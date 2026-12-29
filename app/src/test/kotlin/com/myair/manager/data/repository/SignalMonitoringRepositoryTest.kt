package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.data.local.SignalHistoryEntity
import com.myair.manager.domain.model.SignalMetricRating
import com.myair.manager.domain.model.SignalQuality
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalMonitoringRepositoryTest {

    private fun createRepo(): SignalMonitoringRepository {
        val cm = ModemConnectionManager(context = null, initialBaseUrl = "http://127.0.0.1:8080")
        val api = ModemApiService(cm)
        val auth = ModemAuthenticationManager(api, cm, DummyStore())
        return SignalMonitoringRepository(api, auth, historyDao = null)
    }

    @Test
    fun mapToSignalSnapshot_parses5gSaAndExcludesZeroLte() {
        val repo = createRepo()
        val netObj = Json.parseToJsonElement(
            """
            {
              "network_type": "SA",
              "net_select": "Only_5G",
              "signalbar": "2",
              "wan_active_band": "n50",
              "nr5g_cell_id": 126160909,
              "nr5g_pci": 284,
              "nr5g_action_channel": 290190,
              "nr5g_action_band": "n50",
              "nr5g_bandwidth": "80",
              "nr5g_rsrp": -100,
              "nr5g_rsrq": -13,
              "nr5g_snr": "3.5",
              "nr5g_rssi": -89,
              "lte_rsrp": 0,
              "lte_rsrq": 0,
              "lte_rssi": 0,
              "lte_snr": ""
            }
            """.trimIndent()
        ).jsonObject

        val statusObj = Json.parseToJsonElement(
            """{"current_wan_status":"ipv4_ipv6_connected"}"""
        ).jsonObject

        val snap = repo.mapToSignalSnapshot(netObj, statusObj, pingMs = 18L, nowMillis = 1000L)
        assertTrue(snap.isConnected)
        assertEquals("5G SA", snap.networkTypeLabel)
        assertEquals(SignalQuality.FAIR, snap.signalQuality)
        assertNotNull(snap.nr5g)
        assertNull(snap.lte)
        assertEquals("n50", snap.nr5g?.band)
        assertEquals(284, snap.nr5g?.pci)
        assertEquals("126160909", snap.nr5g?.cellId)
        assertEquals(290190, snap.nr5g?.arfcn)
        assertEquals(-100, snap.primaryRsrpDbm)
        assertEquals(-13, snap.primaryRsrqDb)
        assertEquals(3.5, snap.primarySinrDb!!, 0.01)
        assertEquals(-89, snap.primaryRssiDbm)
        assertEquals(18L, snap.pingMs)
    }

    @Test
    fun downsample_capsListSizePreservingEndpoints() {
        val input = List(200) { idx ->
            SignalHistoryEntity(
                id = idx.toLong(),
                timestampMillis = idx * 1000L,
                rsrpDbm = -90,
                rsrqDb = -10,
                sinrDb = 12.0,
                rssiDbm = -75,
                pingMs = 20L,
                isConnected = true,
                networkType = "5G SA",
                band = "n50"
            )
        }
        val sampled = SignalMonitoringRepository.downsample(input, 90)
        assertEquals(90, sampled.size)
        assertEquals(0L, sampled.first().id)
        assertEquals(199L, sampled.last().id)
    }

    @Test
    fun signalMetricRating_classifiesRsrpRsrqSinrRssiAndPing() {
        assertEquals(SignalMetricRating.BAGUS, SignalMetricRating.fromRsrp(-85))
        assertEquals(SignalMetricRating.CUKUP, SignalMetricRating.fromRsrp(-100))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromRsrp(-112))
        assertEquals(SignalMetricRating.UNAVAILABLE, SignalMetricRating.fromRsrp(null))

        assertEquals(SignalMetricRating.BAGUS, SignalMetricRating.fromRsrq(-8))
        assertEquals(SignalMetricRating.CUKUP, SignalMetricRating.fromRsrq(-13))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromRsrq(-18))

        assertEquals(SignalMetricRating.BAGUS, SignalMetricRating.fromSinr(18.0))
        assertEquals(SignalMetricRating.CUKUP, SignalMetricRating.fromSinr(5.5))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromSinr(-2.0))

        assertEquals(SignalMetricRating.BAGUS, SignalMetricRating.fromRssi(-60))
        assertEquals(SignalMetricRating.CUKUP, SignalMetricRating.fromRssi(-75))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromRssi(-92))

        assertEquals(SignalMetricRating.BAGUS, SignalMetricRating.fromPingMs(25L))
        assertEquals(SignalMetricRating.CUKUP, SignalMetricRating.fromPingMs(75L))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromPingMs(150L))
        assertEquals(SignalMetricRating.BURUK, SignalMetricRating.fromPingMs(null))
    }

    private class DummyStore : CredentialStore {
        override fun saveModemIp(ip: String) {}
        override fun getModemIp(): String? = null
        override fun savePassword(password: String) {}
        override fun getPassword(): String? = null
        override fun clearPassword() {}
        override fun setPollingIntervalSeconds(seconds: Int) {}
        override fun getPollingIntervalSeconds(): Int = 2
        override fun setThemeModeName(modeName: String) {}
        override fun getThemeModeName(): String = "SYSTEM"
    }
}
