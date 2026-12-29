package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.domain.model.SpeedTestStage
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4RepositoriesTest {

    @Test
    fun deviceRepository_parsesWirelessAndLanDevices() {
        val cm = ModemConnectionManager(context = null, initialBaseUrl = "http://127.0.0.1:8080")
        val api = ModemApiService(cm)
        val auth = ModemAuthenticationManager(api, cm, DummyStore())
        val repo = DeviceRepository(api, auth)

        val countObj = Json.parseToJsonElement(
            """{"access_total_num":3,"lan_num":1,"wireless_num":2,"total_num_5g":2,"total_num_24g":0,"offline_num":0}"""
        ).jsonObject

        val wirelessObj = Json.parseToJsonElement(
            """
            {
              "wireless_access_list_info": [
                {
                  "ip_address": "192.168.0.169",
                  "mac_address": "6E:75:0E:FB:DE:55",
                  "hostname": "POCO-F6",
                  "interface_type": "5G",
                  "address_source": "DHCP",
                  "duration_time": 12327
                },
                {
                  "ip_address": "192.168.0.44",
                  "mac_address": "FA:40:A8:A5:B2:49",
                  "hostname": "",
                  "interface_type": "2.4G",
                  "address_source": "STATIC"
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val lanObj = Json.parseToJsonElement(
            """
            {
              "lan_access_list_info": [
                {
                  "ip_address": "192.168.0.10",
                  "mac_address": "00:11:22:33:44:55",
                  "hostname": "Desktop-PC",
                  "address_source": "DHCP"
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val summary = repo.mapToSummary(countObj, wirelessObj, lanObj)
        assertEquals(3, summary.totalCount)
        assertEquals(2, summary.wirelessCount)
        assertEquals(1, summary.lanCount)
        assertEquals(3, summary.devices.size)

        val poco = summary.devices.first { it.macAddress == "6E:75:0E:FB:DE:55" }
        assertEquals("POCO-F6", poco.hostname)
        assertEquals("Wi-Fi 5 GHz", poco.connectionType)

        val unknown = summary.devices.first { it.macAddress == "FA:40:A8:A5:B2:49" }
        assertEquals("Perangkat Tidak Dikenal", unknown.hostname)
        assertEquals("Wi-Fi 2.4 GHz", unknown.connectionType)

        val lanDev = summary.devices.first { it.macAddress == "00:11:22:33:44:55" }
        assertEquals("LAN Kabel", lanDev.connectionType)
    }

    @Test
    fun speedTestRepository_measuresPingDownloadAndUpload() = runTest {
        val server = MockWebServer()
        val payload256k = ByteArray(256 * 1024) { 0x5A }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/__down?bytes=0") -> MockResponse().setResponseCode(200).setBody("")
                    path.startsWith("/__down") -> MockResponse().setResponseCode(200).setBody(
                        okio.Buffer().write(payload256k)
                    )
                    path.startsWith("/__up") -> MockResponse().setResponseCode(200).setBody("ok")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        try {
            val repo = SpeedTestRepository(baseUrl = server.url("/").toString().trimEnd('/'))
            val emissions = repo.runSpeedTest().toList()
            val finalState = emissions.last()
            assertEquals(SpeedTestStage.COMPLETED, finalState.stage)
            assertNotNull(finalState.pingMs)
            assertNotNull(finalState.jitterMs)
            assertTrue((finalState.downloadMbps ?: 0.0) > 0.0)
            assertTrue((finalState.uploadMbps ?: 0.0) > 0.0)
        } finally {
            server.shutdown()
        }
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
