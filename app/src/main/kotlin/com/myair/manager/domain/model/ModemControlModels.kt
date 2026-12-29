package com.myair.manager.domain.model

data class ModemControlInfo(
    val modelName: String?,
    val marketName: String?,
    val hardwareVersion: String?,
    val firmwareVersion: String?,
    val webVersion: String?,
    val wlanMacAddress: String?,
    val lanIp: String?,
    val lanNetmask: String?,
    val netSelect: String?,
    val netSelectMode: String?,
    val saBandLock: String?,
    val lteBandLock: String?,
    val wifiEnabled: Boolean?,
    val wifi24Ssid: String?,
    val wifi5Ssid: String?,
    val bandSteeringEnabled: Boolean?
)
