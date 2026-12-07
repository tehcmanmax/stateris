# Changelog

All notable changes to **Stateris** are documented here.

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
