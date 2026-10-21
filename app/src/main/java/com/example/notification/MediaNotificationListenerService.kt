package com.example.notification

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.ScreenPulseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * We don't actually need to read notification content — this service exists only
 * because Android requires an active NotificationListenerService binding before it
 * will grant MediaSessionManager.getActiveSessions(). Once connected, we track each
 * active MediaController's play/pause/stop transitions to log real "this app was
 * actively playing media" sessions, including while the screen is off — something
 * UsageStatsManager (foreground-only) can never see.
 *
 * This can only ever see sessions from the moment Notification Access is granted
 * onward; Android keeps no history of past media sessions to backfill from.
 */
class MediaNotificationListenerService : NotificationListenerService() {

    private val job = Job()
    // BUG FIX: DB writes used to run on plain Dispatchers.IO, i.e. in parallel and in no
    // particular order. A quick play→pause could run the "close" before the "open" had even
    // inserted its row, so the close was skipped and the row then stayed open indefinitely.
    // A single-lane dispatcher starts the writes in the order the transitions happened, and
    // the (fair, FIFO) mutex keeps that order even while a Room call is suspended.
    private val serialIo = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(serialIo + job)
    private val dbLock = Mutex()

    // packageName -> open DB row id. Only ever touched while holding dbLock.
    private val openSessions = mutableMapOf<String, Long>()
    // packageName -> currently believed to be playing. Only touched on the main thread, so
    // play/pause decisions are made synchronously and never race the async DB writes.
    private val playingPackages = mutableSetOf<String>()
    private val registeredCallbacks = mutableMapOf<MediaController, MediaController.Callback>()
    // Latest active-session list exactly as the system ordered it (highest priority first,
    // i.e. the session that most recently played audio is at the top).
    private var activeControllers: List<MediaController> = emptyList()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val recomputeRunnable = Runnable { recomputePlaying() }
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }

    private val heartbeatPrefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

    // Plug/unplug moments. Android 8+ no longer delivers these to manifest-registered
    // receivers (PowerConnectionReceiver only works on older versions), so without a live
    // registration the moment was only noticed by the next 15-minute worker run — or hours
    // later in Doze — which made "Şarj Geçmişi" periods start/end at the wrong time. This
    // service is kept bound by the system whenever Notification Access is on, so it's the
    // one place in the app that can hear them reliably. The check is repeated a few seconds
    // later in case the sticky battery status hadn't caught up yet when the broadcast came.
    private var powerReceiverRegistered = false
    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val app = applicationContext as ScreenPulseApplication
            kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                try {
                    app.repository.checkAndUpdateChargeTransition()
                    kotlinx.coroutines.delay(3_000L)
                    app.repository.checkAndUpdateChargeTransition()
                    com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(applicationContext)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            handleActiveSessions(controllers ?: emptyList())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // BUG FIX: a previous process may have been killed mid-playback (very common on
        // Vivo/Funtouch overnight), leaving a row with no endTime. These used to be closed
        // with endTime = NOW, so a song that actually stopped at 01:00 when the process died
        // got counted as "playing" right up until the listener came back at 08:00 — which is
        // exactly how several apps could each show the entire selected night-time range.
        // The last heartbeat of the dead process is the latest moment we really know the
        // session could still have been playing, so close it there instead.
        val lastAlive = heartbeatPrefs.getLong(KEY_LAST_ALIVE, 0L)
        scope.launch {
            dbLock.withLock {
                (applicationContext as ScreenPulseApplication).repository
                    .closeDanglingBackgroundMediaSessions(closeAt = lastAlive)
            }
        }
        try {
            val manager = getSystemService(MediaSessionManager::class.java)
            val componentName = ComponentName(this, MediaNotificationListenerService::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, componentName)
            handleActiveSessions(manager.getActiveSessions(componentName))
        } catch (_: Throwable) {
            // If this ever throws (permission timing edge case on some OEMs), we simply
            // won't get background media data this session — never crash the listener.
        }
        startHeartbeatAndSweeper()
        registerPowerReceiver()
    }

    private fun registerPowerReceiver() {
        if (powerReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(powerReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(powerReceiver, filter)
            }
            powerReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    /** Every minute: records that this process is alive (see onListenerConnected for why),
     *  re-checks each tracked controller's real playback state in case a callback was
     *  missed, and closes any DB row that isn't tracked in memory (genuinely abandoned). */
    private fun startHeartbeatAndSweeper() {
        scope.launch {
            while (job.isActive) {
                heartbeatPrefs.edit().putLong(KEY_LAST_ALIVE, System.currentTimeMillis()).apply()
                kotlinx.coroutines.withContext(Dispatchers.Main) { recomputePlaying() }
                try {
                    dbLock.withLock {
                        (applicationContext as ScreenPulseApplication).repository
                            .closeDanglingBackgroundMediaSessions(
                                closeAt = System.currentTimeMillis(),
                                exceptIds = openSessions.values.toList()
                            )
                    }
                } catch (_: Throwable) {
                }
                // 30s: audio actually starting/stopping (isMusicActive) has no callback of
                // its own, so this is how often a silent "PLAYING" session gets caught.
                kotlinx.coroutines.delay(30_000L)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // Close every still-open session — better to slightly undercount than to leave
        // a session "open" indefinitely if the listener gets unbound.
        // BUG FIX: these closes used to be launched on `scope` right before job.cancel(),
        // so they were cancelled before they ever ran and the rows stayed open. Run them
        // detached from the job (NonCancellable) on the same serial lane instead.
        val now = System.currentTimeMillis()
        mainHandler.removeCallbacks(recomputeRunnable)
        if (powerReceiverRegistered) {
            try { unregisterReceiver(powerReceiver) } catch (_: Throwable) {}
            powerReceiverRegistered = false
        }
        playingPackages.clear()
        activeControllers = emptyList()
        kotlinx.coroutines.GlobalScope.launch(serialIo + NonCancellable) {
            dbLock.withLock {
                val repo = (applicationContext as ScreenPulseApplication).repository
                openSessions.values.forEach { id -> repo.closeBackgroundMediaSession(id, now) }
                openSessions.clear()
            }
        }
        registeredCallbacks.keys.forEach { it.unregisterCallback(registeredCallbacks[it]!!) }
        registeredCallbacks.clear()
        job.cancel()
    }

    private fun handleActiveSessions(controllers: List<MediaController>) {
        activeControllers = controllers
        val currentPackages = controllers.map { it.packageName }.toSet()

        // Stop watching controllers that are no longer active.
        val stale = registeredCallbacks.keys.filter { it.packageName !in currentPackages }
        stale.forEach { controller ->
            registeredCallbacks[controller]?.let { controller.unregisterCallback(it) }
            registeredCallbacks.remove(controller)
        }

        controllers.forEach { controller ->
            if (registeredCallbacks.keys.none { it.packageName == controller.packageName }) {
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        recomputeSoon()
                    }

                    override fun onSessionDestroyed() {
                        recomputeSoon()
                    }
                }
                controller.registerCallback(callback)
                registeredCallbacks[controller] = callback
            }
        }
        // Covers both a session that was already playing before we connected and one that
        // just disappeared: an app that releases its media session while "playing" (e.g.
        // the gallery's video player or the Google app closing) never sends a final paused
        // state, and a session that no longer exists isn't playing.
        recomputeSoon()
    }

    /** Re-check now, and once more shortly after: the PLAYING callback usually arrives a
     *  moment before the audio output actually starts, so isMusicActive can still be false. */
    private fun recomputeSoon() {
        recomputePlaying()
        mainHandler.removeCallbacks(recomputeRunnable)
        mainHandler.postDelayed(recomputeRunnable, 3_000L)
    }

    /**
     * Decides which app — at most one — is really playing right now, and opens/closes the
     * DB rows to match.
     *
     * BUG FIX: we used to trust each app's own "PLAYING" state. Some apps (the gallery's
     * video player, the Google app…) leave their media session in PLAYING long after they
     * went silent, so overnight they were all credited with the whole night next to the
     * YouTube video that was really playing. Now a session only counts when audio is
     * actually coming out of the phone (AudioManager.isMusicActive), and only the
     * highest-priority PLAYING session gets it — Android puts the session that most
     * recently took over audio at the top of the active list, and audio focus means only
     * one media app plays at a time.
     */
    private fun recomputePlaying() {
        val audioActive = try { audioManager?.isMusicActive == true } catch (_: Throwable) { false }
        val actuallyPlaying = if (!audioActive) null else activeControllers.firstOrNull {
            try { it.playbackState?.state == PlaybackState.STATE_PLAYING } catch (_: Throwable) { false }
        }?.packageName
        val target = setOfNotNull(actuallyPlaying)

        val now = System.currentTimeMillis()
        val app = applicationContext as ScreenPulseApplication
        (playingPackages - target).forEach { packageName ->
            playingPackages.remove(packageName)
            scope.launch {
                dbLock.withLock {
                    val id = openSessions.remove(packageName)
                    if (id != null) app.repository.closeBackgroundMediaSession(id, now)
                }
            }
        }
        (target - playingPackages).forEach { packageName ->
            playingPackages.add(packageName)
            scope.launch {
                dbLock.withLock {
                    openSessions[packageName] = app.repository.openBackgroundMediaSession(packageName, now)
                }
            }
        }
    }

    // We don't need notification content at all, only the listener-connected binding —
    // deliberately left empty.
    override fun onNotificationPosted(sbn: StatusBarNotification?) {}
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    private companion object {
        const val PREFS_NAME = "media_listener"
        const val KEY_LAST_ALIVE = "last_alive_ms"
    }
}
