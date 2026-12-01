<div align="center">
<img src="logo.jpg" alt="PCBridge" width="500">

![GitHub](https://img.shields.io/github/license/projectcitybuild/pcbridge)
[![Join us on Discord](https://img.shields.io/discord/161649330799902720.svg?label=&logo=discord&logoColor=ffffff&color=7389D8&labelColor=6A7EC2)](https://discord.gg/pcb)

Paper plugin to bridge [Project City Build](https://projectcitybuild.com) and its Minecraft server
</div>

<hr />

## Usage

### Prerequisites
* [LuckPerms](https://www.spigotmc.org/resources/luckperms-an-advanced-permissions-plugin.28140/) installed on the Minecraft server

### How to Install

1. Place the JAR file inside the `plugins` folder of the Spigot server
2. Run the server at least once to generate the `config.json` file
3. Update the generated config file with the required values (eg. API token)
4. Restart the Spigot server


### Native Discord relay

PCBridge can use a Discord bot to forward Minecraft chat, player join and leave
events, and server logs. Set the bot token and channel IDs in
`plugins/PCBridge/config.json`.

```json
{
  "discord": {
    "bot_token": "YOUR_BOT_TOKEN",
    "channels": {
      "chat": "000000000000000000",
      "console": "000000000000000000"
    },
    "console": {
      "refresh_rate_seconds": 1.5,
      "levels": ["info", "warn", "error"]
    }
  }
}
```

Give the bot `View Channels`, `Send Messages`, and `Embed Links` permissions
in the configured channels. Do not grant `Administrator` or `Manage
Messages`.

Discord mentions in forwarded player chat are suppressed.

### Vote Receiver

The Votifier-compatible listener is disabled by default. To enable it, add or update
the `votifier` section in `plugins/PCBridge/config.json`:

```json
{
  "votifier": {
    "enabled": true,
    "host": "0.0.0.0",
    "port": 8192,
    "token": "REPLACE_WITH_A_RANDOM_SECRET"
  }
}
```

Set `token` to a strong secret and use the same value in the voting site's Votifier
v2 settings. Open the configured port in the server firewall.

On startup, the plugin creates `plugins/PCBridge/votifier/public.key` and
`private.key`. Give voting sites the Base64 contents of `public.key` for Votifier
v1. Votifier v2 uses the configured shared token and a per-connection challenge; 
it does not use the RSA public key. 

## Development

### Build JAR

To generate the shaded JAR file
```
./gradlew shadowJar
```

### Generate API models

Builds generate PCB API models from the checked-in OpenAPI snapshot at
`core/pcbridge-api/src/main/openapi/v3.json`. They do not download the schema.
To update the snapshot from production, run:

```
./gradlew :core:pcbridge-api:downloadPcbOpenApi
```

For local development (while running the pcb-web repository locally), set the API
base URL when updating the snapshot:

```
PCB_API_BASE_URL=http://api.localhost ./gradlew :core:pcbridge-api:downloadPcbOpenApi
```

The next build regenerates the Kotlin models from the updated snapshot.

### Testing

To boot up the development Minecraft server

```
./gradlew runServer
```

Then connect to `localhost` in Minecraft

### End-to-end tests

Install the Node.js version configured in `.mise.toml` with mise, then run the Plugwright
tests. Plugwright starts an isolated Paper server and connects real, offline player bots.

```
mise install
mise exec -- ./gradlew :app:paper-plugin:plugwrightTest
```

The server workspace, generated tests, and Node dependencies live under
`app/paper-plugin/src/test/e2e`.