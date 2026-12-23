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
