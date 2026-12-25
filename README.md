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

### Making a release

Run the **Release** workflow from the Actions tab on GitHub, or with the GitHub CLI:

```
gh workflow run release.yml                    # Hot swap
gh workflow run release.yml -f hot_swap=false  # No hot swap
```

The workflow does these steps:

1. It builds the two JAR files.
2. It makes a tag and a GitHub release, and attaches the JAR files. The version
   is `YYYY.MM.DD+BUILD.gitsha`, for example `2026.01.31+57.1a2b3c4d`. The date is
   in UTC, and `BUILD` is the run number of the workflow.
3. It uploads the JAR files to the server through SSH, and deletes the
   `pcbridge-*.jar` files of older versions from the server.

4. If `hot_swap` is on (the default), it runs `/pcbridge hotreload` on the server,
   and reads `logs/latest.log` to make sure that the new engine is active. If
   `hot_swap` is off, the server loads the new version at the next restart.

A hot swap replaces only the engine. A new loader JAR always needs a restart. If the
commands changed, the server refuses the hot swap and the workflow fails: the new
JAR files are then on the server, and a restart loads them.

If the upload or the hot swap fails, "Re-run failed jobs" does only these steps
again, with the same release.

The workflow uses these secrets. Set them in the `production` environment of the
GitHub repository:

| Secret | Value |
| --- | --- |
| `DEPLOY_SSH_HOST` | The host name or IP address of the server |
| `DEPLOY_SSH_PORT` | The SSH port. Optional, the default is 22 |
| `DEPLOY_SSH_USER` | The SSH user. It must have a shell and write access to the `plugins` folder |
| `DEPLOY_SSH_KEY` | The private key of the user, without a passphrase |
| `DEPLOY_SSH_KNOWN_HOSTS` | The host key of the server, from `ssh-keyscan -p <port> <host>`. Make sure that the key is correct |
| `DEPLOY_PLUGINS_DIR` | The absolute path of the `plugins` folder on the server |
| `DEPLOY_HOT_SWAP_COMMAND` | The shell command that sends `pcbridge hotreload` to the server console. For example, for a server in tmux: `tmux send-keys -t minecraft 'pcbridge hotreload' Enter`. Necessary only for a hot swap |

### Deploying a new version

The release workflow copies the JAR files to the server. Do the copy steps below
only if you do not use the workflow.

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

If the new engine does not start, the loader starts the old engine again. The old
engine then uses the last known remote configuration, and gets the configuration
from PCB when it is active.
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
  connects. A player who is not allowed to connect is kicked. If PCB is slow,
  this continues after the new engine is active.
- A player who leaves during the swap has their session ended by the new
  engine.
- A player who logs in when the swap starts keeps their session. If the session
  is missing when the player joins, the new engine authorizes the player again.
  Then it restores the OP elevation, and the watchdog checks for a flagged
  connection.
- A player who joins during the swap gets the unread mail message, and the
  watchdog checks the player, when the new engine is active. The other join
  messages are not sent.
- The old engine waits a maximum of 2 seconds for commands and listeners that are
  in progress. If a command does not complete in that time, its sender gets a
  message, because the result of the command is not known.
- While no engine runs, the loader refuses new connections and commands. The
  player can try again after the swap.
- The old engine gives this data in memory to the new engine:
  - Teleport requests. They expire at the same time as before.
  - Command cooldowns, with the time that remains.
  - World border fill previews, and fills that run. A fill continues from the
    last chunk that it checked, and its owner gets a message.
- The new engine starts again, for each online player, the work that usually
  starts when a player joins: the end of an OP elevation, and the count of the
  time in each world.
- PCB keeps the events for this server during the swap. The new engine gets them
  when it starts. Thus a player who PCB banned in that time is kicked.
- The Votifier port stays open during the swap. A vote that arrives in that time
  waits until the new engine accepts it.
- The new engine connects to Discord in the background. Text for Discord is sent
  when the connection is ready. If a hot reload stops an engine before that, the
  next engine sends the text.
- Other data in memory is lost, for example the Discord message that the chat
  relay edits.

The result of a hot reload shows the time during which no engine was active.

The old engine stays in memory until the next full garbage collection. If that
does not remove an earlier engine, the result of the next hot reload shows the
number of these engines. If this number increases with each hot reload, there is a
memory leak: restart the server when possible.

**Restart.** Use this way when the commands changed, or when the loader JAR
changed.

1. Copy the new JAR files to the server
2. Restart the server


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
- If a feature does work in a `PlayerJoinEvent` listener that must not be lost,
  for example a security check, also implement `MissedJoinAction` and bind it.
  The new engine runs it only for the players who joined while no engine was
  active. Also add it to `MissedJoinActionRegistrationTest`.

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

Do not start work in a listener for `PluginEnableEvent`: this event does not
occur in a hot reload. Use it only for work that must occur only when the server
starts.

#### Cosmetics

Players buy cosmetics in PCB. PCB defines how each cosmetic looks, and which
cosmetics a player owns. PCBridge has the code that shows them. An ID is, for
example, `trail.flame`. The first part is the slot, and a player can wear one
cosmetic in each slot.

All the code is in `features/cosmetics`:

| Package | Contents |
| --- | --- |
| `catalogue` | Gets the cosmetics from PCB and reads their settings |
| `loadout` | What players own and wear, and `/loadout` |
| `effects/text` | Name colors, tab list names, chat icons and their colors, join and leave messages |
| `effects/particles` | Trails, arrow effects, auras and teleport effects |
| `effects/wearables` | Hats |
| `effects/pets` | Pets, which rest when their owner rests, and which players can stroke with a right click |
| `photomode` | `/photo` |
| `moments` | `/moment`, which staff use to start an event for all players |
| `entities`, `sessions`, `settings`, `ticking`, `visibility` | The systems that the effects use |

Players need these permissions. A player without `pcbridge.loadout` cannot put
on a cosmetic, but a cosmetic that they wear already stays visible.

| Permission | Command |
| --- | --- |
| `pcbridge.loadout` | `/loadout` |
| `pcbridge.photo` | `/photo` |
| `pcbridge.moment.manage` | `/moment`, for staff |

The server gets the cosmetics when it starts, when PCB sends the
`cosmetics_changed` event, and every 15 minutes. It saves them in
`cache/cosmetics.json` for when PCB is not available, and tries again each minute
until PCB answers. If this version cannot show
a cosmetic, it writes a warning and ignores only that cosmetic.

To add a cosmetic to a slot, add it in PCB. No change is necessary here.

To add a slot, or a setting to a slot:

- Make a `CosmeticSlot`, for example in `ParticleSlots`, and add it to `all`. It
  must refuse each value that can cause lag or an error.
- Release this change before you add the slot or the setting to `CosmeticSlot` in
  pcb-web.
- For an effect that moves, implement `CosmeticTickHandler` and bind it. Do not
  start a timer. The handler gets the server load and the players who can see
  each player.
- Send effects only to the viewers in `FramePlayer.viewers` or from
  `CosmeticAudience`. If not, an effect can show where a vanished player is.
- Make entities only with `CosmeticEntities` or `CosmeticFollowers`. They remove
  the entities in a hot reload, and `CosmeticEntityListener` makes sure that
  players cannot get items from them.

Players can also buy permissions. `features/perks` gives them to the player.

#### Events from PCB

PCB does not connect to the server. `ServerEventPoller` (in `runtime`) asks PCB
every 5 seconds for new events. PCB keeps an event until the server acknowledges
it, thus events are not lost in a hot reload, a restart or an outage. During an
outage of PCB, the time between requests increases to 60 seconds.

Most events tell only that something changed. The handler then gets the current
data from PCB. If the same thing changed more than once, the handler runs once.

| Event | Handler |
| --- | --- |
| `player_changed` | Gets the data of the player again, and kicks them if they are banned |
| `config_changed` | Gets the remote configuration |
| `cosmetics_changed` | Gets the cosmetics |
| `mail_received` | Tells the recipients who are online |

To handle a new type of event:

- Add the type to `ServerEventType` in pcb-web, and update the PCB specification
  in this repository.
- Implement `ServerEventHandler` and bind it in the Koin module of the feature.
  The handler can run twice for one event, thus it must be safe to repeat.
- Add the handler to `ServerEventHandlerRegistrationTest`.

If the handler throws an exception, the engine tries again every 5 seconds. After
20 attempts, it reports the error and removes the event. An older version of
PCBridge ignores a type that it does not know.

If a feature must act when the data of an online player changes, implement
`PlayerDataRefreshAction` and bind it.

PCB identifies the server by its API token. Each server must have its own token
for its own server record. If two servers share a token, each gets only a part
of the events.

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