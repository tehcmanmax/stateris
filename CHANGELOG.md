# Changelog

All notable changes to **Stateris** are documented here.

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
