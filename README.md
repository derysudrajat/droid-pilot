# DroidPilot

Open-source Android & Huawei HarmonyOS (AOSP 3.x/4.x) AI Agent Controller MCP server paired with a lightweight live visual feedback overlay app.

When an AI agent taps, swipes, or inspects the screen, **DroidPilot** renders a rotating glowing screen border, smoothly interpolated AI cursor, expanding tap ripples, swipe trail, and floating status pill — with zero third-party UI or Python dependencies.

## Features

- **Zero-dependency Kotlin Android Overlay (`dev.droidpilot.overlay`)**
  - Pure Android SDK `Canvas` views (`minSdk 26`, `compileSdk / targetSdk 35`)
  - 3 built-in glow themes: `GEMINI`, `AURORA`, `EMERALD`
  - Non-blocking `TYPE_APPLICATION_OVERLAY` foreground service (`specialUse`)
  - Built-in local HTTP server on port `8765` (localhost-only by default; optional LAN toggle)
- **Zero-dependency Python MCP Server (`mcp-server/droid_pilot_mcp.py`)**
  - Pure Python 3 stdlib JSON-RPC 2.0 `stdio` MCP server
  - 12 ADB control tools (`screen_info`, `get_ui_tree`, `tap`, `swipe`, `type_text`, `press_key`, `list_apps`, `launch_app`, `open_url`, `take_screenshot`, `adb_shell`, `overlay_hide`)
  - Automatic ADB serial resolution (prioritizes `127.0.0.1:5555` over duplicate `emulator-5554` entries)
  - Non-blocking overlay HTTP pings with silent fallback if the overlay app isn't running

## Repository Structure

```text
droid-pilot/
├── android-app/                  # Kotlin Android overlay app (dev.droidpilot.overlay)
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       └── java/dev/droidpilot/overlay/
│           ├── MainActivity.kt
│           ├── OverlayService.kt
│           └── OverlayView.kt
├── mcp-server/
│   ├── droid_pilot_mcp.py        # Zero-dependency stdio MCP server
│   └── pyproject.toml
├── .github/workflows/release.yml # Auto-build & attach APK on v* tags
├── LICENSE                       # MIT
└── README.md
```

## Quickstart

### 1. Build & Install the Android Overlay App

```bash
cd android-app
./gradlew installDebug
```

Grant the **Draw over other apps** permission in the app UI or via ADB:

```bash
adb shell appops set dev.droidpilot.overlay SYSTEM_ALERT_WINDOW allow
```

Open **DroidPilot**, tap **Start Overlay Service**, and hit **✨ Test Glow & Cursor Demo**.

Verify the HTTP server locally:

```bash
curl http://127.0.0.1:8765/health
```

### 2. Run the MCP Server

#### Option A: PC / Mac Host Mode (USB)

Forward the overlay port from your device:

```bash
adb forward tcp:8765 tcp:8765
```

Register with your MCP client (e.g. Antigravity, Claude, Cursor, Codex):

```json
{
  "mcpServers": {
    "droid-pilot": {
      "command": "python3",
      "args": ["/path/to/droid-pilot/mcp-server/droid_pilot_mcp.py"]
    }
  }
}
```

#### Option B: On-Device Mode (Termux + `proot-distro` Ubuntu)

Push the script to your device:

```bash
adb push mcp-server/droid_pilot_mcp.py /sdcard/Download/
```

Inside Termux Ubuntu:

```bash
cp /sdcard/Download/droid_pilot_mcp.py /root/droid_pilot_mcp.py
chmod +x /root/droid_pilot_mcp.py
agy mcp add droid-pilot python3 /root/droid_pilot_mcp.py
```

Optionally auto-start the overlay service from your Termux launcher after `adb connect 127.0.0.1:5555`:

```bash
adb -s 127.0.0.1:5555 shell am start-foreground-service dev.droidpilot.overlay/.OverlayService >/dev/null 2>&1 &
```

### Environment Variables

| Variable | Default | Description |
| :--- | :--- | :--- |
| `DROID_PILOT_SERIAL` | *(auto)* | Override target ADB device serial (prefers `127.0.0.1:5555` if present) |
| `DROID_PILOT_OVERLAY_URL` | `http://127.0.0.1:8765` | Base URL of the DroidPilot HTTP overlay server |
| `DROID_PILOT_OVERLAY` | `1` | Set to `0` to disable overlay HTTP requests |

## Local HTTP Overlay API

- **Default bind:** `http://127.0.0.1:8765` (toggle *"Allow LAN"* in-app to bind `0.0.0.0:8765`; requires service restart)
- **Formats:** Accepts both `GET` query params and `POST` JSON bodies

| Endpoint | Methods | Parameters / JSON Payload | Defaults & Behavior |
| :--- | :--- | :--- | :--- |
| `/health` | `GET` | *(none)* | Returns `{"ok": true, "app": "DroidPilot", "version": "0.1.0", "width": <px>, "height": <px>, "theme": "<THEME>"}`. |
| `/glow` *(alias `/status`)* | `GET`, `POST` | `active` (bool), `label` / `text` (string), `timeout_ms` (int), `theme` (`GEMINI` \| `AURORA` \| `EMERALD`) | `active=true`, `timeout_ms=5000`. Fades in rotating border glow & status pill, optionally switches theme, resets auto-hide timer. |
| `/tap` | `GET`, `POST` | `x` (float), `y` (float), `label` (string) | `label="Tap (x, y)"`. Animates cursor to `(x, y)` over 160ms, spawns expanding ripple ring, keeps glow active for 5s. |
| `/swipe` | `GET`, `POST` | `x1`, `y1`, `x2`, `y2` (float), `duration_ms` (int), `label` (string) | `duration_ms=320` (clamped `120..2000`), `label="Swiping..."`. Spawns ripple at start point, moves cursor along path with fading gradient trail. |
| `/hide` | `GET`, `POST` | *(none)* | Cancels auto-hide timer and smoothly fades out glow, cursor, and status pill. |

## Compatibility & OEM Quirks

**Supported:** Android 8.0+ (API 26+) and Huawei HarmonyOS 3.x / 4.x (AOSP-based).
**Not supported:** HarmonyOS NEXT / 5+ (non-AOSP). Android Go blocks `SYSTEM_ALERT_WINDOW` (MCP ADB control still works without overlay).

| OEM / OS | Setup Notes |
| :--- | :--- |
| **Samsung / Pixel / Motorola** | Works out of the box with Wireless Debugging. |
| **Huawei (HarmonyOS 3–4)** | Enable *"Allow ADB debugging in charge only mode"* + one-time `adb tcpip 5555` via PC. Disable battery auto-management for DroidPilot & Termux (all 3 toggles ON). |
| **Xiaomi (MIUI / HyperOS)** | Enable *"USB debugging (Security settings)"* so `input tap` is permitted. |
| **Oppo / Realme / OnePlus (ColorOS)** | Enable *"Disable permission monitoring"* in Developer Options. |

## License

[MIT](LICENSE)
