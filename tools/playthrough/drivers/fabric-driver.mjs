import { spawn } from 'node:child_process';
import { createWriteStream } from 'node:fs';
import { createInterface } from 'node:readline';
import { join, delimiter } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { createHash } from 'node:crypto';

export class FabricDriver {
  pending = new Map();
  sequence = 0;

  async connect({ port, username, directory, native }) {
    const log = createWriteStream(join(directory, 'client.log'));
    const uuid = createHash('md5').update(`OfflinePlayer:${username}`).digest();
    uuid[6] = (uuid[6] & 15) | 48;
    uuid[8] = (uuid[8] & 63) | 128;
    this.process = spawn('xvfb-run', ['-a', '-s', '-screen 0 960x540x24',
      'java', '-Xmx2G', '-XX:+UseParallelGC', '--enable-native-access=ALL-UNNAMED',
      '-cp', [native.classes, ...native.jars].join(delimiter), 'PlaythroughBot',
      '--gameDir', native.gameDir, '--assetsDir', native.assets, '--assetIndex', native.assetIndex,
      '--version', '26.3', '--username', username, '--uuid', uuid.toString('hex'), '--accessToken', '0',
      '--width', '640', '--height', '360', '--quickPlayMultiplayer', `127.0.0.1:${port}`,
    ], { cwd: directory, detached: true, env: { ...process.env, LIBGL_ALWAYS_SOFTWARE: '1' } });
    this.closed = new Promise(resolve => this.process.once('close', resolve));
    this.process.stderr.pipe(log, { end: false });
    this.process.once('close', () => log.end());
    this.process.stdin.on('error', () => {});
    const fail = error => {
      this.failure = error;
      for (const pending of this.pending.values()) pending.reject(error);
    };
    this.process.on('error', fail);
    this.process.on('exit', code => fail(new Error(`Fabric client exited (${code}); see ${directory}/client.log`)));
    createInterface({ input: this.process.stdout }).on('line', line => {
      let reply;
      try { reply = JSON.parse(line); } catch {
        log.write(line + '\n');
        return;
      }
      const pending = this.pending.get(reply.id);
      if (!pending) return;
      if (reply.error) pending.reject(new Error(reply.error));
      else pending.resolve(reply.result);
    });
    const deadline = Date.now() + 45000;
    while (!(await this.rpc('ready'))) {
      if (Date.now() > deadline) throw new Error(`Fabric login timed out; see ${directory}/client.log`);
      await delay(300);
    }
  }

  rpc(op, ...args) {
    if (this.failure) return Promise.reject(this.failure);
    const id = ++this.sequence;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error(`Fabric client RPC timed out: ${op}`)), 15000);
      this.pending.set(id, { resolve, reject });
      this.process.stdin.write(JSON.stringify({ id, op, args }) + '\n');
      this.pending.get(id).timer = timer;
    }).finally(() => {
      clearTimeout(this.pending.get(id)?.timer);
      this.pending.delete(id);
    });
  }
  command(command) { return this.rpc('command', command.replace(/^\//, '')); }
  chat(message) { return this.rpc('chat', message); }
  getInventory() { return this.rpc('getInventory'); }
  selectSlot(slot) { return this.rpc('selectSlot', slot); }
  useHeldItem() { return this.rpc('useHeldItem'); }
  async placeBlock(pos, face) {
    const dest = pos.map((v, i) => v + face[i]);
    const previous = await this.rpc('block', dest);
    await this.rpc('setSneak', true);
    try {
      await this.waitTicks(2);
      await this.rightClickBlock(pos, face);
      await this.waitTicks(4);
      const current = await this.rpc('block', dest);
      if (current === previous) throw new Error(`Server did not place a block at ${dest} (still ${current})`);
      return current;
    } finally {
      await this.rpc('setSneak', false);
      await this.waitTicks(2);
    }
  }
  rightClickBlock(pos, face = [0, 1, 0]) { return this.rpc('rightClickBlock', pos, face); }
  async breakBlock(pos) {
    const before = await this.rpc('block', pos);
    await this.rpc('startBreak', pos);
    try {
      for (let tick = 0; tick < 120; tick += 2) {
        await this.waitTicks(2);
        const block = await this.rpc('block', pos);
        if (block !== before) return block;
        await this.rpc('continueBreak', pos);
      }
      throw new Error(`Block at ${pos} did not break (still ${before})`);
    } finally { await this.rpc('stopBreak'); }
  }
  async openBlock(pos, face) { await this.rightClickBlock(pos, face); await this.waitTicks(5); return this.getWindow(); }
  clickSlot(slot, button = 0) { return this.rpc('clickSlot', slot, button); }
  moveItemToContainer(from, to, single = false) { return this.rpc('moveItemToContainer', from, to, single); }
  closeWindow() { return this.rpc('closeWindow'); }
  async getWindow() { return (await this.rpc('getWindow')) ?? null; }
  drainChat() { return this.rpc('drainChat'); }
  async waitTicks(ticks) { await delay(ticks * 50); }
  async disconnect() {
    if (!this.process) return;
    if (!this.failure) {
      const stopping = this.rpc('disconnect').catch(() => {});
      this.process.stdin.end();
      await Promise.race([stopping, delay(1000, undefined, { ref: false })]);
    }
    if (!this.process.pid) return;
    for (const signal of ['SIGTERM', 'SIGKILL']) {
      const closed = await Promise.race([this.closed.then(() => true), delay(3000, false, { ref: false })]);
      if (closed) return;
      try { process.kill(-this.process.pid, signal); } catch (error) {
        if (error.code !== 'ESRCH') throw error;
      }
    }
    await this.closed;
  }
}
