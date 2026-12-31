#!/usr/bin/env python3
"""DroidPilot MCP Server — Zero-dependency Android/HarmonyOS ADB controller with live visual overlay."""
import json, os, re, shlex, subprocess, sys, threading, time
import urllib.request
import xml.etree.ElementTree as ET

OVERLAY_URL = os.environ.get("DROID_PILOT_OVERLAY_URL", "http://127.0.0.1:8765").rstrip("/")
OVERLAY_ENABLED = os.environ.get("DROID_PILOT_OVERLAY", "1") != "0"

KEYCODES = {
    "home": "3", "back": "4", "power": "26", "volume_up": "24",
    "volume_down": "25", "enter": "66", "backspace": "67",
    "tab": "61", "recents": "187", "escape": "111", "menu": "82",
}

def overlay_post(path, payload=None, async_call=True):
    if not OVERLAY_ENABLED:
        return
    def _send():
        try:
            data = json.dumps(payload or {}).encode("utf-8")
            req = urllib.request.Request(
                f"{OVERLAY_URL}{path}", data=data,
                headers={"Content-Type": "application/json"}, method="POST"
            )
            urllib.request.urlopen(req, timeout=0.35).read()
        except Exception:
            pass
    if async_call:
        threading.Thread(target=_send, daemon=True).start()
    else:
        _send()

def get_serial():
    forced = os.environ.get("DROID_PILOT_SERIAL", "").strip()
    if forced:
        return forced
    r = subprocess.run(["adb", "devices"], capture_output=True, text=True, timeout=10)
    devs = [l.split()[0] for l in r.stdout.splitlines()[1:] if len(l.split()) >= 2 and l.split()[1] == "device"]
    if "127.0.0.1:5555" in devs:
        return "127.0.0.1:5555"
    if devs:
        return devs[0]
    subprocess.run(["adb", "connect", "127.0.0.1:5555"], capture_output=True, text=True, timeout=10)
    return "127.0.0.1:5555"

def adb(*args, binary=False, timeout=20):
    cmd = ["adb", "-s", get_serial(), *args]
    r = subprocess.run(cmd, capture_output=True, text=not binary, timeout=timeout)
    if r.returncode != 0:
        err = r.stderr.decode(errors="ignore") if binary else r.stderr
        raise RuntimeError(err.strip() or f"adb exited {r.returncode}")
    return r.stdout

def get_ui_tree():
    adb("shell", "uiautomator", "dump", "/data/local/tmp/ui.xml")
    xml_str = adb("exec-out", "cat", "/data/local/tmp/ui.xml")
    root = ET.fromstring(xml_str)
    items = []
    for n in root.iter("node"):
        text = n.attrib.get("text", "").strip()
        desc = n.attrib.get("content-desc", "").strip()
        rid = n.attrib.get("resource-id", "").split("/")[-1]
        clickable = n.attrib.get("clickable") == "true"
        scrollable = n.attrib.get("scrollable") == "true"
        editable = "EditText" in n.attrib.get("class", "")
        if not (text or desc or clickable or editable):
            continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.attrib.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
        flags = [f for f, ok in [("click", clickable), ("scroll", scrollable), ("edit", editable)] if ok]
        parts = [f"[{cx},{cy}]"]
        if text: parts.append(f'text="{text}"')
        if desc: parts.append(f'desc="{desc}"')
        if rid: parts.append(f"id={rid}")
        if flags: parts.append(f"({','.join(flags)})")
        items.append(" ".join(parts))
    return "\n".join(items[:150]) or "(No UI elements found)"

TOOLS = [
    {"name": "screen_info", "description": "Get device screen size and current foreground app/window",
     "inputSchema": {"type": "object", "properties": {}}},
    {"name": "get_ui_tree", "description": "Dump current screen UI elements with tap coordinates [x,y], text, description, and resource-id",
     "inputSchema": {"type": "object", "properties": {}}},
    {"name": "tap", "description": "Tap screen at coordinates (x, y) with animated cursor & ripple",
     "inputSchema": {"type": "object", "properties": {"x": {"type": "integer"}, "y": {"type": "integer"}, "label": {"type": "string"}}, "required": ["x", "y"]}},
    {"name": "swipe", "description": "Swipe from (x1,y1) to (x2,y2) with live cursor trail",
     "inputSchema": {"type": "object", "properties": {"x1": {"type": "integer"}, "y1": {"type": "integer"}, "x2": {"type": "integer"}, "y2": {"type": "integer"}, "duration_ms": {"type": "integer", "default": 320}, "label": {"type": "string"}}, "required": ["x1", "y1", "x2", "y2"]}},
    {"name": "type_text", "description": "Type text into the currently focused input field",
     "inputSchema": {"type": "object", "properties": {"text": {"type": "string"}, "press_enter": {"type": "boolean", "default": False}}, "required": ["text"]}},
    {"name": "press_key", "description": "Press a key: home, back, recents, enter, backspace, volume_up, volume_down, power, or keycode",
     "inputSchema": {"type": "object", "properties": {"key": {"type": "string"}}, "required": ["key"]}},
    {"name": "list_apps", "description": "List installed apps (optional keyword filter)",
     "inputSchema": {"type": "object", "properties": {"filter": {"type": "string", "default": ""}}}},
    {"name": "launch_app", "description": "Launch an app by package name",
     "inputSchema": {"type": "object", "properties": {"package": {"type": "string"}}, "required": ["package"]}},
    {"name": "open_url", "description": "Open a URL or deep link on the device",
     "inputSchema": {"type": "object", "properties": {"url": {"type": "string"}}, "required": ["url"]}},
    {"name": "take_screenshot", "description": "Capture screenshot to /tmp/droidpilot_screen.png",
     "inputSchema": {"type": "object", "properties": {"path": {"type": "string", "default": "/tmp/droidpilot_screen.png"}}}},
    {"name": "adb_shell", "description": "Run a raw adb shell command on the device",
     "inputSchema": {"type": "object", "properties": {"command": {"type": "string"}}, "required": ["command"]}},
    {"name": "overlay_hide", "description": "Fade out the DroidPilot screen glow and cursor overlay",
     "inputSchema": {"type": "object", "properties": {}}},
]

def run_tool(name, args):
    if name == "overlay_hide":
        overlay_post("/hide", async_call=False)
        return "Overlay hidden"
    if name == "screen_info":
        overlay_post("/glow", {"label": "Inspecting screen..."})
        size = adb("shell", "wm", "size").strip()
        focus = adb("shell", "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").strip()
        return f"{size}\n{focus}"
    if name == "get_ui_tree":
        overlay_post("/glow", {"label": "Reading UI..."})
        return get_ui_tree()
    if name == "tap":
        x, y = int(args["x"]), int(args["y"])
        overlay_post("/tap", {"x": x, "y": y, "label": args.get("label") or f"Tap ({x}, {y})"}, async_call=False)
        time.sleep(0.16)
        adb("shell", "input", "tap", str(x), str(y))
        return f"Tapped ({x}, {y})"
    if name == "swipe":
        x1, y1, x2, y2 = int(args["x1"]), int(args["y1"]), int(args["x2"]), int(args["y2"])
        d = int(args.get("duration_ms", 320))
        overlay_post("/swipe", {"x1": x1, "y1": y1, "x2": x2, "y2": y2, "duration_ms": d, "label": args.get("label") or "Swiping..."})
        adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(d))
        return f"Swiped ({x1},{y1}) -> ({x2},{y2})"
    if name == "type_text":
        overlay_post("/glow", {"label": "Typing text..."})
        encoded = args["text"].replace(" ", "%s")
        adb("shell", f"input text {shlex.quote(encoded)}")
        if args.get("press_enter"):
            adb("shell", "input", "keyevent", "66")
        return f"Typed: {args['text']}"
    if name == "press_key":
        overlay_post("/glow", {"label": f"Key: {args['key']}"})
        code = KEYCODES.get(args["key"].lower(), args["key"])
        adb("shell", "input", "keyevent", str(code))
        return f"Pressed key: {args['key']} ({code})"
    if name == "list_apps":
        overlay_post("/glow", {"label": "Listing apps..."})
        flt = args.get("filter", "").lower()
        out = adb("shell", "pm", "list", "packages")
        pkgs = [l.replace("package:", "").strip() for l in out.splitlines() if l.strip()]
        if flt:
            pkgs = [p for p in pkgs if flt in p.lower()]
        return "\n".join(sorted(pkgs)[:100])
    if name == "launch_app":
        pkg = args["package"]
        overlay_post("/glow", {"label": f"Opening {pkg.split('.')[-1]}..."})
        return adb("shell", "monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1").strip()
    if name == "open_url":
        overlay_post("/glow", {"label": "Opening URL..."})
        return adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", shlex.quote(args["url"])).strip()
    if name == "take_screenshot":
        overlay_post("/glow", {"label": "Capturing screen..."})
        path = args.get("path", "/tmp/droidpilot_screen.png")
        data = adb("exec-out", "screencap", "-p", binary=True)
        with open(path, "wb") as f:
            f.write(data)
        return f"Saved screenshot to {path} ({len(data)} bytes)"
    if name == "adb_shell":
        overlay_post("/glow", {"label": "Running command..."})
        return adb("shell", args["command"]).strip() or "(ok)"
    raise ValueError(f"Unknown tool: {name}")

def send(obj):
    sys.stdout.write(json.dumps(obj) + "\n")
    sys.stdout.flush()

def main():
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        req = json.loads(line)
        rid = req.get("id")
        method = req.get("method", "")
        params = req.get("params") or {}
        if rid is None:
            continue
        if method == "initialize":
            send({"jsonrpc": "2.0", "id": rid, "result": {
                "protocolVersion": params.get("protocolVersion", "2024-11-05"),
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "droid-pilot", "version": "0.1.0"},
            }})
        elif method == "ping":
            send({"jsonrpc": "2.0", "id": rid, "result": {}})
        elif method == "tools/list":
            send({"jsonrpc": "2.0", "id": rid, "result": {"tools": TOOLS}})
        elif method == "tools/call":
            try:
                out = run_tool(params["name"], params.get("arguments") or {})
                send({"jsonrpc": "2.0", "id": rid, "result": {"content": [{"type": "text", "text": str(out)}], "isError": False}})
            except Exception as e:
                send({"jsonrpc": "2.0", "id": rid, "result": {"content": [{"type": "text", "text": f"Error: {e}"}], "isError": True}})
        else:
            send({"jsonrpc": "2.0", "id": rid, "error": {"code": -32601, "message": f"Method not found: {method}"}})

if __name__ == "__main__":
    main()
