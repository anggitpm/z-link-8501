package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.network.ModemCrypto
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.domain.model.WifiBandType
import com.myair.manager.domain.model.WifiOptions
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
import java.security.KeyPairGenerator
import java.util.Base64
import javax.crypto.Cipher

class WifiManagementRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repo: WifiManagementRepository
    private val recordedSetPayloads = mutableListOf<String>()
    private var negotiatedAesKeyHex: String? = null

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
                val ids = Regex("\"id\":(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.toList()

                if (body.contains("\"web_login_info\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"login_fail_num":5,"login_fail_lock_lefttime":0,"zte_web_sault":"SALT"}]}]"""
                    )
                }
                if (body.contains("\"web_login\"")) {
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"0","ubus_rpc_session":"stok_wifi_123"}]}]"""
                    )
                }
                if (body.contains("\"web_crt_get\"")) {
                    val escapedPem = pem.replace("\n", "\\n")
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"$escapedPem"}]}]"""
                    )
                }
                if (body.contains("\"web_http_enstr_set\"")) {
                    val match = Regex("\"web_enstr\":\"([^\"]+)\"").find(body)
                    val encB64 = match!!.groupValues[1]
                    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
                    cipher.init(Cipher.DECRYPT_MODE, rsaKeyPair.private)
                    negotiatedAesKeyHex = String(cipher.doFinal(Base64.getDecoder().decode(encB64)), Charsets.UTF_8)
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"success"}]}]"""
                    )
                }
                if (body.contains("\"iface_report\"")) {
                    val aesKey = negotiatedAesKeyHex!!
                    val key24 = ModemCrypto.encryptAesGcmBase64(
                        Base64.getEncoder().encodeToString("Pass24Secret".toByteArray()),
                        aesKey
                    )
                    val key5 = ModemCrypto.encryptAesGcmBase64(
                        Base64.getEncoder().encodeToString("Pass5GSecret".toByteArray()),
                        aesKey
                    )
                    val resp = """
                    [
                      {"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"ifaces":[
                        {"section_name":"main_2g","ssid":"Macd","disabled":"0","hidden":"0","isolate":"0","encryption":"sae-mixed","maxassoc":16},
                        {"section_name":"main_5g","ssid":"Macd 5","disabled":"0","hidden":"0","isolate":"0","encryption":"sae-mixed","maxassoc":16}
                      ]}]},
                      {"jsonrpc":"2.0","id":${ids[1]},"result":[0,{"channel":"auto","htmode":"HE20","hwmode":"11axg","txpowerpercent":"100","country":"ID","maxassoc":16}]},
                      {"jsonrpc":"2.0","id":${ids[2]},"result":[0,{"channel":"36","htmode":"HE80","hwmode":"11axa","txpowerpercent":"80","country":"ID","maxassoc":16}]},
                      {"jsonrpc":"2.0","id":${ids[3]},"result":[0,{"wifi_onoff":"1","lbd":"0","wifi6_switch":"1"}]},
                      {"jsonrpc":"2.0","id":${ids[4]},"result":[0,{"wlan_keys":[
                        {"section_name":"main_2g","key_encode":"$key24"},
                        {"section_name":"main_5g","key_encode":"$key5"}
                      ]}]}
                    ]
                    """.trimIndent()
                    return MockResponse().setResponseCode(200).setBody(resp)
                }
                if (body.contains("\"zwrt_wlan\",\"set\"")) {
                    assertEquals("1", request.getHeader("Z-Mode"))
                    recordedSetPayloads.add(body)
                    return MockResponse().setResponseCode(200).setBody(
                        """[{"jsonrpc":"2.0","id":${ids[0]},"result":[0,{"result":"success"}]}]"""
                    )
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
            override fun getThemeModeName(): String = "LIGHT"
        }
        val auth = ModemAuthenticationManager(api, cm, store)
        repo = WifiManagementRepository(api, auth)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchAndApplyWifiConfig_decryptsAndReEncryptsPasswords() = runTest {
        val cfg = repo.fetchWifiConfig().getOrThrow()
        assertEquals("Macd", cfg.band24.ssid)
        assertEquals("Pass24Secret", cfg.band24.password)
        assertEquals("HE20", cfg.band24.htmode)
        assertEquals("100", cfg.band24.txPowerPercent)

        assertEquals("Macd 5", cfg.band5.ssid)
        assertEquals("Pass5GSecret", cfg.band5.password)
        assertEquals("36", cfg.band5.channel)
        assertEquals("HE80", cfg.band5.htmode)
        assertEquals("80", cfg.band5.txPowerPercent)

        val updated24 = cfg.band24.copy(
            ssid = "MyAir-24G",
            password = "NewPassword24!",
            channel = "6",
            htmode = "HE40",
            txPowerPercent = "80"
        )
        val outcome = repo.applyBandChanges(cfg.band24, updated24).getOrThrow()
        assertTrue(outcome.message.contains("2.4 GHz"))

        val payload = recordedSetPayloads.single()
        assertTrue(payload.contains("\"main_2g\""))
        assertTrue(payload.contains("\"ssid\":\"MyAir-24G\""))
        assertTrue(payload.contains("\"radio2\""))
        assertTrue(payload.contains("\"channel\":\"6\""))
        assertTrue(payload.contains("\"htmode\":\"HE40\""))
        assertTrue(payload.contains("\"txpowerpercent\":\"80\""))
    }

    @Test
    fun wifiOptions_adaptsBandwidthPrefixToHardwareMode() {
        val opts24 = WifiOptions.bandwidthOptionsFor(WifiBandType.BAND_24G, "HE20", "11axg")
        assertEquals(listOf("HE20", "HE40"), opts24.map { it.value })

        val opts5 = WifiOptions.bandwidthOptionsFor(WifiBandType.BAND_5G, "VHT80", "11ac")
        assertEquals(listOf("VHT20", "VHT40", "VHT80", "VHT160"), opts5.map { it.value })
    }
}
