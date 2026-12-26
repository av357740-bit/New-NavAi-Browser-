# Cloudflare Worker Bridge (`navai-browser.av357740.workers.dev`) Fix Checklist

This repository contains the Android & Desktop browser clients only. The deployed Cloudflare Worker source is maintained separately. Based on the 2026-12-26 live diagnostic audit (ChatGPT MCP + Sarvam AI 32-tool report), apply these **6 required Worker-side fixes**:

## Verified Endpoints
- **ChatGPT / MCP endpoint:** `https://navai-browser.av357740.workers.dev/api/mcp`
- **Sarvam AI / Custom REST base URL:** `https://navai-browser.av357740.workers.dev`
- **Device WebSocket endpoint:** `wss://navai-browser.av357740.workers.dev/ws/device`

## Required Server-Side Fixes
1. **Fast-fail offline calls with HTTP `503` (never hang 20s):**
   - If no active device WebSocket is attached (`online === false`), immediately return:
     `HTTP 503 { "ok": false, "online": false, "error": "device_offline", "appState": lastKnownAppState }`
   - Do NOT enqueue requests when the device socket is offline or `appState === "closed"`.
2. **Server-side queue cap & request TTL:**
   - Bound `queuedRequestsWaiting` (e.g., max `10` in-flight requests per device) and expire queued calls after `12s` with `504`.
   - Clear expired requests so reconnecting devices never receive a flood of stale calls.
3. **Accurate `ok` flag on `navai_get_bridge_health`:**
   - Return `ok: Boolean(online && browserAttached)` instead of always returning `ok: true`.
   - Expose separate layers: `bridgeReachable`, `socketState`, `extensionState`, `browserAttached`, `appState` (`foreground` | `minimized` | `closing` | `closed`).
4. **Honest reconnect & drop counters:**
   - Persist `reconnects`, `drops`, and `totalCalls` inside Durable Object storage (not ephemeral in-memory variables that reset on hibernation).
5. **Cloudflare Durable Object WebSocket Hibernation best practices:**
   - Use `ctx.acceptWebSocket(server)` + `ws.serializeAttachment({ deviceId, connSeq, appState })` / `ws.deserializeAttachment()` so Durable Object sleep never loses connected Android devices.
   - Use `ctx.setWebSocketAutoResponse(...)` for automatic `ping`/`pong` handling without waking the Durable Object or disconnecting idle phones.
   - Handle the new `device_state` (`foreground`/`minimized`) and `device_closing` frames emitted by the Android app in PR #42.
6. **Allow read-only device status check with connector tokens:**
   - Either expose a safe `GET /api/v1/browser/status` endpoint accepting the connector bearer token OR return `deviceOnline`, `appState`, and `lastSeenMs` inside `navai_get_bridge_health` so clients do not hit `401 Unauthorized device management call` on `/api/device/ping`.

## User Reconnect Steps (when offline)
1. Open **NavAI Browser** on the phone (minimizing is OK; do NOT swipe it closed from Recents).
2. Confirm **Settings → AI Automation** shows `Bridge: Connected` (green dot).
3. If a token was ever pasted publicly or shows `401/403`, tap **Rotate token** (refresh icon) and paste the new token into ChatGPT / Sarvam AI.
