# GapPulse

A free and open-source, **single-user** Android app for ADHD-friendly deep-tech signal discovery,
market and funding intelligence, finding gaps in patents and developer forums, startup mashups,
and prediction calibration.

Built with Kotlin, Jetpack Compose, Room, WorkManager and coroutines. There's no login, no account,
no cloud backend, no ads and no tracking. The phone fetches free/open sources directly and does all
scoring on the device.

---

## 1. High-level block diagram

```
+-------------------------------------------------------------------------------------------+
|                     EXTERNAL FREE / OPEN SOURCES  (direct phone internet)                  |
|                                                                                            |
|  Research          AI/Code + Dev forums           Market / Defense / CX      Patents / IP  |
|  - arXiv API       - GitHub REST: new repos,      - Crunchbase News RSS      - PatentsView |
|  - OpenAlex API*     releases, pain-point issues  - TechCrunch RSS             PatentSearch*|
|                    - Hacker News Algolia          - DefenseScoop, CX Today   - IPWatchdog  |
|                      (front page, Ask HN,         - HF blog, Quantum Insider   RSS (keyless)|
|                       founder threads)                                                     |
|                    - Lobsters JSON                                 * optional free key     |
+---------------------------------------------+---------------------------------------------+
                                              |  HttpClient (data/remote)
                                              |  - per-host politeness gate (arXiv 3s, GitHub 1s...)
                                              |  - exp. backoff + jitter on IO/5xx; Retry-After aware
                                              |  - 429 / 403-rate-limit => stop now, pause source
                                              |  - 2 MB response cap, 15s/20s timeouts
                                              v
+-------------------------------------------------------------------------------------------+
|                   INGESTION & NORMALISATION PIPELINE  (data/repository)                    |
|  SourceHealthStore: last success / attempt, pause-until, failure count (per source)        |
|  Gate: BACKGROUND -> all healthy | LAUNCH -> only if last good sync > 4h                   |
|        MANUAL -> skip sources attempted < 30 min ago | paused sources always skipped       |
|  Parallel fetch (coroutines) -> partial-failure tolerant -> Unified Signal Object          |
|  Dedup: canonical id/URL/DOI key (Room PK, INSERT IGNORE) + 64-bit SimHash near-dupes      |
+---------------------------------------------+---------------------------------------------+
                                              v
+-------------------------------------------------------------------------------------------+
|              VELOCITY / GAP SCORING & REMIX ENGINE  (domain/, pure Kotlin)                 |
|  Velocity | Novelty | Gap score (friction cues) | Category | Funding tag ($34M Series A)   |
|  Sector tag (Chips, Robotics...) | Hypothesis | 12-Month Gap Twist | 2-Gap Remix + prompt  |
+---------------------------------------------+---------------------------------------------+
                                              v
+-------------------------------------------------------------------------------------------+
|           LOCAL ROOM (SQLite) DATABASE = SINGLE SOURCE OF TRUTH  (data/local)              |
|  signals (all lanes, funding/sector tags, status) | gaps (notes, fit tags, mashups)       |
|  predictions (3M/6M/1Y, HIT/MISS, extends) | seeded fallback records (never empty)        |
+------------------------+------------------------------------------+-----------------------+
                         | Flow<List<...>>                           ^  writes
                         v                                           |
+-----------------------------------------------+   +-----------------------------------------+
|  JETPACK COMPOSE UI  (ui/, MVI / UDF)          |   |  WORKMANAGER BACKGROUND SYNC (worker/)  |
|  Feed (snap pager) | Gap Vault | Ledger        |   |  periodic 8h, flex 2h => runs every 6-8h|
|  Cache badge: LIVE / CACHED / OFFLINE / SYNCING|   |  CONNECTED + battery-not-low constraints|
|  CALM/HIGH, SCANNABLE/COMPACT, Combo Streak    |   |  exp. retry if every source failed      |
|  Export JSON/MD | Quick + voice capture         |   +-----------------------------------------+
+-----------------------------------------------+
```

## 2. System design notes

**Offline-first.** The UI reads only from Room. The network only writes into Room. Feed scrolling, filters,
GAP!, notes, fit tags, mashups, predictions and export all work in airplane mode. On first launch, curated
fallback records (fictional companies, labelled SAMPLE) are seeded so the feed is never empty.

**Refresh cadence.**

| Trigger | Rule |
|---|---|
| Background | WorkManager periodic work, 8 h interval with a 2 h flex window, so it runs every 6–8 h. Requires a connected network and battery not low. |
| App launch | Syncs only if the last *successful* sync is older than **4 h**. |
| Manual refresh | Skips any source attempted in the last **30 min** (per-source cooldown). A snackbar says what was skipped. |

**Rate limits and caching.**
- Requests are batched to the minimum calls per source per sync: arXiv 2, OpenAlex 2, GitHub ~6 (1 repo search, 1 issue search, 4 releases), HN 3, Lobsters 1, PatentsView 4, RSS 1 per feed. That stays far below GitHub's 60 requests/hour unauthenticated limit and OpenAlex's keyless budget.
- A per-host politeness gate spaces calls: arXiv 3 s, PatentsView 1.5 s (45/min), GitHub 1 s, OpenAlex 1 s.
- OpenAlex requests use `select=` so each call returns only the fields the app needs.

**Pausing throttled sources** (`SourceHealthStore`):

| Failure | Pause |
|---|---|
| 429, or 403 with `X-RateLimit-Remaining: 0` | `max(Retry-After, 30 min × 2^(n−1))`, capped at 12 h |
| 401/403 (bad/missing key, or the endpoint blocks scraping) | 6 h |
| Network / 5xx | No pause for the first 2 failures; from the 3rd in a row, `1 h × 2^(n−3)`, capped at 12 h |

Pauses survive app restarts. Settings → *Source health* shows each source's state, with **RESUME** to clear a pause.

**Deduplication / idempotency.** Every item gets a canonical key `source:id`, where the id is the arXiv id, the DOI for
OpenAlex, `owner/repo`, `repo@tag`, the HN id, or a normalised URL (scheme, `www.`, `utm_*` and trailing slash removed)
for RSS. Room uses that key as the primary key with `INSERT IGNORE`. A re-seen item only gets its engagement and
velocity refreshed. Near-duplicate titles across sources (the same launch covered by two feeds) are dropped with a
64-bit SimHash (Hamming distance ≤ 3).

**Error recovery.**
- Each source and each feed inside it fails on its own, so one dead feed never empties a source.
- Sync is mutex-guarded, so a second tap while syncing is a no-op.
- WorkManager retries with exponential backoff only when *every* source failed.
- Uncaught crashes are written to `files/crash.log`.
- Logs are structured `event=… key=value` lines that you can grep in logcat.

**UI resilience.**
- New items wait behind an "N new signals" banner, so the pager never jumps under your thumb.
- Pagination is a windowed Room query that grows 40 rows at a time, 8 cards before the end.
- Each screen has explicit loading, empty, error and cached states.

---

## 3. Folder structure

```
GapPulse/
├── .github/workflows/build-apk.yml      # free cloud build → downloadable APK
├── build.gradle.kts · settings.gradle.kts · gradle.properties
├── gradle/libs.versions.toml            # AGP 8.7.3 · Kotlin 2.1.0 · KSP · Compose BOM 2024.12.01
├── gradle/wrapper/ · gradlew · gradlew.bat   # Gradle 8.11.1
└── app/
    ├── build.gradle.kts · proguard-rules.pro
    └── src/
        ├── main/AndroidManifest.xml     # INTERNET, ACCESS_NETWORK_STATE, VIBRATE
        ├── main/res/                    # window theme, adaptive icon
        ├── main/java/com/gappulse/app/
        │   ├── GapPulseApp.kt · AppContainer.kt · MainActivity.kt
        │   ├── domain/
        │   │   ├── model/Models.kt              # signals, gaps, bets, FitTag, SyncTrigger, SourceHealth
        │   │   ├── scoring/ScoringEngine.kt     # velocity, novelty, gaps, funding, sector, twist
        │   │   ├── scoring/SimHash.kt · TextUtils.kt
        │   │   └── remix/RemixGenerator.kt
        │   ├── data/
        │   │   ├── local/      # Entities, Daos, GapPulseDatabase, UserPrefs, SourceHealthStore
        │   │   ├── remote/     # HttpClient, FeedParser, Sources (all connectors), NetworkMonitor
        │   │   ├── repository/ # SignalRepository (sync policy), VaultRepository, LedgerRepository
        │   │   ├── export/     # Exporter (JSON / Markdown)
        │   │   └── fixtures/   # seeded fallback records
        │   ├── worker/SyncWorker.kt     # periodic sync + scheduler
        │   ├── util/AppLog.kt
        │   └── ui/
        │       ├── theme/ · components/
        │       ├── feed/    # FeedViewModel (MVI), FeedScreen, FeedCards
        │       ├── vault/   # VaultViewModel, VaultScreen (fit filter, quick/voice capture, export)
        │       ├── ledger/  # LedgerViewModel, LedgerScreen
        │       └── GapPulseRoot.kt      # nav, snackbars, Settings (modes, keys, source health)
        └── test/java/.../ScoringEngineTest.kt
```

---

## 4. Design system (ADHD-focused)

| Token | CALM | HIGH | Role |
|---|---|---|---|
| Canvas | `#111318` | `#0B0D11` | background |
| Card | `#181C24` | `#161A22` | elevated cards |
| Border | `#28303F` | `#3B4559` | outlines |
| Text | `#F1F5F9` | `#F8FAFC` | primary (never pure white) |
| Muted | `#94A3B8` | `#CBD5E1` | secondary |
| Amber Gold | `#FBBF24` | `#FCD34D` | startup gaps, funding deals, GAP! |
| Mint Teal | `#2DD4BF` | `#5EEAD4` | quantum-AI, PREDICT, bets |
| Soft Coral | `#FB7185` | `#FDA4AF` | urgent bottlenecks, patents/IP, defense AI |
| Soft Indigo | `#818CF8` | `#A5B4FC` | AI/code, forums, customer AI, mashups |

- **SCANNABLE**: generous line height, bold first words on each line, 64dp buttons.
- **COMPACT**: denser type plus a tag row.
- **Touch targets**: everything you can tap is at least 48dp.
- **Curiosity and reward**: a tap-to-reveal *12-Month Gap Twist* on every card, mashup cards every 6 cards, and a **Combo Streak** that grows when SKIP, PREDICT or GAP! actions come within 20 s of each other. There's no daily streak, so there's nothing to feel guilty about.

**Solo-founder tools**
- Fit tags (AI/Agents, Quantum, DevTool, Market/Infra), auto-suggested when you save a gap, and a filter in the Vault.
- **+ QUICK GAP**: type or 🎤 dictate a gap in one line, using the phone's speech recogniser.
- `[ MIX 2 GAPS ]`
- `[ HIT ] [ MISS ] [ EXTEND ]` with hit rate.
- **⇩ JSON / ⇩ MD** export through the system "save as" sheet, so no storage permission is needed.

---

## 5. Build the APK

### A. No installs: GitHub Actions (free)
1. Create an empty repo on github.com and push this folder:
   ```bash
   cd GapPulse
   git init && git add . && git commit -m "GapPulse v1"
   git branch -M main
   git remote add origin https://github.com/<you>/GapPulse.git
   git push -u origin main
   ```
2. In the **Actions** tab, the **Build APK** workflow runs automatically, or click *Run workflow*.
3. Open the finished run and download **GapPulse-debug-apk**. Unzip it and copy `app-debug.apk` to your phone, then install it (allow "Install unknown apps").

### B. Android Studio
1. Install Android Studio (Ladybug or newer). It bundles JDK 17 and the SDK.
2. **File → Open** → the `GapPulse` folder, and wait for Gradle sync.
3. Debug APK: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Output: `app/build/outputs/apk/debug/app-debug.apk`.
4. Signed release APK: **Build → Generate Signed App Bundle / APK → APK → Create new…** to make a keystore (keep it safe, since you need it for every update). Then choose **release → Create**. Output: `app/build/outputs/apk/release/app-release.apk`.

### C. Command line (JDK 17 + Android SDK platform 35; set `ANDROID_HOME` or `local.properties` → `sdk.dir=…`)
```bash
cd GapPulse
chmod +x gradlew
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # scoring / dedup / remix / funding / sector tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Signed release from the CLI:
```bash
keytool -genkey -v -keystore gappulse.jks -keyalg RSA -keysize 2048 -validity 10000 -alias gappulse
```
Then create `keystore.properties` in the project root. It's git-ignored, so never commit it:
```
storeFile=gappulse.jks
storePassword=…
keyAlias=gappulse
keyPassword=…
```
Then run `./gradlew assembleRelease`. The APK is at `app/build/outputs/apk/release/app-release.apk` (R8-minified and signed).

---

## 6. Sources, keys and how to edit them

All connectors are in `data/remote/Sources.kt` (`SourceRegistry`, plus the `watchedRepos` list in `GitHubSource`).

| Lane | Connector | Key |
|---|---|---|
| QUANTUM-AI / research | arXiv API | none |
| QUANTUM-AI / research | OpenAlex works search | optional, free (keyless = small daily budget; key = 10×) |
| AI/CODE | GitHub REST: new repos, releases of watched repos | none |
| FORUMS | GitHub "feature request" issues, HN Algolia (front page, Ask HN, founder threads), Lobsters | none |
| PATENTS | USPTO PatentsView PatentSearch | free key required; skipped if empty |
| PATENTS | IPWatchdog RSS (patent/IP news) | none: the fallback when PatentsView is off or blocked |
| MARKET | Crunchbase News, TechCrunch Venture/Startups RSS + `$xxM Stage` extraction | none |
| News lanes | HF blog, The Quantum Insider, DefenseScoop, CX Today | none |

Keys are entered in **Settings (gear icon)** and stored only on the phone.

## 7. Known limits (v1)
- Summaries, hypotheses and twists are rule-based (extractive plus templates). There's no LLM on the device yet.
- RSS URLs can change. If a source stays red in *Source health*, edit its URL.
- Voice capture needs a speech-recognition app on the phone (most Android phones have one). Without one, the keyboard's mic key works too.

## License
MIT
