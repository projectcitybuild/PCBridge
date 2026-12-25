import { expect } from '@plugwright/runner';
import type { PlayerWrapper } from '@plugwright/runner';

export type TestServer = {
  execute(command: string): Promise<string>;
};

// LuckPerms runs its commands in the background, and does not tell the console
// when they are complete. A player who runs a command or rejoins immediately can
// be without the permission.
const permissionSettleDelayMs = 250;

export async function grantPermission(server: TestServer, uuid: string, permission: string) {
  await server.execute(`lp user ${uuid} permission set ${permission} true`);
  await new Promise(resolve => setTimeout(resolve, permissionSettleDelayMs));
}

export function runPluginCommand(player: PlayerWrapper, command: string) {
  player.chat(`/pcbridge:${command}`);
}

export async function expectCommandDenied(player: PlayerWrapper, command: string) {
  const since = player.messageBuffer.length;
  player.chat(command);
  await expect(player).toHaveReceivedMessage(
    /(?:Unknown or incomplete|Incorrect argument for) command|You do not have permission/i,
    { since },
  );
}

export async function expectPluginCommandDenied(player: PlayerWrapper, command: string) {
  await expectCommandDenied(player, `/pcbridge:${command}`);
}

export async function prepareFloor(server: TestServer, x: number, z: number) {
  await server.execute(`fill ${x - 2} 79 ${z - 2} ${x + 2} 79 ${z + 2} stone`);
}

/** The player must rejoin after this, because the server gets their cosmetics when they connect. */
export async function wearCosmetics(uuid: string, cosmeticIds: string[]) {
  const response = await fetch(`http://127.0.0.1:18080/test/cosmetics/${uuid}`, {
    method: 'PUT',
    body: JSON.stringify(cosmeticIds),
  });
  if (!response.ok) throw new Error(`The stub API answered ${response.status}`);
}
