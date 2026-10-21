package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One "unplugged → plugged in again" period — what the person actually thinks of as "one
 * charge": how long it lasted, how much screen time it covered and how much battery it
 * used, regardless of how many calendar days it spans.
 *
 * endTime/endLevel are null while the period is still ongoing (phone currently unplugged).
 * screenOnMs/screenOffMs are filled in when the period closes, from Android's usage events
 * — which are only kept for about a week — so they're stored here rather than recomputed.
 */
@Entity(tableName = "discharge_sessions")
data class DischargeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val startLevel: Int,
    val endTime: Long?,
    val endLevel: Int?,
    val screenOnMs: Long,
    val screenOffMs: Long
)
