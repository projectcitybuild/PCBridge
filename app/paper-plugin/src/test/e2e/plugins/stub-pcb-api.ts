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
  // No bans, and no PCB data for the player.
  'POST /v3/server/connection/authorize': { bans: null, player: null },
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
  'POST /v3/server/stats': {},
  'POST /v3/server/stats/kills': {},
  'POST /v3/server/stats/world-times': {},
  'POST /v3/server/alerts': {},
  'POST /v3/server/audit/command/op': {},
  'POST /v3/server/audit/command-executions': {},
  'POST /v3/server/audit/item-content': {},
};

function respond(request: IncomingMessage, response: ServerResponse) {
  const path = new URL(request.url ?? '/', `http://${host}:${port}`).pathname;
  const route = `${request.method} ${path}`;
  const body = responses[route];

  request.resume();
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
