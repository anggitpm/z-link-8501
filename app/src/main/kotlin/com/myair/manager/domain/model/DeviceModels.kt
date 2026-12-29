package com.myair.manager.domain.model

data class ConnectedDevice(
    val hostname: String,
    val ipAddress: String,
    val ipv6Address: String?,
    val macAddress: String,
    val connectionType: String,
    val addressSource: String,
    val accessTime: String?,
    val durationSeconds: Long?,
    val dhcpRemainSeconds: Long?,
    val isOnline: Boolean = true
)

data class ConnectedDevicesSummary(
    val totalCount: Int,
    val wirelessCount: Int,
    val wireless24Count: Int,
    val wireless5Count: Int,
    val lanCount: Int,
    val offlineCount: Int,
    val devices: List<ConnectedDevice>
)
