<div align="center">

# Stateris

**Open-source, free, zero-limits crypto & multi-asset portfolio tracker for Android.**

*Named after the ancient Greek statḗr ("balance / standard coin") — built as a private, community-owned alternative to Delta Investment Tracker.*

[![Get it on Obtainium](https://img.shields.io/badge/Get_it_on-Obtainium-22D3EE?style=for-the-badge&logo=android&logoColor=080A0F)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https%3A%2F%2Fgithub.com%2Ftehcmanmax%2Fstateris)
[![Latest Release](https://img.shields.io/github/v/release/tehcmanmax/stateris?style=for-the-badge&color=3B82F6)](https://github.com/tehcmanmax/stateris/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-10B981?style=for-the-badge)](./LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-6366F1?style=for-the-badge&logo=android&logoColor=white)](https://github.com/tehcmanmax/stateris/releases)

[Landing Page](https://tehcmanmax.github.io/stateris/) · [Import into Obtainium](#easy-install-with-obtainium) · [Delta CSV Guide](#delta-compatible-csv-import--export) · [Wallet Tracking](#automatic-wallet-inflow-tracking-14-chains) · [Free-Quota Architecture](#free-hosting--maximum-quota-architecture)

</div>

---

## Why Stateris?

Proprietary portfolio apps like Delta gate asset limits, portfolio counts, analytics, and multi-wallet connections behind expensive subscriptions while collecting account telemetry. **Stateris** puts everything on your Android device — **100% free, open source (GPL-3.0), local-first, and unlimited**.

| Capability | Delta (Free Tier) | **Stateris** |
| :--- | :---: | :---: |
| Tracked assets & watchlist | Limited | **Unlimited** |
| Multiple portfolios | Limited | **Unlimited** |
| Watch-only wallet connections | Capped | **Unlimited (14 chains)** |
| Auto on-chain inflow detection | Paid / limited | **Free & background-synced** |
| Pro analytics & allocation donut | Paid (PRO) | **Free forever** |
| Cost-basis methods (WAC / FIFO / LIFO) | Limited | **All 3 included (`BigDecimal`)** |
| Delta CSV import & export | Yes | **100% compatible + duplicate guard** |
| Custom / unlisted contract tokens | Unsupported | **Supported (DefiLlama + manual)** |
| Unlimited price alerts | Limited | **Unlimited (local WorkManager)** |
| Account required / tracking | Yes | **None — 100% local SQLite** |

---

## Easy Install with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs and auto-updates Stateris directly from GitHub Releases with no Play Store required. Choose any of the three methods:

### Option 1 — One-Tap Badge (Easiest)
Tap the badge below on your Android phone (desktop visitors see Obtainium's official redirect page):

[![Add Stateris to Obtainium](https://img.shields.io/badge/Add_to-Obtainium-3B82F6?style=for-the-badge&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https%3A%2F%2Fgithub.com%2Ftehcmanmax%2Fstateris)

Direct URI scheme (if pasting into Android):
```text
obtainium://add/https://github.com/tehcmanmax/stateris
```

### Option 2 — Import Obtainium JSON Config (Pre-Configured APK Filter)
1. Download [`obtainium/stateris-obtainium.json`](./obtainium/stateris-obtainium.json) (or from `https://tehcmanmax.github.io/stateris/obtainium.json`).
2. Open **Obtainium → Import / Export → Obtainium Import** and select the downloaded JSON file.

### Option 3 — Paste Repository URL
1. Open **Obtainium → Add App**.
2. Paste `https://github.com/tehcmanmax/stateris` and tap **Add**.
   Release APKs are consistently named `stateris-v<version>-universal.apk` with matching `.sha256` checksums and consistent release signing so upgrades install seamlessly.

---

## Core Features

- **Modern Native Android UI (Jetpack Compose + Material 3):** Obsidian Dark, **OLED Pure Black (`#000000`)**, and Light themes, edge-to-edge layout, tabular lining numerals (`tnum`), interactive touch-scrubbable charts (`1H`, `24H`, `1W`, `1M`, `3M`, `1Y`, `ALL`) with haptic feedback, and 7-day inline sparklines.
- **Exact `BigDecimal` Ledger Engine:** Supports `BUY`, `SELL`, `DEPOSIT`, `WITHDRAW`, `TRANSFER`, `DIVIDEND`, `AIRDROP`, `STAKING`, `MINING`, `FORK`, and `OTHER` with **WAC**, **FIFO**, and **LIFO** accounting, realized & unrealized P/L, break-even price, fee audits, and Delta-style **Sync Holding** cash deduction.
- **Multi-Asset Coverage:** Cryptocurrencies (15,000+ via CoinGecko, Binance, CoinPaprika & DefiLlama contract lookup), plus Stocks, ETFs/Funds, Indices, Commodities, Forex (Yahoo Finance), and Fiat currencies (`USD`, `EUR`, `GBP`, `CHF`, `JPY`, `CAD`, `AUD`, `PLN`, `SEK`, `BRL`, `INR`, `BTC`, `ETH`).
- **Crypto Security & Privacy Best Practices:**
  - **Strictly Watch-Only:** Stateris never requests private keys or mnemonics and **actively blocks accidental pastes** of 12/24-word seed phrases, 64-hex private keys, and Bitcoin WIF keys.
  - **Discreet Mode:** One-tap balance masking (`•••••`).
  - **Screenshot & Recents Protection:** Optional `FLAG_SECURE` toggle.
  - **Biometric / Device Lock:** Optional fingerprint, face, or PIN prompt on launch.
  - **Scam & Dust Token Filter:** Automatically ignores phishing airdrop tokens containing URLs/claim bait and configurable micro-dust under a USD threshold.
  - **Tx-Hash Deduplication:** Unique database index on `externalTxId` prevents duplicate wallet or CSV entries across repeated syncs.
- **Portfolio Analytics & Unlimited Alerts:** Allocation donut charts (by Asset, Asset Class, or Exchange/Wallet), diversification score (inverse HHI), stablecoin exposure, top performers, fee breakdown by currency, and background local price alerts (`Above`, `Below`, `+% 24h`, `-% 24h`).

---

## Automatic Wallet Inflow Tracking (14 Chains)

Add any public address under the **Wallets** tab. Stateris auto-detects the blockchain format, validates checksums (including Bitcoin Base58Check), and syncs incoming deposits and tokens automatically on a configurable background `WorkManager` schedule (`15 min` – `12 hr` or manual, optional Wi-Fi-only) with Android push notifications for newly received inflows.

| Blockchain | Native + Tokens | Free Keyless Provider(s) | Mode |
| :--- | :--- | :--- | :--- |
| **Bitcoin** | BTC | Mempool.space → Blockstream failover | Full UTXO tx history + mempool |
| **Ethereum** | ETH + ERC-20 | Blockscout v2 → Routescan → PublicNode RPC | Full tx & token transfer history |
| **Solana** | SOL + SPL | Solana Mainnet RPC → PublicNode SOL | Balance + SPL accounts + tx deltas |
| **Optimism** | ETH + ERC-20 | Blockscout v2 (`explorer.optimism.io`) | Full tx & token transfer history |
| **Avalanche C-Chain** | AVAX + ERC-20 | Routescan → PublicNode RPC | Full tx & token transfer history |
| **zkSync Era** | ETH + ERC-20 | Blockscout v2 (`zksync.blockscout.com`) | Full tx & token transfer history |
| **Base** | ETH + ERC-20 | PublicNode RPC (`eth_getBalance` + `eth_getLogs`) | Auto inflow & token watcher* |
| **Arbitrum One** | ETH + ERC-20 | PublicNode RPC (`eth_getBalance` + `eth_getLogs`) | Auto inflow & token watcher* |
| **Polygon PoS** | POL + ERC-20 | PublicNode RPC (`eth_getBalance` + `eth_getLogs`) | Auto inflow & token watcher* |
| **BNB Smart Chain** | BNB + BEP-20 | PublicNode RPC (`eth_getBalance` + `eth_getLogs`) | Auto inflow & token watcher* |
| **Litecoin** | LTC | Litecoinspace (Esplora) | Full UTXO tx history |
| **TRON** | TRX + TRC-20 | TronGrid Public API | Balance + TRC-20 transfers |
| **XRP Ledger** | XRP | XRPL Cluster JSON-RPC | Full payment history |
| **Dogecoin** | DOGE | BlockCypher Public API | Balance + tx refs |

*\*Tip: Adding an optional free **Etherscan V2 API key** in **Settings → Optional API Keys & Proxy** unlocks full legacy historical transaction lists across Base, Arbitrum, Polygon, and BNB Smart Chain as well.*

---

## Delta-Compatible CSV Import & Export

Open **Settings → CSV Import / Export & Backup** (or tap **Delta CSV** on the Portfolio screen).

- **Import CSV:** Uses Android's Storage Access Framework (no storage permissions required).
  - Supports official **Delta v2 CSV**, **Delta Legacy CSV**, and generic exchange CSVs (comma, semicolon, or tab separated, European or US decimals).
  - **Auto-skips Delta template instructional rows** above the header.
  - Parses bracketed names such as `SOL (Solana)` or `RENDER* (RENDER)`.
  - Shows a **live import preview** with detected assets, row warnings, and **duplicate skipping** before committing.
- **Export Transactions CSV (Delta format):**
  ```csv
  Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency (name),Exchange,Sent/Received from,Sent to,Fee amount,Fee currency (name),Broker,Notes,Sync Base Holding
  ```
- **Export Holdings Snapshot CSV:** Current quantities, avg buy prices, live prices, cost basis, unrealized/realized P/L, fees, allocation %, and 24h changes.
- **Full JSON Backup & Restore:** One file containing all portfolios, custom assets, transactions, watched wallets, alerts, and watchlist.
- Sample ready-to-test file: [`samples/delta-sample-import.csv`](./samples/delta-sample-import.csv).

---

## Free Hosting & Maximum Quota Architecture

Stateris is deliberately engineered so hosting costs **$0/month** while scaling smoothly to **tens of thousands of users**:

```mermaid
flowchart LR
    Device["Android App (Room SQLite)"] -->|"Direct per-user IP quota"| Binance["Binance Data API\n(6,000 weight/min/IP)"]
    Device -->|"Batch IDs & 0x contracts"| Llama["DefiLlama Coins API\n(Free, Keyless)"]
    Device -->|"Icons, Ranks, 7d Sparkline"| Gecko["CoinGecko / CoinPaprika"]
    Device -->|"Stocks, ETFs, Indices"| Yahoo["Yahoo Finance v8"]
    Device -->|"Fiat FX"| FX["Frankfurter ECB / ER-API"]
    Device -->|"On-Chain Wallets"| Chains["Mempool · Blockscout · Routescan\nPublicNode · Solana · TronGrid · XRPL"]
    Device -.->|"Zero-limit CDN Fallback"| Pages["GitHub Pages (Fastly CDN)\nmarket-snapshot.json"]
    Device -.->|"Optional Edge Cache"| CF["Cloudflare Worker\n(100k req/day free + Cache API)"]
    Actions["GitHub Actions\n(Hourly Cron)"] --> Pages
```

1. **Local-First User Data:** All portfolios, transactions, and alerts live exclusively in on-device Room/SQLite — zero database hosting costs and zero central server bottleneck.
2. **Client-Distributed API Quotas:** Every user's phone queries high-quota keyless public APIs directly (`data-api.binance.vision`, `coins.llama.fi`, `api.frankfurter.dev`, `publicnode.com`, `mempool.space`, `eth.blockscout.com`), meaning total effective quota **scales linearly with your user count** instead of exhausting one shared server key.
3. **Aggressive Request Efficiency:** Single batched HTTP requests (up to 80 Binance tickers or 60 DefiLlama tokens per call), 24 MB OkHttp disk cache, Room historical chart TTL caching, and smart exponential backoff.
4. **Free GitHub Pages CDN Fallback:** `.github/workflows/pages.yml` refreshes `docs/data/market-snapshot.json` hourly and publishes it via GitHub Pages (Fastly global CDN) at `https://tehcmanmax.github.io/stateris/data/market-snapshot.json` — absorbing massive traffic if any upstream API throttles.
5. **Optional Cloudflare Worker Edge Proxy:** Ready-to-deploy worker in [`cloudflare-worker/`](./cloudflare-worker/) (100,000 free requests/day + Cloudflare Cache API).
6. **Free Release Distribution:** Signed universal APKs hosted on GitHub Releases with automated CI/CD builds (`.github/workflows/release.yml`).

---

## Building from Source

Requirements: **JDK 21** and Android SDK (`compileSdk 37.2`).

```bash
git clone https://github.com/tehcmanmax/stateris.git
cd stateris

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (provide keystore env vars or local.properties)
export STATERIS_KEYSTORE_PATH=/path/to/stateris-release.keystore
export STATERIS_KEYSTORE_PASSWORD=***
export STATERIS_KEY_ALIAS=stateris
export STATERIS_KEY_PASSWORD=***
./gradlew assembleRelease
```

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [`LICENSE`](./LICENSE).
