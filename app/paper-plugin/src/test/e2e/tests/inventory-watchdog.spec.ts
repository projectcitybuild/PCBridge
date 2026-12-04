import { expect, test } from '@plugwright/runner';

test('invalid inventory items on join trigger the E2E chat alert', async ({ player, server }) => {
  await player.clearInventory();
  const giveResult = await server.execute(
    `minecraft:give ${player.username} minecraft:diamond_sword[minecraft:enchantments={"minecraft:sharpness":99}] 1`,
  );
  if (!giveResult.includes('Gave 1')) {
    throw new Error(`Could not give the invalid test item: ${giveResult}`);
  }
  await expect(player).toContainItem('diamond_sword');
  const since = player.getMessageBufferIndex();

  await player.rejoin({ clearMessages: false });

  await expect(player).toHaveReceivedMessage(
    `[E2E] Invalid inventory item detected for ${player.username}: 1 invalid finding(s).`,
    { since },
  );
});
