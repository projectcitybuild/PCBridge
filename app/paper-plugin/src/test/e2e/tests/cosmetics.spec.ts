import { expect, test, waitUntil } from '@plugwright/runner';
import { expectPluginCommandDenied, grantPermission, runPluginCommand, wearCosmetics } from './helpers/helpers.js';
import { permissionNodes } from './helpers/permission-nodes.generated.js';

test('players without permission cannot use cosmetics', async ({ player }) => {
  await expectPluginCommandDenied(player, 'loadout');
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

test('a pet sits when its owner rests, and shows hearts when they stroke it', async ({ player }) => {
  await wearCosmetics(player.bot.player.uuid, ['pet.cat']);
  await player.rejoin();

  const findCat = () => Object.values(player.bot.entities).find(entity => entity.name === 'cat');
  // Bit 1 of this metadata of a tameable animal tells that it sits.
  const isSitting = () => (Number(findCat()?.metadata[17] ?? 0) & 1) === 1;
  await waitUntil(isSitting, { timeout: 25_000, message: 'The pet did not sit' });

  let hearts = 0;
  player.bot._client.on('world_particles', packet => {
    if (packet.particle?.type === 'heart') hearts += packet.amount;
  });
  await player.bot.activateEntity(findCat()!);
  await waitUntil(() => hearts > 0, { timeout: 5_000, message: 'The pet did not show hearts' });
});
