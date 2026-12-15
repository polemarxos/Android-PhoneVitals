# PhoneVitals

Temperature and battery log for Android: what heats the phone, battery health, system info and benchmarks. Everything stays on the phone.

| Tab | What it does |
|---|---|
| **Monitor** | Battery temperature, level, current (mA), power (W), CPU and GPU temperature, CPU clock, thermal state. Graphs for 6 h, 24 h, 7 or 30 days; drag sideways on a graph (or hold a finger on it) to read a value. |
| **Apps** | Average and highest temperature and battery drain while each app was on screen. Sort by hottest, most used or most drain. Needs *Usage access*. |
| **Bench** | Benchmark: CPU one core and all cores, graphics (OpenGL ES, 1080p), memory copy speed, storage write/read. Throttling test: full load for 5/10/15 min, graphs of score and temperature, stability = lowest ÷ best. Results are kept for comparison; share a result as a code and add codes from other phones to compare. |
| **System** | Battery health (capacity now vs design, cycles, charger power, time to full, time left), live CPU clocks per core, all temperature sensors (pick the CPU/GPU one), phone, Android/HyperOS, chip, GPU, RAM, storage, display, cameras, network, sensors. |
| **Logs** | **Days**: every logged day, newest first, with an overnight drain report. **Charging**: every charge (start/end %, top watts, hottest, time). **Screen time**: per day for 7/30 days and the most used apps. **Battery wear**: capacity over months. Each day: A day shows its summary (hottest moment and the app on screen, hottest CPU/GPU, screen-on time, drain per hour, charging, time above the hot limit, most used apps), graphs and every reading. Day summaries are kept forever; detailed readings as long as set in Settings. Export a day or everything as CSV to **Download/PhoneVitals**. |

**Widget:** battery, CPU and GPU temperature, level and current on the home screen.

**Settings:** sample interval (1/2/5/10 min), how long to keep data (7–365 days), start at boot, alerts (too hot, charging too hot, charge limit such as 80%, one app keeping the phone hot), backup and restore, live overlay over other apps, battery design capacity.

## How it saves battery

The logger is a foreground service that sleeps between samples. A sample is a few system calls (well under a millisecond). Samples are kept in memory and written together every 10 minutes; while the screen is off and nothing changes, readings are skipped (one is kept every 15 minutes). Roughly 2 MB of storage per month and well under 1% battery per day. When Android puts the phone into deep sleep, samples are taken less often.

On Xiaomi (HyperOS/MIUI) allow **Autostart** and set **Battery saver → No restrictions**, otherwise the system stops the logger. The Monitor tab walks you through it.

## Limits

- Android only lets normal apps see which app is in front (Usage access), not exact battery use per app; the Apps tab shows temperature and current while each app was on screen.
- Frame rate (FPS) of other apps can't be read without root; the overlay shows the CPU clock instead.
- CPU and GPU temperature come from the phone's thermal sensors. Limit/trip-point zones (often a fixed 95 °C) are skipped; System → Temperature sensors lists them all and lets you pick one. Some phones hide them; battery temperature always works.
- Some battery values (cycle count, design capacity) depend on what the phone exposes.

## Download

Get `PhoneVitals.apk` from [Releases](../../releases) (Android 10 or newer). The app checks this repository at start and installs new versions itself (Settings → Check for updates).

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

Store screenshots and a layout check (narrow phone, large text) are rendered with Robolectric:
`./gradlew testDebugUnitTest -Pscreenshots --tests '*Screens*'` → `store/screenshots/1-3.png`, `app/build/layout/` (or run the *Screenshots* workflow on GitHub). The icon is drawn by `tools/make_icon.py`.

Releases: raise `appVersion` and `appVersionCode` (+1) in `app/build.gradle.kts`, add a section at the top of `CHANGES.md`, push to `main`. GitHub Actions builds, tests and publishes the release when that version has none yet. The same run renders the store screenshots of that version and attaches them to the release (`screenshot-1..3.png`). `tools/publish_agora.py` puts every version in the Agora store with those screenshots (`--images-only` refreshes just the screenshots).

The release key is `keystore/release.jks` (every version must be signed with it so updates install over the old one).
