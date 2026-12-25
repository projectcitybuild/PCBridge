import { definePlugin } from '@plugwright/runner';
import { createServer } from 'node:http';
import type { IncomingMessage, Server, ServerResponse } from 'node:http';

// Keep this address the same as `base_url` in app/paper-plugin/build.gradle.kts.
const host = '127.0.0.1';
const port = 18080;

/**
 * The responses that the plugin needs for the tests. The plugin refuses all
 * connections when it cannot get an authorization from the PCB API, thus the
 * tests need an API that always answers.
 *
 * An empty object is sufficient for a request whose response the plugin
 * does not read.
 */
const responses: Record<string, unknown> = {
  'POST /v3/server/connection/start': {},
  'POST /v3/server/connection/end': {},
  'POST /v3/server/players/online': {},
  // The plugin uses its default for each value that is not here.
  'GET /v3/server/config': {
    id: 1,
    version: 1,
    config: {},
    created_at: null,
    updated_at: null,
    deleted_at: null,
  },
  'GET /v3/server/cosmetics': {
    cosmetics: [{ id: 'pet.cat', name: 'Kitten', schema_version: 1, settings: { mob: 'cat' } }],
  },
  'POST /v3/server/stats': {},
  'POST /v3/server/stats/kills': {},
  'POST /v3/server/stats/world-times': {},
  'POST /v3/server/alerts': {},
  'POST /v3/server/audit/command/op': {},
  'POST /v3/server/audit/command-executions': {},
  'POST /v3/server/audit/item-content': {},
};

// The API keeps the teleport mode of each player, thus the mode must be the
// same when the player connects again.
const teleportModes = new Map<string, string>();

// The API keeps the speeds of each player.
const speeds = new Map<string, { fly_speed: number; walk_speed: number }>();
const speedsOf = (uuid: string) => speeds.get(uuid) ?? { fly_speed: 1, walk_speed: 1 };

// The cosmetics that each player owns and wears. Only the tests change them.
const cosmetics = new Map<string, string[]>();

type Teleport = { id: string; player_uuid: string; teleported_at: string };

// The newest teleport is first.
const teleports: Teleport[] = [];

// The API sends more fields, but the plugin does not read them.
function authorize(uuid: string) {
  const worn = cosmetics.get(uuid) ?? [];
  return {
    bans: null,
    player: {
      player: {
        id: 1,
        uuid,
        last_seen_at: '2026-01-01T00:00:00.000000Z',
        teleport_mode: teleportModes.get(uuid) ?? 'request',
        connection_flagged: false,
      },
      roles: [],
      badges: [],
      trophies: [],
      milestones: [],
      permission_groups: [],
      permission_nodes: [],
      cosmetics: worn.map(id => ({ id, expires_at: null })),
      loadout: { cosmetic_ids: worn, changed_at: '2026-01-01T00:00:00.000Z' },
    },
  };
}

// The server starts before this API, thus it did not get the cosmetics. This
// event tells it to get them now, and not after a minute.
let events = [{ id: 1, type: 'cosmetics_changed', key: null, mail: null }];

function responseTo(route: string, requestBody: string): unknown {
  if (route === 'POST /v3/server/connection/authorize' || route === 'POST /v3/server/players/state') {
    return authorize(JSON.parse(requestBody).uuid);
  }
  if (route === 'POST /v3/server/events/poll') {
    const acknowledged: number[] = JSON.parse(requestBody).acknowledged_ids;
    events = events.filter(event => !acknowledged.includes(event.id));
    return { events };
  }
  // This is not in the PCB API. See `wearCosmetics` in the test helpers.
  const wearer = route.match(/^PUT \/test\/cosmetics\/([^/]+)$/)?.[1];
  if (wearer) {
    cosmetics.set(wearer, JSON.parse(requestBody));
    return {};
  }
  const updatedPlayer = route.match(/^PATCH \/v3\/players\/([^/]+)$/)?.[1];
  if (updatedPlayer) {
    const { teleport_mode, ...changedSpeeds } = JSON.parse(requestBody);
    if (teleport_mode) teleportModes.set(updatedPlayer, teleport_mode);
    speeds.set(updatedPlayer, { ...speedsOf(updatedPlayer), ...changedSpeeds });
    return {};
  }
  const shownPlayer = route.match(/^GET \/v3\/players\/([^/]+)$/)?.[1];
  if (shownPlayer) {
    return { id: 1, uuid: shownPlayer, ...speedsOf(shownPlayer) };
  }
  if (route === 'POST /v3/server/teleports') {
    teleports.unshift(...JSON.parse(requestBody).teleports);
    return {};
  }
  const history = route.match(/^GET \/v3\/players\/([^/]+)\/teleports(?:\/([^/]+))?$/);
  if (history) {
    const [, player, id] = history;
    const data = teleports.filter(teleport => teleport.player_uuid === player);
    if (id) return data.find(teleport => teleport.id === id);
    return { data, links: [], current_page: 1, last_page: 1, per_page: 25, to: data.length, total: data.length };
  }
  return responses[route];
}

async function respond(request: IncomingMessage, response: ServerResponse) {
  const path = new URL(request.url ?? '/', `http://${host}:${port}`).pathname;
  const route = `${request.method} ${path}`;
  const chunks: Buffer[] = [];
  for await (const chunk of request) chunks.push(chunk as Buffer);
  const body = responseTo(route, Buffer.concat(chunks).toString());

  response.setHeader('Content-Type', 'application/json');
  if (body === undefined) {
    console.warn(`[stub-pcb-api] No response for ${route}`);
    response.statusCode = 404;
    response.end(JSON.stringify({ message: `The stub API has no response for ${route}` }));
    return;
  }
  response.end(JSON.stringify(body));
}

let api: Server | undefined;

export default definePlugin({
  name: 'stub-pcb-api',

  // Runs after the Minecraft server starts, and before the first player joins.
  async setup() {
    const server = createServer(respond);
    await new Promise<void>((resolve, reject) => {
      server.once('error', reject);
      server.listen(port, host, resolve);
    });
    api = server;
  },

  async teardown() {
    api?.closeAllConnections();
    api?.close();
    api = undefined;
  },
});
