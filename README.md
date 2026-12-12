<div align="center">

# Stateris

**Stateris is an open-source Android app that tracks portfolios of crypto and other assets.**

*The name comes from the ancient Greek statḗr, which was a standard coin and a unit of weight.*

[![Get it on Obtainium](https://img.shields.io/badge/Get_it_on-Obtainium-5B83B0?style=flat-square&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https%3A%2F%2Fgithub.com%2Ftehcmanmax%2Fstateris)
[![Latest Release](https://img.shields.io/github/v/release/tehcmanmax/stateris?style=flat-square)](https://github.com/tehcmanmax/stateris/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-4FAF7A?style=flat-square)](./LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-777?style=flat-square&logo=android&logoColor=white)](https://github.com/tehcmanmax/stateris/releases)

[Website](https://tehcmanmax.github.io/stateris/) · [Install with Obtainium](#install-with-obtainium) · [CSV import and export](#csv-import-and-export) · [Wallet tracking](#wallet-tracking-14-chains)

</div>

---

## What it does

- Tracks crypto, stocks, ETFs, funds, commodities, forex and cash across as many portfolios as you like.
- Watches public wallet addresses on 14 blockchains and records incoming coins for you.
- Imports and exports transactions as CSV, and backs everything up to one JSON file.
- Calculates cost basis with WAC, FIFO or LIFO, shows realized and unrealized profit and loss, and sends price alerts.
- Keeps all data on the phone. It needs no account, has no tracking and is licensed under GPL-3.0.

---

## Install with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs Stateris from GitHub Releases and keeps it updated, without the Play Store. Pick one of three ways.

### Option 1, one tap

Tap this badge on your Android phone. On a desktop it opens Obtainium's redirect page.

[![Add Stateris to Obtainium](https://img.shields.io/badge/Add_to-Obtainium-3B82F6?style=for-the-badge&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https%3A%2F%2Fgithub.com%2Ftehcmanmax%2Fstateris)

Or paste this link on the phone:
```text
obtainium://add/https://github.com/tehcmanmax/stateris
```

### Option 2, import the config file

1. Download [`obtainium/stateris-obtainium.json`](./obtainium/stateris-obtainium.json), also at `https://tehcmanmax.github.io/stateris/obtainium.json`. It already has the right APK filter.
2. In Obtainium, open **Import / Export**, choose **Obtainium Import** and pick the file.

### Option 3, paste the repository URL

1. In Obtainium, open **Add App**.
2. Paste `https://github.com/tehcmanmax/stateris` and tap **Add**.

Release APKs are always named `stateris-v<version>-universal.apk`, ship with a `.sha256` checksum and use the same signing key, so updates install over the old version.

---

## Features

- **Native Android app.** Stateris uses Jetpack Compose and Material 3. You can choose System, Dark or Light mode, seven accent colours and three dark backgrounds, including pure black for OLED screens. Numbers use tabular figures, so columns line up. Charts cover `1H`, `24H`, `1W`, `1M`, `3M`, `1Y` and `ALL`, respond to touch with haptic feedback, and each asset has a 7-day sparkline.
- **Exact accounting.** Every amount is a `BigDecimal`. Transaction types are `BUY`, `SELL`, `DEPOSIT`, `WITHDRAW`, `TRANSFER`, `DIVIDEND`, `AIRDROP`, `STAKING`, `MINING`, `FORK` and `OTHER`. Stateris calculates cost basis with WAC, FIFO or LIFO, and shows realized and unrealized profit and loss, break-even price and fees. With **Sync Holding** on, a trade also subtracts the currency you paid with.
- **Many asset types.** Stateris prices more than 15,000 cryptocurrencies through CoinGecko, Binance, CoinPaprika and DefiLlama contract lookup. It prices stocks, ETFs, funds, indices, commodities and forex through Yahoo Finance. It holds cash in `USD`, `EUR`, `GBP`, `CHF`, `JPY`, `CAD`, `AUD`, `PLN`, `SEK`, `BRL` and `INR`, plus `BTC` and `ETH` as base currencies.
- **Security and privacy.**
  - Stateris is watch-only. It never asks for private keys or seed phrases, and it refuses a paste that looks like a 12- or 24-word seed phrase, a 64-character hex private key or a Bitcoin WIF key.
  - One tap on discreet mode replaces balances with `•••••`.
  - An optional `FLAG_SECURE` switch blocks screenshots and hides the app in Recents.
  - An optional lock asks for fingerprint, face or PIN at launch.
  - A filter drops scam airdrop tokens that contain links or ask you to "claim" something. It also drops dust below a USD amount you set.
  - A unique index on `externalTxId` stops the same transaction from being saved twice across wallet syncs and CSV imports.
- **Analytics and alerts.** Donut charts show allocation by asset, asset class or exchange and wallet. Stateris also shows a diversification score based on the inverse HHI, the stablecoin share, the best and worst performers and fees by currency. Price alerts run on the phone in the background and trigger above or below a price, or on a 24-hour move up or down.

---

## Wallet tracking (14 chains)

Add a public address in the **Wallets** tab. Stateris detects which blockchain it belongs to, checks the checksum, including Bitcoin Base58Check, and syncs incoming coins and tokens in the background with `WorkManager`. You choose an interval between 15 minutes and 12 hours, or manual sync only. You can also limit sync to Wi-Fi. A notification tells you when something new arrives.

| Blockchain | Native coin and tokens | Free providers, no key | Mode |
| :--- | :--- | :--- | :--- |
| Bitcoin | BTC | Mempool.space, then Blockstream failover | Full UTXO history and mempool |
| Ethereum | ETH, ERC-20 | Blockscout v2, then Routescan, then PublicNode RPC | Full transaction and token history |
| Solana | SOL, SPL | Solana Mainnet RPC, then PublicNode SOL | Balance, SPL accounts and transaction changes |
| Optimism | ETH, ERC-20 | Blockscout v2 (`explorer.optimism.io`) | Full transaction and token history |
| Avalanche C-Chain | AVAX, ERC-20 | Routescan, then PublicNode RPC | Full transaction and token history |
| zkSync Era | ETH, ERC-20 | Blockscout v2 (`zksync.blockscout.com`) | Full transaction and token history |
| Base | ETH, ERC-20 | PublicNode RPC with `eth_getBalance` and `eth_getLogs` | Incoming coins and tokens* |
| Arbitrum One | ETH, ERC-20 | PublicNode RPC with `eth_getBalance` and `eth_getLogs` | Incoming coins and tokens* |
| Polygon PoS | POL, ERC-20 | PublicNode RPC with `eth_getBalance` and `eth_getLogs` | Incoming coins and tokens* |
| BNB Smart Chain | BNB, BEP-20 | PublicNode RPC with `eth_getBalance` and `eth_getLogs` | Incoming coins and tokens* |
| Litecoin | LTC | Litecoinspace (Esplora) | Full UTXO history |
| TRON | TRX, TRC-20 | TronGrid Public API | Balance and TRC-20 transfers |
| XRP Ledger | XRP | XRPL Cluster JSON-RPC | Full payment history |
| Dogecoin | DOGE | BlockCypher Public API | Balance and transaction references |

*\*If you add a free Etherscan V2 API key under **Optional API Keys & Proxy** in Settings, Stateris also loads the full transaction history on Base, Arbitrum, Polygon and BNB Smart Chain.*

---

## CSV import and export

Open **CSV Import / Export & Backup** in Settings, or tap **CSV** on the Portfolio screen.

- **Import CSV.** Pick a file with Android's file picker. Stateris doesn't need storage permission.
  - Columns can be separated by commas, semicolons or tabs. US and European decimals both work, and so do ISO 8601, RFC 2822 and `yyyy-MM-dd HH:mm:ss±hh:mm` dates.
  - Stateris skips instruction rows above the header and understands names like `SOL (Solana)`.
  - Before saving anything, a preview lists the assets it found, warnings, duplicates and how much each balance will change.
  - Stateris skips rows with an unknown transaction type and shows a warning. Stateris never counts them as purchases.
  - When a trade is paid in another currency, for example ETH bought with BTC, Stateris subtracts the BTC too. If the file has a `Sync Base Holding` column, that column decides row by row.
- **Export transactions as CSV** with these columns:
  ```csv
  Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency (name),Exchange,Sent/Received from,Sent to,Fee amount,Fee currency (name),Broker,Notes,Sync Base Holding
  ```
- **Export holdings as CSV.** The file has one row per asset with the quantity, average buy price, current price, cost basis, profit and loss, and allocation.
- **Back up and restore as JSON.** One file holds portfolios, custom assets, transactions, wallets, alerts and the watchlist.
- **Automatic backups.** Stateris writes the JSON backup daily, weekly or monthly to a folder you choose, such as one your cloud app syncs, and keeps the newest 5, 10 or 30.
- To try the import, use [`samples/sample-import.csv`](./samples/sample-import.csv).

---

## Hosting for $0 a month

Stateris needs no paid server, even with many users.

```mermaid
flowchart LR
    Device["Android App (Room SQLite)"] -->|"Direct per-user IP quota"| Binance["Binance Data API\n(6,000 weight/min/IP)"]
    Device -->|"Batch IDs & 0x contracts"| Llama["DefiLlama Coins API\n(Free, Keyless)"]
    Device -->|"Icons, Ranks, 7d Sparkline"| Gecko["CoinGecko / CoinPaprika"]
    Device -->|"Stocks, ETFs, Indices"| Yahoo["Yahoo Finance v8"]
    Device -->|"Fiat FX"| FX["Frankfurter ECB / ER-API"]
    Device -->|"On-Chain Wallets"| Chains["Mempool · Blockscout · Routescan\nPublicNode · Solana · TronGrid · XRPL"]
    Device -.->|"CDN fallback"| Pages["GitHub Pages (Fastly CDN)\nmarket-snapshot.json"]
    Device -.->|"Optional Edge Cache"| CF["Cloudflare Worker\n(100k req/day free + Cache API)"]
    Actions["GitHub Actions\n(Hourly Cron)"] --> Pages
```


1. **Your data stays on your phone.** Portfolios, transactions and alerts exist only in the app's Room database, which is SQLite. There is no central database to pay for or to go down.
2. **Each phone uses its own API quota.** The app calls public APIs that need no key, such as `data-api.binance.vision`, `coins.llama.fi`, `api.frankfurter.dev`, `publicnode.com`, `mempool.space` and `eth.blockscout.com`. Rate limits apply per phone, so more users don't use up a shared key.
3. **The app sends few requests.** One HTTP call fetches up to 80 Binance tickers or 60 DefiLlama tokens. A 24 MB OkHttp disk cache, chart history cached in Room and exponential backoff reduce the number further.
4. **GitHub Pages hosts a fallback.** `.github/workflows/pages.yml` rebuilds `docs/data/market-snapshot.json` every hour and publishes it through GitHub Pages at `https://tehcmanmax.github.io/stateris/data/market-snapshot.json`. The app reads it when an upstream API rate-limits requests.
5. **A Cloudflare Worker is optional.** [`cloudflare-worker/`](./cloudflare-worker/) holds a proxy you can deploy on the free tier. The free tier allows 100,000 requests a day and includes the Cloudflare Cache API.
6. **Releases cost nothing.** GitHub Actions builds the signed universal APKs with `.github/workflows/release.yml`, and GitHub Releases hosts them.

---

## Build from source

You need JDK 21 and the Android SDK (`compileSdk 37.2`).

```bash
git clone https://github.com/tehcmanmax/stateris.git
cd stateris

# Run unit tests
./gradlew testDebugUnitTest

# Build a debug APK
./gradlew assembleDebug

# Build a signed release APK (set the keystore variables or use local.properties)
export STATERIS_KEYSTORE_PATH=/path/to/stateris-release.keystore
export STATERIS_KEYSTORE_PASSWORD=***
export STATERIS_KEY_ALIAS=stateris
export STATERIS_KEY_PASSWORD=***
./gradlew assembleRelease
```

---

## License

GNU General Public License v3.0 (GPL-3.0). See [`LICENSE`](./LICENSE).
