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

async function addonWindow(s, position, label) {
  const window = s.evidence[label] = await s.open(position);
  if (!window) throw new Error(`Could not open ${label}`);
  return window;
}

async function addonPower(s, generator = 'CELESTIAL_PANEL') {
  const regulator = s.pos(-2);
  await s.placeSf('ENERGY_REGULATOR', regulator);
  await s.placeSf(generator, add(regulator, WEST));
  await s.placeSf('ENERGIZED_CAPACITOR', add(regulator, [0, 0, 1]));
}

async function observeWindow(s, label, predicate, ticks = 300) {
  for (let elapsed = 0; ; elapsed += 10) {
    const window = s.evidence[label] = await s.bot.getWindow();
    if (!window || predicate(window.slots) || elapsed >= ticks) return window;
    await s.bot.waitTicks(10);
  }
}

async function takeStack(s, window, predicate) {
  const item = window?.slots.find(predicate);
  if (!item) return null;
  const hotbar = await s.emptyHand();
  await s.bot.clickSlot(item.slot);
  await s.bot.clickSlot(window.size + 27 + hotbar);
  await s.bot.waitTicks(5);
  return (await s.bot.getInventory()).find(stack => stack.slot === hotbar
    && stack.type === item.type && stack.name === item.name) ?? null;
}

const exactStack = item => stack => stack.name === item.name && stack.type === item.type;

async function infinityReactor(s) {
  const pos = s.pos(), regulator = s.pos(-2), paper = s.target === 'paper';
  s.evidence.recipe = { machine: 'INFINITY_REACTOR', inputs: { INFINITE_INGOT: 1, VOID_INGOT: 1 } };
  await s.placeSf('ENERGY_REGULATOR', regulator);
  await s.placeSf('ENERGIZED_CAPACITOR', s.pos(-1));
  await s.placeSf('INFINITY_REACTOR', pos);
  const infinity = exactStack(await s.sf('INFINITE_INGOT'));
  const voidIngot = exactStack(await s.sf('VOID_INGOT'));
  await addonWindow(s, pos, 'reactor');
  await s.insert(infinity, paper ? 10 : 19);
  await s.bot.waitTicks(30);
  s.evidence.missingVoid = await s.bot.getWindow();
  await s.close();
  await s.near(regulator);
  s.evidence.networkBeforeFuel = await s.status();
  if (!await s.open(pos)) return false;
  await s.insert(voidIngot, paper ? 16 : 20);
  const fueled = await observeWindow(s, 'fueled', slots => !slots.some(infinity) && !slots.some(voidIngot));
  await s.close();
  await s.near(regulator);
  s.evidence.networkWithFuel = await s.status();
  const surplus = /\+\s*[1-9][\d,.]*\s*[KMGT]?\s*J\b/i;
  return Boolean(s.evidence.missingVoid?.slots.some(infinity) && fueled
    && !fueled.slots.some(infinity) && !fueled.slots.some(voidIngot)
    && !s.evidence.networkBeforeFuel.some(line => surplus.test(line))
    && s.evidence.networkWithFuel.some(line => surplus.test(line)));
}

async function networksBlueprint(s) {
  const controller = s.pos(), cell = s.pos(1), grid = s.pos(2), cap = s.pos(-1);
  const encoder = s.pos(0, 1), auto = s.pos(1, 1), paper = s.target === 'paper';
  const blueprint = 'NTW_CRAFTING_BLUEPRINT', log = type('oak_log'), planks = type('oak_planks');
  s.evidence.recipe = { blueprint, encode: { oak_log: 1 }, stored: { oak_log: 2 }, expected: { oak_planks: 8 } };
  await addonPower(s, 'INFINITE_PANEL');
  for (const [id, pos] of [
    ['NTW_CONTROLLER', controller], ['NTW_CELL', cell], ['NTW_GRID', grid],
    ['NTW_CAPACITOR_3', cap], ['NTW_RECIPE_ENCODER', encoder], ['NTW_AUTO_CRAFTER', auto],
  ]) await s.placeSf(id, pos);
  const blank = exactStack(await s.sf(blueprint));
  await s.vanilla('oak_log', 3);
  await addonWindow(s, encoder, 'encoder');
  await s.insert(blank, paper ? 19 : 10);
  await s.insert(log, paper ? 12 : 2, true);
  s.evidence.encoderLoaded = await s.bot.getWindow();
  const encodeSlot = paper ? 16 : 15, outputSlot = paper ? 34 : 16;
  await s.bot.waitTicks(40);
  await s.bot.clickSlot(encodeSlot);
  const encoded = await observeWindow(s, 'encoded', slots => slots.some(item => item.slot === outputSlot), 100);
  const print = await takeStack(s, encoded, item => item.slot === outputSlot);
  if (!print) return false;
  await s.close();
  await addonWindow(s, cell, 'cell');
  await s.insert(log, 0);
  s.evidence.cellLoaded = await s.bot.getWindow();
  await s.close();
  await addonWindow(s, auto, 'autoCrafter');
  await s.insert(exactStack(print), 10);
  await s.bot.waitTicks(80);
  s.evidence.autoCrafterAfter = await s.bot.getWindow();
  await s.close();
  await addonWindow(s, grid, 'grid');
  const gridShowsOutput = slots => slots.some(item => planks(item)
    && (item.count === 8 || item.lore.some(line => /^amount:\s*8$/i.test(line.trim()))))
    && !slots.some(log);
  const result = await observeWindow(s, 'gridAfter', gridShowsOutput, 100);
  await s.close();
  const stored = await addonWindow(s, cell, 'cellAfter');
  return Boolean(result && gridShowsOutput(result.slots)
    && count(stored.slots, planks) === 8 && count(stored.slots, log) === 0);
}

async function galactifunRocket(s) {
  const pos = s.pos(), paper = s.target === 'paper';
  const shape = ['..nn..', '..HH..', '.HUUH.', 'HtMMtH', 'HttttH', 'H.11.H'];
  const ingredients = { n: 'NOSE_CONE', H: 'HEAVY_DUTY_SHEET', U: 'ADVANCED_PROCESSING_UNIT',
    t: 'FUEL_TANK', M: 'LIFE_SUPPORT_MODULE', 1: 'ROCKET_ENGINE' };
  const onTarget = id => paper ? id : `GF_${id}`;
  const ids = ['ASSEMBLY_TABLE', ...Object.values(ingredients), 'ROCKET_TIER_ONE'];
  s.evidence.idDiff = Object.fromEntries(ids.map(id => [`GF_${id}`, onTarget(id)]));
  s.evidence.recipe = { shape, ingredients, output: 'GF_ROCKET_TIER_ONE' };
  await addonPower(s);
  await s.placeSf(onTarget('ASSEMBLY_TABLE'), pos);
  const grid = shape.join('');
  const stacks = {};
  for (const [symbol, id] of Object.entries(ingredients)) {
    stacks[symbol] = exactStack(await s.sf(onTarget(id), [...grid].filter(cell => cell === symbol).length));
  }
  await addonWindow(s, pos, 'assemblyTable');
  for (const [index, symbol] of [...grid].entries()) {
    if (symbol !== '.') await s.insert(stacks[symbol], Math.floor(index / 6) * 9 + index % 6, true);
  }
  s.evidence.assemblyLoaded = await s.bot.getWindow();
  await s.bot.waitTicks(40);
  await s.bot.clickSlot(16);
  const rocket = named(/(?:tier\s*(?:1|one|i)\b.*rocket|rocket.*(?:tier\s*)?(?:1|one|i)\b)/i);
  const result = await observeWindow(s, 'assemblyResult', slots => slots.some(item => item.slot === 43 && rocket(item)));
  s.evidence.retrieved = await takeStack(s, result, rocket);
  return s.evidence.retrieved?.count === 1;
}

async function dynatechGrowth(s) {
  const pos = s.pos(), paper = s.target === 'paper';
  const canonical = 'DYNATECH_GROWTH_CHAMBER_MK2_END';
  const id = paper ? 'DYNATECH_END_GROWTH_CHAMBER_MARK_2' : canonical;
  const input = paper ? 1 : 19;
  s.evidence.idDiff = { [canonical]: id };
  s.evidence.recipe = { input: { chorus_flower: 1 }, expected: { chorus_flower: 6, chorus_fruit: 24 } };
  await addonPower(s);
  await s.placeSf(id, pos);
  await s.vanilla('chorus_flower');
  await addonWindow(s, pos, 'chamber');
  await s.insert(type('chorus_flower'), input);
  s.evidence.loaded = await s.bot.getWindow();
  const outputSlots = paper ? [28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43, 46, 47, 48, 49, 50, 51, 52]
    : [24, 25, 33, 34, 42, 43];
  const products = slots => slots.filter(item => outputSlots.includes(item.slot)
    && /^(chorus_flower|chorus_fruit)$/.test(item.type));
  const result = await observeWindow(s, 'finished', slots => count(products(slots), type('chorus_fruit')) >= 24, 500);
  s.evidence.products = products(result?.slots ?? []);
  return count(s.evidence.products, type('chorus_fruit')) === 24
    && count(s.evidence.products, type('chorus_flower')) === 6;
}

async function fluffyAltar(s) {
  const pos = s.pos();
  const slots = [19, 20, 21, 28, 29, 30, 37, 38, 39];
  const ingredients = ['stone', 'MAGIC_LUMP_1', 'stone', 'MAGIC_LUMP_1', 'obsidian',
    'MAGIC_LUMP_1', 'stone', 'MAGIC_LUMP_1', 'stone'];
  s.evidence.recipe = { machine: 'AUTO_ANCIENT_ALTAR', ingredients, perSlot: 2, output: 'BLANK_RUNE' };
  await addonPower(s);
  await s.placeSf('AUTO_ANCIENT_ALTAR', pos);
  const lump = exactStack(await s.sf('MAGIC_LUMP_1', 8));
  await s.vanilla('stone', 8);
  await s.vanilla('obsidian', 2);
  await addonWindow(s, pos, 'altar');
  for (const [index, id] of ingredients.entries()) {
    const matches = id === 'MAGIC_LUMP_1' ? lump : type(id);
    for (let i = 0; i < 2; i++) await s.insert(matches, slots[index], true);
  }
  await s.bot.waitTicks(40);
  s.evidence.disabled = await s.bot.getWindow();
  await s.bot.clickSlot(6);
  const rune = named(/^blank rune$/i);
  await observeWindow(s, 'firstCraft', items => items.some(rune));
  await s.bot.waitTicks(60);
  s.evidence.after = await s.bot.getWindow();
  return Boolean(s.evidence.disabled?.slots.every(item => !rune(item))
    && count(s.evidence.after?.slots ?? [], rune) === 1
    && slots.every(slot => s.evidence.after?.slots.some(item => item.slot === slot && item.count === 1)));
}

async function tinkerSmeltery(s) {
  const controller = s.pos(0, 0, -59);
  const blocks = [
    ['SEARED_BRICK_BLOCK', 'SEARED_BRICK_BLOCK', 'SEARED_BRICK_BLOCK'],
    ['SEARED_TANK', 'SMELTERY_CONTROLLER', 'SPOUT'],
    ['SEARED_BRICK_BLOCK', 'SEARED_BRICK_BLOCK', 'SEARED_BRICK_BLOCK'],
  ];
  s.evidence.recipe = { blocks, fuel: 'lava_bucket', inputs: { iron_ingot: 2, coal: 4 },
    cast: 'CAST_INGOT', output: 'STEEL_INGOT' };
  const bricks = exactStack(await s.sf('SEARED_BRICK_BLOCK', 6));
  for (const [row, ids] of blocks.entries()) {
    for (const [col, id] of ids.entries()) {
      const pos = s.pos(col - 1, 0, -60 + row);
      if (id === 'SEARED_BRICK_BLOCK') await s.place(await s.find(bricks), pos);
      else await s.placeSf(id, pos);
    }
  }
  await s.vanilla('lava_bucket');
  await s.vanilla('iron_ingot', 2);
  await s.vanilla('coal', 4);
  const cast = exactStack(await s.sf('CAST_INGOT'));
  await addonWindow(s, controller, 'smeltery');
  await s.insert(type('lava_bucket'), 10);
  const fueled = await observeWindow(s, 'fueled', items => items.some(item => item.slot === 16 && item.type === 'bucket'));
  const bucket = await takeStack(s, fueled, type('bucket'));
  if (!bucket) return false;
  for (const input of ['iron_ingot', 'coal']) {
    await s.insert(type(input), 10);
    const melted = await observeWindow(s, `melted_${input}`, items => !items.some(item => item.slot === 10));
    if (!melted || melted.slots.some(item => item.slot === 10)) return false;
  }
  await s.bot.clickSlot(33);
  await s.bot.waitTicks(10);
  s.evidence.alloyed = await s.bot.getWindow();
  await s.insert(cast, 13);
  await s.bot.clickSlot(34);
  const steel = named(/^steel ingot$/i);
  const poured = await observeWindow(s, 'poured', items => items.some(item => item.slot === 16 && steel(item)));
  s.evidence.retrieved = await takeStack(s, poured, steel);
  return s.evidence.retrieved?.count === 1 && Boolean(poured?.slots.some(item => item.slot === 13 && cast(item)));
}

async function warfareForge(s) {
  const pattern = ['SEGGANESSON', 'ARSENIC', 'SEGGANESSON', 'OSMIUM_DUST', 'OSMIUM_INGOT',
    'OSMIUM_DUST', 'SEGGANESSON', 'ARSENIC', 'SEGGANESSON'];
  const table = s.pos(0, 0, -58), dispenser = s.pos(1, 0, -58), chest = s.pos(2, 0, -58);
  s.evidence.recipe = { pattern, output: 'UNPATENTABLIUM' };
  for (const x of [-1, 0, 1]) {
    await s.placeVanilla('dirt', s.pos(x));
    await s.placeVanilla('dirt', s.pos(x, 0, -59));
    await s.placeVanilla(x === 0 ? 'smithing_table' : x < 0 ? 'hopper' : 'dispenser', s.pos(x, 0, -58));
    if (x) {
      await s.placeVanilla('nether_brick_wall', s.pos(x, 0, -57));
      await s.placeVanilla('netherite_block', s.pos(x, 0, -56));
    }
  }
  // Paper needs output space before consuming the full 3×3 dispenser recipe.
  await s.placeVanilla('dirt', s.pos(2));
  await s.placeVanilla('dirt', s.pos(2, 0, -59));
  await s.placeSf('OUTPUT_CHEST', chest);
  const piston = await s.vanilla('piston');
  await s.command(`tp @s ${table[0] + 0.5} -60 ${table[2] + 1.5} 180 -65`);
  await s.bot.selectSlot(piston.slot);
  const pistonPos = s.pos(0, 0, -56);
  const carrier = await s.bot.placeBlock(add(pistonPos, EAST), WEST);
  s.evidence.placed.push({ item: piston.name, pos: pistonPos, carrier });
  await s.bot.drainChat();
  await s.command(`execute if block ${pistonPos.join(' ')} minecraft:piston[facing=down]`);
  s.evidence.pistonFacing = await s.bot.drainChat();
  const stacks = {};
  for (const id of new Set(pattern)) stacks[id] = exactStack(await s.sf(id, pattern.filter(value => value === id).length));
  await addonWindow(s, dispenser, 'dispenser');
  for (const [slot, id] of pattern.entries()) await s.insert(stacks[id], slot, true);
  s.evidence.loaded = await s.bot.getWindow();
  await s.close();
  await s.bot.drainChat();
  await s.interact(table, [0, 0, 1]);
  s.evidence.feedback = await s.bot.drainChat();
  await s.close();
  const remaining = await addonWindow(s, dispenser, 'dispenserAfter');
  await s.close();
  const result = await addonWindow(s, chest, 'outputChest');
  const alloy = named(/unpatentablium/i);
  s.evidence.retrieved = await takeStack(s, result, alloy);
  return s.evidence.retrieved?.count === 1 && remaining.slots.length === 0;
}

async function cultivationGrill(s) {
  if (s.target === 'paper') {
    s.evidence.baselineUnavailable = 'Cultivation failed to enable on Paper 1.20.6';
    return false;
  }
  const pos = s.pos();
  s.evidence.recipe = { machine: 'CLT_COUNTER_GRILL', input: 'CLT_BANANA', output: 'CLT_GRILLED_BANANA' };
  await addonPower(s);
  await s.placeSf('CLT_COUNTER_GRILL', pos);
  const banana = exactStack(await s.sf('CLT_BANANA'));
  await addonWindow(s, pos, 'grill');
  await s.insert(banana, 11);
  s.evidence.loaded = await s.bot.getWindow();
  await s.bot.waitTicks(40);
  await s.bot.clickSlot(14);
  const grilled = named(/^grilled banana$/i);
  const result = await observeWindow(s, 'cooked', items => items.some(grilled));
  s.evidence.retrieved = await takeStack(s, result, grilled);
  return s.evidence.retrieved?.count === 1 && !result?.slots.some(banana);
}

async function foxyRefinery(s) {
  const pos = s.pos();
  s.evidence.recipe = { machine: 'ELECTRIC_GOLD_REFINERY', input: 'GOLD_DUST', loaded: 5, output: 'GOLD_8K' };
  await addonPower(s);
  await s.placeSf('ELECTRIC_GOLD_REFINERY', pos);
  const dust = exactStack(await s.sf('GOLD_DUST', 5));
  await addonWindow(s, pos, 'refinery');
  await s.insert(dust, 21, true);
  await s.insert(dust, 21, true);
  await s.insert(dust, 30);
  await s.bot.waitTicks(40);
  s.evidence.noSelection = await s.bot.getWindow();
  await s.bot.clickSlot(18);
  const gold = item => [25, 34].includes(item.slot) && /\b8\s*[- ]?\s*(?:k|carat|karat)\b/i.test(item.name);
  const result = await observeWindow(s, 'refined', items => items.some(gold));
  s.evidence.products = result?.slots.filter(gold) ?? [];
  return count(s.evidence.noSelection?.slots ?? [], dust) === 5
    && count(s.evidence.products, () => true) === 1 && count(result?.slots ?? [], dust) === 2;
}

async function supremeBatchForge(s) {
  const pos = s.pos(), id = 'SUPREME_FORGE_INGOT_III', paper = s.target === 'paper';
  s.evidence.recipe = { machine: id, input: { LEAD_DUST: 32 }, expected: { LEAD_INGOT: 32 } };
  await addonPower(s);
  await s.placeSf(id, pos);
  const dust = exactStack(await s.sf('LEAD_DUST', 32));
  const lead = named(/^lead ingot$/i);
  await addonWindow(s, pos, 'forge');
  const input = paper ? 10 : 19;
  for (let i = 0; i < 31; i++) await s.insert(dust, input, true);
  await s.bot.waitTicks(60);
  s.evidence.partialBatch = await s.bot.getWindow();
  const partial = s.evidence.partialBatch?.slots ?? [];
  const readyForFinalDust = count(partial, dust) === 31 || (paper && partial.some(item =>
    item.slot === 37 && item.lore.some(line => /^Progress:\s*31\s*\/\s*32$/.test(line.trim()))));
  await s.insert(dust, input);
  const result = await observeWindow(s, 'completedBatch', items => count(items, lead) >= 32, 400);
  s.evidence.retrieved = await takeStack(s, result, lead);
  return readyForFinalDust && !partial.some(lead)
    && s.evidence.retrieved?.count === 32 && !result?.slots.some(dust);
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
  ['InfinityExpansion — Infinity Reactor', infinityReactor],
  ['Networks — Blueprint-to-storage automation', networksBlueprint],
  ['Galactifun — Tier-One Rocket assembly', galactifunRocket],
  ['DynaTech — End Growth Chamber MK2', dynatechGrowth],
  ['FluffyMachines — Auto Ancient Altar', fluffyAltar],
  ['SlimeTinker — Smeltery alloy & cast steel', tinkerSmeltery],
  ['SlimefunWarfare — Element Forge alloying', warfareForge],
  ['Cultivation — Powered kitchen grill', cultivationGrill],
  ['FoxyMachines — Selectable gold refinery', foxyRefinery],
  ['Supreme — Tier III batch forge', supremeBatchForge],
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
