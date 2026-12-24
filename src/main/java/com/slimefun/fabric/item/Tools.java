package com.slimefun.fabric.item;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.Talismans;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Tool/weapon/armor behaviors ported from the Slimefun4 item classes:
 * ExplosiveTool, LumberAxe, PickaxeOfVeinMining, SmeltersPickaxe,
 * SwordOfBeheading, VampireBlade, ClimbingPick, SeismicAxe,
 * PickaxeOfTheSeeker, StomperBoots, LongFallBoots, EnderBoots,
 * FarmerShoes, elemental staves, bows, and the small use-items.
 */
public final class Tools {

    private Tools() {}

    /** entity tag set on arrows fired from a Slimefun bow. */
    public static final String TAG_EXPLOSIVE_BOW = "slimefun:explosive_bow";
    public static final String TAG_ICY_BOW = "slimefun:icy_bow";

    private static final String USES_KEY = "uses_left";
    private static final int STORM_STAFF_USES = 8;

    // ---------------- registration ----------------

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register(Tools::onBlockBreak);
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register(Tools::onKill);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(Tools::onDamageDealt);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Tools::onIncomingDamage);
        ServerEntityEvents.ENTITY_LOAD.register(Tools::onEntityLoad);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                .register(Grapple::tick);
    }

    // ---------------- block-break tools ----------------

    private static void onBlockBreak(net.minecraft.world.level.Level raw, Player player,
            BlockPos pos, BlockState state, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(raw instanceof ServerLevel level) || !(player instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        String id = SlimefunItems.idOf(tool);
        if (id == null || !Researches.isUnlocked(player, id)) {
            return;
        }
        switch (id) {
            case "EXPLOSIVE_PICKAXE", "EXPLOSIVE_SHOVEL" -> {
                if (!player.isShiftKeyDown()) {
                    explosiveBreak(level, sp, pos, state, tool, id);
                }
            }
            case "LUMBER_AXE" -> {
                if (!player.isShiftKeyDown() && state.is(BlockTags.LOGS)) {
                    veinBreak(level, sp, pos, tool, 100, s -> s.is(BlockTags.LOGS));
                }
            }
            case "PICKAXE_OF_VEIN_MINING" -> {
                if (!player.isShiftKeyDown() && isVeinMinable(state)) {
                    // SlimefunTag.PICKAXE_OF_VEIN_MINING_BLOCKS: all ores +
                    // ancient debris; the vein chains through any tagged block.
                    veinBreak(level, sp, pos, tool, 16, Tools::isVeinMinable);
                }
            }
            case "SMELTERS_PICKAXE" -> {
                // smelters_pickaxe_blocks: ores + ancient debris only.
                if (isVeinMinable(state)) {
                    smeltDrops(level, pos, tool, sp, state.is(Blocks.LAPIS_ORE));
                }
            }
            default -> {}
        }
    }

    /** explosive_shovel_blocks.json: sand, concrete powders, dirt variants,
     * snow(-block), gravel, clay, soul sand/soil. */
    private static boolean isShovelable(BlockState s) {
        String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(s.getBlock()).getPath();
        return s.is(BlockTags.SAND) || key.endsWith("_concrete_powder")
                || Set.of("dirt", "coarse_dirt", "grass_block", "dirt_path", "rooted_dirt",
                        "mud", "muddy_mangrove_roots", "farmland", "podzol", "mycelium",
                        "snow", "snow_block", "gravel", "clay", "soul_sand", "soul_soil")
                        .contains(key);
    }

    /** ExplosiveTool: breaks a 3x3x3 cube around the broken block, drops into the world. */
    private static void explosiveBreak(ServerLevel level, ServerPlayer player,
            BlockPos pos, BlockState center, ItemStack tool, String id) {
        boolean shovel = "EXPLOSIVE_SHOVEL".equals(id);
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
        level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.0);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (p.equals(pos)) {
                continue;
            }
            // ExplosiveShovel.canBreak: only tagged blocks break in the cube.
            if (shovel && !isShovelable(level.getBlockState(p))) {
                continue;
            }
            breakWithDrops(level, player, p.immutable(), tool);
        }
        tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
    }

    /** Breaks a block, popping its drops (Slimefun block ids get their own drop). */
    private static void breakWithDrops(ServerLevel level, ServerPlayer player, BlockPos p,
            ItemStack tool) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || s.getDestroySpeed(level, p) < 0 || !s.getFluidState().isEmpty()) {
            return;
        }
        String sfId = SlimefunBlocks.idAt(level, p);
        if (sfId != null) {
            if (SlimefunItems.get(sfId) != null) {
                Block.popResource(level, p, SlimefunItems.stack(sfId));
            }
            SlimefunStorage st = SlimefunStorage.get(level.getServer());
            String dim = dimKey(level);
            String key = dim + ";" + p.getX() + ";" + p.getY() + ";" + p.getZ();
            com.slimefun.fabric.electric.Electric.dropStateItems(
                    level, p, st.machineState(key));
            st.clearMachineState(key);
            var ped = st.pedestalItem(dim, p.getX(), p.getY(), p.getZ());
            if (!ped.isEmpty()) {
                Block.popResource(level, p, ped);
                st.clearPedestal(dim, p.getX(), p.getY(), p.getZ());
            }
            st.removeBlock(dim, p.getX(), p.getY(), p.getZ());
            st.removeBlockOwner(dim, p.getX(), p.getY(), p.getZ());
            level.removeBlock(p, false);
            return;
        }
        for (ItemStack drop : Block.getDrops(s, level, p,
                level.getBlockEntity(p), player, tool)) {
            Block.popResource(level, p, drop);
        }
        level.removeBlock(p, false);
    }

    /** LumberAxe / PickaxeOfVeinMining: BFS vein break through 26 neighbors. */
    /** SlimefunTag.PICKAXE_OF_VEIN_MINING_BLOCKS: every *_ore + ancient debris. */
    private static boolean isVeinMinable(BlockState s) {
        if (s.is(Blocks.ANCIENT_DEBRIS)) {
            return true;
        }
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(s.getBlock()).getPath().endsWith("_ore");
    }

    private static void veinBreak(ServerLevel level, ServerPlayer player, BlockPos origin,
            ItemStack tool, int max, java.util.function.Predicate<BlockState> accepts) {
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(origin);
        visited.add(origin);
        int broken = 0;
        while (!queue.isEmpty() && broken < max) {
            BlockPos p = queue.poll();
            for (BlockPos n : neighbors26(p)) {
                BlockPos ip = n.immutable();
                if (visited.add(ip) && accepts.test(level.getBlockState(ip))) {
                    queue.add(ip);
                }
            }
            if (p.equals(origin)) {
                continue;
            }
            breakWithDrops(level, player, p, tool);
            broken++;
        }
        tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
    }

    private static List<BlockPos> neighbors26(BlockPos p) {
        List<BlockPos> out = new ArrayList<>(26);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        out.add(p.offset(dx, dy, dz));
                    }
                }
            }
        }
        return out;
    }

    /** SmeltersPickaxe: freshly spawned drops are replaced by their furnace result. */
    private static void smeltDrops(ServerLevel level, BlockPos pos, ItemStack tool, Player player,
            boolean lapis) {
        var rm = level.getServer().getRecipeManager();
        // SF4 getBonusDropsWithFortune: random bonus scaled by fortune, with a
        // lapis-only multiplier; smelt() sets each drop's amount to it.
        int fortuneLevel = com.slimefun.fabric.Talismans.enchantLevel(tool, "fortune");
        boolean silk = com.slimefun.fabric.Talismans.enchantLevel(tool, "silk_touch") > 0;
        int fortune = 1;
        if (fortuneLevel > 0 && !silk) {
            var rand = level.getRandom();
            fortune = Math.max(1, rand.nextInt(fortuneLevel + 2) - 1);
            fortune = (lapis ? 4 + rand.nextInt(5) : 1) * (fortune + 1);
        }
        for (ItemEntity drop : level.getEntitiesOfClass(
                ItemEntity.class, new AABB(pos).inflate(1.0))) {
            if (drop.getAge() > 3) {
                continue;
            }
            ItemStack stack = drop.getItem();
            var found = rm.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING,
                    new SingleRecipeInput(stack), level);
            if (found.isPresent()) {
                ItemStack result = found.get().value()
                        .assemble(new SingleRecipeInput(stack));
                result.setCount(Math.max(1, fortune));
                drop.setItem(result);
                level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.8,
                        pos.getZ() + 0.5, 3, 0.2, 0.2, 0.2, 0.01);
            }
        }
    }

    // ---------------- weapons ----------------

    /** SwordOfBeheading: chance-based head drops keyed by entity type. */
    private static void onKill(ServerLevel level, Entity entity, LivingEntity killed,
            net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        if (!"SWORD_OF_BEHEADING".equals(SlimefunItems.idOf(weapon))) {
            return;
        }
        int roll = level.getRandom().nextInt(100);
        ItemStack head = switch (killed.getType().toString()) {
            case "entity.minecraft.zombie" -> roll < 40 ? new ItemStack(Items.ZOMBIE_HEAD) : ItemStack.EMPTY;
            case "entity.minecraft.skeleton" -> roll < 40 ? new ItemStack(Items.SKELETON_SKULL) : ItemStack.EMPTY;
            case "entity.minecraft.wither_skeleton" -> roll < 25 ? new ItemStack(Items.WITHER_SKELETON_SKULL) : ItemStack.EMPTY;
            case "entity.minecraft.creeper" -> roll < 40 ? new ItemStack(Items.CREEPER_HEAD) : ItemStack.EMPTY;
            case "entity.minecraft.piglin", "entity.minecraft.piglin_brute" ->
                    roll < 40 ? new ItemStack(Items.PIGLIN_HEAD) : ItemStack.EMPTY;
            case "entity.minecraft.player" -> roll < 70 ? playerHead(killed) : ItemStack.EMPTY;
            default -> ItemStack.EMPTY;
        };
        if (!head.isEmpty()) {
            Block.popResource(level, killed.blockPosition(), head);
        }
    }

    private static ItemStack playerHead(LivingEntity killed) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        if (killed instanceof Player p) {
            head.set(DataComponents.PROFILE,
                    net.minecraft.world.item.component.ResolvableProfile.createResolved(
                            p.getGameProfile()));
        }
        return head;
    }

    /** VampireBlade: 45% chance to heal the attacker 4.0 health on a dealt hit. */
    private static void onDamageDealt(LivingEntity entity,
            net.minecraft.world.damagesource.DamageSource source,
            float baseDamage, float damageTaken, boolean blocked) {
        if (!(source.getEntity() instanceof ServerPlayer player)
                || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (!"BLADE_OF_VAMPIRES".equals(SlimefunItems.idOf(player.getMainHandItem()))
                || !Researches.isUnlocked(player, "BLADE_OF_VAMPIRES")) {
            return;
        }
        if (level.getRandom().nextInt(100) < 45) {
            player.heal(4.0f);
        }
    }

    // ---------------- boots ----------------

    private static boolean onIncomingDamage(LivingEntity entity,
            net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer player)) {
            return true;
        }
        // SF4 GrapplingHookListener: one fall-damage immunity after a grapple pull.
        if (source.is(net.minecraft.world.damagesource.DamageTypes.FALL)
                && Grapple.consumeFallImmunity(player.getUUID())) {
            return false;
        }
        // ElytraCap: no crash damage while gliding (damages the helmet instead).
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if ("ELYTRA_CAP".equals(SlimefunItems.idOf(helmet))
                && (source.is(DamageTypes.FALL) || source.is(DamageTypes.FLY_INTO_WALL))
                && player.isFallFlying()) {
            helmet.hurtAndBreak(1, player, EquipmentSlot.HEAD);
            return false;
        }
        // BeeListener: full hazmat set nullifies bee damage, damaging the armor.
        if (source.getEntity() instanceof net.minecraft.world.entity.animal.bee.Bee
                && isFullHazmat(player)) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                player.getItemBySlot(slot).hurtAndBreak(1, player, slot);
            }
            return false;
        }
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        String id = SlimefunItems.idOf(boots);
        if (id == null || !Researches.isUnlocked(player, id)) {
            return true;
        }
        return switch (id) {
            case "BOOTS_OF_THE_STOMPER" -> {
                if (source.is(DamageTypes.FALL) && entity.level() instanceof ServerLevel lvl) {
                    stomp(lvl, player, amount);
                    yield false;
                }
                yield true;
            }
            case "SLIME_BOOTS", "SLIME_STEEL_BOOTS", "BEE_BOOTS" -> {
                // LongFallBoots: absorbs all fall damage.
                yield !source.is(DamageTypes.FALL);
            }
            case "ENDER_BOOTS" -> {
                // EnderBoots: no damage from ender-pearl teleports.
                yield !source.is(DamageTypes.ENDER_PEARL);
            }
            default -> true;
        };
    }

    private static boolean isFullHazmat(ServerPlayer p) {
        return isHazmatPiece(p.getItemBySlot(EquipmentSlot.HEAD))
                && isHazmatPiece(p.getItemBySlot(EquipmentSlot.CHEST))
                && isHazmatPiece(p.getItemBySlot(EquipmentSlot.LEGS))
                && isHazmatPiece(p.getItemBySlot(EquipmentSlot.FEET));
    }

    private static boolean isHazmatPiece(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return "SCUBA_HELMET".equals(id)
                || "HAZMAT_CHESTPLATE".equals(id)
                || "RUBBER_BOOTS".equals(id) || "HAZMAT_LEGGINGS".equals(id);
    }

    /** StomperBoots: cancels fall damage and knocks nearby entities back for half of it. */
    private static void stomp(ServerLevel level, ServerPlayer player, float fallDamage) {
        player.setDeltaMovement(player.getDeltaMovement().x, 0.7, player.getDeltaMovement().z);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 0.5f, 1.4f);
        Vec3 origin = player.position();
        for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(4.0))) {
            if (!(e instanceof LivingEntity living) || e instanceof ArmorStand
                    || !living.hasLineOfSight(player)) {
                continue;
            }
            Vec3 direction = e.position().subtract(origin);
            Vec3 velocity = origin.distanceToSqr(e.position()) < 0.05
                    ? new Vec3(0, 1, 0)
                    : direction.normalize().scale(1.4);
            e.setDeltaMovement(e.getDeltaMovement().add(velocity));
            living.hurtServer(level, level.damageSources().playerAttack(player), fallDamage / 2);
        }
    }

    // ---------------- bows ----------------

    /** Tags arrows shot while holding a Slimefun bow so hits can apply effects. */
    private static void onEntityLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof Player player)) {
            return;
        }
        String bow = SlimefunItems.idOf(player.getMainHandItem());
        if (bow == null) {
            bow = SlimefunItems.idOf(player.getOffhandItem());
        }
        ItemStack weapon = arrow.getWeaponItem();
        if (weapon != null && "INFINITY_BOW".equals(SlimefunItems.idOf(weapon))) {
            arrow.addTag(TAG_EXPLOSIVE_BOW);
            arrow.addTag(TAG_ICY_BOW);
        } else if ("EXPLOSIVE_BOW".equals(bow)) {
            arrow.addTag(TAG_EXPLOSIVE_BOW);
        } else if ("ICY_BOW".equals(bow)) {
            arrow.addTag(TAG_ICY_BOW);
        }
    }

    /** Called from {@code SlimefunArrowMixin} when a tagged arrow hits an entity. */
    public static void onArrowHit(AbstractArrow arrow, Entity target, boolean blocked) {
        if (!(target instanceof LivingEntity living)
                || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (arrow.entityTags().contains(TAG_EXPLOSIVE_BOW)) {
            explosiveArrowHit(arrow, target, level);
        }
        if (arrow.entityTags().contains(TAG_ICY_BOW)
                && !(blocked && arrow.entityTags().contains(TAG_EXPLOSIVE_BOW))) {
            icyArrowHit(living, level);
        }
    }

    /** ExplosiveBow: area damage + knockback, no block damage. */
    private static void explosiveArrowHit(AbstractArrow arrow, Entity target, ServerLevel level) {
        int radius = 3;
        level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY(), target.getZ(),
                8, 0.4, 0.4, 0.4, 0.0);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 1.0f, 1.0f);
        double damage = arrow instanceof AbstractArrow a ? ((com.slimefun.fabric.mixin.AbstractArrowAccessor) a).slimefun$getBaseDamage() : 2.0;
        Entity owner = arrow.getOwner();
        for (Entity e : level.getEntities(target, target.getBoundingBox().inflate(radius))) {
            if (!(e instanceof LivingEntity living) || e == target) {
                continue;
            }
            Vec3 dist = e.position().subtract(target.position()).add(0, 0.75, 0);
            double scaled = damage * (1 - dist.lengthSqr() / (2.0 * radius * radius));
            if (scaled <= 0) {
                continue;
            }
            dist = new Vec3(dist.x, 0.75, dist.z);
            e.setDeltaMovement(e.getDeltaMovement().add(dist.normalize().scale(2)));
            if (owner instanceof Player p) {
                living.hurtServer(level, level.damageSources().playerAttack(p), (float) scaled);
            }
        }
    }

    /** IcyBow: slowness 10 + heavy jump penalty, players also freeze. */
    private static void icyArrowHit(LivingEntity target, ServerLevel level) {
        if (target instanceof Player p) {
            p.setTicksFrozen(60);
        }
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 10));
        target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 40, -10));
        level.playSound(null, target.blockPosition(), SoundEvents.GLASS_BREAK,
                SoundSource.PLAYERS, 1.0f, 1.2f);
    }

    // ---------------- use behaviors (called from Behaviors) ----------------

    /** WaterStaff: extinguishes the user. */
    public static boolean waterStaff(ServerPlayer player) {
        player.clearFire();
        return true;
    }

    /** StormStaff: lightning at the aimed block; 8 uses, costs 4 hunger. */
    public static boolean stormStaff(ServerPlayer player, ItemStack stack, Level level) {
        if (player.getFoodData().getFoodLevel() < 4
                && player.gameMode() != GameType.CREATIVE) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component
                    .literal("You are too hungry to use this."));
            return false;
        }
        BlockHitResult hit = raycast(level, player, 30);
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return false;
        }
        if (level instanceof ServerLevel serverLevel) {
            LightningBolt bolt = new LightningBolt(
                    (net.minecraft.world.entity.EntityType<LightningBolt>)
                            (net.minecraft.world.entity.EntityType<?>)
                                    com.slimefun.fabric.EntityLookup.byId("lightning_bolt"),
                    serverLevel);
            bolt.snapTo(hit.getBlockPos().getX() + 0.5, hit.getBlockPos().getY(),
                    hit.getBlockPos().getZ() + 0.5);
            serverLevel.addFreshEntity(bolt);
        }
        if (player.gameMode() != GameType.CREATIVE) {
            player.getFoodData().setFoodLevel(
                    Math.max(0, player.getFoodData().getFoodLevel() - 4));
        }
        int left = usesLeft(stack) - 1;
        if (left <= 0) {
            stack.shrink(1);
        } else {
            setUses(stack, left);
        }
        return true;
    }

    /** TelepositionScroll: flips every nearby living entity 180 degrees. */
    public static boolean teleposition(ServerPlayer player, Level level) {
        double range = 10;
        for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(range))) {
            if (!(e instanceof LivingEntity) || e instanceof ArmorStand) {
                continue;
            }
            float yaw = e.getYRot() + 180f;
            if (yaw > 360f) {
                yaw -= 360f;
            }
            if (e instanceof ServerPlayer sp) {
                sp.teleportTo((ServerLevel) level, e.getX(), e.getY(), e.getZ(),
                        java.util.Set.of(), yaw, e.getXRot(), true);
            } else {
                e.snapTo(e.getX(), e.getY(), e.getZ(), yaw, e.getXRot());
                if (e instanceof LivingEntity le) {
                    le.setYHeadRot(yaw);
                }
            }
        }
        return true;
    }

    /** MagicEyeOfEnder: throws an ender pearl when wearing the full ender set. */
    public static boolean eyeOfEnder(ServerPlayer player, Level level) {
        boolean armored = "ENDER_HELMET".equals(
                        SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.HEAD)))
                && "ENDER_CHESTPLATE".equals(
                        SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.CHEST)))
                && "ENDER_LEGGINGS".equals(
                        SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.LEGS)))
                && "ENDER_BOOTS".equals(
                        SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.FEET)));
        if (!armored) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You need the full Ender armor set to use this."));
            return false;
        }
        if (level instanceof ServerLevel serverLevel) {
            ThrownEnderpearl pearl = new ThrownEnderpearl(serverLevel, player,
                    new ItemStack(Items.ENDER_PEARL));
            pearl.shootFromRotation(player, player.getXRot(), player.getYRot(),
                    0f, 1.5f, 1.0f);
            serverLevel.addFreshEntity(pearl);
        }
        return true;
    }

    /** KnowledgeTome: first click binds the owner, a different player copies the owner's researches. */
    public static boolean tomeOfKnowledge(ServerPlayer player, ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        String owner = tag.getStringOr("tome_owner", "");
        if (owner.isEmpty()) {
            tag.putString("tome_owner", player.getUUID().toString());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Tome bound to " + player.getGameProfile().name()));
            return true;
        }
        if (player.getUUID().toString().equals(owner)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You cannot use your own tome."));
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        for (String research : storage.unlocked(UUID.fromString(owner))) {
            storage.unlock(player.getUUID(), research);
        }
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "You absorbed the owner's knowledge."));
        return true;
    }

    /** ChristmasPresent / EasterEgg: drops a random gift next to the clicked block. */
    public static boolean present(ServerPlayer player, ItemStack stack, String id, Level level,
            net.minecraft.core.BlockPos spawnPos) {
        // Upstream gift tables (SlimefunItemSetup registrations).
        String[][] gifts = "EASTER_EGG".equals(id)
                ? new String[][] {{"EASTER_EGG", "2"}, {"EASTER_CARROT_PIE", "4"},
                        {"CARROT_JUICE", "1"}, {"EMERALD", "1"}, {"CAKE", "1"},
                        {"RABBIT_FOOT", "1"}, {"GOLDEN_CARROT", "4"}}
                : new String[][] {{"CHRISTMAS_PRESENT", "1"}, {"CHRISTMAS_EGG_NOG", "1"},
                        {"CHRISTMAS_MILK", "1"}, {"CHRISTMAS_APPLE_CIDER", "1"},
                        {"CHRISTMAS_FRUIT_CAKE", "4"}, {"CHRISTMAS_APPLE_PIE", "4"},
                        {"EMERALD", "1"}};
        if (player.gameMode() != GameType.CREATIVE) {
            stack.shrink(1);
        }
        String[] pick = gifts[level.getRandom().nextInt(gifts.length)];
        ItemStack gift = SlimefunItems.get(pick[0]) != null
                ? SlimefunItems.stack(pick[0])
                : new ItemStack(BuiltInRegistries.ITEM.getValue(
                        Identifier.withDefaultNamespace(pick[0].toLowerCase())));
        if (gift.isEmpty()) {
            gift = new ItemStack(Items.EMERALD);
        }
        gift.setCount(Integer.parseInt(pick[1]));
        Block.popResource(level, spawnPos, gift);
        // FireworkUtils.launchRandom: 3 fireworks for christmas, 2 for easter.
        int fireworks = "EASTER_EGG".equals(id) ? 2 : 3;
        for (int i = 0; i < fireworks; i++) {
            com.slimefun.fabric.Researches.launchResearchFirework(player);
        }
        return true;
    }

    /** SeismicAxe: ground shockwave launching falling blocks and entities along the aim. */
    /** RAG/BANDAGE: heals and extinguishes when hurt or burning (Bandage port). */
    public static boolean bandage(ServerPlayer p, ItemStack stack, int healingLevel) {
        if (p.getRemainingFireTicks() <= 0 && p.getHealth() >= p.getMaxHealth()) {
            return false;
        }
        if (!p.isCreative()) {
            stack.shrink(1);
        }
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.INSTANT_HEALTH, 1, healingLevel));
        p.setRemainingFireTicks(0);
        return true;
    }

    public static boolean seismicAxe(ServerPlayer player, ItemStack stack, Level level) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        List<BlockPos> line = lineOfSight(player, 10);
        Set<UUID> pushed = new HashSet<>();
        for (int i = 2; i < line.size(); i++) {
            BlockPos ground = findGround(serverLevel, line.get(i));
            BlockPos above = ground.above();
            if (serverLevel.getBlockState(above).isAir()) {
                // SF4 SeismicAxe ghost blocks: FallingBlockEntities that jump up
                // and are removed on landing (SeismicAxeListener cancels them).
                var ghost = net.minecraft.world.entity.item.FallingBlockEntity.fall(
                        serverLevel, above, serverLevel.getBlockState(ground));
                ghost.disableDrop();
                ghost.setDeltaMovement(0, 0.4 + i * 0.01, 0);
                ghost.addTag("slimefun:seismic");
            }
            for (Entity e : serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(ground).inflate(1.5))) {
                if (e instanceof ArmorStand || e == player || !pushed.add(e.getUUID())
                        || e.position().distanceToSqr(Vec3.atBottomCenterOf(ground)) > 2.25
                        || player.position().distanceToSqr(e.position()) < 0.04) {
                    continue;
                }
                Vec3 vector = e.position().subtract(player.position());
                if (vector.lengthSqr() < 0.0001) {
                    continue;
                }
                // SF4 pushEntity: normalize, scale by STRENGTH=1.2, then Y=HEIGHT=0.9.
                Vec3 v = vector.normalize().scale(1.2);
                e.setDeltaMovement(v.x, 0.9, v.z);
                ((LivingEntity) e).hurtServer(serverLevel,
                        serverLevel.damageSources().playerAttack(player), 6);
            }
        }
        stack.hurtAndBreak(4, player, EquipmentSlot.MAINHAND);
        return true;
    }

    /** PickaxeOfTheSeeker: rotates the player toward the closest ore within 5 blocks. */
    public static boolean seeker(ServerPlayer player, Level level) {
        BlockPos start = player.blockPosition();
        BlockPos closest = null;
        double best = Double.MAX_VALUE;
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    BlockPos p = start.offset(x, y, z);
                    BlockState s = level.getBlockState(p);
                    // pickaxe_of_the_seeker_blocks: #slimefun:ores + ancient_debris
                    if (!isVeinMinable(s)) {
                        continue;
                    }
                    double d = p.distSqr(start);
                    if (d < best) {
                        best = d;
                        closest = p;
                    }
                }
            }
        }
        if (closest == null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "No ores found nearby."));
            return false;
        }
        double l = closest.getX() + 0.5 - player.getX();
        double w = closest.getZ() + 0.5 - player.getZ();
        double c = Math.sqrt(l * l + w * w);
        float a1 = (float) -(Math.asin(l / c) / Math.PI * 180);
        float a2 = (float) (Math.acos(w / c) / Math.PI * 180);
        float yaw = a2 > 90 ? (180 - a1) : a1;
        float pitch = (float) (-Math.atan(
                (closest.getY() - 0.5 - player.getY()) / Math.sqrt(l * l + w * w))
                * 180 / Math.PI);
        player.teleportTo((ServerLevel) level, player.getX(), player.getY(), player.getZ(),
                java.util.Set.of(), yaw, pitch, true);
        player.getCooldowns().addCooldown(player.getMainHandItem(), 10);
        return true;
    }

    /** ClimbingPick: launches the player up when right-clicking a climbable side face. */
    public static boolean climbingPick(ServerPlayer player, ItemStack stack,
            BlockHitResult hit) {
        if (hit.getDirection() == Direction.DOWN || hit.getDirection() == Direction.UP) {
            return false;
        }
        BlockPos pos = hit.getBlockPos();
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 4.4) {
            return false;
        }
        // Dual wielding: both hands must hold a climbing pick.
        if (!"CLIMBING_PICK".equals(SlimefunItems.idOf(otherHand(player, stack)))) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You need a Climbing Pick in each hand."));
            return false;
        }
        double power = climbingSpeed(player.level().getBlockState(pos))
                + Talismans.enchantLevel(stack, "efficiency") * 0.125;
        if (power <= 0.05) {
            return false;
        }
        if (player.getCooldowns().isOnCooldown(stack)) {
            return false;
        }
        player.setDeltaMovement(0, power, 0);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        player.fallDistance = 0;
        player.getCooldowns().addCooldown(stack, 4);
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        return true;
    }

    private static ItemStack otherHand(Player player, ItemStack held) {
        return player.getMainHandItem() == held ? player.getOffhandItem() : player.getMainHandItem();
    }

    /** CLIMBING_PICK surface speeds: strong 1.0, weak 0.6, else 0. */
    private static double climbingSpeed(BlockState state) {
        String key = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return switch (key) {
            // strong surfaces (SlimefunTag.CLIMBING_PICK_STRONG_SURFACES)
            case "ice", "packed_ice", "frosted_ice", "blue_ice",
                    "stone", "granite", "andesite", "diorite",
                    "netherrack", "blackstone", "basalt", "calcite", "deepslate",
                    "dripstone_block", "smooth_basalt", "tuff" -> 1.0;
            default -> {
                if (key.contains("terracotta")) {
                    yield 1.0;
                }
                // weak surfaces (concrete powders, sand, gravel, clay, skulk)
                if (key.contains("concrete_powder") || key.equals("sand")
                        || key.equals("red_sand") || key.equals("gravel")
                        || key.equals("clay") || key.equals("sculk")) {
                    yield 0.6;
                }
                yield 0;
            }
        };
    }

    // ---------------- helpers ----------------

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    private static BlockHitResult raycast(Level level, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        return level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
    }

    /** Every block the player's line of sight crosses (getLineOfSight equivalent). */
    private static List<BlockPos> lineOfSight(Player player, int range) {
        List<BlockPos> out = new ArrayList<>();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        BlockPos last = null;
        for (int i = 0; i <= range * 2; i++) {
            Vec3 p = eye.add(look.scale(i * 0.5));
            BlockPos bp = BlockPos.containing(p);
            if (!bp.equals(last)) {
                out.add(bp);
                last = bp;
            }
        }
        return out;
    }

    private static BlockPos findGround(ServerLevel level, BlockPos p) {
        if (level.getBlockState(p).isAir()) {
            for (int y = p.getY(); y > level.getMinY(); y--) {
                BlockPos below = new BlockPos(p.getX(), y, p.getZ());
                if (!level.getBlockState(below).isAir()) {
                    return below;
                }
            }
        }
        return p;
    }

    private static int usesLeft(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag().getIntOr(USES_KEY, STORM_STAFF_USES) : STORM_STAFF_USES;
    }

    private static void setUses(ItemStack stack, int uses) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        tag.putInt(USES_KEY, uses);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
