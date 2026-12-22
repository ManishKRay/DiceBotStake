# DiceBotStake

A clean, single-screen Android dice bot built with **Kotlin** and **Jetpack Compose** featuring smooth Manual/Auto controls, live profit charting, multi-coin API sync, editable multiplier settings, and a blue cube mascot icon.

## Features

- **Single-Screen Dark Interface**
  - Clean minimal top bar with quick drop-down coin selector (25 currencies including INR with flag badge and 8-decimal crypto coins), wallet modal, and API login button.
  - Interactive dice slider with 3D isometric roll marker, last-5 roll history pills, and live editable **Multiplier**, **Roll Over / Under**, and **Win Chance** fields.
  - **Live Stats Card** with dual-color profit area chart (`#00E701` above zero, `#E9113C` below zero) and 2×2 **Profit / Wagered / Wins / Losses** summary (never masked when hiding the top balance).

- **Smooth Manual & Auto Betting**
  - Gliding pill selector and seamless crossfade inside a locked height slot so switching between **Manual** and **Auto** never shifts the layout.
  - Zero-balance friendly bet stepping: starts at `0.00` (`INR` / fiat) or `0.00000000` (crypto), jumping cleanly to `0.01` or `0.00000001` on the first `½`, `2×`, or step tap.
  - Simplified **Advanced** menu with **On Win** (Reset / Increase %), **On Loss** (Reset / Increase %), **Stop on Profit**, and **Stop on Loss**.

- **Quick Settings & Bot Settings**
  - Bottom utility bar: **Settings** popover (Volume slider with mute toggle, Instant Bet, Animations, Max Bet, Game Info, Hotkeys), **Stats**, **Suggest** toggle, **Hide Balance** eye toggle, and **Bot Settings** (instant `2×` button multiple editor with quick presets, bet limits & delay, editable multiplier override, house edge, and loss streak alert).
  - Real hardware keyboard hotkeys when enabled (`Space` Bet/Toggle Autobet, `S` Step Up, `A` Halve, `Q` Roll Over/Under, `W` Manual/Auto).

- **Direct Mirror API Connection**
  - Supports mirror domains with `x-access-token` authentication, host normalization, automatic reconnect on launch for saved tokens, and live balance sync across all coins after manual rolls.

## Building & Releasing a New APK

1. Open the project in Android Studio or run Gradle:
   ```bash
   ./gradlew :app:assembleRelease
   ```
2. Bump `versionCode` and `versionName` in `app/build.gradle.kts` before creating a new GitHub Release tag (e.g. `v1.1`, `v1.2`) so previous releases remain preserved and are not replaced.
3. Attach the built APK from `app/build/outputs/apk/release/` to the new GitHub Release.
