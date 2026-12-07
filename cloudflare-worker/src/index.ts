/**
 * Optional Cloudflare Workers edge-caching market proxy for Stateris.
 *
 * Free tier gives 100,000 requests/day per worker + global edge Cache API,
 * collapsing thousands of concurrent user reads into ~1 upstream API call per minute.
 *
 * Deploy: `cd cloudflare-worker && npm install && npx wrangler deploy`
 * Then paste the worker URL in Stateris -> Settings -> Optional API Keys & Proxy.
 */
export interface Env {
  CACHE_TTL_SECONDS?: string;
  COINGECKO_DEMO_KEY?: string;
}

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
};

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: CORS_HEADERS });
    }
    if (request.method !== "GET") {
      return jsonResponse({ error: "Method not allowed" }, 405);
    }

    const url = new URL(request.url);
    const ttl = Math.max(30, Number(env.CACHE_TTL_SECONDS || "60"));
    const cache = caches.default;
    const cacheKey = new Request(url.toString(), { method: "GET" });

    const cached = await cache.match(cacheKey);
    if (cached) {
      const headers = new Headers(cached.headers);
      headers.set("X-Stateris-Cache", "HIT");
      return new Response(cached.body, { status: cached.status, headers });
    }

    let upstreamUrl: string | null = null;
    const upstreamHeaders: Record<string, string> = {
      Accept: "application/json",
      "User-Agent": "StaterisEdgeProxy/1.0",
    };

    if (url.pathname === "/api/markets") {
      const perPage = Math.min(250, Math.max(10, Number(url.searchParams.get("per_page") || "100")));
      upstreamUrl =
        `https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd` +
        `&order=market_cap_desc&per_page=${perPage}&page=1&sparkline=true&price_change_percentage=24h`;
      if (env.COINGECKO_DEMO_KEY) {
        upstreamHeaders["x-cg-demo-api-key"] = env.COINGECKO_DEMO_KEY;
      }
    } else if (url.pathname === "/api/fx") {
      upstreamUrl = "https://api.frankfurter.dev/v1/latest?base=USD";
    } else if (url.pathname === "/health") {
      return jsonResponse({ ok: true, service: "stateris-edge-proxy", ttl_seconds: ttl }, 200);
    } else {
      return jsonResponse({ error: "Unknown route. Try /api/markets, /api/fx, or /health." }, 404);
    }

    const res = await fetch(upstreamUrl, { headers: upstreamHeaders });
    const body = await res.text();
    const response = new Response(body, {
      status: res.status,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": res.ok ? `public, max-age=${ttl}, s-maxage=${ttl}` : "no-store",
        "X-Stateris-Cache": "MISS",
        ...CORS_HEADERS,
      },
    });

    if (res.ok) {
      ctx.waitUntil(cache.put(cacheKey, response.clone()));
    }
    return response;
  },
};

function jsonResponse(payload: unknown, status: number): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...CORS_HEADERS },
  });
}
