<div align="center">

# 🏁 Monitor Hondash

**Real-time telemetry from your Honda's ECU, right on your phone.**

Plug in the scanner, start the car and watch RPM, coolant temperature, air-fuel ratio, VTEC and trouble codes live,
with charts, alerts and a report for every drive.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Version](https://img.shields.io/badge/version-1.1.0-E84040)
![ECUs](https://img.shields.io/badge/ECU-Honda%20OBD1%20%2F%20OBD2A%2092--01-1f2937)

<img src="docs/screenshots/banner.png" alt="Monitor Hondash screens" width="100%">

[**⬇️ Download the APK**](../../releases/latest) · [Features](#-features) · [Screenshots](#-screenshots) · [Building](#%EF%B8%8F-building)

</div>

> The app's interface is in Brazilian Portuguese.

---

## ✨ Features

| | |
|---|---|
| 🎛️ **Live dashboard** | Speedometer and tachometer with a shift light, VTEC, check engine (MIL), brake and A/C indicators, plus cards for coolant and intake air temperature, throttle, manifold pressure, air-fuel ratio (AFR), O2 sensor, battery voltage and ignition advance. |
| 📈 **Real-time charts** | Pick the channels and the time window (30 s, 1 min, 2 min…) and follow each sensor's curve with its min and max. |
| 🔬 **Automatic analysis** | Fuel trims (short and long term), O2 sensor switching, an RPM × MAP load map and other readings that help you understand engine health. |
| 🎥 **Session recording** | Record every drive and see duration, distance, top speed, max RPM, 0–100 km/h time and time spent in VTEC. It can start recording on its own when the car starts. |
| 🚨 **Smart alerts** | Sound, vibration and notifications for overheating, over-revving, lean mixture, low battery and the check engine light. Each alert is saved in the session with its time, worst value and duration. |
| 🩺 **Diagnostics** | Read and clear diagnostic trouble codes (DTCs) with descriptions, see live min/max for every channel and inspect the raw communication log with the scanner. |
| 📄 **PDF and CSV reports** | Export a clean PDF report or the raw data as CSV and share it over WhatsApp, email or Drive. |
| 🔋 **Background monitoring** | Connects automatically when you start the car and keeps monitoring with the app closed. |
| ⚙️ **Customizable** | Units (°C/°F, km/h/mph), shift light RPM, alert thresholds and ECU type. |
| **Parameter alarms** | Create your own alarms on any channel (above/below a limit), with a minimum duration to filter spikes and a critical or warning level. |
| **Shift light** | Progressive LED bar, beep through the car audio and a flashing screen border at the shift point. |
| **Automatic DTC manager** | Reads trouble codes on connect, every few minutes and when the check engine light turns on, keeps a history and notifies new codes. |
| **Polling rate** | Choose how many readings per second the app requests from the ECU and see the real rate. |
| **Calibration** | Gain and offset per sensor, speedometer correction against GPS and a tire size calculator. |
| **Fuel log** | Fill-ups, km/l per tank and overall, cost per km, monthly spending and an ethanol vs. gasoline calculator based on your car's real consumption. |
| **Parking location** | Saves where the car was parked when it is turned off, with walking directions, map and sharing. |
| **Performance tools** | 0-60, 0-100, 60-100 and 80-120 km/h, 402 m, 1000 m and 100-0 braking, with records, plus a trip meter. |
| **Dashboard customization** | Gauge style, main values, which tiles appear and in what order, columns and tile size. |
| **Backup** | Export and import settings, logs and recorded sessions in a single .zip file. |
| **Android Auto** | Simple grid with up to 6 values on the car's display. |

## 🔌 Data sources

| Source | Connection | What it provides |
|---|---|---|
| **Hondash scanner** ([hondash.net](https://hondash.net)) | Bluetooth (SPP) on the 3-pin DLC connector | Native Honda PGM-FI protocol for 1992–2001 OBD1/OBD2A ECUs. Reads and clears trouble codes. |
| **HonDash on a Raspberry Pi** | Wi-Fi (WebSocket `ws://<ip>:5678`) | Data from Hondata K-Pro (v2/v3/v4) and S300 v3 every 100 ms. |
| **OBD-II ELM327** | Bluetooth (SPP) | Mode 01 PIDs, reading (03/07) and clearing (04) trouble codes on OBD-II cars. |
| **Simulator** | None | Realistic data generated on the phone, so you can try the app without a car. |

## 📱 Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/dashboard.png" width="220"><br><b>Dashboard</b></td>
    <td align="center"><img src="docs/screenshots/charts.png" width="220"><br><b>Live charts</b></td>
    <td align="center"><img src="docs/screenshots/analysis.png" width="220"><br><b>Analysis</b></td>
    <td align="center"><img src="docs/screenshots/sessions.png" width="220"><br><b>Sessions</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/session-detail.png" width="220"><br><b>Session detail</b></td>
    <td align="center"><img src="docs/screenshots/diagnostics.png" width="220"><br><b>Diagnostics</b></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="220"><br><b>Settings</b></td>
    <td align="center"><img src="docs/screenshots/tools.png" width="220"><br><b>Tools</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/fuel.png" width="220"><br><b>Fuel log</b></td>
    <td align="center"><img src="docs/screenshots/performance.png" width="220"><br><b>Performance</b></td>
    <td align="center"><img src="docs/screenshots/customize.png" width="220"><br><b>Customize dashboard</b></td>
    <td></td>
  </tr>
</table>

### Landscape mode

The layout adapts when the phone is turned sideways, perfect for a dashboard mount.

<p align="center">
  <img src="docs/screenshots/dashboard-landscape.png" width="49%">
  <img src="docs/screenshots/charts-landscape.png" width="49%">
</p>
<p align="center">
  <img src="docs/screenshots/session-detail-landscape.png" width="49%">
  <img src="docs/screenshots/diagnostics-landscape.png" width="49%">
</p>

## 🚗 Getting started

1. Download and install the APK from the [latest release](../../releases/latest).
2. Pair the scanner in Android's Bluetooth settings (the Hondash shows up as **"OBD"**, PIN **1234**).
3. Open the app, tap the gear icon (**Ajustes**, Settings), choose the data source and tap **Conectar** (Connect).
4. Start the car and follow everything on the **Painel** (Dashboard). To save the drive, tap **Iniciar gravação** (Start recording) on the **Sessões** (Sessions) tab.

> No car nearby? Pick the **Simulador** (Simulator) source and explore every screen.

### Android Auto

The app is installed outside the Play Store, so Android Auto only shows it after enabling unknown sources:

1. In the phone, open the Android Auto settings and tap the version number about 10 times to unlock developer mode.
2. In the menu (three dots), open **Developer settings** and enable **Unknown sources**.
3. Connect the phone to the car: **Monitor Hondash** appears in the app launcher. Pick the grid values in **Ferramentas > Personalizar painel**.

## 🛠️ Building

Requires JDK 17+ and the Android SDK (platform 35, build-tools 35).

```bash
./gradlew testDebugUnitTest      # tests
./gradlew recordPaparazziDebug   # renders the screens into app/src/test/snapshots/images
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # release APK (signed via keystore.properties; falls back to the debug key)
```

To sign a release build, create `keystore.properties` in the project root (it is git-ignored) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

## 🧱 Tech stack

- **Kotlin** and **Jetpack Compose** with Material 3 and a dark theme
- Charts and gauges drawn on Canvas, with no charting library
- Foreground service to keep monitoring with the app closed
- **kotlinx.serialization** for sessions and settings
- **Paparazzi** to render and test the screens
- Honda DLC (K-line, 9600 baud) and ELM327 protocols written from scratch; HonDash WebSocket via **OkHttp**

```
app/src/main/java/com/monitorveicular/hondash/
├── source/    # Hondash DLC, HonDash Wi-Fi, ELM327, simulator and DTC dictionary
├── data/      # telemetry repository, sessions and settings
├── domain/    # alerts, shift light, calibration, fuel, performance, parking and sessions
├── auto/      # Android Auto grid (Car App Library)
├── export/    # PDF and CSV reports
└── ui/        # Compose screens, charts and gauges
```
