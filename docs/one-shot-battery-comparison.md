# ScreenPulse Tek Okuma Testi

Separate debug-only application: `com.teknoweb.screenpulse.oneshotcycletest`. It never updates the Play app or Test 7 and requests no persistent Android DUMP privilege.

On Samsung Android 11+, open **Ayarlar → Samsung pil tanısı (Tek Okuma Testi)**. Use Android's own Wireless debugging consent and pairing code with the explicitly initiated local search. Scan only the same device; no port entry and no other target. When done, forget the ScreenPulse Battery Test pairing entry and disable Wireless debugging in Android Settings.

The app reads the battery service once and closes the connection. Only if that response has no valid reading and is neither denied nor contradictory, it reads the fixed Android battery health HAL report once within the same session. Denied or ambiguous reports do not become measurements. The HAL fallback accepts a direct count only. Samsung’s throughput-derived equivalent is labeled separately; it is not a hardware count or a local automatic estimate.

Only the last valid typed result, source and timestamp persist in the app's no-backup directory. No raw diagnostic data, code, endpoint or keys are retained by the app, and there is no scheduled/background battery diagnostic. A failed attempt does not overwrite the previous successful reading.
