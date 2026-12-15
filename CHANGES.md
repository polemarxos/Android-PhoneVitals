# Changes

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
