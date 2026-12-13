// Registers the /support-ticket slash command with Discord.
//
//   node register-commands.mjs
//
// Env required:
//   DISCORD_APP_ID    = 1555970692812505099   (Nexus_Bot — owns the interactions endpoint)
//   DISCORD_BOT_TOKEN = <bot token>   (rotate if it ever leaked)
//   GUILD_ID          = <optional: register to one guild for instant update>
//
// Guild-scoped commands appear instantly; global commands take up to ~1h.

const APP_ID = process.env.DISCORD_APP_ID;
const BOT_TOKEN = process.env.DISCORD_BOT_TOKEN;
const GUILD_ID = process.env.GUILD_ID || "";

if (!APP_ID || !BOT_TOKEN) {
  console.error("set DISCORD_APP_ID and DISCORD_BOT_TOKEN");
  process.exit(1);
}

const commands = [
  {
    name: "support-ticket",
    description: "เปิดเมนู support (Reset HWID ฯลฯ)",
    type: 1, // CHAT_INPUT
  },
];

const url = GUILD_ID
  ? `https://discord.com/api/v10/applications/${APP_ID}/guilds/${GUILD_ID}/commands`
  : `https://discord.com/api/v10/applications/${APP_ID}/commands`;

const res = await fetch(url, {
  method: "PUT",
  headers: {
    Authorization: `Bot ${BOT_TOKEN}`,
    "Content-Type": "application/json",
  },
  body: JSON.stringify(commands),
});

const text = await res.text();
console.log(res.status, text);
if (!res.ok) process.exit(1);
console.log(GUILD_ID ? "registered (guild — instant)" : "registered (global — up to ~1h)");
