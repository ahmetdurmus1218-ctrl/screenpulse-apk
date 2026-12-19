# ScreenPulse Döngü Testi

Private debug package `com.teknoweb.screenpulse.cycleaccuracytest` (209). It installs separately; Play/Test 7/Tek Okuma remain unchanged. There are no ADB, Shizuku, DUMP, vendor APIs, or filesystem paths for reading a protected counter.

Android 14+ hardware data comes only from the public `ACTION_BATTERY_CHANGED` / `BatteryManager.EXTRA_CYCLE_COUNT`. Absent or invalid data stays blank. Zero is an Android-reported value but may be a firmware placeholder; it is not replaced with an estimate.

The separate app estimate uses only changes in valid readings while power is connected. Losing continuity (invalid/unknown reading, unplugging, reboot/clock shift or a gap over 30 minutes) never adds an unobserved charge. A high-water mark keeps an observed increase from being lost at a late unplug or counted twice. Like any sampled estimate it may undercount. The existing cumulative observed-progress field is kept. In Settings the optional manual starting count is explicitly an estimate; saving during an active charge resets its own observation anchor without discarding the existing since-installation progress. This separate package starts with its own storage and never overwrites another installation.
