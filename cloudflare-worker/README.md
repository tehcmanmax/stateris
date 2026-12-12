# Optional Stateris edge proxy on Cloudflare Workers

Stateris doesn't need a backend. Each phone calls public APIs itself and falls back to the free market snapshot on GitHub Pages.

This Worker adds a shared cache in front of those APIs if you want one. The free tier allows 100,000 requests a day, and the Cloudflare Cache API turns many simultaneous reads into about one upstream request per minute.

```bash
cd cloudflare-worker
npm install
npx wrangler login
# Optional: add a free CoinGecko Demo key
npx wrangler secret put COINGECKO_DEMO_KEY
npm run deploy
```

Then open Settings in Stateris, go to **Optional API Keys & Proxy** and paste your `https://stateris-edge-proxy.<your-subdomain>.workers.dev` URL into **Cloudflare Worker Proxy URL**.
