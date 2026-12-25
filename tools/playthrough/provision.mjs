import { execFile, spawn } from 'node:child_process';
import { createHash } from 'node:crypto';
import { createWriteStream } from 'node:fs';
import { copyFile, mkdir, mkdtemp, readFile, rename, rm, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { basename, dirname, join, resolve } from 'node:path';
import { once } from 'node:events';
import { setTimeout as delay } from 'node:timers/promises';
import { promisify } from 'node:util';

export const root = fileURLToPath(new URL('../..', import.meta.url));
export const cache = resolve(root, '.playthrough-cache');
const exec = promisify(execFile);
const minecraft = '26.3';
const fabricLoader = '0.20.1';
const fabricApi = '0.169.4+26.3';
const installer = '2.0.1';
export const baseline = {
  Paper: '1.20.6-151', Slimefun4: 'Dev/1160', FluffyMachines: 'Dev/10',
  Networks: 'Dev/4', SlimeTinker: 'Dev/7', Supreme: 'Dev/5',
  InfinityExpansion: 'Dev/144', Galactifun: 'Dev/90', DynaTech: 'Main/50',
  SlimefunWarfare: 'Dev/85', FoxyMachines: 'Dev/73',
};
// Cultivation on Paper 1.20.6: original Dev 11 fails with "Profile name must not be null";
// Guizhan builds 12 and 16 fail with NoSuchMethodError on KitchenObject.addWikiPage.
const pluginHashes = {
  Slimefun4: '8aa3ca4bcda767f04713511f2d2fb2be3be0a5a08a8f72543f1fbc4cbd773caa',
  FluffyMachines: '982876ce9b9c8007c04d642869b3f1149f722ed02eeb001202804ce5413543f7',
  Networks: '4e8319640ecefbfe0aed5952782b984541ce81c452bc8bf99ee237ace5296492',
  SlimeTinker: '7dffc883a39a1547df627f4e00e8827c59063c9a69e9a0612fc5f2f338f6c2a8',
  Supreme: '9e0015447035f6dc69896f2029821188da06cfac3cbada61259df3845ed8af33',
  InfinityExpansion: '852c36ba931854a67c39698fbc668392f2fc7d3a095ad3e4bf84be81420be120',
  Galactifun: '1eabf0e4348d807f0f3b58704f5ca2292671eba806738925f030167232ab0fb9',
  DynaTech: 'd82bfbfad244252d303d82364d23144a392f1a07d8d3af18f492b56cc4779df9',
  SlimefunWarfare: 'fde439e5b24e57648141e2a7117ae9c72fffd89002b07c987dabaee0051ebad0',
  FoxyMachines: '2540b4e4591e169dcc0232da4a5bf9038e1cfb36c037ba06d710be701afcea7f',
};
const pluginUrls = {
  InfinityExpansion: 'https://thebusybiscuit.github.io/builds/Mooy1/InfinityExpansion/master/InfinityExpansion-144.jar',
};
const paperHash = '4b011f5adb5f6c72007686a223174fce82f31aeb4b34faf4652abc840b47e640';
const manifestHash = '8a56e718e635b6285e362744be29149f3402cc6c';

async function download(url, path, hash) {
  const matches = async file => {
    try {
      const data = await readFile(file);
      return !hash || createHash(hash.length === 40 ? 'sha1' : 'sha256').update(data).digest('hex') === hash;
    } catch (error) {
      if (error.code === 'ENOENT') return false;
      throw error;
    }
  };
  if (await matches(path)) return path;
  await mkdir(dirname(path), { recursive: true });
  const temp = `${path}.${process.pid}.part`;
  try {
    await exec('curl', ['--fail', '--silent', '--show-error', '--location', '--retry', '2', '--max-time', '90', '--output', temp, url]);
    if (!(await matches(temp))) throw new Error(`Checksum mismatch for ${url}`);
    await rename(temp, path);
  } finally { await rm(temp, { force: true }); }
  return path;
}

async function parallel(items, operation) {
  const queue = [...items];
  return (await Promise.all(Array.from({ length: Math.min(8, queue.length) }, async () => {
    const results = [];
    while (queue.length) results.push(await operation(queue.shift()));
    return results;
  }))).flat();
}

async function paper(directory) {
  const stored = join(cache, 'downloads', 'paper');
  const jar = await download(`https://fill-data.papermc.io/v1/objects/${paperHash}/paper-${baseline.Paper}.jar`,
    join(stored, `paper-${baseline.Paper}.jar`), paperHash);
  await mkdir(join(directory, 'plugins'));
  await Promise.all(Object.entries(pluginHashes).map(async ([name, hash]) => {
    const version = baseline[name];
    const url = pluginUrls[name] ?? `https://blob.build/dl/${name}/${version}`;
    const artifact = await download(url, join(stored, name, `${version}.jar`), hash);
    await copyFile(artifact, join(directory, 'plugins', `${name}.jar`));
  }));
  return { jar };
}

async function client(directory) {
  const stored = join(cache, 'downloads', 'client');
  const assetRoot = join(stored, 'assets');
  const manifest = JSON.parse(await readFile(await download(
    `https://piston-meta.mojang.com/v1/packages/${manifestHash}/${minecraft}.json`, join(stored, '26.3.json'), manifestHash)));
  const metadata = manifest.assetIndex;
  const assets = JSON.parse(await readFile(await download(metadata.url, join(assetRoot, 'indexes', metadata.id + '.json'), metadata.sha1)));
  const linux = lib => lib.rules?.reduce((allowed, rule) => (!rule.os?.name || rule.os.name === 'linux') && !rule.features
    ? rule.action === 'allow' : allowed, false) ?? true;
  const artifacts = manifest.libraries.filter(linux).map(lib => lib.downloads.artifact);
  const [jar, libraries] = await Promise.all([
    download(manifest.downloads.client.url, join(stored, 'client.jar'), manifest.downloads.client.sha1),
    parallel(artifacts, artifact => download(artifact.url, join(stored, 'libraries', artifact.path), artifact.sha1)),
    parallel([...new Set(Object.entries(assets.objects)
      .filter(([key]) => !key.startsWith('minecraft/sounds/') && !key.startsWith('minecraft/lang/') || key === 'minecraft/lang/en_us.json')
      .map(([, asset]) => asset.hash))], hash => {
      const key = `${hash.slice(0, 2)}/${hash}`;
      return download(`https://resources.download.minecraft.net/${key}`, join(assetRoot, 'objects', key), hash);
    }),
  ]);
  const jars = [jar, ...libraries];
  const classes = join(directory, 'classes');
  const gameDir = join(directory, 'client');
  await Promise.all([mkdir(classes), mkdir(gameDir)]);
  await writeFile(join(gameDir, 'options.txt'), 'onboardAccessibility:false\npreferredGraphicsBackend:"opengl"\nsoundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:30\n');
  await exec('javac', ['-cp', jars.join(':'), '-d', classes, join(root, 'tools/playthrough/fabric-bot/PlaythroughBot.java')]);
  return { classes, jars, gameDir, assets: assetRoot, assetIndex: metadata.id };
}

async function fabric(directory) {
  const stored = join(cache, 'downloads', 'fabric');
  const api = `fabric-api-${fabricApi}.jar`;
  const [jar, apiJar, native] = await Promise.all([
    download(`https://meta.fabricmc.net/v2/versions/loader/${minecraft}/${fabricLoader}/${installer}/server/jar`, join(stored, 'fabric-server.jar')),
    download(`https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/${fabricApi}/${api}`, join(stored, api)),
    client(directory),
    exec('./gradlew', ['jar'], { cwd: root, maxBuffer: 8 * 1024 * 1024 })
      .then(result => writeFile(join(directory, 'gradle.log'), result.stdout + result.stderr)),
  ]);
  const properties = await readFile(join(root, 'gradle.properties'), 'utf8');
  const version = properties.match(/^version=(.+)$/m)?.[1].trim();
  const mod = join(root, 'build/libs', `slimefun-fabric-${version}.jar`);
  await mkdir(join(directory, 'mods'));
  await Promise.all([mod, apiJar].map(file => copyFile(file, join(directory, 'mods', basename(file)))));
  return { jar, native, version };
}

const flat = JSON.stringify({ biome: 'minecraft:plains', layers: [
  { block: 'minecraft:bedrock', height: 1 }, { block: 'minecraft:dirt', height: 2 }, { block: 'minecraft:grass_block', height: 1 },
], lakes: false, features: false, structure_overrides: [] });

export async function prepare(target) {
  const runs = join(cache, 'runs');
  await mkdir(runs, { recursive: true });
  const directory = await mkdtemp(join(runs, target + '-'));
  const port = target === 'paper' ? 25566 : 25565;
  const username = 'playthroughbot';
  await Promise.all([
    writeFile(join(directory, 'eula.txt'), 'eula=true\n'),
    writeFile(join(directory, 'server.properties'), [
      'server-ip=127.0.0.1', `server-port=${port}`, 'online-mode=false', 'enforce-secure-profile=false', 'white-list=false',
      'level-type=minecraft:flat', `generator-settings=${flat}`, 'force-gamemode=true', 'gamemode=survival',
      'difficulty=peaceful', 'spawn-protection=0', 'view-distance=4', 'simulation-distance=4', 'allow-flight=true',
      'generate-structures=false', 'level-seed=1', 'max-tick-time=-1', '',
    ].join('\n')),
  ]);
  return { target, directory, port, username, ...(target === 'paper' ? await paper(directory) : await fabric(directory)) };
}

export function startServer(config) {
  const { directory, jar, target } = config;
  const child = spawn('java', ['-Xms512M', '-Xmx2G', '-XX:+UseParallelGC', '-jar', jar, 'nogui'], { cwd: directory });
  const log = createWriteStream(join(directory, 'server.log'));
  child.stdout.pipe(log, { end: false });
  child.stderr.pipe(log, { end: false });
  child.stdin.on('error', () => {});
  child.on('close', () => log.end());
  let output = '';
  child.stdout.on('data', chunk => { output = (output + chunk).slice(-24000); });
  let failure;
  child.on('error', error => { failure = error; });
  const exited = once(child, 'close').catch(() => {});
  return {
    async ready() {
      const deadline = Date.now() + 180000;
      while (!/Done \([\d.]+s\)!/.test(output)) {
        if (failure) throw failure;
        if (child.exitCode !== null || child.signalCode || Date.now() > deadline) {
          throw new Error(`${target} did not boot; see ${directory}/server.log\n${output.slice(-1800)}`);
        }
        await delay(200);
      }
    },
    command(command) { child.stdin.write(command + '\n'); },
    async stop() {
      if (child.exitCode !== null || child.signalCode || !child.pid) return;
      child.stdin.write('stop\n');
      await Promise.race([exited, delay(12000, undefined, { ref: false })]);
      if (child.exitCode === null && !child.signalCode) child.kill('SIGTERM');
      await Promise.race([exited, delay(5000, undefined, { ref: false })]);
      if (child.exitCode === null && !child.signalCode) child.kill('SIGKILL');
      await exited;
    },
  };
}
