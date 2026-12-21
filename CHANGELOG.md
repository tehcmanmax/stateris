# Changelog

Every release of Stateris and what changed in it.

## [1.0.6] - 2026-12-21

### Added
- Undo snackbar when deleting a transaction, restoring both the transaction and any synced quote-currency leg.
- SHA-256 integrity checksums and schema-version checks on JSON backups, while staying compatible with older backup files.
- TalkBack descriptions for masked balances and gain or loss badges.

### Changed
- Currency conversions and 24-hour portfolio changes run in `BigDecimal`, allocation percentages sum to 100% with the Largest Remainder method, and tiny dust remainders after full sells clamp to zero.
- Portfolio and analytics calculations run on a background dispatcher instead of the main thread.
- Biometric lock shows the lock screen immediately on startup without flashing balances, keeps lock state across screen rotation, and re-locks after 15 seconds in the background.
- Android cloud backups and device transfers exclude Stateris data, including Room WAL and SHM files, and notifications mask amounts while discreet mode or app lock is active.
- Watch-only wallet validation also blocks extended private keys (`xprv`, `yprv`, `zprv`) and Solana JSON keypairs.
- CSV export neutralizes spreadsheet formula cells and strips the guard cleanly on re-import.

### Fixed
- Editing a non-Bitcoin transaction no longer risks overwriting its asset with Bitcoin.
- Double-tapping Save in the transaction form no longer inserts duplicate rows, and the date picker no longer shifts dates west of UTC.
- European decimal inputs (such as `1.234,56`) parse accurately, crypto-quoted pairs keep 8 decimal places in the add-transaction form, and formatted zero values no longer show a minus sign.
- Restoring a JSON backup preserves wallet links (`walletId` and `externalId`) and deduplicates price alerts.
- Non-USD Yahoo Finance quotes and historical charts convert to USD instead of mixing currencies.
- EVM, TRON, and Solana wallet sync no longer creates duplicate transfers when pagination shifts or logs zero-balance ERC-20 withdrawals.

## [1.0.5] - 2026-12-07

### Fixed
- CSV imports no longer double-count quote-currency movements when a trade row has `Sync Base Holding = true` (or a crypto-for-crypto pair without a sync column) and its companion counter-leg row is already present in the file, including on Stateris CSV export/re-import round-trips.
- Ledgers hit by earlier imports clean themselves up. On startup and after a JSON restore, Stateris removes the redundant auto-generated `"Synced holding from …"` rows and leaves real synced trades alone.
- The balance changes in the CSV import preview update as soon as you toggle "Skip duplicate transactions" or "Also move the paid currency".

## [1.0.4] - 2026-12-07

### Added
- Automatic backups, under Automatic Backups in Settings. Stateris writes the full JSON backup daily, weekly or monthly to a folder you choose and keeps the newest 5, 10 or 30. It shows when the last backup ran or why it failed. "Back up now" runs a backup at once. You restore a backup as before, from CSV Import / Export & Backup.

## [1.0.3] - 2026-12-07

### Added
- Appearance settings: Mode (System / Dark / Light), seven accent colours (Cobalt, Emerald, Gold, Violet, Rose, Teal, Graphite) and three dark backgrounds (Graphite, Midnight, Pure black). Changes apply instantly. The old "OLED Pure Black" switch carries over as the Pure black background.

### Changed
- Dark themes use distinct tones for the background, cards and controls, brighter secondary text and visible borders.
- Switches were nearly invisible when off. They now show a thumb, track and outline in every theme.
- Filter chips, time-range selectors and the bottom navigation use a filled selected state instead of a faint tint.
- Accent-coloured buttons pick a readable text colour for each accent, and income entries use a theme colour.

## [1.0.2] - 2026-12-07

### Fixed
- Holdings with no live price, for example gold imported as `GOLD (Gold (non expiry))`, were valued at $0, left out of the portfolio total and shown as a -100% loss.
  - Currency names with nested brackets are now split correctly (`GOLD` / `Gold (non expiry)`). Assets already imported with the broken symbol are repaired on the next price refresh.
  - Commodities map to real Yahoo tickers, such as `GC=F` for gold and `SI=F` for silver, instead of the bare symbol. On Yahoo, `GOLD` is Barrick Gold stock. Forex pairs map to `EURUSD=X` style tickers.
  - Crypto imported under a symbol that Binance does not list gets its CoinGecko id looked up once, so it is priced too.
  - If a holding still has no live quote, Stateris values it at its last trade price, marked "last trade", instead of $0.
- Re-importing a CSV that was imported with an older version still detects the duplicates.

### Changed
- New app icon and logo: an allocation ring with a rising line, instead of the crypto-style faceted coin. The themed (monochrome) icon and the website logo match.

## [1.0.1] - 2026-12-07

### Fixed
- Crash ("FOREIGN KEY constraint failed") after importing a CSV or loading sample data. Price refreshes deleted and re-inserted asset rows, which broke the transactions pointing at them. Stateris now updates assets in place.
- CSV import overstating crypto balances:
  - Stateris now subtracts the currency paid in a trade, for example the BTC spent on ETH. A `Sync Base Holding` column, if present, still decides per row.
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
- `BigDecimal` accounting with WAC, FIFO and LIFO cost basis, realized and unrealized profit and loss, break-even price, dividends, staking, airdrops, fees, and Delta-style syncing of the quote currency holding.
- Portfolio and asset price charts you can scrub with a finger (`1H`, `24H`, `1W`, `1M`, `3M`, `1Y`, `ALL`), plus 7-day sparklines.
- CSV import and export compatible with Delta Investment Tracker. RFC 4180 parser, skips template instructions, detects duplicates, exports a holdings snapshot, includes a sample file. Full JSON backup and restore.
- Watch-only wallet tracking that detects incoming and outgoing transfers on 14 blockchains: Bitcoin, Ethereum, Solana, Base, Arbitrum, Optimism, Polygon, BNB Smart Chain, Avalanche C-Chain, zkSync Era, Litecoin, TRON, XRP Ledger and Dogecoin. Background sync with notifications, a spam and phishing token filter, a dust filter, and a block on pasting seed phrases or private keys.
- Analytics: allocation donut by asset, class or exchange and wallet, diversification score, stablecoin share, fees, top gainers and losers, and unlimited local price alerts.
- Privacy: discreet mode that hides balances, optional `FLAG_SECURE` screenshot blocking, and an optional biometric or device-credential lock.
- Free market data with fallbacks: Binance Data API, DefiLlama, CoinGecko, CoinPaprika, Yahoo Finance, Frankfurter (ECB rates), an hourly snapshot on GitHub Pages and an optional Cloudflare Worker proxy.
- One-tap Obtainium install link, a downloadable Obtainium config and a GitHub Actions pipeline that builds releases.
