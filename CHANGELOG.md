# Changelog

Every release of Stateris and what changed in it.

## [1.0.5] - 2026-12-07

### Fixed
- CSV imports no longer double-count quote-currency movements when a trade row has `Sync Base Holding = true` (or a crypto-for-crypto pair without a sync column) and its companion counter-leg row is already present in the file, including on Stateris CSV export/re-import round-trips.
- Ledgers hit by earlier imports clean themselves up. On startup and after a JSON restore, Stateris removes the redundant auto-generated `"Synced holding from …"` rows and leaves real synced trades alone.
- The balance changes in the CSV import preview update as soon as you toggle "Skip duplicate transactions" or "Also move the paid currency".

## [1.0.4] - 2026-12-07

### Added
- Automatic backups (Settings → Automatic Backups): writes the full JSON backup Daily, Weekly or Monthly to a folder you choose, keeps the newest 5, 10 or 30, and shows when the last backup ran or why it failed. "Back up now" runs one immediately. Restore as before from CSV Import / Export & Backup.

## [1.0.3] - 2026-12-07

### Added
- Appearance settings: Mode (System / Dark / Light), seven accent colours (Cobalt, Emerald, Gold, Violet, Rose, Teal, Graphite) and three dark backgrounds (Graphite, Midnight, Pure black). Changes apply instantly. The old "OLED Pure Black" switch carries over as the Pure black background.

### Changed
- Dark themes have clearly separated background, card and control tones, brighter secondary text and visible borders.
- Switches were nearly invisible when off. They now show a thumb, track and outline in every theme.
- Filter chips, time-range selectors and the bottom navigation use a filled selected state instead of a faint tint.
- Accent-coloured buttons pick a readable text colour for each accent, and income entries use a theme colour.

## [1.0.2] - 2026-12-07

### Fixed
- Holdings with no live price (e.g. gold imported as `GOLD (Gold (non expiry))`) were valued at $0, left out of the portfolio total and shown as a -100% loss.
  - Currency names with nested brackets are now split correctly (`GOLD` / `Gold (non expiry)`). Assets already imported with the broken symbol are repaired on the next price refresh.
  - Commodities map to real Yahoo tickers (gold → `GC=F`, silver → `SI=F`, etc.) instead of the bare symbol (`GOLD` on Yahoo is Barrick Gold stock). Forex pairs map to `EURUSD=X` style tickers.
  - Crypto imported under a symbol that Binance does not list gets its CoinGecko id looked up once, so it is priced too.
  - If a holding still has no live quote, it is valued at its last trade price (marked "last trade") instead of $0.
- Re-importing a CSV that was imported with an older version still detects the duplicates.

### Changed
- New app icon and logo: an allocation ring with a rising line, instead of the crypto-style faceted coin. The themed (monochrome) icon and the website logo match.

## [1.0.1] - 2026-12-07

### Fixed
- Crash ("FOREIGN KEY constraint failed") after importing a CSV or loading sample data. Price refreshes deleted and re-inserted asset rows, which broke the transactions pointing at them. Stateris now updates assets in place.
- CSV import overstating crypto balances:
  - The currency paid in a trade (e.g. BTC spent on ETH) is now subtracted. A `Sync Base Holding` column, if present, still decides per row.
  - Unknown transaction types are skipped with a warning instead of being counted as additions.
  - Negative amounts on incoming types are treated as outflows.
- Dates like `2023-06-01 19:31:54-04:00` are accepted; dates without a timezone use the phone's local time.
- CSV import runs in a single database transaction and falls back to an existing portfolio if the selected one was deleted.

### Changed
- Import preview shows how much each balance will change.
- Plainer design: neutral colours, smaller corner radii, no gradients, less marketing text.
- The app describes CSV import and export in general terms and no longer names other apps.

## [1.0.0] - 2026-12-07

### Added
- Native Android app in Kotlin, Jetpack Compose and Material 3, with Obsidian Dark, OLED Pure Black and Light themes.
- Unlimited portfolios and tracked assets: crypto, stocks, ETFs and funds, indices, commodities, forex, fiat, and custom or contract tokens.
- `BigDecimal` accounting with WAC, FIFO and LIFO cost basis, realized and unrealized P/L, break-even price, dividends, staking, airdrops, fees, and Delta-style syncing of the quote currency holding.
- Portfolio and asset price charts you can scrub with a finger (`1H`, `24H`, `1W`, `1M`, `3M`, `1Y`, `ALL`), plus 7-day sparklines.
- CSV import and export compatible with Delta Investment Tracker. RFC 4180 parser, skips template instructions, detects duplicates, exports a holdings snapshot, includes a sample file. Full JSON backup and restore.
- Watch-only wallet tracking that detects incoming and outgoing transfers on 14 blockchains: Bitcoin, Ethereum, Solana, Base, Arbitrum, Optimism, Polygon, BNB Smart Chain, Avalanche C-Chain, zkSync Era, Litecoin, TRON, XRP Ledger and Dogecoin. Background sync with notifications, a spam and phishing token filter, a dust filter, and a block on pasting seed phrases or private keys.
- Analytics: allocation donut by asset, class or exchange and wallet, diversification score, stablecoin share, fees, top gainers and losers, and unlimited local price alerts.
- Privacy: discreet mode that hides balances, optional `FLAG_SECURE` screenshot blocking, and an optional biometric or device-credential lock.
- Free market data with fallbacks: Binance Data API, DefiLlama, CoinGecko, CoinPaprika, Yahoo Finance, Frankfurter (ECB rates), an hourly snapshot on GitHub Pages and an optional Cloudflare Worker proxy.
- One-tap Obtainium install link, a downloadable Obtainium config and a GitHub Actions pipeline that builds releases.
