package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDao {

    @Query("SELECT * FROM usage_history ORDER BY date DESC")
    fun getAllUsageHistory(): Flow<List<UsageHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageHistory(history: UsageHistoryEntity)

    @Query("SELECT * FROM battery_logs WHERE timestamp >= :since ORDER BY timestamp ASC")
    fun getBatteryLogs(since: Long): Flow<List<BatteryLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatteryLog(log: BatteryLogEntity)

    @Query("SELECT * FROM battery_logs ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestBatteryLog(): BatteryLogEntity?

    @Query("SELECT * FROM battery_logs WHERE timestamp >= :since ORDER BY timestamp ASC")
    suspend fun getBatteryLogsOnce(since: Long): List<BatteryLogEntity>

    @Query("DELETE FROM battery_logs WHERE timestamp < :before")
    suspend fun deleteOldBatteryLogs(before: Long)

    @Query("SELECT * FROM power_samples WHERE time >= :since ORDER BY time ASC")
    suspend fun getPowerSamples(since: Long): List<PowerSampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPowerSample(sample: PowerSampleEntity)

    @Query("DELETE FROM power_samples WHERE time < :before")
    suspend fun deleteOldPowerSamples(before: Long)

    @Insert
    suspend fun insertBackgroundMediaLog(log: BackgroundMediaLogEntity): Long

    @Query("UPDATE background_media_logs SET endTime = :endTime WHERE id = :id")
    suspend fun closeBackgroundMediaLog(id: Long, endTime: Long)

    // Closes any session left dangling (endTime still null) from a previous process —
    // e.g. the app/service was killed mid-playback. closeAt is the last moment the session
    // could really have been playing (the dead process's last heartbeat), never before the
    // row's own start — so a stale row from hours ago can't stretch across the gap.
    @Query("UPDATE background_media_logs SET endTime = MAX(startTime, :closeAt) WHERE endTime IS NULL AND id NOT IN (:exceptIds)")
    suspend fun closeDanglingBackgroundMediaLogs(closeAt: Long, exceptIds: List<Long> = emptyList())

    // Raw sessions overlapping [start, end], so callers can subtract the time the same app
    // was already counted as foreground (playing on-screen isn't "background" playback).
    @Query("SELECT * FROM background_media_logs WHERE startTime < :end AND COALESCE(endTime, :end) > :start")
    suspend fun getBackgroundMediaLogsInRange(start: Long, end: Long): List<BackgroundMediaLogEntity>

    // Retention cleanup — mirrors deleteOldBatteryLogs. Without this, background_media_logs
    // grows forever since every play/pause transition adds a row.
    @Query("DELETE FROM background_media_logs WHERE startTime < :before")
    suspend fun deleteOldBackgroundMediaLogs(before: Long)

    // Total ms per package overlapping [start, end]: for each session, only the portion
    // that falls within the requested window counts (min(endTime,end) - max(startTime,start)).
    @Query(
        """
        SELECT packageName, SUM(
            MIN(COALESCE(endTime, :end), :end) - MAX(startTime, :start)
        ) as totalMs
        FROM background_media_logs
        WHERE startTime < :end AND COALESCE(endTime, :end) > :start
        GROUP BY packageName
        ORDER BY totalMs DESC
        """
    )
    suspend fun getBackgroundMediaTotals(start: Long, end: Long): List<BackgroundMediaTotal>

    @Insert
    suspend fun insertDischargeSession(session: DischargeSessionEntity): Long

    @Query("SELECT * FROM discharge_sessions WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenDischargeSession(): DischargeSessionEntity?

    @Query(
        """
        UPDATE discharge_sessions
        SET endTime = :endTime, endLevel = :endLevel, screenOnMs = :screenOnMs, screenOffMs = :screenOffMs
        WHERE id = :id
        """
    )
    suspend fun closeDischargeSession(id: Long, endTime: Long, endLevel: Int, screenOnMs: Long, screenOffMs: Long)

    // Only one period can ever be open; any other open row is a leftover with no real
    // end (e.g. a plug-in that happened while the phone was switched off) and is dropped.
    @Query("DELETE FROM discharge_sessions WHERE endTime IS NULL AND id != :keepId")
    suspend fun deleteOtherOpenDischargeSessions(keepId: Long)

    @Query("DELETE FROM discharge_sessions WHERE endTime IS NOT NULL AND startTime >= :since")
    suspend fun deleteClosedDischargeSessionsSince(since: Long)

    @Query("SELECT * FROM discharge_sessions ORDER BY startTime DESC LIMIT :limit")
    fun getDischargeSessions(limit: Int): Flow<List<DischargeSessionEntity>>
}

data class BackgroundMediaTotal(
    val packageName: String,
    val totalMs: Long
)
