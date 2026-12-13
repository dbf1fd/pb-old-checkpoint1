# PB license server + Discord support-ticket

Cloudflare Worker that serves client activation **and** a Discord support-ticket
panel. The panel has three buttons; only **Reset HWID** is active — the user
types their key and the bound HWID is cleared so they can re-activate on a new
machine. The other two buttons are present but disabled.

## ⚠ Rotate leaked secrets first

The bot token and `PB_ADMIN_KEY` were shared in chat. Before deploying:
- Discord Developer Portal → Bot → **Reset Token**
- Set a new `PB_ADMIN_KEY` (see secrets below)

## Routes

| method | path | purpose |
|---|---|---|
| POST | `/api/v1/activate` | client activation (unchanged contract) |
| POST | `/api/discord/interactions` | Discord slash cmd + buttons + modal |
| POST | `/api/admin/reset-hwid` | admin reset (`X-Admin-Key` / `?k=`) |
| GET  | `/admin` | admin dashboard (`?k=ADMIN_KEY`) |

## KV schema

Records are JSON under `lic:<KEY-UPPERCASED>`:

```json
{ "plan": "vip", "expires_at": 1767225600, "hwid": "",
  "banned": false, "revoked": false, "hwid_reset_at": 0 }
```

> If your existing worker stores keys differently, reconcile `readKey`,
> `writeKey`, and `keyId` in `src/index.js` — the rest keys off those three.

## Deploy

```bash
cd license-server
npm i -g wrangler            # or: npx wrangler ...

# 1. KV namespace (reuse your existing id in wrangler.toml if you have one)
npx wrangler kv namespace create LICENSES
#   -> paste the id into wrangler.toml [[kv_namespaces]].id

# 2. secrets (rotated values)
npx wrangler secret put PB_ADMIN_KEY
npx wrangler secret put DISCORD_BOT_TOKEN
# optional ed25519 token signing (base64 pkcs8):
# npx wrangler secret put SIGNING_KEY_PKCS8

# 3. ship
npx wrangler deploy
```

DISCORD_PUBLIC_KEY is in `wrangler.toml [vars]` (public value, not a secret).

## Register the slash command

```bash
DISCORD_APP_ID=1577773846335987863 \
DISCORD_BOT_TOKEN=<token> \
GUILD_ID=<your server id> \
node register-commands.mjs
```

Guild-scoped = instant. Omit `GUILD_ID` for a global command (~1h to appear).

## Discord portal setup

- **Interactions Endpoint URL**:
  `https://pb-license-server.l41nzxgen1c3.workers.dev/api/discord/interactions`
- Saving that URL makes Discord send a signed PING; the worker verifies it with
  `DISCORD_PUBLIC_KEY` and replies PONG. If it fails, the public key in
  `wrangler.toml` doesn't match the app.

## Flow

1. Staff runs `/support-ticket` → panel with 3 buttons.
2. User clicks **Reset HWID** → modal asks for the license key.
3. Worker looks up the key, clears `hwid`, stamps `hwid_reset_at`.
4. Reply (ephemeral): success + old hwid prefix, or an error
   (not found / banned / revoked / 24h cooldown).

Cooldown: one self-service reset per key per 24h (`RESET_COOLDOWN_SEC` in
`src/index.js`). Admin resets via `/admin` bypass the cooldown.
