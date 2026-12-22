# DiceBotStake

A clean, single-screen Android dice bot built with **Kotlin** and **Jetpack Compose**, featuring embedded **Cur / Max** grey streak & **Bal Bust** header readouts, audible grey streak loss alerts, distinct win/loss sounds, multi-mirror API login (including `stake.jp`), music-player-style background AutoBet notifications with a direct **STOP** button and live profit graph, and full settings persistence.

## Features

- **Embedded Top Header & Single-Screen Dark UI**
  - **Left:** Embedded **CUR / MAX** grey streak badge matching the app's Inter tabular typography and dark slate border (tap to open the draggable Suggest bar).
  - **Middle:** 25-coin drop-down balance selector (vector logos including INR with flag badge and 8-decimal crypto coins) and wallet modal.
  - **Right:** Embedded **BUST** (or **FLAT** when `2×` is disabled) countdown badge beside the Profile / API Login icon.
  - Interactive dice slider with 3D isometric roll marker, last-5 roll history pills, and live editable **Multiplier**, **Roll Over / Under**, and **Win Chance** fields.
  - **Live Stats Card** with dual-color profit area chart (`#00E701` above zero, `#E9113C` below zero) and **Profit / Wagered / Wins / Losses** summary (never masked when hiding the top balance).

- **High-Contrast Circular App Icon**
  - Crisp white stylized italic serif **`S`** emblem inside a thin grey circle on a dark slate background (`#172029`), built as an adaptive icon with round & square PNGs across all densities (`mdpi`–`xxxhdpi`).

- **Smooth Manual & Auto Betting**
  - Gliding pill selector and crossfade inside a locked height slot so switching between **Manual** and **Auto** never shifts the layout.
  - Instant bet validation, `try/finally` roll safety, and automatic reconnect if a saved API token is still syncing.
  - Zero-balance friendly bet stepping: starts at `0.00` (`INR` / fiat) or `0.00000000` (crypto), stepping cleanly to `0.01` or `0.00000001` on the first tap.
  - Simple **Advanced** rules with **On Win** (Reset / Increase %), **On Loss** (Reset / Increase %), **Stop on Profit**, and **Stop on Loss**.

- **Exact Bal Bust Calculator & Grey Streak Sound Alert**
  - Uses exact `BigDecimal` math (zero floating-point drift) simulating clicking your active button multiple (`2×`, `1.5×`, custom `1.01×–1000×`) on every grey loss — or flat balance division when **Enable 2× Button** is turned off.
  - Uses your live game multiplier / win chance to show exact step progression (e.g., `0.01 → 0.02 → 0.04`), bust risk %, covered losses, and bust-on streak number.
  - Triggers an unmistakable **triple-pulse in-app alarm sound** and a high-priority audible notification when consecutive grey losses hit your configured target (default **5**).
  - Synthesized `AudioTrack` sound effects: bright ascending chime for **Green (Win)** vs. low descending thud for **Grey (Loss)**.

- **Background AutoBet Music-Player Notification & Lock Screen Graph**
  - Driven directly by `DiceViewModel` so stats stay 100% live-synced even when backgrounded or with the screen off.
  - Shows a subtle small status bar dot beside the clock (toggleable independently from the panel).
  - Displays a music-player-style compact bar and expanded lock-screen card (`VISIBILITY_PUBLIC`) with live profit, W/L, grey/max streak, balance, rendered profit graph, and a direct **STOP AUTOBET** button.

- **Multi-Mirror API Login, Auto-Save & Auto-Refresh**
  - Connects directly via `x-access-token` with host normalization, modern browser headers, plain decimal JSON serialization, and automatic endpoint fallback across mirrors including `stake.jp`, `stake.bet`, `stake.com`, and `stake.ac`.
  - Remembers all settings (`Instant Bet`, `Animations`, `Sound Volume`, `2×` toggle & factor, streak target, notification toggles), API credentials, cached balances, AutoBet rules, and last bet setup.
  - Automatically refreshes balances on launch, app resume, every 10 seconds while connected, on coin switches, after manual rolls, and periodically during AutoBet.

## Testing

Run the local JVM and Robolectric test suite:

```bash
./gradlew :app:testDebugUnitTest
```

## Building & Releasing a New APK (`v1.3`)

This update bumps the app version to **`versionCode = 4`** and **`versionName = "1.3"`** in `app/build.gradle.kts` (while preserving `applicationId` and signing configs) so previous releases remain intact and are not overwritten.

1. Build the release APK:
   ```bash
   ./gradlew :app:assembleRelease
   ```
   *(Or use **GitHub** push/export in AI Studio to push this commit and trigger your release workflow.)*
2. Create a **new** GitHub Release tag (e.g., `v1.3`) rather than replacing `v1.2` or `v1.1`, keeping old APKs available.
3. Attach the built APK from `app/build/outputs/apk/release/` to the new release.
