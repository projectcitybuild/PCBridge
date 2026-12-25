import { expect, test } from '@plugwright/runner';
import { expectPluginCommandDenied, grantPermission, runPluginCommand } from './helpers/helpers.js';
import { permissionNodes } from './helpers/permission-nodes.generated.js';

test('players without permission cannot use cosmetics', async ({ player }) => {
  await expectPluginCommandDenied(player, 'wardrobe');
  await expectPluginCommandDenied(player, 'photo pose standing');
  await expectPluginCommandDenied(player, 'moment start party');
});

test('a player with permission can make and remove a photo pose', async ({ player, server }) => {
  await grantPermission(server, player.bot.player.uuid, permissionNodes.photoMode.use);
  await player.rejoin();

  runPluginCommand(player, 'photo pose standing');
  await expect(player).toHaveReceivedMessage(/Your pose stays here for/);

  runPluginCommand(player, 'photo end');
  await expect(player).toHaveReceivedMessage(/Your photo pose was removed/);
});
