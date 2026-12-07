# Stateris Optional Edge Proxy (Cloudflare Workers)

Stateris works **100% standalone with no backend required** (each Android device queries high-quota public APIs directly + falls back to the free GitHub Pages CDN market snapshot).

If you ever want an additional ultra-fast shared edge cache (100,000 free requests/day + Cloudflare Cache API collapsing concurrent reads to ~1 upstream request per minute):

```bash
cd cloudflare-worker
npm install
npx wrangler login
# Optional: attach a free CoinGecko Demo key
npx wrangler secret put COINGECKO_DEMO_KEY
npm run deploy
```

Then open **Stateris → Settings → Optional API Keys & Proxy → Cloudflare Worker Proxy URL** and paste your `https://stateris-edge-proxy.<your-subdomain>.workers.dev` URL.
