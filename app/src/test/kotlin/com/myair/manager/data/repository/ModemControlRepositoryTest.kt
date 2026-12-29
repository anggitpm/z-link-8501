package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.security.CredentialStore
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ModemControlRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repo: ModemControlRepository
    private val recordedPayloads = mutableListOf<String>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body.readUtf8()
                recordedPayloads.add(body)
                val ids = Regex("\"id\":(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.toList()

                if (body.contains("\"web_login_info\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"login_fail_num":5,"login_fail_lock_lefttime":0,"zte_web_sault":"SALT"}]}]"""
                    )
                }
                if (body.contains("\"web_login\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"0","ubus_rpc_session":"stok_ctrl_123"}]}]"""
                    )
                }
                if (body.contains("\"web_crt_get\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":""}]}]"""
                    )
                }
                if (body.contains("\"device_reboot\"") ||
                    body.contains("\"set_wwaniface\"") ||
                    body.contains("\"zwrt_wlan\",\"set\"")
                ) {
                    assertEquals("1", request.getHeader("Z-Mode"))
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"success"}]}]"""
                    )
                }
                if (body.contains("\"zwrt_common_info\"")) {
                    val resp = """
                    [
                      {"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"values":{"model_name":"MC8501","device_market_name":"ZTE MC8501","hardware_version":"V1.0","wa_inner_version":"MYR_V1.2"}}]},
                      {"jsonrpc":"2.0","id":${ids[1]},"result":[0,{"values":{"wlan_mac_address":"88:9E:96:85:5C:33"}}]},
                      {"jsonrpc":"2.0","id":${ids[2]},"result":[0,{"values":{"ipaddr":"192.168.0.1","netmask":"255.255.255.0"}}]},
                      {"jsonrpc":"2.0","id":${ids[3]},"result":[0,{"net_select":"Only_5G","net_select_mode":"auto_select","nr5g_sa_band_lock":"50","lte_band_lock":"0x000000000"}]},
                      {"jsonrpc":"2.0","id":${ids[4]},"result":[0,{"wifi_onoff":"1","main2g_ssid":"Macd","main5g_ssid":"Macd 5","lbd_enable":"0"}]}
                    ]
                    """.trimIndent()
                    return MockResponse().setResponseCode(200).setBody(resp)
                }
                return MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val cm = ModemConnectionManager(context = null, initialBaseUrl = "http://127.0.0.1:${server.port}")
        val api = ModemApiService(cm)
        val store = object : CredentialStore {
            override fun saveModemIp(ip: String) {}
            override fun getModemIp(): String? = null
            override fun savePassword(password: String) {}
            override fun getPassword(): String? = "admin123"
            override fun clearPassword() {}
            override fun setPollingIntervalSeconds(seconds: Int) {}
            override fun getPollingIntervalSeconds(): Int = 2
            override fun setThemeModeName(modeName: String) {}
            override fun getThemeModeName(): String = "SYSTEM"
        }
        val auth = ModemAuthenticationManager(api, cm, store)
        repo = ModemControlRepository(api, auth)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchModemControlInfo_parsesHardwareAndWifiState() = runTest {
        val info = repo.fetchModemControlInfo().getOrThrow()
        assertEquals("ZTE MC8501", info.marketName)
        assertEquals("V1.0", info.hardwareVersion)
        assertEquals("MYR_V1.2", info.firmwareVersion)
        assertEquals("192.168.0.1", info.lanIp)
        assertEquals("Only_5G", info.netSelect)
        assertEquals("50", info.saBandLock)
        assertEquals(true, info.wifiEnabled)
    }

    @Test
    fun reconnectAndWifiToggle_sendExpectedUbusMethods() = runTest {
        assertTrue(repo.reconnectCellularNetwork().isSuccess)
        assertTrue(repo.setWifiEnabled(false).isSuccess)
        assertTrue(recordedPayloads.any { it.contains("\"set_wwaniface\"") && it.contains("\"enable\":0") })
        assertTrue(recordedPayloads.any { it.contains("\"set_wwaniface\"") && it.contains("\"enable\":1") })
        assertTrue(recordedPayloads.any { it.contains("\"wifi_onoff\":\"0\"") })
    }
}
