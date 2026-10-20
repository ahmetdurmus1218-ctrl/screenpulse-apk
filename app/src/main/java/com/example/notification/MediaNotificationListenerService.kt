package com.example.notification

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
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

    private val heartbeatPrefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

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
    }

    /** Every minute: records that this process is alive (see onListenerConnected for why),
     *  re-checks each tracked controller's real playback state in case a callback was
     *  missed, and closes any DB row that isn't tracked in memory (genuinely abandoned). */
    private fun startHeartbeatAndSweeper() {
        scope.launch {
            while (job.isActive) {
                heartbeatPrefs.edit().putLong(KEY_LAST_ALIVE, System.currentTimeMillis()).apply()
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    registeredCallbacks.keys.toList().forEach { controller ->
                        onStateChanged(controller.packageName, controller.playbackState)
                    }
                }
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
                kotlinx.coroutines.delay(60_000L)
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
        playingPackages.clear()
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
        val currentPackages = controllers.map { it.packageName }.toSet()

        // Stop watching controllers that are no longer active.
        val stale = registeredCallbacks.keys.filter { it.packageName !in currentPackages }
        stale.forEach { controller ->
            registeredCallbacks[controller]?.let { controller.unregisterCallback(it) }
            registeredCallbacks.remove(controller)
            // BUG FIX: an app that releases its media session while "playing" (e.g. the
            // gallery's video player or the Google app closing) never sends a final paused
            // state. We used to drop the callback but leave its row open, and since the
            // package was still tracked in memory the sweeper skipped it too, so the row
            // kept counting for hours. A session that no longer exists isn't playing.
            onStateChanged(controller.packageName, null)
        }

        controllers.forEach { controller ->
            if (registeredCallbacks.keys.none { it.packageName == controller.packageName }) {
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        onStateChanged(controller.packageName, state)
                    }

                    override fun onSessionDestroyed() {
                        onStateChanged(controller.packageName, null)
                    }
                }
                controller.registerCallback(callback)
                registeredCallbacks[controller] = callback
                // Also handle the case where it's already playing at the moment we
                // start watching it (e.g. app was already playing before we connected).
                onStateChanged(controller.packageName, controller.playbackState)
            }
        }
    }

    private fun onStateChanged(packageName: String, state: PlaybackState?) {
        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        val now = System.currentTimeMillis()
        val app = applicationContext as ScreenPulseApplication

        if (isPlaying && playingPackages.add(packageName)) {
            scope.launch {
                dbLock.withLock {
                    openSessions[packageName] = app.repository.openBackgroundMediaSession(packageName, now)
                }
            }
        } else if (!isPlaying && playingPackages.remove(packageName)) {
            scope.launch {
                dbLock.withLock {
                    val id = openSessions.remove(packageName)
                    if (id != null) app.repository.closeBackgroundMediaSession(id, now)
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
