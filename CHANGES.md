# Changes

## 1.19.0
- Battery usage: a **Share** button on the *Since last charge* card shares the stats as an image (title, period, phone model, every tile and the date), to any app from Android's share sheet.

## 1.18.1
- Battery usage: **Screen on** now counts all the time the screen was on off the charger, lock screen included, the same way as the widget and the overlay (it added up only the time an app was known to be on screen, so it was lower than the widget). The apps' own total is still in the note under it.

## 1.18.0
- **New look** across the app: rounded cards with a thin border and an icon by each title, calmer colours and clearer text sizes.
- **Monitor:** a battery ring with % and charging state, with temperature, current, watts and voltage beside it; processor tiles (CPU, GPU, heat); all graphs in one **History** card where you pick the graph and the range.
- **Battery usage:** the summary as tiles (drop per hour, screen on, battery used, deep sleep, max temperatures, mAh); each app as one clean row (icon, name, mAh, bar, then time, %/h and mA).
- Widgets: slightly stronger tiles and rounder corners.
- Fixed: a widget's tap action didn't change (tiles kept opening their screen after choosing e.g. *Turns the overlay on/off*).
- Fixed: dragging a tile in the widget preview sometimes didn't move it.

## 1.17.0
- Widget set-up: the preview now stays at the top while you scroll the settings, so every change shows straight away.
- Widget set-up: **hold a tile in the preview and drag it** onto another to move it there; the order numbers in *What it shows* follow.

## 1.16.0
- Widget: new tap action **Opens the matching screen** (now the default): tap a tile to open its screen: battery, charge, screen-on and sleep tiles → Battery usage; temperatures, power and current → Monitor; RAM, storage, network and uptime → System; health → Battery wear.
- **Since last charge** is now the default range everywhere (Monitor and Battery usage).
- New values for the widget and the overlay:
  - Battery: **health %** (measured capacity against the design capacity) and **charging speed** (W, and %/h on the overlay).
  - Since last charge: **time since the charge**, **deep sleep**, **max battery and CPU temperature** (with screen on and drop per hour).
  - Today: **screen on**, **deep sleep**, **max battery and CPU temperature**.
  - Phone: **network speed** (down and up), **CPU clock** (GHz) and **uptime**.
- Battery usage, *Since last charge*: also deep sleep, battery used, and the max battery and CPU temperature.
- Deep sleep is worked out from Android's clocks, from snapshots taken when the phone comes off the charger and at midnight (or since a restart).

## 1.15.0
- Widget and overlay settings: the values are listed under categories (Battery, Since last charge, Processor and camera, Memory and storage, Other), with a tick on the chosen ones; in the widget the tick shows the order they appear in.
- New values for the widget and the overlay: **Screen on** and **Drop per hour** since the phone last came off the charger.
- Battery usage: **Drop per hour** (how fast the battery % fell while off the charger) and **Screen on** for the chosen range, and **%/h** for each app.
- Battery usage: "Of the battery" is now "Of a full charge" and is explained. It showed "–" after the app restarted on a short range: the battery capacity is now measured from the last 7 days and kept, and a capacity typed in Settings is used first.
- New **Debug log** (Settings → About): what the app did and what went wrong (background log, overlay, notification, widget resizes and style changes, uploads, errors, crashes), newest first; share or clear it. Kept on the phone, at most ~256 KB.

## 1.14.0
- Battery usage: new **Since last charge** range (from when the phone last came off the charger; while charging, since the charge before), shown with its start time. The 6 h range is gone from Battery usage (Monitor keeps it and gets *Since last charge* too).

## 1.13.0
- Widget set-up: new **Columns** setting (Auto, 1, 2, 3, 4): choose how many tile columns the widget uses; Auto keeps the arrangement where your values read biggest.
- Widget set-up: the size buttons are now called **Preview at size** and say clearly that they only change the preview. Android doesn't let apps resize a home-screen widget; long-press it and drag its edges, and it rearranges itself.

## 1.12.2
- Widget: resizing on the home screen now changes the layout straight away. On Android 12+ the widget gives the launcher a ready-made layout for every size, so it no longer waits for the launcher to report the new size (some launchers, like HyperOS's, don't).
- Widget set-up: the preview no longer cuts the big numbers on small sizes (its titles took more height than on the home screen).

## 1.12.1
- Widget: on small widgets the big numbers (%, GB, °) now shrink to fit the tile's height too, so they're never cut or covered by the bar.

## 1.12.0
- Widget: it now arranges itself to show **every value you chose**. For its size it tries every grid from 1 × 1 to 4 × 4 tiles and picks the one where all values read biggest (for example 6 values in a tall widget become 2 × 3 wide tiles). Only when a widget is too small for all of them to be readable are the last ones left out, and the set-up screen says so.
- Widget: icons now show whenever the titles have room (they were left out too early).
- The set-up preview is laid out exactly like the widget on the home screen.

## 1.11.0
- Widget: new **Time left** tile: how long the battery lasts at the recent drain, or "Full in …" while charging (Android's own estimate).
- Widget: **tap actions**, chosen for each widget: open PhoneVitals, refresh it, turn the overlay on/off, or open the widget's settings.
- Widget: **icons** in the accent colour before each title (battery, charge, power, current, voltage, CPU, GPU, camera, RAM, storage, clock). On narrow tiles, where the titles wouldn't fit, the totals ("· 12 GB") and then the icons are left out, so titles are never cut.
- Widget: letters in values ("h", "m", "GB") are drawn smaller than the numbers.

## 1.10.1
- Widget: nothing is cut any more. All values of a widget use one text size, worked out for its real size, so the longest one fits and the tiles match; units (GB, W, mA, %) are drawn smaller than the numbers. Titles are in normal letters (Battery, Storage) and always fit.
- RAM and storage can show **GB / MB used**, **GB / MB free** or **percent used**, and optionally the phone's total in the title ("RAM · 12 GB", "Storage · 512 GB"). The bar always shows how full it is.
- The set-up screen's preview now opens at your widget's real size (marked "this widget"), so it shows the same layout as the home screen.

## 1.10.0
- New home-screen widget design: tiles with a small title and a big value, clean and readable, in **8 sizes** from 1 × 1 to 4 × 3 (resize it; it picks the matching layout by itself).
- Each widget is set up when you add it (and later: long-press → settings, or Settings → Style all widgets): what it shows and in which order (battery temperature, %, power, current, voltage, CPU, GPU and camera temperature, RAM, storage), **themes** (Dark glass, AMOLED, Light, Neon, Sunset, See-through) or **Custom** text, background and accent colours, background **opacity** (none to 100%), rounded or square corners, title row, bars, warning colours. Live preview at every size.
- Every widget can have its own style.

## 1.9.1
- *Hide while PhoneVitals is open* now hides the overlay on every tab, also on the Overlay tab (where it covered the settings); the preview there shows your changes.

## 1.9.0
- New **Overlay** tab (next to Monitor): choose what the overlay shows (battery temperature, %, current, power, CPU load and temperature, GPU and camera temperature, RAM used, heat status, time), full or short labels, layout (a line per part, one line, each value on its own line), position (corners, top centre, or where you drag it), text colour, background colour and opacity, text size, font, refresh rate, warning colours, *taps go through* (taps reach the game below), and hide it while PhoneVitals is open. Live preview; changes apply to the overlay at once. Reset to defaults.
- The overlay hides itself while PhoneVitals is open (it covered the title), except on the Overlay tab.
- Fixed: hiding the logging notification still didn't work. Android shows a background-service notification even on a channel the app turned off; only you can turn it off. *Hide notification* and Settings → Notification → Hidden now open Android's switch for it (turn it off there); logging keeps running. Settings shows whether it is off yet.

## 1.8.4
- The live overlay now labels the battery temperature ("Battery 24.2°C"), like CPU, GPU and Camera.
- Settings: "Logging notification" is now simply "Notification".

## 1.8.3
- Fixed: *Hide notification* (and Settings → Logging notification → Hidden or Minimized) didn't remove the notification that was already shown. Android keeps a shown notification when it is posted again on a hidden channel; each mode now uses its own notification, and the old one is removed.

## 1.8.2
- The logging notification's *Pause* button is replaced by *Hide notification*: one tap hides it and logging keeps running (Android 13+; older Android minimizes it). Show it again in Settings → Logging notification. Pause logging from the app.
- Settings explains how the log is written: readings are kept in memory and saved in one small batch every 10 minutes, so storage wear is negligible.

## 1.8.1
- Fixed: the online ranking (and Compare phones) showed Xiaomi's model number (e.g. "2512BPNDAG") instead of the phone's name. The app now reads the marketing name ("Xiaomi 17 Ultra"); System shows both.
- New score scale: every part of the benchmark is 1 000 points on a Xiaomi 17 Ultra, so CPU, graphics, memory and storage weigh the same (before, the CPU scores were so large that the total was almost only the CPU). A Xiaomi 17 Ultra scores about 5 000 in total.
- Results from before 1.8.1 are marked "old scale": they aren't compared with new ones, aren't sent online and aren't in the ranking. Run the benchmark again.

## 1.8.0
- New: online benchmark ranking (Bench tab). After each benchmark the result is uploaded to the Agora server: phone maker, model, code name (e.g. "nezha"), Android version, app version and the scores, with a random id made for this install. No personal data, and the server keeps no IP address. Turn it off in Settings → About → Share benchmark results online.
- The ranking lists every phone model by its median score (each phone counts once, with its best run), with CPU and GPU parts, and shows where your phone model stands.
- My phone vs others: how your best result compares with other results from the same phone model.
- Results that couldn't be sent (no internet) are sent later by themselves. Results from before 1.8.0 aren't sent: their storage read speed came from memory.

## 1.7.1
- The live overlay stops reading while the screen is off and continues when it turns on.
- With the screen off, the notification and widget are no longer refreshed at every reading (nobody sees them); they update as soon as the screen turns on.
- The overlay can no longer be dragged off the screen and lost.
- Fixed: the Charging view read every stored reading each time it refreshed, which with a long log (up to a year) could run out of memory. It now only reads what's new since the last saved charge, in weekly pieces.
- Fixed: exporting everything as CSV loaded the whole log into memory at once; it now writes it week by week.
- Fixed: the storage test could read several GB when one installed game is very large (now 512 MB at most), and it failed when storage was nearly full (now uses a smaller file, or says it needs 200 MB free).
- Fixed: Battery usage % didn't follow a design capacity typed in Settings until the app was restarted.

## 1.7.0
- New: camera temperature. Many phones show their camera modules' sensors (cam_therm, camera-flash …) to apps; PhoneVitals finds them and shows the hottest in the live overlay, in System and in Diagnostics, and marks them as "camera" in System → Temperature sensors. Phones that don't show one simply leave it out.
- The live overlay is now on by default. The set-up card asks for "Display over other apps" and the overlay starts as soon as it is allowed; turn it off in Settings or with Stop in its notification.

## 1.6.0
- The home-screen widget uses its full height: battery temperature, CPU and GPU temperature, battery %, current and watts, and RAM and storage use with bars. On a small widget it keeps the compact layout; the right one is chosen by the widget's size.

## 1.5.0
- The logging notification refreshes every 10 seconds while the screen is on (Settings → Logging → Notification refresh: with each reading, every 10 s or every 5 s). These quick updates aren't saved to the log and stop when the screen turns off, so they cost no battery while the phone sleeps.
- New setting to hide the logging notification: Shown, Minimized (no icon in the status bar) or Hidden (Android 13 and newer). Logging keeps running; alerts still show.

## 1.4.0
- Fixed: an idle phone drawing under 20 mA (screen off at night) could be logged as drawing 1–20 A, because the unit was guessed per reading. The app now learns once whether this phone reports µA or mA (Settings → Battery to set it by hand). Readings already logged that way are corrected and the day summaries rebuilt.
- Better overnight logging: a wake-up allowed in deep sleep takes a reading about every 16 minutes, so nights no longer have hour-long gaps.
- Time on the lock screen no longer counts for the last app used.
- Real storage read speed: the read test now reads installed apps that weren't used lately (from flash) instead of the file it just wrote (from memory). Read scores are lower than before and comparable between phones.
- Battery capacity and health: impossible charge-counter values are rejected, other units (mAh, 10 µAh) are recognised, readings near empty or full are skipped, and no estimate is shown while the readings disagree.
- New setting for phones with two battery cells (some Xiaomi), where watts looked half of the real value.
- New: Settings → Battery → Diagnostics shows every raw value the app reads (current, voltage, charge counter, kernel battery files, temperature sensors, logger state) and can share them as text.
- Time left is shown separately for screen on and screen off, from the last 3 days.
- The home-screen widget also refreshes while logging is paused (when the app is open and every 30 minutes).
- Clear the log now asks whether to also delete the day summaries and charging history; by default they stay.

## 1.3.0
- The Apps tab is now **Battery usage**: for each app, the battery used while it was on screen (mAh and % of the battery), the average current and the time on screen. Sort by most battery, most time or highest drain.
- Removed temperatures per app (in Battery usage, day summaries and next to the hottest moment): the battery heats and cools too slowly to say which app caused it, so those numbers were misleading.
- "Hottest" is now labelled **Battery max**, and the Monitor tab says when the highest temperature happened while charging.
- The "phone hot" alert says which app was open ("Phone hot while using …") instead of claiming the app caused it.

## 1.2.1
- Fixed: the Battery wear graph showed separate dots instead of a line.

## 1.2.0
- New: home-screen widget with battery, CPU and GPU temperature, level and current (long-press the home screen → Widgets → PhoneVitals).
- New: Logs → Charging: every charge with start and end %, top speed in watts, hottest temperature, time taken and time per 10%. Kept forever.
- New: Logs → Battery wear: the battery's capacity over weeks and months, health now and wear per month.
- New: overnight drain report for each day: how much battery was lost while the phone slept, per hour, and compared with your usual night.
- New: Logs → Screen time: screen-on time per day for 7 or 30 days, compared with the week before, and the apps you used most.
- New: alert when one app keeps the phone hot (above 40 °C for 10 minutes by default; Settings → Alerts).
- New: compare phones: share your benchmark result as a code and add codes from PhoneVitals on other phones (Bench tab).
- New: back up everything to a file and restore it, for example on a new phone (Settings → Data).

## 1.1.0
- Fixed: the CPU temperature always showed 95 °C. The app read a limit (a trip point the phone uses for throttling) instead of a sensor. Limits are now recognised and never used; CPU values logged by 1.0.x are removed.
- New: GPU temperature in the Monitor tab, the temperature graph, the System tab, the throttling test and the live overlay.
- New: CPU and GPU temperature in the logging notification.
- New: System → Temperature sensors lists every sensor the phone shows apps, with its value; tap one to use it for the CPU or GPU if the automatic choice is wrong.
- CSV export has a GPU temperature column.
- New: the Reports tab is now **Logs**: a list of every logged day. Tap a day for its summary, graphs and every reading; arrows go to the day before or after. A summary of each day is kept forever, even after its detailed readings are deleted.
- Fixed: the page couldn't be scrolled when the swipe started on a graph. Graphs now only react to sideways drags or a finger held still; up and down swipes scroll.
- Graphs zoom to the data there is until the log covers the whole chosen range (no more dots at the right edge on the first day).

## 1.0.2
- Fixed: the "Health" label in Battery health was cut off on narrow phones with large text.

## 1.0.1
- Fixed: on narrow phones or with large text, big values (temperature, current) were cut off, tab names broke over two lines and an app's battery drain could be hidden. Text now shrinks to fit.

## 1.0.0
- First version of PhoneVitals.
- Background log of battery temperature, level, current, charging power, thermal state and CPU temperature (when the phone shows it), every 1–10 minutes. Identical readings while the phone sleeps are skipped; about 2 MB per month.
- Monitor: live values and graphs for 6 hours to 30 days; touch a graph to read it.
- Apps: which app was on screen when the phone got hot or drained the battery (needs Usage access).
- Benchmark: CPU (one core and all cores), graphics (OpenGL at 1080p), memory and storage, with history and comparison to the previous run.
- Throttling test (5, 10 or 15 minutes): shows when the phone slows down to cool off, with a stability score.
- System: phone, processor with live clocks, graphics, memory, storage, display, cameras, network and sensors.
- Battery health: estimated capacity, health in %, charge cycles, charging power, time to full and time left.
- Alerts: phone too hot, charging too hot, charge limit reached (for example 80%).
- Live overlay over other apps with temperature, power and CPU clock.
- Daily reports and CSV export to Download/PhoneVitals.
- Updates itself from GitHub.
