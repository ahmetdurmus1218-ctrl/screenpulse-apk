package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The battery's power over a few seconds (on the charger) or a minute (on battery): what the
 *  Analytics page's "Charging power" ring is drawn from. Written by PowerLog, kept for a week. */
@Entity(tableName = "power_samples")
data class PowerSampleEntity(
    @PrimaryKey val time: Long, // Epoch ms
    val watts: Float, // the average
    val peak: Float, // the highest seen meanwhile
    val level: Int, // 0-100
    val temperature: Float, // °C, 0 = unknown
    val charging: Boolean // on the charger: into the battery; else out of it
)
