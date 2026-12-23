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

In order to facilitate plugin updating without restarting the server,
PCBridge consists of two JAR files:

1. The loader plugin (`pcbridge-<version>.jar`)
2. The engine (`pcbridge-engine-<version>.jar`)

The loader plugin is a small, rarely changing plugin that loads and swaps
the engine. The engine is the main plugin that implements the features.

1. Put the loader JAR in the `plugins` folder of the Paper server
2. Put the engine JAR in the `plugins/PCBridge/engine` folder
3. Start the server one time to make the `config.json` file
4. Put the necessary values in the config file (for example, the API token)
5. Restart the Paper server

#### Caveats

Hot-swapping only works when the command tree of the new engine is the same
as the old engine. If, for example, the next version changes command names
or arguments, you must restart the server to load the new engine instead.

When hot-swapping, run the `/pcbridge hotreload` command from the console 
or in the game.

### Deploying a new version

There are two ways to deploy a new engine. Use a hot reload when you can.

**Hot reload (no restart).** Use this way when the commands did not change.

1. Copy the new engine JAR to `plugins/PCBridge/engine`. You can replace the
   old JAR while the server runs: the loader uses its own copy of each JAR.
   If there is more than one JAR in the folder, the loader uses the newest file.
2. Run `/pcbridge hotreload` (permission `pcbridge.engine.hotreload`) from the
   console or in the game.

The loader compares the command tree of the new engine with the command tree
that the server has. The command tree is the names and argument types of the
commands, their descriptions, and which commands run and give suggestions.
Changes to command code, permission checks, messages and suggestions do not
change the command tree. If the command tree is different, the loader does not
swap the engine. The old engine continues to run, and the loader shows the
differences. Use a restart for that engine.

If the new engine does not start, the loader starts the old engine again.
This is not possible if the new engine made a database change that the old
engine cannot use. The release notes must identify such a version. For that
version, stop the server, make a backup of `plugins/PCBridge/outbox.db` and the
`outbox.db-wal` file if it exists, and then start the server with the new engine.

During a hot reload, players stay connected:

- The old engine does not end the PCB sessions of the players, and Discord does
  not get the "server stopped" and "server started" messages.
- The old engine gives the player sessions (account, roles, badges, elevation,
  connection time and AFK time) to the new engine. The new engine does not
  call the PCB API for these players.
- If the new engine cannot read the sessions (for example, the session format
  changed), it authorizes each online player again, as when the player
  connects. A player who is not allowed to connect is kicked.
- A player who leaves during the swap has their session ended by the new
  engine.
- While no engine runs, the loader refuses new connections. The player can
  connect again after the swap.
- The old engine gives this data in memory to the new engine:
  - Teleport requests. They expire at the same time as before.
  - Command cooldowns, with the time that remains.
  - World border fill previews, and fills that run. A fill continues from the
    last chunk that it checked, and its owner gets a message.
- The new engine starts again, for each online player, the work that usually
  starts when a player joins: the end of an OP elevation, and the count of the
  time in each world.
- Other data in memory is lost, for example the Discord message that the chat
  relay edits.

**Restart.** Use this way when the commands changed, or when the loader JAR
changed.

1. Copy the new JAR files to the server
2. Restart the server

A hot reload keeps some memory of each old engine until the server restarts.
Restart the server from time to time, for example at a scheduled maintenance
time.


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

To make the loader and engine JAR files
```
./gradlew shadowJar
```

The loader JAR is in `app/paper-plugin/build/release`, and the engine JAR is in
`app/engine/build/release`. If you set `BUILD_OUTPUT_DIR` in `.env` to a
`plugins` folder, the loader JAR goes to that folder and the engine JAR goes to
`PCBridge/engine` in that folder.

The loader (`app/paper-plugin`) contains only the engine API (`app/engine-api`),
the Kotlin, coroutine and MCCoroutine libraries, and the code that loads and
swaps engines. Do not add PCBridge modules to the loader: the engine class
loader asks the loader class loader first, thus a module in the loader would
replace the module in each new engine. Put new code in the engine
(`app/engine`) or in the modules that it uses.

#### State in memory and hot reloads

A hot reload replaces the engine, but the players stay connected. If a feature
keeps state in memory that players can see, keep it through a hot reload:

- Implement `EngineStateHandover` (in `runtime`) and bind it in the Koin
  module of the feature. The old engine calls `exportState` when it starts to
  stop. The new engine calls `restoreState` before its listeners become active.
  Put a version in `handoverKey`, for example `teleportation.requests.v1`.
  Change the version when the new format cannot read the old format: the new
  engine then ignores the old state.
- If a feature does setup in a `PlayerJoinEvent` listener, also implement
  `OnlinePlayerResumeAction` and bind it. The new engine runs it for each
  online player after a hot reload. Do not send join messages from it.

You do not have to hand over caches that the feature can load again from the
API or from a file.

Player sessions have their own format, `SessionHandoverDocument`. When you
change it, increment `CURRENT_VERSION` and add an upgrade from the version
before, as in `SessionHandoverUpgrade.kt`. Without an upgrade, the new engine
authorizes all online players again and kicks them if the PCB API does not
respond.

#### Work in the background

If a feature has work that runs while the engine runs, for example a server or a
repeating job, implement `BackgroundService` (in `runtime`) and bind it in the
Koin module of the feature. The engine starts and stops it. Also add it to
`BackgroundServiceRegistrationTest`, which finds services that are not bound.

#### Webhooks from PCB

If a feature receives a webhook, implement `WebhookRoute` (in
`platform/web-server`) and bind it in the Koin module of the feature. The web
server does the authentication. To receive the event, listen to
`WebhookReceivedEvent`. Also add the path to `WebhookRegistrationTest`.

#### Database changes

The engine opens and migrates `outbox.db` when it starts, after the old engine
stops. Do not open the database in a constructor or in a Koin definition: the
loader makes the services of a new engine while the old engine runs.

When you change the schema, increment `SCHEMA_VERSION` in `SqliteDatabaseSchema`.
If older engines cannot use the new schema, also set
`MIN_COMPATIBLE_SCHEMA_VERSION` to the new version. Older engines then refuse
the database, and a hot reload cannot go back to them. Engines that do not have
`MIN_COMPATIBLE_SCHEMA_VERSION` refuse all newer schemas.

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

To test a change without a restart, copy the new engine to the development
server, then run `/pcbridge hotreload`:

```
./gradlew :app:paper-plugin:deployEngineToRunServer
```

### End-to-end tests

Install the Node.js version configured in `.mise.toml` with mise, then run the Plugwright
tests. Plugwright starts an isolated Paper server and connects real, offline player bots.

```
mise install
mise exec -- ./gradlew :app:paper-plugin:plugwrightTest
```

The tests do not use the PCB API. The `stub-pcb-api` plugin in
`app/paper-plugin/src/test/e2e/plugins` answers the requests of the server. If a test
needs a different endpoint, add its response there.

The server workspace, generated tests, and Node dependencies live under
`app/paper-plugin/src/test/e2e`.