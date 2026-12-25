## What's New in v1.8 (versionCode 9)

### Floating Window & Icon Balance Polish
- **Exact Main-App Coin Logos:** Ported all 25 official vector coin marks from the main app (`CoinBadge`) into the floating window and floating icon so logos match 1-to-1.
- **No Brackets & Zero Gap:** Removed parentheses `()` and spacing between the coin logo and balance readout—crypto with fiat enabled shows `[logo]₹850.00` / `[logo]$10.00`, crypto with fiat off shows `[logo]0.00010000`, and pure fiat (`INR`, `USD`, `EUR`) shows symbol and balance only (no logo).
- **Non-Overwriting Release:** Uses a unique GitHub Release tag (`v1.8-b<run_number>`) so all earlier APK releases are preserved.

---

## What's New in v1.7 (versionCode 8)

### Profit & Balance Accuracy
- **Exact `BigDecimal` Balance & Profit Math:** Upgraded API parsing (`payout`, `amount`, `balances`, and `payoutMultiplier`) and cached balance storage to exact `BigDecimal` precision to eliminate floating-point drift across long sessions.
- **Anchored Session Balance (`Base + Profit = Balance`):** Active balance is now strictly anchored to your starting balance plus session profit (for example, `1000` base + `+4` profit strictly equals `1004`), and delayed server read-replica snapshots right after a roll are ignored until betting settles (4-second cooldown).
- **Consistent Signed Formatting Across Every Surface:** Live Stats, Stats Pop-Out, Notification Player, Floating Window, and Floating Icon all format signed profit/wagered values consistently even when the top balance is hidden, and fixed `"MATIC" -> "POL"` normalization on API rolls.
- **Eliminated Roll & Sync Race Conditions:** Added in-flight roll locking (`AtomicBoolean`) and cancellable balance sync jobs so overlapping refreshes can never overwrite an active roll balance.

### Crypto Precision & Clean Display
- **8-Decimal Precision for All Crypto (Including Stablecoins):** `USDT`, `USDC`, `BUSD`, and `DAI` now support up to `8` decimal places (`0.00000000`) everywhere—including AutoBet and when **Display Currency** is turned off—preventing small bets from rounding down to zero. Pure fiat currencies (`INR`, `USD`, `EUR`) remain at `2` decimal places (`0.00`).
- **Removed Crypto Text Symbols:** Removed text symbol prefixes (`₿`, `₮`, `$`, `Ξ`, `Ł`, `Ð`, `S`, `U`, `A`, `C`, `T`, etc.) for all cryptocurrencies (and `DisplayCurrency.USDT`), while keeping fiat symbols (`₹`, `$`, `€`) intact.

### Floating Window & Icon Balance Upgrade
- **Exact Main-App Coin Logos in Balance Only (No Brackets):** Both the **Floating Window** header balance pill and the **Floating Icon** balance line now render the exact same vector coin logos used in the main app (`CoinBadge`) beside the balance with **no parentheses** `()`—showing `[coin logo] ₹850.00` when fiat Display Currency is on and `[coin logo] 0.00010000` when fiat is off. Pure fiat currencies (`INR`, `USD`, `EUR`) show symbol and balance only (no logo), and hidden balances and profit/wagered/bet lines stay unchanged.
- **Non-Overwriting Release:** Uses a unique GitHub Release tag (`v1.7-b<run_number>`) so previous APK releases remain available.

---

## What's New in v1.6 (versionCode 7)

### Floating Small Window & Icon
- **Smooth Manual Bet (No Delay / No `...`):** Fixed sluggish main-thread redraws by caching graph bitmaps, roll badges, and minimized logo measurements. Removed the `...` loading text on the floating **Bet** button and replaced it with a smooth press & pulsing animation while rolling.
- **Equal-Size Action Buttons:** **Bet** and **Start Auto / Stop Auto** buttons inside the floating window are now identical in size side-by-side.
- **Drag Anywhere & Clean Edge Resize:** Removed the extra top drag bar, bottom hint text, and visible corner arrow graphics. Press and drag anywhere on the window to move it, swipe toward either edge to dock as a compact circular logo, and drag either bottom corner invisibly to resize freely.
- **Inline Bet Amount Editing:** Tap the **Bet Amount** box directly inside the floating window to type a new amount and confirm with **✓** or keyboard Done.
- **Optional Reset Stats Button:** Added a toggle in **Bot Settings → Small Window** to show or hide the **Reset Stats (`↻`)** button in the floating window header.
- **Flat Bust in Floating Header:** Displays both multiple bust (`B`) and flat bust (`F`) side by side.
- **Redesigned Circular Stake Logo Icon:** Removed the green corner dot. The minimized circular **S** ring is now **blue** when running and **grey** when stopped.
- **Toggleable Floating Icon Stats:** Added separate **Bot Settings → Floating Icon Info** toggles for **W/L**, **Bet / Profit**, and **Balance**.
- **Screenshot Privacy Toggle:** Added **Hide Floating Window in Screenshots** (default ON) using Android's `FLAG_SECURE` strictly on the floating overlay—never on the main app—so screenshots in other apps (such as OneDrive) can exclude the Stake logo while staying allowed. Turn off in Settings if your phone blocks captures with overlays.

### Gameplay, Graph & UI Fixes
- **`½` Button Down to Zero:** Clicking **½** now steps cleanly all the way down to `0` (`0.00` / `0.00000000`) and stays at `0` instead of stopping at `0.01` or jumping back up.
- **Full-Session Profit Graph:** Removed the 60-roll window cap so the live graph shows the entire session from roll `0` until you reset stats (with min/max envelope downsampling so dips and peaks stay crisp and fast).
- **Clean Login Icon:** Removed the green connected dot beside the top-right account icon.
- **Safer Overlay Handling:** Added graceful fallback to **App Info** for Android 13+/OEM restricted-settings devices when granting overlay permission.
- **Zero Bet Allowed & Auto-Themed Notification Player:** Supports `0.00` bets, Start/Stop Autobet directly from notifications, live Bet Amount in the notification card, and automatic Light/Dark system notification theming.

### Security & Stability
- **Protected API Token Storage:** API tokens are encrypted via Android Keystore (`SecureTokenStore`) with automatic migration out of plaintext preferences.
- **Non-Overwriting Releases:** Each GitHub APK release uses a unique versioned tag (`v<versionName>-b<run_number>`) so older APK releases are always preserved.
