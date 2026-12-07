# Changelog

All notable changes to **Stateris** are documented here.

## [1.0.5] - 2026-12-07

### Fixed
- CSV imports no longer double-count quote-currency movements when a trade row has `Sync Base Holding = true` (or a crypto-for-crypto pair without a sync column) and its companion counter-leg row is already present in the file, including on Stateris CSV export/re-import round-trips.
- Existing ledgers affected by earlier imports automatically remove redundant auto-generated `"Synced holding from …"` rows on startup and after JSON backup restore, while leaving legitimate synced trades untouched.
- CSV import preview balance changes now update live when toggling "Skip duplicate transactions" or "Also move the paid currency".

## [1.0.4] - 2026-12-07

### Added
- Automatic backups (Settings → Automatic Backups): writes the full JSON backup Daily, Weekly or Monthly to a folder you choose, keeps the newest 5, 10 or 30, and shows when the last backup ran or why it failed. "Back up now" runs one immediately. Restore as before from CSV Import / Export & Backup.

## [1.0.3] - 2026-12-07

### Added
- Appearance settings: Mode (System / Dark / Light), seven accent colours (Cobalt, Emerald, Gold, Violet, Rose, Teal, Graphite) and three dark backgrounds (Graphite, Midnight, Pure black). Changes apply instantly. The old "OLED Pure Black" switch carries over as the Pure black background.

### Changed
- Dark themes have clearly separated background, card and control tones, brighter secondary text and visible borders.
- Switches were nearly invisible when off; they now have a visible thumb, track and outline in every theme.
- Filter chips, time-range selectors and the bottom navigation use a filled selected state instead of a faint tint.
- Accent-coloured buttons pick a readable text colour for each accent; income entries use a theme colour.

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
- Crash ("FOREIGN KEY constraint failed") after importing a CSV or loading sample data. Price refreshes replaced asset rows by deleting and re-inserting them, which broke rows that transactions point to. Assets are now updated in place.
- CSV import overstating crypto balances:
  - The currency paid in a trade (e.g. BTC spent on ETH) is now subtracted. A `Sync Base Holding` column, if present, still decides per row.
  - Unknown transaction types are skipped with a warning instead of being counted as additions.
  - Negative amounts on incoming types are treated as outflows.
- Dates like `2023-06-01 19:31:54-04:00` are accepted; dates without a timezone use the phone's local time.
- CSV import runs in a single database transaction and falls back to an existing portfolio if the selected one was deleted.

### Changed
- Import preview shows how much each balance will change.
- Plainer design: neutral colours, smaller corner radii, no gradients, less marketing text.
- CSV import/export described generically; no references to other apps.

## [1.0.0] - 2026-12-07

### Added
- Native Android app built with Kotlin, Jetpack Compose, and Material 3 (Obsidian Dark, OLED Pure Black, and Light themes).
- Unlimited portfolios, unlimited tracked assets (crypto, stocks, ETFs/funds, indices, commodities, forex, fiat, and custom/contract tokens).
- Exact `BigDecimal` accounting engine supporting **WAC**, **FIFO**, and **LIFO** cost-basis methods, realized/unrealized P/L, break-even price, dividends/staking/airdrops, fees, and Delta-style quote cash holding sync.
- Interactive touch-scrubbable portfolio and asset price charts (`1H`, `24H`, `1W`, `1M`, `3M`, `1Y`, `ALL`) with inline 7-day sparklines.
- Full **Delta Investment Tracker-compatible CSV import & export** (RFC 4180 parser, auto-skipping template instructions, duplicate detection, Holdings Snapshot CSV, sample template, plus Full JSON Backup & Restore).
- Watch-only automatic on-chain wallet tracking & inflow/outflow detection across **14 blockchains** (Bitcoin, Ethereum, Solana, Base, Arbitrum, Optimism, Polygon, BNB Smart Chain, Avalanche C-Chain, zkSync Era, Litecoin, TRON, XRP Ledger, Dogecoin) with background WorkManager notifications, spam/phishing token filter, dust filter, and seed-phrase/private-key paste protection.
- Portfolio Analytics: interactive Donut Allocation (by asset, class, exchange/wallet), diversification score, stablecoin ratio, fee breakdown, top gainers/losers, and unlimited local Price Alerts.
- Security & privacy: Discreet balance masking, optional `FLAG_SECURE` screenshot blocking, optional Biometric / device credential lock.
- Zero-cost high-quota market data failover stack (Binance Data API, DefiLlama, CoinGecko, CoinPaprika, Yahoo Finance, Frankfurter ECB, GitHub Pages Fastly CDN snapshot, plus optional Cloudflare Worker edge proxy).
- 1-click **Obtainium** install deep link, downloadable JSON config, and automated GitHub Actions CI/CD release pipeline.
