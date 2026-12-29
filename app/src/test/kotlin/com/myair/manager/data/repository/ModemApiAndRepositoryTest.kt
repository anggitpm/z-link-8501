package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.network.ModemCrypto
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.domain.model.SignalQuality
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.KeyPairGenerator
import java.util.Base64

class ModemApiAndRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var credentialStore: FakeCredentialStore
    private lateinit var connectionManager: ModemConnectionManager
    private lateinit var apiService: ModemApiService
    private lateinit var authManager: ModemAuthenticationManager
    private lateinit var repository: NetworkInformationRepository

    private var activeStok = "stok_initial_12345678901234567890"
    private var expireNextBatchOnce = false

    @Before
    fun setUp() {
        val rsaKeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val pem = "-----BEGIN PUBLIC KEY-----\n" +
            Base64.getEncoder().encodeToString(rsaKeyPair.public.encoded) +
            "\n-----END PUBLIC KEY-----"

        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body.readUtf8()
                assertNotNull("Referer header required", request.getHeader("Referer"))
                assertNotNull("Origin header required", request.getHeader("Origin"))
                assertTrue("jsonrpc field required", body.contains("\"jsonrpc\":\"2.0\""))
                assertTrue("method field required", body.contains("\"method\":\"call\""))

                val ids = Regex("\"id\":(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.toList()

                if (body.contains("\"web_login_info\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"login_fail_num":5,"login_fail_lock_lefttime":0,"zte_web_sault":"SALT1234"}]}]"""
                    )
                }

                if (body.contains("\"web_login\"")) {
                    val expected = ModemCrypto.computeLoginPasswordHash("secret123", "SALT1234")
                    val result = if (body.contains(expected)) {
                        """{"result":"0","ubus_rpc_session":"$activeStok"}"""
                    } else {
                        """{"result":"2","errorcode":-1}"""
                    }
                    return MockResponse().setResponseCode(200)
                        .addHeader("Set-Cookie", "webtoken=\"COOKIE123\";path=/;HttpOnly")
                        .setBody("""[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,$result]}]""")
                }

                if (body.contains("\"web_crt_get\"")) {
                    val escapedPem = pem.replace("\n", "\\n")
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"$escapedPem"}]}]"""
                    )
                }

                if (body.contains("\"web_http_enstr_set\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"success"}]}]"""
                    )
                }

                if (body.contains("\"router_get_status\"")) {
                    if (expireNextBatchOnce) {
                        expireNextBatchOnce = false
                        return MockResponse().setResponseCode(200).setBody(
                            """[{"jsonrpc":"2.0","id":${ids[0]},"error":{"code":-32002,"message":"Access denied"}}]"""
                        )
                    }
                    val resp = """
                    [
                      {"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"current_wan_status":"ipv4_ipv6_connected","opms_wan_mode":"PPP"}]},
                      {"jsonrpc":"2.0","id":${ids[1]},"result":[0,{"real_time":12793,"real_tx_speed":1944,"real_rx_speed":121812,"day_rx_bytes":2450200577,"day_tx_bytes":200216050,"month_rx_bytes":38672521634,"month_tx_bytes":3264860725}]},
                      {"jsonrpc":"2.0","id":${ids[2]},"result":[0,{"network_type":"SA","signalbar":"2","wan_active_band":"n50","network_provider_fullname":"MyRepublic","nr5g_action_band":"n50","nr5g_bandwidth":"80","nr5g_rsrp":-103,"nr5g_rsrq":-13,"nr5g_snr":"1.5","lte_rsrp":-32768}]},
                      {"jsonrpc":"2.0","id":${ids[3]},"result":[0,{"spn_name_data":"004D007900520065007000750062006C00690063"}]},
                      {"jsonrpc":"2.0","id":${ids[4]},"result":[0,{"access_total_num":3,"lan_num":0,"wireless_num":3}]},
                      {"jsonrpc":"2.0","id":${ids[5]},"result":[0,{"connect_status":"ipv4_ipv6_connected","ipv4_address":"10.245.11.193","ipv4_gateway":"10.245.11.194","ipv4_dns_prefer":"172.17.13.100","ipv4_dns_standby":"172.17.33.100","ipv6_address":"2402:8780:2033:cb40::1"}]},
                      {"jsonrpc":"2.0","id":${ids[6]},"result":[0,{"wifi_onoff":"1","main2g_ssid":"Macd","main5g_ssid":"Macd 5"}]},
                      {"jsonrpc":"2.0","id":${ids[7]},"result":[0,{"values":{"ipaddr":"192.168.0.1"}}]},
                      {"jsonrpc":"2.0","id":${ids[8]},"result":[0,{"values":{"device_market_name":"ZTE MC8501","wa_inner_version":"MC8501_MYR_V1"}}]}
                    ]
                    """.trimIndent()
                    return MockResponse().setResponseCode(200).setBody(resp)
                }

                return MockResponse().setResponseCode(404)
            }
        }
        server.start()

        credentialStore = FakeCredentialStore()
        connectionManager = ModemConnectionManager(
            context = null,
            initialBaseUrl = "http://127.0.0.1:${server.port}"
        )
        apiService = ModemApiService(connectionManager)
        authManager = ModemAuthenticationManager(apiService, connectionManager, credentialStore)
        repository = NetworkInformationRepository(apiService, authManager, connectionManager)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loginAndFetchDashboard_parsesRealMc8501Schema() = runTest {
        val loginResult = authManager.login("secret123", rememberCredentials = true)
        assertTrue(loginResult.isSuccess)
        assertEquals("secret123", credentialStore.getPassword())

        val snapshot = repository.fetchDashboardSnapshot().getOrThrow()
        assertTrue(snapshot.isConnected)
        assertEquals("5G SA", snapshot.networkTypeLabel)
        assertEquals("MyRepublic", snapshot.operatorName)
        assertEquals(121812L * 8L, snapshot.downloadSpeedBps)
        assertEquals(1944L * 8L, snapshot.uploadSpeedBps)
        assertEquals(12793L, snapshot.connectionDurationSeconds)
        assertEquals(3, snapshot.connectedDevicesCount)
        assertEquals("192.168.0.1", snapshot.modemIp)
        assertEquals("10.245.11.193", snapshot.wanIpV4)
        assertEquals("2402:8780:2033:cb40::1", snapshot.wanIpV6)
        assertEquals(-103, snapshot.rsrpDbm)
        assertEquals(-13, snapshot.rsrqDb)
        assertEquals(1.5, snapshot.sinrDb!!, 0.01)
        assertEquals(SignalQuality.FAIR, snapshot.signalQuality)
        assertEquals("n50", snapshot.activeBand)
        assertEquals("80", snapshot.bandwidthMhz)
    }

    @Test
    fun sessionExpired_autoReloginsAndRetries() = runTest {
        authManager.login("secret123", rememberCredentials = true).getOrThrow()
        expireNextBatchOnce = true
        activeStok = "stok_refreshed_0987654321098765"

        val snapshot = repository.fetchDashboardSnapshot().getOrThrow()
        assertEquals("MyRepublic", snapshot.operatorName)
        assertNull(snapshot.gatewayLatencyMs?.takeIf { it < 0 })
    }
}

private class FakeCredentialStore : CredentialStore {
    private var ip: String? = null
    private var pw: String? = null
    private var poll = 2

    override fun saveModemIp(ip: String) { this.ip = ip }
    override fun getModemIp(): String? = ip
    override fun savePassword(password: String) { this.pw = password }
    override fun getPassword(): String? = pw
    override fun clearPassword() { this.pw = null }
    override fun setPollingIntervalSeconds(seconds: Int) { poll = seconds }
    override fun getPollingIntervalSeconds(): Int = poll
    override fun setThemeModeName(modeName: String) {}
    override fun getThemeModeName(): String = "SYSTEM"
}
