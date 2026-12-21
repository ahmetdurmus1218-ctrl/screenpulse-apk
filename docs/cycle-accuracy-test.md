# ScreenPulse Döngü Testi

Private debug package `com.teknoweb.screenpulse.cycleaccuracytest` (210, "-cycle-accuracy-test-2"). It installs over test 209 and keeps its data; Play is unchanged.

Hardware cycles come only from the public `ACTION_BATTERY_CHANGED` / `BatteryManager.EXTRA_CYCLE_COUNT` (Android 14+). Build 2.1 read `getIntProperty(6)` = BATTERY_PROPERTY_STATUS there. Absent stays blank; 0 is shown with a note that it may be a placeholder.

The estimate counts charge the way a battery counter does: every percent charged adds up, 100 = one cycle. Since 210 it also counts charging the app didn't watch (app stopped, phone rebooted): any rise between two samples is at least what was charged in between, so the count stays at or below the real one. While plugged in only new highs count (a battery held at 80 % that wobbles to 79 isn't counted again); a 1–2 point rise between two unplugged samples is noise. Test 209 dropped any gap over 30 minutes, which undercounted on phones that stop the app.

The starting count (Settings, now in every build and all 18 languages) is optional: the person types their phone's own number once and only charging after that is added to it.
