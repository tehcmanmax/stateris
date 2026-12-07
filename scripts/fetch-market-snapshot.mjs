#!/usr/bin/env node
/**
 * Zero-dependency market snapshot fetcher run by GitHub Actions on a cron schedule.
 * Publishes top 250 crypto assets + 7d sparklines + fiat FX rates to docs/data/market-snapshot.json,
 * served globally via GitHub Pages (Fastly CDN) at $0/month for virtually unlimited concurrent users.
 */
import { mkdir, writeFile } from "node:fs/promises";
import path from "node:path";

const OUT_PATH = path.resolve("docs/data/market-snapshot.json");
const UA = "StaterisSnapshotBot/1.0 (+https://github.com/tehcmanmax/stateris)";

function downsample(arr, target = 28) {
  if (!Array.isArray(arr) || arr.length <= target) return arr || [];
  const step = (arr.length - 1) / (target - 1);
  return Array.from({ length: target }, (_, i) => {
    const v = arr[Math.min(arr.length - 1, Math.round(i * step))];
    return Number.isFinite(v) ? Number(v.toPrecision(6)) : 0;
  });
}

async function fetchJson(url) {
  const res = await fetch(url, {
    headers: { Accept: "application/json", "User-Agent": UA },
  });
  if (!res.ok) throw new Error(`${url} -> HTTP ${res.status}`);
  return res.json();
}

async function fetchCryptoAssets() {
  try {
    const cg = await fetchJson(
      "https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&order=market_cap_desc&per_page=200&page=1&sparkline=true&price_change_percentage=24h"
    );
    if (Array.isArray(cg) && cg.length > 0) {
      return {
        source: "coingecko",
        assets: cg.map((c) => ({
          id: c.id,
          symbol: String(c.symbol || "").toUpperCase(),
          name: c.name,
          rank: c.market_cap_rank ?? null,
          price_usd: c.current_price ?? 0,
          change_24h_pct: c.price_change_percentage_24h ?? 0,
          high_24h: c.high_24h ?? 0,
          low_24h: c.low_24h ?? 0,
          volume_24h: c.total_volume ?? 0,
          market_cap: c.market_cap ?? 0,
          circulating_supply: c.circulating_supply ?? 0,
          image: c.image ?? null,
          sparkline: downsample(c.sparkline_in_7d?.price, 28),
        })),
      };
    }
  } catch (err) {
    console.warn("CoinGecko fetch failed, trying CoinPaprika:", err.message);
  }

  const cp = await fetchJson("https://api.coinpaprika.com/v1/tickers?quotes=USD");
  return {
    source: "coinpaprika",
    assets: cp.slice(0, 200).map((c) => ({
      id: `cp:${c.id}`,
      symbol: String(c.symbol || "").toUpperCase(),
      name: c.name,
      rank: c.rank ?? null,
      price_usd: c.quotes?.USD?.price ?? 0,
      change_24h_pct: c.quotes?.USD?.percent_change_24h ?? 0,
      high_24h: 0,
      low_24h: 0,
      volume_24h: c.quotes?.USD?.volume_24h ?? 0,
      market_cap: c.quotes?.USD?.market_cap ?? 0,
      circulating_supply: c.circulating_supply ?? 0,
      image: null,
      sparkline: [],
    })),
  };
}

async function fetchFxRates() {
  try {
    const data = await fetchJson("https://api.frankfurter.dev/v1/latest?base=USD");
    return { source: "frankfurter", rates: { USD: 1, ...(data.rates || {}) } };
  } catch {
    const data = await fetchJson("https://open.er-api.com/v6/latest/USD");
    return { source: "open-er-api", rates: { USD: 1, ...(data.rates || {}) } };
  }
}

async function main() {
  const [crypto, fx] = await Promise.all([fetchCryptoAssets(), fetchFxRates()]);
  const payload = {
    schema_version: 1,
    generated_at: new Date().toISOString(),
    crypto_source: crypto.source,
    fx_source: fx.source,
    fx_from_usd: fx.rates,
    count: crypto.assets.length,
    assets: crypto.assets,
  };
  await mkdir(path.dirname(OUT_PATH), { recursive: true });
  await writeFile(OUT_PATH, JSON.stringify(payload), "utf8");
  console.log(`Wrote ${payload.count} assets (${crypto.source}) + FX (${fx.source}) to ${OUT_PATH}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
