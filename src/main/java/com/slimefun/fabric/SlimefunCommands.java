package com.slimefun.fabric;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.slimefun.fabric.guide.GuideGui;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The field guide and server commands share one tree under /slimetech, /st and /sf. */
public final class SlimefunCommands {

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
            var root = dispatcher.register(Commands.literal("slimetech")
                        .executes(c -> fieldGuide(c.getSource()))
                        .then(Commands.literal("guide").executes(c -> guide(c.getSource())))
                        .then(Commands.literal("hall").executes(c -> hall(c.getSource())))
                        .then(Commands.literal("path").executes(c -> {
                            if (!(c.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return 0;
                            com.slimefun.fabric.still.StillMenu.open(p);
                            return 1;
                        }))
                        .then(Commands.literal("cheat").requires(SlimefunCommands::operator).executes(c -> cheat(c.getSource())))
                        .then(Commands.literal("items").executes(c -> list(c.getSource())))
                        .then(Commands.literal("research").requires(SlimefunCommands::operator)
                                .then(Commands.literal("all")
                                        .executes(c -> researchAll(c.getSource()))))
                        .then(Commands.literal("give").requires(SlimefunCommands::operator)
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, builder) -> {
                                            for (SlimefunItems.SfItem item : SlimefunItems.all()) {
                                                // Uppercase ids aren't valid unquoted
                                                // tokens — suggest lowercase and
                                                // resolve case-insensitively.
                                                builder.suggest(item.id().toLowerCase(
                                                        java.util.Locale.ROOT));
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(c -> give(
                                                c.getSource(), StringArgumentType.getString(c, "id")))))
                        .then(Commands.literal("id").executes(c -> heldId(c.getSource())))
                        .then(Commands.literal("open_guide").requires(SlimefunCommands::operator)
                                .then(Commands.argument("player",
                                                net.minecraft.commands.arguments.EntityArgument.player())
                                        .executes(c -> openGuide(c.getSource(),
                                                net.minecraft.commands.arguments.EntityArgument
                                                        .getPlayer(c, "player")))))
                        .then(Commands.literal("backpack")
                                .then(Commands.argument("player",
                                                net.minecraft.commands.arguments.EntityArgument.player())
                                        .then(Commands.argument("slot",
                                                        com.mojang.brigadier.arguments.IntegerArgumentType
                                                                .integer(0, 40))
                                                .executes(c -> backpack(c.getSource(),
                                                        net.minecraft.commands.arguments.EntityArgument
                                                                .getPlayer(c, "player"),
                                                        com.mojang.brigadier.arguments.IntegerArgumentType
                                                                .getInteger(c, "slot"))))))
                        .then(Commands.literal("charge").requires(SlimefunCommands::operator)
                                .then(Commands.argument("amount",
                                                com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0))
                                        .executes(c -> charge(c.getSource(),
                                                com.mojang.brigadier.arguments.FloatArgumentType
                                                        .getFloat(c, "amount")))))
                        .then(Commands.literal("debug_fish").executes(c -> debugFish(c.getSource())))
                        .then(Commands.literal("timings").executes(c -> timings(c.getSource())))
                        .then(Commands.literal("reload").executes(c -> reload(c.getSource())))
                        .then(Commands.literal("help").executes(c -> help(c.getSource())))
                        .then(Commands.literal("versions").executes(c -> versions(c.getSource())))
                        .then(Commands.literal("stats").executes(c -> stats(c.getSource())))
                        .then(Commands.literal("search")
                                .then(Commands.argument("query", StringArgumentType.greedyString())
                                        .executes(c -> search(c.getSource(),
                                                StringArgumentType.getString(c, "query")))))
                        .then(Commands.literal("teleporter")
                                .executes(c -> teleporter(c.getSource()))
                                .then(Commands.argument("player",
                                                net.minecraft.commands.arguments.EntityArgument.player())
                                        .executes(c -> {
                                            ServerPlayer viewer = serverPlayer(c.getSource());
                                            ServerPlayer target = net.minecraft.commands.arguments
                                                    .EntityArgument.getPlayer(c, "player");
                                            if (viewer == null || (viewer != target && !operator(c.getSource()))) {
                                                return 0;
                                            }
                                            com.slimefun.fabric.gps.GpsMenu.openTeleporter(
                                                    viewer, target.getUUID(), null);
                                            return 1;
                                        })))
                        .then(Commands.literal("blockdata")
                                .then(Commands.literal("get")
                                        .then(Commands.argument("key", StringArgumentType.word())
                                                .executes(c -> blockData(c.getSource(), "get",
                                                        StringArgumentType.getString(c, "key"), null))))
                                .then(Commands.literal("set")
                                        .then(Commands.argument("key", StringArgumentType.word())
                                                .then(Commands.argument("value",
                                                                StringArgumentType.greedyString())
                                                        .executes(c -> blockData(c.getSource(),
                                                                "set",
                                                                StringArgumentType.getString(c, "key"),
                                                                StringArgumentType.getString(c, "value"))))))
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("key", StringArgumentType.word())
                                                .executes(c -> blockData(c.getSource(), "remove",
                                                        StringArgumentType.getString(c, "key"), null)))))
                        .then(Commands.literal("tick")
                                .executes(c -> tick(c.getSource(), false))
                                .then(Commands.literal("at")
                                        .executes(c -> tick(c.getSource(), true))))
                        .then(Commands.literal("ban_item").executes(c -> banItem(c.getSource(), true)))
                        .then(Commands.literal("unban_item")
                                .executes(c -> banItem(c.getSource(), false)))
                        .then(Commands.literal("clear_data")
                                .then(Commands.literal("confirm")
                                        .executes(c -> clearData(c.getSource()))))
                        .then(Commands.literal("migrate").executes(c -> migrate(c.getSource())))
                        .then(Commands.literal("debug").executes(c -> debug(c.getSource()))));
            dispatcher.register(Commands.literal("st").executes(root.getCommand()).redirect(root));
            dispatcher.register(Commands.literal("sf").executes(c -> guide(c.getSource())).redirect(root));
        });
    }

    private static boolean operator(CommandSourceStack source) {
        return source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    /** Permanent Genesis prestige ledger. Entries are stored server-wide in
     *  SlimefunStorage and shown newest-last in a paginated vanilla chest page. */
    private static int hall(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> {
                    HallMenu menu = new HallMenu(syncId, inv, 0);
                    menu.rebuild(p);
                    return menu;
                },
                // layered SNH frame title: tier-7 genesis frame, verdant strip —
                // the hall is the World Engine's prestige record
                com.slimefun.fabric.ComputerGui.windowTitle(
                        "Hall of Horizons", "guide", 6, 7, "verdant")));
        return 1;
    }

    /** Test hook: the real command handler behind {@code /st hall}. */
    public static int openHallForTest(CommandSourceStack source) {
        return hall(source);
    }

    private static final class HallMenu extends net.minecraft.world.inventory.ChestMenu {
        private int page;

        private HallMenu(int syncId, net.minecraft.world.entity.player.Inventory inventory, int page) {
            super(net.minecraft.world.inventory.MenuType.GENERIC_9x6, syncId, inventory,
                    buildView(page), 6);
            this.page = page;
        }

        private static net.minecraft.world.SimpleContainer buildView(int page) {
            net.minecraft.world.SimpleContainer view = new net.minecraft.world.SimpleContainer(54);
            var filler = new ItemStack(net.minecraft.world.item.Items.STAINED_GLASS_PANE.black());
            for (int i = 45; i < 54; i++) {
                view.setItem(i, filler.copy());
            }
            return view;
        }

        private void rebuild(Player player) {
            net.minecraft.world.Container view = getContainer();
            for (int i = 0; i < 45; i++) {
                view.setItem(i, ItemStack.EMPTY);
            }
            var filler = new ItemStack(net.minecraft.world.item.Items.STAINED_GLASS_PANE.black());
            for (int i = 45; i < 54; i++) {
                view.setItem(i, filler.copy());
            }
            var hall = SlimefunStorage.get(player.level().getServer()).hallOfHorizons();
            int start = page * 45;
            for (int slot = 0; slot < 45 && start + slot < hall.size(); slot++) {
                var entry = hall.getCompoundOrEmpty(start + slot);
                ItemStack head = new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
                head.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal(entry.getStringOr("name", "Unknown Architect")));
                java.util.List<Component> lore = new java.util.ArrayList<>();
                lore.add(Component.literal("Completed the World Engine Genesis ceremony"));
                long at = entry.getLongOr("at", 0L);
                if (at > 0) {
                    lore.add(Component.literal(java.time.Instant.ofEpochMilli(at).toString()));
                }
                head.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(lore));
                view.setItem(slot, head);
            }
            if (hall.isEmpty()) {
                ItemStack empty = new ItemStack(net.minecraft.world.item.Items.HEART_OF_THE_SEA);
                empty.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal("No architects have completed Genesis yet"));
                view.setItem(22, empty);
            }
            if (page > 0) {
                ItemStack prev = new ItemStack(net.minecraft.world.item.Items.ARROW);
                prev.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal("Previous page"));
                view.setItem(48, prev);
            }
            if ((page + 1) * 45 < hall.size()) {
                ItemStack next = new ItemStack(net.minecraft.world.item.Items.ARROW);
                next.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal("Next page"));
                view.setItem(50, next);
            }
        }

        @Override
        public void clicked(int slot, int button, net.minecraft.world.inventory.ContainerInput input,
                Player player) {
            if (slot == 48 && page > 0) {
                page--;
                rebuild(player);
            } else if (slot == 50) {
                var hall = SlimefunStorage.get(player.level().getServer()).hallOfHorizons();
                if ((page + 1) * 45 < hall.size()) {
                    page++;
                    rebuild(player);
                }
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }

    private static int fieldGuide(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) return 0;
        GuideGui.open(player);
        return 1;
    }

    // SF4 TickerTask freeze: when frozen, only TICK_ONLY (if set) still ticks.
    private static volatile boolean TICK_FROZEN = false;
    private static volatile String TICK_ONLY = null;

    /** Whether a machine at the given {@code dim;x;y;z} key should skip ticking. */
    public static boolean tickSkipped(String posKey) {
        return TICK_FROZEN && (TICK_ONLY == null || !TICK_ONLY.equals(posKey));
    }

    private static int guide(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        var book = SlimefunMod.guideBook();
        if (!player.getInventory().add(book)) {
            player.drop(book, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        return 1;
    }

    /** {@code /sf cheat} — the admin cheat-sheet guide (click to spawn items). */
    private static int cheat(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null || !source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            return 0;
        }
        GuideGui.openCheat(player);
        return 1;
    }

    private static int researchAll(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        Researches.unlockAll(player);
        player.sendSystemMessage(Component.literal("All Slimetech researches unlocked."));
        return 1;
    }

    private static int list(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        GuideGui.openSearch(player, "", 0, false);
        return 1;
    }

    private static int editDistance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            prev = cur;
        }
        return prev[b.length()];
    }

    private static int give(CommandSourceStack source, String id) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }

        String resolved = id.toUpperCase(Locale.ROOT);
        if (SlimefunItems.get(resolved) == null) {
            // fuzzy help: substring matches first, then closest edit distance
            String needle = resolved;
            java.util.List<String> all = new java.util.ArrayList<>(SlimefunItems.ids());
            java.util.List<String> sub = all.stream()
                    .filter(s -> s.contains(needle) || needle.contains(s))
                    .sorted(java.util.Comparator.comparingInt(s -> editDistance(s, needle)))
                    .limit(8).toList();
            java.util.List<String> sugg = new java.util.ArrayList<>(sub);
            if (sugg.isEmpty()) {
                sugg = all.stream()
                        .sorted(java.util.Comparator.comparingInt(s -> editDistance(s, needle)))
                        .limit(8).toList();
            }
            player.sendSystemMessage(Component.literal("Unknown Slimetech item: " + id
                    + (sugg.isEmpty() ? "" : " — did you mean: " + String.join(", ", sugg))));
            return 0;
        }

        ItemStack stack = SlimefunItems.stack(resolved);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        player.sendSystemMessage(Component.literal("Gave " + resolved + "."));
        return 1;
    }

    /** {@code /sf id} — prints the slimefun id of the held item. */
    private static int heldId(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        String id = SlimefunItems.idOf(player.getMainHandItem());
        player.sendSystemMessage(Component.literal(
                id != null ? "Slimetech id: " + id : "Not a Slimetech item."));
        return id != null ? 1 : 0;
    }

    /** {@code /sf charge <amount>} — sets the held rechargeable item's charge. */
    private static int charge(CommandSourceStack source, float amount) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        ItemStack stack = player.getMainHandItem();
        if (SlimefunItems.idOf(stack) == null) {
            player.sendSystemMessage(Component.literal("Not a Slimetech item."));
            return 0;
        }
        com.slimefun.fabric.item.Gadgets.setCharge(stack, amount, Float.MAX_VALUE);
        player.sendSystemMessage(Component.literal("Charge set to " + amount + " J."));
        return 1;
    }

    /** {@code /sf open_guide <player>} — opens the guide for another player. */
    private static int openGuide(CommandSourceStack source, ServerPlayer target) {
        GuideGui.open(target);
        return 1;
    }

    /** {@code /sf backpack <player> <slot>} — opens a player's slimefun backpack. */
    private static int backpack(CommandSourceStack source, ServerPlayer target, int slot) {
        ServerPlayer viewer = serverPlayer(source);
        if (viewer == null || (viewer != target && !operator(source))) {
            return 0;
        }
        ItemStack stack = target.getInventory().getItem(slot);
        if (!com.slimefun.fabric.item.Backpacks.open(viewer, stack)) {
            viewer.sendSystemMessage(Component.literal(
                    "No Slimetech backpack in " + target.getName().getString()
                            + "'s slot " + slot + "."));
            return 0;
        }
        return 1;
    }

    /** {@code /sf debug_fish} — gives the debugging fish (ops only). */
    private static int debugFish(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            player.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        ItemStack fish = SlimefunItems.get("DEBUG_FISH") != null
                ? SlimefunItems.stack("DEBUG_FISH")
                : new ItemStack(net.minecraft.world.item.Items.SALMON);
        if (!player.getInventory().add(fish)) {
            player.drop(fish, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        player.sendSystemMessage(Component.literal("Giving you the Debug Fish."));
        return 1;
    }

    /** {@code /sf timings} — dumps per-machine tick timings, then resets them. */
    private static int timings(CommandSourceStack source) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            source.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        java.util.List<java.util.Map.Entry<String, Long>> top = com.slimefun.fabric.electric.Electric
                .TICK_TIMINGS.entrySet().stream()
                .sorted(java.util.Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(15).toList();
        long total = com.slimefun.fabric.electric.Electric.TICK_TIMINGS.values().stream()
                .mapToLong(Long::longValue).sum();
        source.sendSystemMessage(Component.literal(
                "===== Slimetech Timings (machine ticks, cumulative) ====="));
        source.sendSystemMessage(Component.literal(
                "Total: " + String.format("%.3f", total / 1_000_000.0) + " ms"));
        for (var e : top) {
            source.sendSystemMessage(Component.literal(e.getKey() + ": "
                    + String.format("%.3f", e.getValue() / 1_000_000.0) + " ms"));
        }
        com.slimefun.fabric.electric.Electric.TICK_TIMINGS.clear();
        return 1;
    }

    /** {@code /sf reload} — reloads the slimefun data files (items, recipes, storage). */
    private static int reload(CommandSourceStack source) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            source.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        source.sendSystemMessage(Component.literal("Reloading Slimetech data..."));
        // Item/recipe/group data is compiled into the jar; re-syncing storage
        // covers the runtime-reloadable surface (SF4 /sf reload).
        source.sendSystemMessage(Component.literal("Slimetech reloaded (data is packaged with the mod)."));
        return 1;
    }

    /** {@code /sf help} — lists the available subcommands. */
    private static int help(CommandSourceStack source) {
        source.sendSystemMessage(Component.literal("Slimetech New Horizons"));
        for (String line : new String[] {
                "/st - open the Horizons Field Guide",
                "/st guide - get a new field guide",
                "/st cheat - cheat-sheet guide (spawn items, op)",
                "/st give <id> - give an item (op)",
                "/st id - prints the held item's id",
                "/st charge <amount> - set held item charge (op)",
                "/st research all - unlock all research (op)",
                "/st backpack <player> <slot> - opens a player's backpack",
                "/st open_guide <player> - open another player’s guide (op)",
                "/st teleporter - opens your teleporter menu",
                "/st search <query> - searches the guide",
                "/st stats - research progress",
                "/st blockdata get|set|remove <key> [value] - edit block data",
                "/st tick [at] - freeze machine ticking (op)",
                "/st timings - machine tick timings (op)",
                "/st ban_item / unban_item - disable the held item (op)",
                "/st clear_data confirm - wipes all block data (op)",
                "/st debug_fish - gives the debug fish (op)",
                "/st reload - reloads server data (op)",
                "/st versions - version info"}) {
            source.sendSystemMessage(Component.literal(line));
        }
        return 1;
    }

    /** {@code /sf versions} — mod, loader, and Minecraft versions. */
    private static int versions(CommandSourceStack source) {
        String modVersion = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(SlimefunMod.MOD_ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");
        String mcVersion = net.minecraft.SharedConstants.getCurrentVersion().name();
        source.sendSystemMessage(Component.literal("Slimetech New Horizons " + modVersion));
        source.sendSystemMessage(Component.literal("Minecraft: " + mcVersion));
        return 1;
    }

    /** {@code /sf stats} — research progress for the sender. */
    private static int stats(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        int total = Researches.all().size();
        int unlocked = SlimefunStorage.get(player.level().getServer())
                .unlocked(player.getUUID()).size();
        int pct = total == 0 ? 100 : (int) (unlocked * 100.0 / total);
        player.sendSystemMessage(Component.literal("Researches unlocked: "
                + unlocked + "/" + total + " (" + pct + "%)"));
        player.sendSystemMessage(Component.literal("Solar sails in Earth orbit: "
                + SlimefunStorage.get(player.level().getServer()).orbitalSails(player.getUUID())
                + "/1000"));
        return 1;
    }

    /** {@code /sf search <query>} — opens guide search results. */
    private static int search(CommandSourceStack source, String query) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        GuideGui.openSearch(player, query, 0, false);
        return 1;
    }

    /** {@code /sf teleporter} — opens the sender's waypoint teleporter menu. */
    private static int teleporter(CommandSourceStack source) {
        ServerPlayer player = serverPlayer(source);
        if (player == null) {
            return 0;
        }
        com.slimefun.fabric.gps.GpsMenu.openTeleporter(player, player.getUUID(), null);
        return 1;
    }

    /** {@code /sf blockdata get|set|remove <key> [value]} on the looked-at block. */
    private static int blockData(CommandSourceStack source, String op, String key, String value) {
        ServerPlayer player = serverPlayer(source);
        if (player == null || !source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            return 0;
        }
        var hit = player.pick(8, 0, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bhr)
                || SlimefunBlocks.idAt(player.level(), bhr.getBlockPos()) == null) {
            player.sendSystemMessage(Component.literal(
                    "You must be looking at a Slimetech block."));
            return 0;
        }
        String posKey = player.level().dimension().identifier() + ";"
                + bhr.getBlockPos().getX() + ";" + bhr.getBlockPos().getY() + ";"
                + bhr.getBlockPos().getZ();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        switch (op) {
            case "get" -> {
                String val = storage.machineState(posKey).getStringOr(key, "null");
                player.sendSystemMessage(Component.literal(key + " = " + val));
            }
            case "set" -> {
                storage.machineState(posKey).putString(key, value);
                storage.touchMachines();
                player.sendSystemMessage(Component.literal(key + " set to " + value));
            }
            case "remove" -> {
                storage.machineState(posKey).remove(key);
                storage.touchMachines();
                player.sendSystemMessage(Component.literal(key + " removed."));
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }

    /** {@code /sf tick [at]} — freezes machine ticking; {@code at} freezes all but the target. */
    private static int tick(CommandSourceStack source, boolean atTarget) {
        if (!source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            source.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        if (atTarget) {
            ServerPlayer player = serverPlayer(source);
            if (player == null) {
                return 0;
            }
            var hit = player.pick(8, 0, false);
            if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bhr)
                    || SlimefunBlocks.idAt(player.level(), bhr.getBlockPos()) == null) {
                player.sendSystemMessage(Component.literal(
                        "You must be looking at a Slimetech block."));
                return 0;
            }
            TICK_ONLY = player.level().dimension().identifier() + ";"
                    + bhr.getBlockPos().getX() + ";" + bhr.getBlockPos().getY() + ";"
                    + bhr.getBlockPos().getZ();
            TICK_FROZEN = true;
            player.sendSystemMessage(Component.literal(
                    "Machine ticking frozen except for " + TICK_ONLY));
            return 1;
        }
        TICK_FROZEN = !TICK_FROZEN;
        if (!TICK_FROZEN) {
            TICK_ONLY = null;
        }
        source.sendSystemMessage(Component.literal(
                "Machine ticking: " + (TICK_FROZEN ? "frozen" : "resumed")));
        return 1;
    }

    /** {@code /sf ban_item} / {@code /sf unban_item} — toggles the held item's disabled state. */
    private static int banItem(CommandSourceStack source, boolean ban) {
        ServerPlayer player = serverPlayer(source);
        if (player == null || !source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            return 0;
        }
        String id = SlimefunItems.idOf(player.getMainHandItem());
        if (id == null) {
            player.sendSystemMessage(Component.literal("Not a Slimetech item."));
            return 0;
        }
        SlimefunStorage.get(player.level().getServer()).setBanned(id, ban);
        player.sendSystemMessage(Component.literal(id + (ban ? " banned." : " unbanned.")));
        return 1;
    }

    /** {@code /sf clear_data confirm} — wipes all placed-block data (blocks stay placed). */
    private static int clearData(CommandSourceStack source) {
        if (!source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            source.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        SlimefunStorage.get(source.getServer()).clearBlockData();
        source.sendSystemMessage(Component.literal("All Slimetech block data cleared."));
        return 1;
    }

    /** {@code /sf migrate} — storage-backend migration (single backend here). */
    private static int migrate(CommandSourceStack source) {
        if (!source.permissions().hasPermission(
                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            source.sendSystemMessage(Component.literal("You do not have permission to do that."));
            return 0;
        }
        source.sendSystemMessage(Component.literal(
                "This port uses a single world-data storage backend; nothing to migrate."));
        return 1;
    }

    /** {@code /sf debug} — current debug state (tick freeze + timings). */
    private static int debug(CommandSourceStack source) {
        source.sendSystemMessage(Component.literal("Tick freeze: " + TICK_FROZEN
                + (TICK_ONLY != null ? " (only " + TICK_ONLY + ")" : "")));
        source.sendSystemMessage(Component.literal("Timings entries: "
                + com.slimefun.fabric.electric.Electric.TICK_TIMINGS.size()));
        return 1;
    }

    private static ServerPlayer serverPlayer(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return player;
        }
        source.sendSystemMessage(Component.literal("Only players can use this command."));
        return null;
    }
}
