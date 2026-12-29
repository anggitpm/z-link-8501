# Z-Link 8501

Native Android application (Kotlin, Jetpack Compose, Material 3) for monitoring and managing the **ZTE MC8501 5G** modem (MyRepublic Air firmware) directly over local Wi-Fi — no cloud server required.

## Features

- **Dashboard (Minimalist 4-Card Layout):** Live connection status, 5G/4G network info, real-time download/upload speed, traffic usage, IPv4/IPv6, DNS, latency, connected device count, and Wi-Fi status.
- **Signal Monitoring:** Real-time RSRP, RSRQ, SINR, and RSSI with quality ratings (`Bagus` / `Cukup` / `Buruk`), 5G NR cell details (Band, Bandwidth, PCI, Cell ID, NR-ARFCN), live `1.1.1.1` ping log, and Vico historical charts backed by Room (1h / 24h / 7d).
- **Connected Devices:** List of wireless/LAN devices with IP, MAC, hostname, interface type, and connection duration.
- **Tools & Diagnostics:** Speed test (Cloudflare edge), 6-point diagnostic center, and modem controls (restart, reconnect cellular, Wi-Fi toggle) with confirmation dialogs.
- **Wi-Fi Management:** Configure 2.4 GHz & 5 GHz SSID, password (show/hide), enable/disable, hidden SSID, channel (Auto/Manual), bandwidth, Wi-Fi mode, and transmit power using the modem's native encrypted `ubus` API.
- **Premium Liquid Glass Navigation:** Floating bottom navigation bar with dynamic frosted backdrop blur (Haze) and elastic sliding active bubble.
- **Settings & Security:** Configurable polling interval (`2s` / `5s` / `10s` / `30s`), Light / Dark / System theme, Android Keystore-backed session storage, and no plaintext password storage.

## Tech Stack

- **Language:** Kotlin `2.3.20`
- **UI:** Jetpack Compose (BOM `2026.03.01`), Material 3, Haze `1.7.2`, Vico Charts `3.0.3`
- **Architecture:** MVVM + Repository pattern + Navigation 3
- **Networking:** OkHttp `4.12.0` + `kotlinx.serialization` (OpenWrt `ubus` JSON-RPC 2.0)
- **Persistence:** Room `2.8.5` (KSP)
- **Build:** AGP `9.0.1`, Gradle `9.1.0`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

### Signed Release Build

Configure release signing via a local `keystore.properties` file (ignored by Git) or environment variables:

- `MYAIR_KEYSTORE_PATH` (defaults to `~/.android/myair-release.jks`)
- `MYAIR_KEYSTORE_PASS`
- `MYAIR_KEY_ALIAS`
- `MYAIR_KEY_PASS`

Then run:

```bash
./gradlew assembleRelease
```

## Credits

Developed by **apndev**
