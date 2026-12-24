import mineflayer from 'mineflayer';
import { once } from 'node:events';
import { setTimeout as delay } from 'node:timers/promises';

function plain(value) {
  if (value == null) return '';
  if (typeof value === 'string') {
    if (value.startsWith('{') || value.startsWith('"')) {
      try { return plain(JSON.parse(value)); } catch { /* literal text */ }
    }
    return value.replace(/§[0-9a-fk-orx]/gi, '');
  }
  if (Array.isArray(value)) return value.map(plain).join('');
  if ('type' in value && 'value' in value) return plain(value.value);
  return plain(value.text ?? value.translate) + plain(value.extra);
}

const stack = (item, slot) => item && ({
  slot, type: item.name, name: plain(item.customName) || plain(item.displayName), count: item.count,
  lore: (Array.isArray(item.customLore) ? item.customLore : item.customLore?.value?.value ?? []).map(plain),
});
const logical = slot => slot >= 36 ? slot - 36 : slot;
const physical = slot => slot < 9 ? slot + 36 : slot;
const vanillaTitles = new Map([
  ['container.dispenser', 'Dispenser'], ['container.chest', 'Chest'],
  ['container.chestDouble', 'Large Chest'], ['container.furnace', 'Furnace'],
  ['container.dropper', 'Dropper'], ['container.hopper', 'Item Hopper'],
  ['container.barrel', 'Barrel'], ['container.crafting', 'Crafting'],
]);

export class PaperDriver {
  chatQueue = [];
  async connect({ port, username }) {
    this.bot = mineflayer.createBot({ host: '127.0.0.1', port, username, auth: 'offline', version: '1.20.6' });
    this.bot.on('messagestr', message => this.chatQueue.push(plain(message)));
    this.bot.on('error', error => this.chatQueue.push(`Client error: ${error.message}`));
    this.bot.on('kicked', reason => this.chatQueue.push(`Kicked: ${plain(reason)}`));
    await once(this.bot, 'spawn', { signal: AbortSignal.timeout(25000) });
    this.bot.physicsEnabled = true;
  }
  async command(command) { this.bot.chat('/' + command.replace(/^\//, '')); }
  async chat(message) { this.bot.chat(message); }
  async getInventory() {
    const window = this.bot.currentWindow ?? this.bot.inventory;
    return window.slots.slice(window.inventoryStart, window.inventoryStart + 36)
      .map((item, index) => stack(item, logical(index + 9))).filter(Boolean)
      .sort((a, b) => a.slot - b.slot);
  }
  async selectSlot(slot) {
    if (slot < 9) this.bot.setQuickBarSlot(slot);
    else {
      const item = this.bot.inventory.slots[physical(slot)];
      if (!item) throw new Error(`Empty player slot ${slot}`);
      await this.bot.equip(item, 'hand');
    }
  }
  async useHeldItem() { this.bot.activateItem(); }
  at([x, y, z]) { return this.bot.entity.position.offset(x - this.bot.entity.position.x, y - this.bot.entity.position.y, z - this.bot.entity.position.z); }
  block(pos) {
    const block = this.bot.blockAt(this.at(pos));
    if (!block) throw new Error(`Unloaded block ${pos}`);
    return block;
  }
  async placeBlock(pos, face) {
    this.bot.setControlState('sneak', true);
    try {
      await this.waitTicks(2);
      await this.bot.placeBlock(this.block(pos), this.at(face));
      return this.block(pos.map((v, i) => v + face[i])).name;
    } finally { this.bot.setControlState('sneak', false); }
  }
  async rightClickBlock(pos, face = [0, 1, 0]) {
    await this.bot.activateBlock(this.block(pos), this.at(face));
  }
  async breakBlock(pos) { await this.bot.dig(this.block(pos), true); return this.block(pos).name; }
  async openBlock(pos, face) { await this.rightClickBlock(pos, face); await this.waitTicks(5); return this.getWindow(); }
  async clickSlot(slot, button = 0) { await this.bot.clickWindow(slot, button, 0); }
  async moveItemToContainer(from, to, single = false) {
    const window = this.bot.currentWindow;
    if (!window) throw new Error('No container is open');
    const source = from < 9 ? window.inventoryEnd - 9 + from : window.inventoryStart + from - 9;
    await this.clickSlot(source);
    await this.clickSlot(to, single ? 1 : 0);
    if (window.selectedItem) await this.clickSlot(source);
  }
  async closeWindow() {
    if (this.bot.currentWindow) this.bot.closeWindow(this.bot.currentWindow);
  }
  async getWindow() {
    const window = this.bot.currentWindow;
    if (!window) return null;
    const title = plain(window.title?.json ?? window.title);
    return {
      title: vanillaTitles.get(title) ?? title,
      size: window.inventoryStart,
      slots: window.slots.slice(0, window.inventoryStart).map(stack).filter(Boolean),
    };
  }
  async drainChat() { return this.chatQueue.splice(0); }
  async waitTicks(ticks) { await delay(ticks * 50); }
  async disconnect() { this.bot?.quit(); }
}
