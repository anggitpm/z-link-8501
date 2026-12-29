package com.myair.manager.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "signal_history",
    indices = [Index(value = ["timestampMillis"])]
)
data class SignalHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestampMillis: Long,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Double?,
    val rssiDbm: Int?,
    val pingMs: Long?,
    val isConnected: Boolean,
    val networkType: String?,
    val band: String?
)
