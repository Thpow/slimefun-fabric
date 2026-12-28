package com.slimefun.fabric;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

final class TinkerCommands {

    private TinkerCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = dispatcher.register(literal("toolcraft")
                .executes(TinkerCommands::usage)
                .then(literal("AddExp").requires(TinkerCommands::isAdmin)
                        .then(argument("amount", integer(1)).executes(TinkerCommands::addExp)))
                .then(literal("GenerateItem").requires(TinkerCommands::isAdmin)
                        .then(generate("Armour", "plateMat", "gambesonMat", "linksMat"))
                        .then(generate("Tool", "headMat", "binderMat", "rodMat"))));
        for (String alias : new String[] {"slimetinker", "tinker"}) {
            dispatcher.register(literal(alias).executes(TinkerCommands::usage).redirect(root));
        }
    }

    private static boolean isAdmin(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    private static int usage(CommandContext<CommandSourceStack> context) {
        context.getSource().sendFailure(Component.literal(
                "Usage: /toolcraft AddExp <amount> or /toolcraft GenerateItem <Armour|Tool> <type> <material1> <material2> <material3>"));
        return 0;
    }

    private static int addExp(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (!TinkerProgression.isTool(stack) && !TinkerProgression.isArmour(stack)) {
            context.getSource().sendFailure(Component.literal("Hold an assembled tool or armour piece."));
            return 0;
        }
        TinkerProgression.addExp(stack, getInteger(context, "amount"), player, false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> generate(
            String kind, String first, String second, String third) {
        return literal(kind).then(argument("type", word())
                .then(argument(first, word()).then(argument(second, word()).then(argument(third, word())
                        .executes(c -> generateItem(c, kind.equals("Armour"), first, second, third))))));
    }

    private static int generateItem(CommandContext<CommandSourceStack> context, boolean armour,
            String first, String second, String third) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        String type = upper(context, "type");
        if (!armour && type.equals("PICKAXE")) {
            type = "PICK";
        }
        ItemStack stack = armour ? TinkerTools.buildArmour(
                part("PART_PLATES_" + type + upper(context, first)),
                part("PART_GAMBESON_" + upper(context, second)),
                part("PART_LINKS_" + upper(context, third)))
                : TinkerTools.buildTool(
                        part("PART_HEAD_" + type + upper(context, first)),
                        part("PART_BINDING_" + upper(context, second)),
                        part("PART_ROD_" + upper(context, third)));
        if (stack.isEmpty()) {
            context.getSource().sendFailure(Component.literal("Invalid assembled-tool type or materials."));
            return 0;
        }
        if (!player.getInventory().add(stack)) {
            context.getSource().sendFailure(Component.literal("Not enough room in your inventory."));
            return 0;
        }
        return 1;
    }

    private static ItemStack part(String id) {
        return SlimefunItems.get(id) == null ? ItemStack.EMPTY : SlimefunItems.stack(id);
    }

    private static String upper(CommandContext<CommandSourceStack> context, String argument) {
        return getString(context, argument).toUpperCase(Locale.ROOT);
    }
}
