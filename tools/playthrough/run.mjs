import { execFile } from 'node:child_process';
import { mkdir } from 'node:fs/promises';
import { join } from 'node:path';
import { promisify } from 'node:util';
import { setTimeout as delay } from 'node:timers/promises';
import { PaperDriver } from './drivers/paper-driver.mjs';
import { FabricDriver } from './drivers/fabric-driver.mjs';
import { runScenarios } from './scenarios.mjs';
import { baseline, cache, prepare, root, startServer } from './provision.mjs';
import { writeReport } from './diff.mjs';

const exec = promisify(execFile);
const args = process.argv.slice(2);
const target = args.length ? args[1] : 'both';
if ((args.length && (args.length !== 2 || args[0] !== '--target')) || !['both', 'paper', 'fabric'].includes(target)) {
  console.error('Usage: node tools/playthrough/run.mjs [--target both|paper|fabric]');
  process.exit(2);
}
const [revision, changes] = await Promise.all([
  exec('git', ['rev-parse', 'HEAD'], { cwd: root }),
  exec('git', ['status', '--porcelain', '--', 'src', 'build.gradle', 'gradle.properties'], { cwd: root }),
]);
const metadata = { timestamp: new Date().toISOString(), fabricSha: revision.stdout.trim(), fabricDirty: Boolean(changes.stdout.trim()), baseline };
const targets = {};
let interrupted = false;
let shutdown = async () => {};
for (const [signal, exitCode] of [['SIGINT', 130], ['SIGTERM', 143]]) {
  process.on(signal, async () => {
    if (interrupted) return;
    interrupted = true;
    try { await shutdown(); } finally { process.exit(exitCode); }
  });
}
for (const side of target === 'both' ? ['paper', 'fabric'] : [target]) {
  const outcome = targets[side] = { results: [] };
  let server;
  let bot;
  let stopping;
  shutdown = () => stopping ??= (async () => {
    try {
      if (bot) await bot.disconnect().catch(error => {
        outcome.error ??= `Client shutdown: ${error.message}`;
        process.exitCode = 1;
      });
    } finally {
      if (server) await server.stop().catch(error => {
        outcome.error ??= `Server shutdown: ${error.message}`;
        process.exitCode = 1;
      });
    }
  })();
  try {
    console.log(`Preparing ${side}…`);
    const config = await prepare(side);
    if (interrupted) break;
    outcome.directory = config.directory;
    if (config.version) outcome.version = config.version;
    server = startServer(config);
    await server.ready();
    if (interrupted) break;
    server.command(`op ${config.username}`);
    await delay(1500);
    if (interrupted) break;
    bot = side === 'paper' ? new PaperDriver() : new FabricDriver();
    await bot.connect(config);
    console.log(`${side}: logged in (TCP 127.0.0.1:${config.port})`);
    await bot.waitTicks(20);
    outcome.results = await runScenarios(bot, config, result => {
      console.log(`${side}: ${result.name} — ${result.status}${result.error ? `: ${result.error}` : ''}`);
    });
  } catch (error) {
    outcome.error = error.message;
    console.error(`${side}: ${outcome.error}`);
    process.exitCode = 1;
  } finally {
    await shutdown();
  }
  if (interrupted) break;
}
if (!interrupted) {
  await mkdir(cache, { recursive: true });
  const output = join(root, 'tools/playthrough/REPORT.md');
  await writeReport({ metadata, targets, output, raw: join(cache, 'report.json') });
  console.log(`Report: ${output}`);
}
