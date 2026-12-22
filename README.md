# Stake

A clean, single-screen Android dice bot built with **Kotlin** and **Jetpack Compose** featuring a crisp rounded-corner **`S`** logo everywhere, embedded **CUR / MAX** grey streak & **BUST / FLAT** header badges, exact `BigDecimal` Bal Bust calculation, repeating streak vibration with selectable sounds, multi-mirror API login with HTTP `407` bypass & fallback (including `stake.jp`), zero distracting in-app or floating notifications, and a live lock-screen AutoBet player with profit graph and direct **STOP** button.

---

## Features

### 1. Single-Screen Dark UI & Embedded Header
- **Left (`CUR / MAX`):** Embedded grey loss streak counter and session max badge shifted right beside the middle balance pill, styled natively with Inter tabular numerals (`tnum`) and dark slate borders. Highlights amber near your threshold and red when reached; tap to open **Bot Settings**.
- **Middle (Balance & Coin Picker):** 25-coin dropdown balance selector (including INR with flag badge and 8-decimal crypto coins) with a wallet sheet. Centered cleanly between the two header badges on narrow and wide screens.
- **Right (`BUST | FLAT` + Profile):** Matching two-column live countdown showing multiplied grey losses until bust (**`BUST`**) right beside flat-bet losses until bust (**`FLAT`**), next to the **API Login** icon with a green connected indicator dot. You can toggle **`FLAT`** off anytime in **Bot Settings → Show Flat Bet Bust In**.
- **Dice Arena Card:** Interactive slider with 3D isometric roll marker, last-5 roll history pills, and live editable **Multiplier**, **Roll Over / Under**, and **Win Chance** fields. Rolls snap instantly when **Instant Bet** is enabled or animations are turned off.
- **Live Stats Card:** Dual-color profit area chart (`#00E701` above zero, `#E9113C` below zero) with **Profit / Wagered / Wins / Losses** summary. Live Stats values are never masked when hiding the top balance.
- **Bottom Utility Bar:** Quick popover (**Settings** — volume, mute, Instant Bet, Animations), **Live Stats** toggle, **Hide Balance** eye toggle, and **Bot Settings** tuner.

### 2. Crisp Rounded-Corner **`S`** Logo Everywhere
- High-resolution, razor-sharp white italic script **`S`** on a flat dark charcoal-slate background (`#13181C`), enhanced from the exact reference mark.
- Applied identically everywhere: transparent PNG adaptive launcher foreground & Android 13+ monochrome themed layer (`62dp` safe zone over `#13181C`), rounded-corner square mipmap PNGs (`mdpi`–`xxxhdpi`), round launcher mipmaps, **API Login** sheet header, live AutoBet notification cards, and exact pixel-extracted transparent white **`S`** status bar / lock screen notification icons (`ic_stat_s_logo.png`, `mdpi`–`xxxhdpi`).
- *(Tip: if an OEM launcher such as ColorOS/OnePlus/Realme still displays an older cached app icon after an in-place upgrade, uninstall once and reinstall the fresh APK to clear the system icon cache.)*

### 3. Clean, Zero-Popup Experience
- **No floating suggestion overlay** blocking the game board.
- **No in-app notification banners, popups, or notification sheets** — including when AutoBet stops (manually, via Profit/Loss stop limits, or from the notification **STOP** button) and on grey loss streaks.
- Connection errors appear strictly inline inside the **API Login** sheet when connecting.

### 4. Exact Bal Bust Calculator, Repeating Vibration & Selectable Sounds
- Uses exact **`BigDecimal`** math (zero floating-point drift) simulating clicking your active button multiple (`2×`, `1.5×`, or any custom `1.01×–1000×`) on every grey loss — or flat balance division when **Enable 2× Button** is turned off.
- Pulls your live game multiplier / win chance to show the step progression (e.g., `0.01 → 0.02 → 0.04`), bust risk %, covered losses, bust-on loss number, and a **Flat bet bust in** readout (toggleable via **Show Flat Bet Bust In**).
- **Repeating Grey Streak Vibration:** Toggleable in **Bot Settings** (`Vibrate on Every Loss (≥ X)`). Vibrates and plays your chosen streak sound on **every** loss at or above your threshold (e.g., losses `5, 6, 7…`) with no push notification spam.
- **Stop AutoBet on Grey Streak:** Toggleable in **Bot Settings → Grey Streak Alert** with an editable consecutive-loss count (`1–99`). Saves automatically, stops AutoBet silently with no notification when reached, and is preserved when saving **Advanced** rules.
- **Selectable Sounds with Instant Preview** in **Bot Settings**:
  - **Green (Win):** `Chime` / `Bell` / `Coin` / `Off`
  - **Grey (Loss):** `Thud` / `Drop` / `Buzz` / `Off`
  - **Streak Alert:** `Alarm` / `Siren` / `Beep` / `Off`

### 5. Lock-Screen AutoBet Player & Live Graph
- Powered by a foreground service synced directly from `DiceViewModel` so stats stay live even when backgrounded or with the screen off.
- Uses upgraded lock-screen-visible silent notification channels (`IMPORTANCE_DEFAULT` with status bar icon, `IMPORTANCE_LOW` without status bar icon — old `v1` channels are automatically cleaned up), zero sound/vibration, `FOREGROUND_SERVICE_IMMEDIATE`, `VISIBILITY_PUBLIC`, and a full **`publicVersion`** so the card renders on lock screens even when sensitive notification content is hidden.
- Compact and expanded views feature the rounded-corner **`S`** logo, live profit, W/L, grey/max streak, balance, rendered live profit graph, and a direct **STOP AUTOBET** button sized to remain visible without clipping.
- Separate toggles in **Bot Settings** let you turn the **Status Bar Icon** and **Notification Panel** on or off independently.

### 6. Multi-Mirror API Login (`stake.jp` HTTP `407` Fix) & Auto-Save
- **Compact API Login Sheet:** Minimal vertical layout with the rounded-corner **`S`** logo, mirror selector chips (`stake.com`, `stake.bet`, `stake.games`, `stake.ac`, `stake.mba`, `stake.jp`, `stake.pet`, `stake.bz`, `stake.ceo`), custom domain input, API token input (`x-access-token`), inline error display, and **Connect & Sync** button.
- **HTTP `407` Proxy Fix:** Detects proxy authentication errors (`407`) on `stake.jp` (and other mirrors), retries directly via `Proxy.NO_PROXY` over HTTP/1.1 with minimal headers (`Connection: close`), cycles through candidate GraphQL paths (`/_api/graphql`, `/api/graphql`, `api.<host>/graphql`), and falls back across working Stake mirrors while automatically saving the working domain.
- **Full Persistence & Auto-Refresh:** Instantly remembers all settings (`Instant Bet`, `Animations`, `Sound Volume`, chosen win/loss/streak sounds, vibration toggle, `2×` toggle & factor, streak target, notification toggles), API token, mirror domain, cached balances, AutoBet rules, active coin, and last bet setup. Automatically refreshes balances on launch, resume, every 10 seconds while connected, on coin switches, after manual rolls, and periodically during AutoBet.

### 7. Manual & Auto Betting
- Gliding pill selector and crossfade inside a fixed-height slot so switching between **Manual** and **Auto** never shifts the layout.
- Instant validation, `try/finally` roll state safety, and automatic reconnect if a saved API token hasn't synced yet.
- Zero-balance friendly bet stepping starting at `0.00` (fiat) or `0.00000000` (crypto), advancing cleanly by the coin's minimum unit (`0.01` / `0.00000001`).
- **Fast Cold Start:** Lazily initializes `OkHttpClient` instances (sharing a single pool/dispatcher), defers the initial silent balance sync until after the first frame renders, and skips duplicate cold-start `ON_RESUME` refreshes for snappy app opening.
- **Simple Advanced AutoBet controls:** **On Win** (Reset / Increase %), **On Loss** (Reset / Increase %), **Stop on Profit**, and **Stop on Loss**.

---

## Creator Links

Inside the **API Login** sheet footer: **App built by @ManishKRay with love**

- [GitHub — @ManishKRay](https://github.com/ManishKRay)
- [Instagram — @imanishkray](https://instagram.com/imanishkray)
- [Facebook — @imanishkray](https://facebook.com/imanishkray)
- [YouTube — @ManishKRay](https://youtube.com/@ManishKRay)
- [Kick — @manishkray](https://kick.com/manishkray)

---

## Tech Stack & Project Structure

- **Language / UI:** Kotlin, Jetpack Compose, Material 3, Inter font with tabular numerals
- **Architecture:** Single-activity MVVM (`MainActivity`, `DiceViewModel`, `StateFlow`)
- **Networking:** OkHttp (`StakeApiClient`) with plain `BigDecimal` JSON serialization, `Proxy.NO_PROXY` HTTP/1.1 retry, and mirror fallback
- **Background Service:** `BackgroundBotService` + `ProfitGraphBitmapRenderer`
- **Persistence:** `SettingsRepository` (`SharedPreferences`)
- **Audio & Haptics:** Synthesized PCM `SoundEffectsPlayer` + API 24–37+ safe vibration helper
- **Testing:** JUnit + Robolectric (`@Config(sdk = [36])`)

---

## Testing

Run the local JVM and Robolectric test suite (covers `BigDecimal` Bal Bust math, `stake.jp` normalization / plain JSON / fallback mirrors, sound & vibration safety, settings persistence, profit graph rendering, lock-screen `publicVersion` & `v2` notification channels, silent `stopAutoBet()`, and all drawable assets):

```bash
./gradlew :app:testDebugUnitTest
```

---

## Building & Releasing

Current app metadata in `app/build.gradle.kts`: **`versionCode = 6`**, **`versionName = "1.5"`** (`applicationId` and signing configs preserved).

1. Build the APK:
   ```bash
   ./gradlew :app:assembleRelease
   ```
   *(Or push commits to GitHub to trigger your APK build workflow in `.github/workflows/build-apk.yml`.)*
2. Publish new versions under a **new** GitHub Release tag (never overwriting previous releases) so earlier APKs remain available.
