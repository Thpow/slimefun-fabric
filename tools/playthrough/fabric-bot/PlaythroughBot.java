import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class PlaythroughBot {
    private static final Gson JSON = new Gson();
    private static final Field MESSAGES = chatMessages();
    private static GuiMessage lastMessage;

    public static void main(String[] args) {
        var replies = new PrintWriter(new FileOutputStream(FileDescriptor.out), true);
        System.setOut(System.err);
        Thread.ofPlatform().daemon().name("Playthrough RPC").start(() -> {
            try (var input = new BufferedReader(new InputStreamReader(System.in))) {
                for (String line; (line = input.readLine()) != null;) {
                    var request = JSON.fromJson(line, JsonObject.class);
                    var response = new JsonObject();
                    response.add("id", request.get("id"));
                    try {
                        String op = request.get("op").getAsString();
                        JsonArray params = request.getAsJsonArray("args");
                        var minecraft = Minecraft.getInstance();
                        Object result = minecraft == null ? null
                            : minecraft.submit(() -> dispatch(minecraft, op, params)).join();
                        response.add("result", JSON.toJsonTree(result));
                    } catch (Exception exception) {
                        var cause = exception.getCause();
                        response.addProperty("error", (cause == null ? exception : cause).toString());
                    }
                    replies.println(JSON.toJson(response));
                }
            } catch (Exception error) {
                error.printStackTrace(System.err);
            }
            System.exit(0);
        });
        net.minecraft.client.main.Main.main(args);
    }

    private static Object dispatch(Minecraft game, String op, JsonArray args) {
        var player = game.player;
        boolean ready = player != null && game.level != null && game.gameMode != null;
        if (op.equals("ready")) return ready;
        if (op.equals("disconnect")) {
            game.stop();
            return true;
        }
        if (!ready) throw new IllegalStateException("Not connected");
        var mode = game.gameMode;
        var inventory = player.getInventory();
        return switch (op) {
            case "command" -> { player.connection.sendCommand(args.get(0).getAsString()); yield true; }
            case "chat" -> { player.connection.sendChat(args.get(0).getAsString()); yield true; }
            case "getInventory" -> {
                var result = new ArrayList<>();
                for (int i = 0; i < 36; i++) {
                    if (!inventory.getItem(i).isEmpty()) result.add(stack(inventory.getItem(i), i));
                }
                yield result;
            }
            case "selectSlot" -> {
                int slot = args.get(0).getAsInt();
                if (slot >= 9) {
                    mode.handleContainerInput(0, slot, inventory.getSelectedSlot(), ContainerInput.SWAP, player);
                } else inventory.setSelectedSlot(slot);
                yield true;
            }
            case "useHeldItem" -> mode.useItem(player, InteractionHand.MAIN_HAND).toString();
            case "setSneak" -> { game.options.keyShift.setDown(args.get(0).getAsBoolean()); yield true; }
            case "rightClickBlock" -> {
                var target = pos(args.get(0));
                var face = direction(args.get(1));
                var hit = Vec3.atCenterOf(target).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
                yield mode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, target, false)).toString();
            }
            case "startBreak" -> mode.startDestroyBlock(pos(args.get(0)), Direction.UP);
            case "continueBreak" -> mode.continueDestroyBlock(pos(args.get(0)), Direction.UP);
            case "stopBreak" -> { mode.stopDestroyBlock(); yield true; }
            case "block" -> BuiltInRegistries.BLOCK.getKey(game.level.getBlockState(pos(args.get(0))).getBlock()).getPath();
            case "clickSlot" -> {
                var menu = player.containerMenu;
                mode.handleContainerInput(menu.containerId, args.get(0).getAsInt(), args.get(1).getAsInt(), ContainerInput.PICKUP, player);
                yield true;
            }
            case "moveItemToContainer" -> {
                var menu = player.containerMenu;
                int source = -1;
                for (var slot : menu.slots) {
                    if (slot.container == inventory && slot.getContainerSlot() == args.get(0).getAsInt()) {
                        source = slot.index;
                        break;
                    }
                }
                if (source < 0 || source == args.get(1).getAsInt()) throw new IllegalStateException("No accessible inventory source");
                mode.handleContainerInput(menu.containerId, source, 0, ContainerInput.PICKUP, player);
                mode.handleContainerInput(menu.containerId, args.get(1).getAsInt(), args.get(2).getAsBoolean() ? 1 : 0, ContainerInput.PICKUP, player);
                if (!menu.getCarried().isEmpty()) mode.handleContainerInput(menu.containerId, source, 0, ContainerInput.PICKUP, player);
                yield true;
            }
            case "closeWindow" -> { if (player.containerMenu != player.inventoryMenu) player.closeContainer(); yield true; }
            case "getWindow" -> {
                if (!(game.gui.screen() instanceof AbstractContainerScreen<?> screen)) yield null;
                var menu = screen.getMenu();
                var stacks = new ArrayList<>();
                int size = 0;
                for (var slot : menu.slots) {
                    if (slot.container == inventory) continue;
                    size++;
                    if (slot.hasItem()) stacks.add(stack(slot.getItem(), slot.index));
                }
                yield Map.of("title", screen.getTitle().getString(), "size", size, "slots", stacks);
            }
            case "drainChat" -> drainChat(game);
            default -> throw new IllegalArgumentException("Unknown operation " + op);
        };
    }

    private static Map<String, Object> stack(ItemStack stack, int slot) {
        var lore = stack.get(DataComponents.LORE);
        return Map.of("slot", slot, "type", BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(),
            "name", stack.getHoverName().getString(), "count", stack.getCount(),
            "lore", lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList());
    }

    private static BlockPos pos(JsonElement value) {
        var xyz = value.getAsJsonArray();
        return new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
    }

    private static Direction direction(JsonElement value) {
        var pos = pos(value);
        for (var direction : Direction.values()) {
            if (direction.getStepX() == pos.getX() && direction.getStepY() == pos.getY() && direction.getStepZ() == pos.getZ()) return direction;
        }
        throw new IllegalArgumentException("Not a block face: " + value);
    }

    private static Field chatMessages() {
        try {
            var field = ChatComponent.class.getDeclaredField("allMessages");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> drainChat(Minecraft game) {
        try {
            var messages = (List<GuiMessage>) MESSAGES.get(game.gui.hud.getChat());
            var result = new ArrayList<String>();
            for (var message : messages) {
                if (message == lastMessage) break;
                result.add(message.content().getString());
            }
            if (!messages.isEmpty()) lastMessage = messages.getFirst();
            return result.reversed();
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
