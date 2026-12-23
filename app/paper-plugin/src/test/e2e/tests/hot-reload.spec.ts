import { expect, test } from '@plugwright/runner';
import { expectPluginCommandDenied, grantPermission, runPluginCommand } from './helpers/helpers.js';
import { permissionNodes } from './helpers/permission-nodes.generated.js';

// The loader owns this permission, thus it is not in the generated nodes.
const hotReloadPermission = 'pcbridge.engine.hotreload';

test('hot reload needs permission', async ({ player }) => {
  await expectPluginCommandDenied(player, 'pcbridge hotreload');
});

test('hot reload swaps the engine, and engine commands and listeners continue to work', async ({ player, server }) => {
  await grantPermission(server, player.bot.player.uuid, hotReloadPermission);
  await grantPermission(server, player.bot.player.uuid, permissionNodes.maintenance.manage);
  await player.rejoin();

  runPluginCommand(player, 'pcbridge hotreload');
  await expect(player).toHaveReceivedMessage(/Hot reload started/);
  await expect(player).toHaveReceivedMessage(/Hot reload complete\. Engine .+ is now active\./, { timeout: 30000 });

  // A command of the new engine runs.
  runPluginCommand(player, 'maintenance');
  await expect(player).toHaveReceivedMessage(/Maintenance mode is currently (?:ON|OFF)/);

  // The connection listeners of the new engine let the player join again.
  await player.rejoin();
  runPluginCommand(player, 'maintenance');
  await expect(player).toHaveReceivedMessage(/Maintenance mode is currently (?:ON|OFF)/);
});

// An engine that does not release a port, the database or a listener breaks a
// later hot reload, not always the first one.
test('a player stays connected through several hot reloads', async ({ player, server }) => {
  await grantPermission(server, player.bot.player.uuid, hotReloadPermission);
  await grantPermission(server, player.bot.player.uuid, permissionNodes.maintenance.manage);
  await player.rejoin();
  let disconnected = false;
  player.bot.once('end', () => { disconnected = true; });

  for (let reload = 1; reload <= 3; reload++) {
    let since = player.messageBuffer.length;
    runPluginCommand(player, 'pcbridge hotreload');
    await expect(player).toHaveReceivedMessage(/Hot reload complete\. Engine .+ is now active\./, { since, timeout: 30000 });

    since = player.messageBuffer.length;
    runPluginCommand(player, 'maintenance');
    await expect(player).toHaveReceivedMessage(/Maintenance mode is currently (?:ON|OFF)/, { since });
  }

  expect(disconnected).toBe(false);
});

test('hot reload keeps state in memory, such as a world border fill preview', async ({ player, server }) => {
  await grantPermission(server, player.bot.player.uuid, hotReloadPermission);
  await grantPermission(server, player.bot.player.uuid, permissionNodes.worlds.manage);
  await player.rejoin();

  const runAndExpect = async (command: string, message: RegExp, timeout = 15000) => {
    const since = player.messageBuffer.length;
    runPluginCommand(player, command);
    await expect(player).toHaveReceivedMessage(message, { since, timeout });
  };

  try {
    await runAndExpect('worlds border set rectangle 16 16 0 0', /World border set: rectangle/);
    await runAndExpect('worlds border fill', /Fill preview: up to 4 chunks/);

    await runAndExpect('pcbridge hotreload', /Hot reload complete\. Engine .+ is now active\./, 30000);

    // The new engine has the preview of the old engine, thus the fill starts.
    await runAndExpect('worlds border fill confirm', /Starting world border fill/);
  } finally {
    await runAndExpect('worlds clear', /World border cleared/);
  }
});
