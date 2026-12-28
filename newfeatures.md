<p align="center">
  <img width="640" alt="N.D.S — Be more Productive" src="images/nds_logo_wordmark_1920x1080.png" />
</p>

# What's New in N.D.S

A summary of the latest features, visual upgrades, speed improvements, and reliability fixes.

---

## ✨ New Features

### 1. In-Focus Study Timer & Stopwatch Switcher
Switch between **Stopwatch** and **Timer** right inside Focus mode. Pick quick presets (**15m**, **25m**, **45m**, **1h**) or set any custom **HH:MM:SS** countdown timer with Start, Pause, Resume, Reset, and a completion chime — without affecting your main Focus lock-in duration.

<!-- Replace src with your screenshot or drag & drop on GitHub -->
<p align="center">
  <img width="320" alt="In-Focus Timer & Stopwatch" src="images/screenshot_focus_timer.png" />
</p>

---

### 2. Emergency Exit History & Disable Toggle
- Tap the **Emergency exits left** card on Home to view a **History** list with the exact date and time of every used exit.
- Added an **Emergency Exit** on/off slider at the top of the card so you can disable Emergency Exits completely when you want strict Focus.

<p align="center">
  <img width="320" alt="Emergency Exit History & Toggle" src="images/screenshot_exit_history.png" />
</p>

---

### 3. iOS-Style Orange Sliders
Replaced plain On/Off switches with smooth orange iOS-style toggle sliders across:
- **Emergency Exit History**
- **Settings → Permissions**
- **Study Session** (Notify & Lock-in)
- **Daily Reminders**

<p align="center">
  <img width="320" alt="iOS-Style Orange Sliders in Settings" src="images/screenshot_ios_sliders.png" />
</p>

---

### 4. Unified `Add` Menu in Reminders
Replaced the separate quick/daily reminder card and `Add task` button with a single **`Add`** button that smoothly expands **Add a task** and **Add reminder** over a clean blurred backdrop.

<p align="center">
  <img width="320" alt="Unified Add Menu with Blur" src="images/screenshot_reminders_add.png" />
</p>

---

### 5. Retour Confirmation Card & Updated Tagline
- Tapping **Tour once again** in Settings now opens a calm confirmation card (*"Want a retour again ?"*) instead of a warning.
- Changed the tagline in the persistent notification and app launch intro to **"Be more Productive"**.

<p align="center">
  <img width="320" alt="Retour Confirmation Card" src="images/screenshot_retour_card.png" />
</p>

---

## 🔍 Smarter App Search
- **Relevance-Ranked Results:** Searches now prioritize exact matches, prefixes, and word starts ahead of mid-word substrings.
- **Flexible Matching:** Supports multi-word searches in any order, camelCase boundaries, accent-insensitive matching, and acronyms/initials (e.g., `yt`, `wa`, `gp`).
- **Faster Typing:** Typing in search bars responds smoothly without frame drops, and pressing the keyboard Search button dismisses the keyboard.

---

## 🎨 Animations & Visual Polish
- **App-Like Card Open & Suction Close:** Cards and dialogs expand directly out of the tapped button or row over a blurred background (without shrinking the screen behind them) and glide smoothly back into place when closed.
- **Classic Section Transitions:** Preserved the clean horizontal slide transitions when switching between main sections and pages.
- **Cleaner Popups:** Removed the `"Draft restored"` popup while keeping automatic draft saving/restoring active in the background.

---

## 🔒 Stronger & More Reliable Focus Mode
- **Immersive Focus Screen:** Hides system navigation and status bars on the Focus screen, blocks navigation keys, snaps back immediately if Home or Recents is pressed, and hides the Emergency Exit button when disabled or out of exits.
- **Biometric & App-Lock Support:** Opening an allowed emergency app during Focus no longer rolls back to the Focus screen when fingerprint, face unlock, or system app-lock prompts appear.
- **Reliable Emergency App Launching:** Fixed issues preventing allowed emergency apps (including Phone and Contacts) from opening cleanly during Focus, with system navigation buttons automatically reappearing inside opened emergency apps.

---

## ⚡ Speed, Caching & Reliability
- **Two-Tier Offline Caching:** Added fast in-memory and offline disk caching for the installed app list, app icons, and daily usage checkpoints so screens load quickly even after memory clears or phone restarts.
- **Faster Startup & Smoother Scrolling:** Shortened the launch intro, pre-warmed app lists and icons at boot and startup, enabled smooth list recycling on the Apps page, optimized ambient background glow rendering, and eliminated redundant 1-second Home screen redraws.
- **Anti-Bypass & Bug Fixes:**
  - Hardened protection against clock/date manipulation and device-transfer/backup resets.
  - Restored all reminder and study alarms reliably after phone restarts and prevented overlapping notification/alarm IDs.
  - Fixed edge-case crashes, stale Focus state flags, 24-hour time picker support, and cleaned up unused leftover files and resources.
