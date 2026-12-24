const UP = [0, 1, 0];
const EAST = [1, 0, 0];
const WEST = [-1, 0, 0];
const at = (x, z = 0, y = -60) => [x, y, z];
const add = (a, b) => a.map((value, i) => value + b[i]);
const count = (stacks, predicate) => stacks.filter(predicate).reduce((total, item) => total + item.count, 0);
const type = name => item => item.type === name;
const named = pattern => item => pattern.test(item.name);

class Scenario {
  evidence = {};
  constructor(bot, target, username, origin) {
    Object.assign(this, { bot, target, username, origin });
  }
  pos(dx = 0, z = 0, y = -60) { return at(this.origin + dx, z, y); }
  async command(command) {
    await this.bot.command(command);
    await this.bot.waitTicks(4);
  }
  async near([x, y, z]) {
    await this.command(`tp @s ${x + 0.5} -60 ${z + 2.5} 180 0`);
    return [x, y, z];
  }
  async init() {
    await this.bot.closeWindow();
    await this.command('clear @s');
    await this.near(this.pos());
    await this.bot.waitTicks(10);
    await this.bot.drainChat();
  }
  async sf(id, amount = 1) {
    const before = await this.bot.getInventory();
    if (this.target === 'paper') await this.command(`sf give ${this.username} ${id} ${amount}`);
    else for (let n = 0; n < amount; n++) await this.command(`sf give ${id}`);
    const after = await this.bot.getInventory();
    const received = after.find(item => item.count > (before.find(old => old.slot === item.slot && old.type === item.type && old.name === item.name)?.count ?? 0));
    if (!received) throw new Error(`No item received for ${id}`);
    (this.evidence.provisioned ??= {})[id] = received;
    return received;
  }
  async vanilla(id, amount = 1) {
    await this.command(`give @s minecraft:${id} ${amount}`);
    return this.find(type(id));
  }
  async find(predicate) {
    const item = (await this.bot.getInventory()).find(predicate);
    if (!item) throw new Error('Required item is not in the player inventory');
    return item;
  }
  async emptyHand() {
    const inventory = await this.bot.getInventory();
    const slot = Array.from({ length: 9 }, (_, i) => i).find(i => !inventory.some(item => item.slot === i));
    if (slot == null) throw new Error('No empty hotbar slot for interaction');
    await this.bot.selectSlot(slot);
    return slot;
  }
  async place(item, position, face = UP) {
    const anchor = add(position, face.map(value => -value));
    await this.near(position);
    await this.bot.selectSlot(item.slot);
    const carrier = await this.bot.placeBlock(anchor, face);
    (this.evidence.placed ??= []).push({ item: item.name, pos: position, carrier });
    return carrier;
  }
  async placeSf(id, position, face) { return this.place(await this.sf(id), position, face); }
  async placeVanilla(id, position, face) { return this.place(await this.vanilla(id), position, face); }
  async open(position, face) {
    await this.near(position);
    await this.emptyHand();
    return (await this.bot.openBlock(position, face)) ?? null;
  }
  async close() { await this.bot.closeWindow(); await this.bot.waitTicks(2); }
  async interact(position, face) {
    await this.near(position);
    await this.emptyHand();
    await this.bot.rightClickBlock(position, face);
    await this.bot.waitTicks(5);
  }
  async insert(predicate, slot, single = false) {
    await this.bot.moveItemToContainer((await this.find(predicate)).slot, slot, single);
    await this.bot.waitTicks(3);
  }
  async status() {
    await this.bot.drainChat();
    await this.command('data get entity @e[type=minecraft:armor_stand,distance=..6,sort=nearest,limit=1] CustomName');
    await this.command('data get entity @e[type=minecraft:text_display,distance=..6,sort=nearest,limit=1] text');
    return this.bot.drainChat();
  }
}

async function guide(s) {
  const b = s.bot;
  s.evidence.startingInventory = await b.getInventory();
  await s.command('sf guide');
  await b.waitTicks(12);
  const inventory = await b.getInventory();
  const isGuide = named(/slimefun guide/i);
  const before = count(s.evidence.startingInventory, isGuide);
  const after = count(inventory, isGuide);
  s.evidence.guide = { before, after, items: inventory.filter(isGuide) };
  const item = inventory.find(isGuide);
  if (!item) return false;
  await b.selectSlot(item.slot);
  await b.useHeldItem();
  await b.waitTicks(12);
  let window = await b.getWindow();
  if (!window) {
    await b.useHeldItem();
    await b.waitTicks(12);
    window = await b.getWindow();
  }
  s.evidence.guideWindow = window ?? null;
  const category = window?.slots.find(item => /weapons|armo[u]?r/i.test(item.name))
    ?? window?.slots.find(item => item.slot >= 9 && item.slot < 44 && !item.type.endsWith('_pane'));
  if (!category) return false;
  await b.clickSlot(category.slot);
  await b.waitTicks(12);
  s.evidence.category = { clicked: category, window: await b.getWindow() ?? null };
  await s.close();
  return after > before && Boolean(s.evidence.category.window)
    && JSON.stringify(s.evidence.category.window) !== JSON.stringify(window);
}

async function multiblock(s, { top, sides, recipe, output }) {
  const dispenser = s.pos(), trigger = s.pos(0, 0, -59);
  await s.placeVanilla('dispenser', dispenser);
  await s.placeVanilla(top, trigger);
  if (sides) {
    await s.placeVanilla(sides, s.pos(-1));
    await s.placeVanilla(sides, s.pos(1));
  }
  for (const [item, amount] of recipe.materials) await s.vanilla(item, amount);
  s.evidence.inputMenu = await s.open(dispenser);
  if (s.evidence.inputMenu?.size !== 9) throw new Error('Could not open the 9-slot dispenser');
  for (const [item, slot, single] of recipe.slots) await s.insert(type(item), slot, single);
  s.evidence.loaded = await s.bot.getWindow();
  await s.close();
  await s.bot.drainChat();
  await s.interact(trigger);
  s.evidence.feedback = await s.bot.drainChat();
  s.evidence.inventoryOutput = (await s.bot.getInventory()).filter(output);
  await s.close();
  s.evidence.afterCraft = await s.open(dispenser);
  return Boolean(s.evidence.inventoryOutput.length || s.evidence.afterCraft?.slots.some(output));
}

async function electricity(s, { generator = 'SOLAR_GENERATOR', machine = 'ELECTRIC_FURNACE',
  input = 'raw_iron', amount = 1, output = type('iron_ingot'), maxTicks = 240, breaks = false } = {}) {
  const regulator = s.pos(), gen = s.pos(-2), capacitor = s.pos(2), consumer = s.pos(4);
  await s.placeSf('ENERGY_REGULATOR', regulator);
  await s.placeSf(generator, gen);
  await s.placeSf('SMALL_CAPACITOR', capacitor);
  const machineItem = await s.sf(machine);
  await s.place(machineItem, consumer);
  await s.vanilla(input, amount);
  await s.near(regulator);
  s.evidence.networkBefore = await s.status();
  s.evidence.initial = await s.open(consumer);
  if (!s.evidence.initial) return false;
  await s.insert(type(input), 19);
  s.evidence.afterInsert = await s.bot.getWindow();
  const result = await waitForOutput(s, output, maxTicks);
  s.evidence.finished = await s.bot.getWindow() ?? null;
  await s.close();
  await s.near(regulator);
  s.evidence.networkAfter = await s.status();
  if (!breaks) return Boolean(result);
  const pick = await s.vanilla('diamond_pickaxe');
  await s.near(consumer);
  await s.bot.selectSlot(pick.slot);
  const remaining = await s.bot.breakBlock(consumer);
  await s.command(`tp @s ${consumer[0] + 0.5} -60 ${consumer[2] + 0.5}`);
  await s.bot.waitTicks(30);
  const drops = (await s.bot.getInventory()).filter(item => item.name === machineItem.name || output(item));
  s.evidence.break = { remaining, drops };
  const gotOutput = Boolean(result) || Boolean(s.evidence.finished?.slots.some(output)) || drops.some(output);
  return gotOutput && drops.some(item => item.name === machineItem.name);
}

async function waitForOutput(s, predicate, maxTicks) {
  for (let tick = 0; tick < maxTicks; tick += 10) {
    await s.bot.waitTicks(10);
    const window = await s.bot.getWindow();
    if (!window) return null;
    const item = window.slots.find(item => item.slot >= 24 && predicate(item));
    if (item) return (s.evidence.output = item);
    if (tick === 20) s.evidence.inProgress = window;
  }
  return null;
}

async function cargo(s) {
  const source = s.pos(-2), destination = s.pos(2);
  await s.placeVanilla('chest', source);
  await s.placeVanilla('chest', destination);
  await s.placeSf('CARGO_MANAGER', s.pos());
  await s.placeSf('CARGO_NODE_INPUT', s.pos(-1), EAST);
  await s.placeSf('CARGO_NODE_OUTPUT', s.pos(1), WEST);
  s.evidence.node = await s.open(s.pos(-1));
  const whitelist = s.evidence.node?.slots.find(item => /:\s*whitelist$/i.test(item.name));
  if (whitelist) {
    await s.bot.clickSlot(whitelist.slot);
    await s.bot.waitTicks(5);
    s.evidence.nodeConfigured = await s.bot.getWindow();
  }
  await s.close();
  await s.vanilla('cobblestone', 7);
  s.evidence.source = await s.open(source);
  if (!s.evidence.source) return false;
  await s.insert(type('cobblestone'), 0);
  s.evidence.loadedSource = await s.bot.getWindow();
  await s.close();
  await s.bot.waitTicks(100);
  s.evidence.destination = await s.open(destination);
  await s.close();
  s.evidence.sourceAfter = await s.open(source);
  return count(s.evidence.destination?.slots ?? [], type('cobblestone')) === 7
    && count(s.evidence.sourceAfter?.slots ?? [], type('cobblestone')) === 0;
}

async function networks(s) {
  await s.placeSf('NTW_CONTROLLER', s.pos());
  await s.placeSf('NTW_BRIDGE', s.pos(1));
  await s.placeSf('NTW_GRID', s.pos(2));
  await s.bot.waitTicks(20);
  s.evidence.controller = await s.open(s.pos());
  await s.close();
  s.evidence.grid = await s.open(s.pos(2));
  return Boolean(s.evidence.grid);
}

async function barrel(s) {
  const pos = s.pos();
  await s.placeSf('SMALL_FLUFFY_BARREL', pos);
  const stuff = await s.vanilla('cobblestone', 8);
  s.evidence.initial = await s.open(pos);
  if (s.evidence.initial) {
    await s.insert(type('cobblestone'), 19);
  } else {
    await s.bot.selectSlot(stuff.slot);
    await s.bot.rightClickBlock(pos);
  }
  await s.bot.waitTicks(20);
  s.evidence.afterStore = { inventory: await s.bot.getInventory(), window: await s.bot.getWindow() ?? null };
  const window = s.evidence.afterStore.window;
  if (window) {
    const output = window.slots.find(item => (item.slot === 24 || item.slot === 25) && item.type === 'cobblestone');
    if (!output) return false;
    const slot = await s.emptyHand();
    await s.bot.clickSlot(output.slot);
    await s.bot.clickSlot(window.size + 27 + slot);
  } else {
    await s.emptyHand();
    await s.bot.rightClickBlock(pos);
  }
  await s.bot.waitTicks(5);
  s.evidence.afterRetrieve = await s.bot.getInventory();
  if (window) s.evidence.afterRetrieveWindow = await s.bot.getWindow();
  return count(s.evidence.afterStore.inventory, type('cobblestone')) === 0
    && count(s.evidence.afterRetrieve, type('cobblestone')) === 8;
}

async function tinker(s) {
  await s.placeSf('TINKERS_TABLE', s.pos());
  s.evidence.table = await s.open(s.pos());
  return Boolean(s.evidence.table);
}

async function supreme(s) {
  const generator = s.pos(0, 0, -58), support = s.pos(0, 0, -59), fuel = s.pos(), regulator = s.pos(2, 0, -58);
  await s.placeVanilla('netherrack', fuel);
  await s.placeVanilla('dirt', support);
  await s.placeSf('SUPREME_BASIC_IGNIS_GENERATOR', generator);
  await s.placeVanilla('dirt', s.pos(2));
  await s.placeVanilla('dirt', s.pos(2, 0, -59));
  await s.placeSf('ENERGY_REGULATOR', regulator);
  await s.near(generator);
  await s.emptyHand();
  await s.bot.breakBlock(support);
  s.evidence.beforeFire = await s.status();
  await s.placeVanilla('campfire', support);
  await s.bot.waitTicks(60);
  s.evidence.withFire = await s.status();
  s.evidence.generator = await s.open(generator);
  const surplus = /\+\s*[1-9][\d,.]*[KMGT]?\s*J\b/i;
  return s.evidence.withFire.some(line => surplus.test(line))
    && !s.evidence.beforeFire.some(line => surplus.test(line));
}

const scenarios = [
  ['Onboarding & Guide', guide],
  ['Enhanced Crafting Table — Gold Pan', s => multiblock(s, { top: 'crafting_table',
    recipe: { materials: [['stone', 5], ['bowl', 1]], slots: [[ 'stone', 3, true], ['bowl', 4], ...[5, 6, 7, 8].map(slot => ['stone', slot, true])] },
    output: named(/^gold pan$/i) })],
  ['Grind Stone — Bone Meal', s => multiblock(s, { top: 'oak_fence',
    recipe: { materials: [['bone', 1]], slots: [['bone', 0]] }, output: type('bone_meal') })],
  ['Ore Crusher — Cobblestone', s => multiblock(s, { top: 'nether_brick_fence', sides: 'iron_bars',
    recipe: { materials: [['cobblestone', 8]], slots: [['cobblestone', 0]] }, output: type('sand') })],
  ['Electric network — Furnace and break drops', s => electricity(s, { breaks: true })],
  ['Cargo — Chest-to-chest transfer', cargo],
  ['Networks — Storage Grid', networks],
  ['Endgame core — Carbon Press III', s => electricity(s, { generator: 'SOLAR_GENERATOR_4',
    machine: 'CARBON_PRESS_3', input: 'charcoal', amount: 4, output: type('coal') })],
  ['FluffyMachines — Barrel round trip', barrel],
  ['SlimeTinker — Tinker’s Table', tinker],
  ['Supreme — Basic Ignis Generator', supreme],
];

export async function runScenarios(bot, config, onResult = () => {}) {
  const results = [];
  for (const [i, [name, run]] of scenarios.entries()) {
    const scenario = new Scenario(bot, config.target, config.username, i * 16);
    let status, error;
    try {
      if (i) await scenario.init();
      if (i === 1) {
        await scenario.command(config.target === 'paper' ? `sf research ${config.username} all` : 'sf research all');
        await bot.waitTicks(20);
        await bot.drainChat();
        await scenario.command('time set noon');
        await scenario.command(config.target === 'paper' ? 'gamerule doDaylightCycle false' : 'gamerule minecraft:advance_time false');
        await scenario.command('weather clear');
        await bot.drainChat();
      }
      status = await run(scenario) ? 'observed' : 'not observed';
    } catch (failure) {
      status = 'error';
      error = failure.message;
    } finally {
      await bot.closeWindow().catch(() => {});
      const chat = await bot.drainChat().catch(() => []);
      if (chat.length) scenario.evidence.chat = chat;
    }
    const result = { name, status, ...(error ? { error } : {}), evidence: scenario.evidence };
    results.push(result);
    onResult(result);
  }
  return results;
}
