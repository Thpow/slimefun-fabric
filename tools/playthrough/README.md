# Slimefun TCP playthrough

From the repo root:

```sh
npm ci --prefix tools/playthrough && node tools/playthrough/run.mjs
```

Requires Node 22+, Java 25 (including `javac`), curl, and Linux with
Xvfb, xauth and Mesa software OpenGL for the stock Fabric-side client.
Ports 25565 (Fabric) and 25566 (Paper) must be free. Running the tool
accepts the Minecraft EULA for the two disposable servers. They bind
only to loopback and run in offline mode.

Use `--target paper` or `--target fabric` to debug just one target. Each
target starts with a fresh world in `.playthrough-cache/runs/`; downloaded
artifacts are reused. The script writes `tools/playthrough/REPORT.md`
and `.playthrough-cache/report.json`; inspect the run directories for
server logs and the Fabric client log.

The same survival scenarios use administrative item provisioning and
teleportation to skip resource gathering and travel. On Paper, plugin
items come from `/sf give <bot> <id> [amount]`; Fabric's equivalent is
`/sf give <id>`. Vanilla supplies use `/give`. All world placements,
crafting clicks, inventory transfers, machine ticks and breaks go
through the live servers; the harness never sets machine state.
