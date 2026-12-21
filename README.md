# PhoneVitals

Temperature and battery log for Android: what heats the phone, battery health and wear, charging history, screen time, system info and benchmarks. Everything stays on the phone.

<p>
  <img src="https://github.com/polemarxos/Android-PhoneVitals/releases/latest/download/screenshot-1.png" width="30%" alt="Monitor">
  <img src="https://github.com/polemarxos/Android-PhoneVitals/releases/latest/download/screenshot-2.png" width="30%" alt="Battery usage">
  <img src="https://github.com/polemarxos/Android-PhoneVitals/releases/latest/download/screenshot-3.png" width="30%" alt="Benchmark">
</p>

## What it does

| Tab | |
|---|---|
| **Monitor** | A battery ring with %, charging state and time left; battery temperature, current (mA), power (W), CPU and GPU temperature, CPU clock, thermal state, drain per hour, and time left with the screen on and off. One History card with graphs of temperature, battery level, current or charging power, since the last charge (the default) or for 6 h, 24 h, 7 or 30 days. Drag sideways on a graph (or hold a finger on it) to read a value; swiping up and down scrolls. |
| **Battery usage** | For each app: battery used while it was on screen (mAh and % of the battery), average current and time on screen; since the last charge (from when it came off the charger), or over 24 h, 7 or 30 days; with how fast the battery % dropped per hour and screen-on time (lock screen included, the same as the widget); sort by most battery, most time or highest drain; share the summary as an image. It measures the phone's whole current while the app is in front (screen and background work included). Needs *Usage access*. |
| **Bench** | Benchmark: CPU one core and all cores, graphics (OpenGL ES at 1080p), memory speed, storage write (synced to flash) and read (installed apps not used lately, so from flash, not from memory), with history and the change since the last run. Throttling test (5/10/15 min at full load): score and battery/CPU/GPU temperature over time, stability = lowest ÷ best. **Online ranking**: results are uploaded to the Agora server (phone maker, model name, code name, Android version, app version and scores, with a random install id; no personal data, no IP kept; can be turned off), and the app shows every phone model by its median score and how your phone compares with others of the same model. **Compare phones**: share your result as a code and add codes from PhoneVitals on other phones. |
| **System** | Battery health (capacity now vs design, health %, charge cycles, charging power, time to full, time left), live clock of each CPU core, all temperature sensors, including camera sensors (pick the CPU/GPU one if the automatic choice is wrong), phone, Android/HyperOS, chip, GPU, RAM, storage, display, cameras, network, sensors. |
| **Logs** | **Days**: every logged day, newest first. A day shows its summary (highest battery, CPU and GPU temperature, screen-on time, drain per hour, charging, time above the hot limit, apps on screen with the battery they used), an **overnight drain** report compared with your usual night, graphs and every reading; arrows go to the day before or after. **Charging**: every charge with start/end %, top speed in watts, hottest temperature and time taken. **Screen time**: per day for 7 or 30 days, compared with the week before, and the most used apps. **Battery wear**: the battery's capacity over weeks and months. Export a day or everything as CSV to **Download/PhoneVitals**. |

**Notification:** while logging, it shows battery, CPU and GPU temperature, battery %, current and power, with a *Hide notification* button (logging keeps running; show it again in Settings). It refreshes every 10 s while the screen is on (5 s, or only with each reading, in Settings) and never while the phone sleeps. It can be minimized (no status-bar icon) or hidden (Android 13+). Android doesn't let an app hide its own background-service notification by itself, so *Hide notification* (or Settings → Notification → Hidden) opens Android's switch for it: turn it off there. Logging keeps running, alerts still show, and Android lists PhoneVitals under active apps in quick settings.

**Home-screen widget:** tiles with a small title and a big value, any size from 1 × 1 to 4 × 4. It arranges itself to show every value you chose as big as possible, shrinking the numbers to fit the tiles' width and height on small widgets; on Android 12+ it switches layout instantly while you resize it (it tries every grid from 1 × 1 to 4 × 4 tiles for its size). When you add it (or later: long-press → settings, or Settings → *Style all widgets*) choose the number of tile columns (or Auto), what it shows and in which order (battery temperature, %, power, current, voltage, time left or time to full, health %, charging speed; since the last charge: time, screen on, deep sleep, drop per hour, max battery and CPU temperature; today: screen on, deep sleep, max temperatures; CPU, GPU and camera temperature, CPU clock, RAM, storage, network speed, uptime; RAM and storage as percent, GB/MB used or GB/MB free, optionally with the total), a theme (Dark glass, AMOLED, Light, Neon, Sunset, See-through) or your own text, background and accent colours, background opacity, rounded or square corners, title row, icons, bars, warning colours and what a tap does (each tile opens its own screen — battery → Battery usage, temperatures → Monitor, memory → System — or open the app, refresh, overlay on/off, or the widget's settings), with a live preview at the widget's real size that stays on screen while you scroll (hold a tile and drag it to change the order). All values use one text size worked out for the widget's size, so nothing is cut. Each widget can look different. Long-press the home screen → Widgets → PhoneVitals.

**Live overlay** (on by default, **Overlay** tab): a small box over other apps (also games). Choose what it shows (battery temperature, %, current, power, charging speed, health %; since the last charge: time, screen on, deep sleep, drop per hour, max temperatures; today: screen on, deep sleep, max temperatures; CPU load, clock and temperature, GPU and camera temperature, RAM used, network speed, uptime, heat status, time), each labelled (full or short labels); the layout (a line per part, one line, or each value on its own line); the position (a corner, top centre, or wherever you drag it); text and background colour, background opacity, text size and font; refresh (1, 2 or 5 s); warning colours when the battery gets hot; *taps go through* (locks it so taps reach the game below); and hiding it while PhoneVitals is open (on every tab; the preview shows your changes). A live preview shows the result. It pauses while the screen is off. Turn it off in the Overlay tab, Settings, or with *Stop* in its notification.

**Alerts:** phone too hot (default 42 °C), charging too hot (40 °C), charge limit reached (for example 80%), and the phone staying hot while one app is open (above 40 °C for 10 minutes). All adjustable in Settings.

**Settings:** sample interval (1/2/5/10 min, plus an overnight wake-up about every 16 min in deep sleep), how long detailed readings are kept (7 days to 1 year; day summaries and charges are kept forever), start at boot, notification (shown, minimized or hidden), widget style, alerts, live overlay on/off, battery design capacity, battery cells (1 or 2) and current unit (automatic, µA or mA), **Diagnostics** (every raw value the app reads, shareable as text), phone settings shortcuts (battery, autostart, usage access), **back up and restore** everything to a file (for example when moving to a new phone), clear the log (day summaries and charges kept unless you choose otherwise), updates, and a **Debug log** (what the app did and what went wrong, including crashes; shareable as text, kept on the phone).

## How it saves battery

The logger is a foreground service that sleeps between samples. A sample is a few system calls (well under a millisecond). Samples are kept in memory and written together every 10 minutes; while the screen is off and nothing changes, readings are skipped (one is kept every 15 minutes). With the screen off the notification, widget and overlay are not refreshed. That is about 144 small writes a day, roughly 2 MB of storage per month, which doesn't measurably wear the phone's storage and well under 1% battery per day. When Android puts the phone into deep sleep, a wake-up that Android allows takes a reading about every 16 minutes.

On Xiaomi (HyperOS/MIUI) allow **Autostart** and set **Battery saver → No restrictions**, otherwise the system stops the logger. The Monitor tab walks you through it.

## Limits

- Android only lets normal apps see which app is in front (Usage access), not exact battery use per app; Battery usage shows the current measured while each app was on screen. For the same reason the overnight report can't name the app that used the battery in the background.
- Frame rate (FPS) of other apps can't be read without root, so the overlay can't show it.
- With *taps go through*, Android 12+ requires the overlay to be slightly see-through (80%).
- CPU, GPU and camera temperature come from the phone's thermal sensors. Limit and trip-point zones (often a fixed 95 °C) are never used; System → Temperature sensors lists every sensor and lets you pick one. Some phones hide them; battery temperature always works.
- Battery capacity, health and cycle count depend on what the phone exposes; the capacity estimate gets better the longer the app logs. Impossible counter values are rejected, and no estimate is shown while readings disagree.
- Some Xiaomi phones have two battery cells but report one cell's voltage, which halves the watts; choose 2 cells in Settings if charging power looks half of your charger's.
- Time on the lock screen is not counted for any app.
- Temperatures are not split per app: the battery heats and cools over minutes, so the app open at a hot moment is often not the cause.
- Benchmark scale: every part is 1 000 points on a Xiaomi 17 Ultra (5 000 in total), so all parts weigh the same. Results before 1.8.1 used an older scale and are marked "old scale".
- The online ranking needs the Agora server's setup version 27 or newer.
- Benchmark scores are PhoneVitals' own units: compare them with PhoneVitals on other phones, not with Geekbench or AnTuTu.

## Download

- **Agora hub:** PhoneVitals is in the Applications tab.
- **GitHub:** `PhoneVitals.apk` from [Releases](../../releases) (Android 10 or newer).

The app checks this repository at start and installs new versions itself (Settings → Check for updates). What changed in each version: [CHANGES.md](CHANGES.md).

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

Store screenshots and a layout check (narrow phone, large text) are rendered with Robolectric:
`./gradlew testDebugUnitTest -Pscreenshots --tests '*Screens*'` → `store/screenshots/1-3.png`, `app/build/layout/` (or run the *Screenshots* workflow on GitHub). The icon is drawn by `tools/make_icon.py`.

**Releases:** raise `appVersion` and `appVersionCode` (+1) in `app/build.gradle.kts`, add a section at the top of `CHANGES.md`, update this README, push to `main`. GitHub Actions builds, tests and publishes the release when that version has none yet; the same run renders the store screenshots of that version and attaches them to the release (`screenshot-1..3.png`, also shown above). Then `tools/publish_agora.py --store <BoardGames-Android checkout> --apk PhoneVitals.apk` puts the version in the Agora hub with those screenshots (`--images-only` refreshes just the screenshots).

The release key is `keystore/release.jks` (every version must be signed with it so updates install over the old one).
