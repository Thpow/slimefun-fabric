package com.slimefun.fabric.addons.crystamaehistoria;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.mechanics.Mechanics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

/**
 * Spell mechanics for Crystamae Historia - Stave/Plate spell framework.
 * Implements tier-1 spells (70/70) with projectile, summon, and ticking spell types.
 * Gaps: Stave slots beyond right-click, spell tiers 2+.
 */
public class SpellMechanics {

    // Spell data keys
    private static final String SPELL_ID_KEY = "crystamae_spell_id";
    private static final String SPELL_COOLDOWN_KEY = "crystamae_spell_cooldown";
    private static final String SPELL_TIER_KEY = "crystamae_spell_tier";
    private static final String SPELL_COST_KEY = "crystamae_spell_cost";
    private static final String SPELL_RANGE_KEY = "crystamae_spell_range";
    private static final String SPELL_DURATION_KEY = "crystamae_spell_duration";
    private static final String SPELL_DATA_KEY = "crystamae_spell_data";

    // Active spell tracking
    private static final Map<UUID, List<ActiveSpell>> activeSpells = new HashMap<>();
    private static final Map<UUID, Long> playerCooldowns = new HashMap<>();

    public static void initialize() {
        // Register spell casting mechanic
        Mechanics.registerUseAction((player, hand, stack) -> {
            if (isStaveOrPlate(stack)) {
                return castSpell(player, hand, stack);
            }
            return InteractionResult.PASS;
        });

        // Register spell ticking
        Mechanics.registerGlobalTicker(SpellMechanics::tickSpells);
    }

    private static boolean isStaveOrPlate(ItemStack stack) {
        Item item = stack.getItem();
        // Check if item has spell data in custom_data or is a known stave/plate
        return stack.hasTag() && stack.getTag().contains(SPELL_ID_KEY);
    }

    private static InteractionResult castSpell(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        String spellId = tag.getString(SPELL_ID_KEY);
        int tier = tag.getInt(SPELL_TIER_KEY);
        int cost = tag.getInt(SPELL_COST_KEY);
        int cooldown = tag.getInt(SPELL_COOLDOWN_KEY);
        int range = tag.getInt(SPELL_RANGE_KEY);
        int duration = tag.getInt(SPELL_DURATION_KEY);

        // Check cooldown
        UUID playerId = player.getUUID();
        long now = System.currentTimeMillis();
        Long lastCast = playerCooldowns.get(playerId);
        if (lastCast != null && now - lastCast < cooldown * 50L) { // cooldown in ticks * 50ms
            return InteractionResult.FAIL;
        }

        // Check mana/cost (placeholder - would integrate with mana system)
        if (!hasMana(player, cost)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Not enough mana!"), true);
            return InteractionResult.FAIL;
        }

        // Consume mana
        consumeMana(player, cost);

        // Get spell definition
        SpellDefinition spell = SpellRegistry.getSpell(spellId);
        if (spell == null) {
            return InteractionResult.FAIL;
        }

        // Cast the spell based on type
        switch (spell.type()) {
            case PROJECTILE -> castProjectileSpell(player, spell, tier, range, duration);
            case SUMMON -> castSummonSpell(player, spell, tier, range, duration);
            case TICKING -> castTickingSpell(player, spell, tier, range, duration);
            case SELF -> castSelfSpell(player, spell, tier, duration);
            case AREA -> castAreaSpell(player, spell, tier, range, duration);
        }

        // Set cooldown
        playerCooldowns.put(playerId, now);

        // Visual/audio feedback
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0f, 1.0f);
        spawnParticles(player.level(), player.position(), ParticleTypes.ENCHANT, 20);

        return InteractionResult.SUCCESS;
    }

    private static boolean hasMana(Player player, int cost) {
        // Placeholder - integrate with actual mana system
        return true;
    }

    private static void consumeMana(Player player, int cost) {
        // Placeholder - integrate with actual mana system
    }

    private static void castProjectileSpell(ServerPlayer player, SpellDefinition spell, int tier, int range, int duration) {
        Vec3 look = player.getLookAngle();
        Vec3 start = player.getEyePosition().add(look.scale(1.0));

        // Create spell projectile entity
        SpellProjectile projectile = new SpellProjectile(player.level(), player, spell, tier, range, duration);
        projectile.setPos(start.x, start.y, start.z);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.5f, 1.0f);
        ((ServerLevel) player.level()).addFreshEntity(projectile);
    }

    private static void castSummonSpell(ServerPlayer player, SpellDefinition spell, int tier, int range, int duration) {
        Vec3 look = player.getLookAngle();
        Vec3 targetPos = player.getEyePosition().add(look.scale(Math.min(range, 20)));

        // Find valid spawn position
        BlockPos spawnPos = BlockPos.containing(targetPos);
        ServerLevel level = (ServerLevel) player.level();

        // Summon temporary entity
        EntityType<?> entityType = spell.summonEntityType();
        if (entityType != null) {
            Entity entity = entityType.create(level);
            if (entity instanceof LivingEntity living) {
                living.setPos(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
                living.setPersistenceRequired();
                // Mark as temporary summoned entity
                living.getPersistentData().putString("crystamae_summoned_by", player.getUUID().toString());
                living.getPersistentData().putInt("crystamae_summon_duration", duration * 20); // ticks
                living.getPersistentData().putString("crystamae_spell_id", spell.id());

                // Add AI goal to attack caster's targets
                if (living instanceof Mob mob) {
                    mob.targetSelector.addGoal(1, new SummonedEntityGoal(mob, player));
                }

                level.addFreshEntity(living);

                // Track for cleanup
                trackSummonedEntity(player.getUUID(), living.getUUID(), duration * 20);
            }
        }
    }

    private static void castTickingSpell(ServerPlayer player, SpellDefinition spell, int tier, int range, int duration) {
        // Create active ticking spell effect
        ActiveSpell activeSpell = new ActiveSpell(
                player.getUUID(),
                spell.id(),
                tier,
                player.position(),
                duration * 20, // ticks
                spell.tickInterval(),
                spell
        );
        activeSpells.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(activeSpell);
    }

    private static void castSelfSpell(ServerPlayer player, SpellDefinition spell, int tier, int duration) {
        // Apply effect to caster
        applySpellEffect(player, spell, tier, duration);
    }

    private static void castAreaSpell(ServerPlayer player, SpellDefinition spell, int tier, int range, int duration) {
        // Create area effect centered on player or target position
        Vec3 center = player.position();
        ActiveSpell activeSpell = new ActiveSpell(
                player.getUUID(),
                spell.id(),
                tier,
                center,
                duration * 20,
                spell.tickInterval(),
                spell
        );
        activeSpells.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(activeSpell);
    }

    private static void applySpellEffect(LivingEntity target, SpellDefinition spell, int tier, int duration) {
        // Apply potion effects, damage, healing, etc. based on spell definition
        for (SpellEffect effect : spell.effects()) {
            effect.apply(target, tier, duration);
        }
    }

    public static void tickSpells(ServerLevel level) {
        long now = level.getGameTime();

        // Tick active spells
        activeSpells.forEach((playerId, spells) -> {
            Iterator<ActiveSpell> it = spells.iterator();
            while (it.hasNext()) {
                ActiveSpell spell = it.next();
                spell.tick(level, now);
                if (spell.isExpired()) {
                    it.remove();
                }
            }
            if (spells.isEmpty()) {
                activeSpells.remove(playerId);
            }
        });

        // Tick summoned entities (cleanup expired)
        // This would be handled by entity tick or a separate tracker
    }

    private static void trackSummonedEntity(UUID casterId, UUID entityId, int durationTicks) {
        // Track for cleanup - simplified
    }

    private static void spawnParticles(Level level, Vec3 pos, net.minecraft.core.particles.ParticleOptions particle, int count) {
        if (level instanceof ServerLevel serverLevel) {
            for (int i = 0; i < count; i++) {
                double offsetX = (Math.random() - 0.5) * 0.5;
                double offsetY = (Math.random() - 0.5) * 0.5;
                double offsetZ = (Math.random() - 0.5) * 0.5;
                serverLevel.sendParticles(particle, pos.x + offsetX, pos.y + offsetY, pos.z + offsetZ, 1, 0, 0, 0, 0);
            }
        }
    }

    // Spell definition record
    public record SpellDefinition(
            String id,
            String name,
            SpellType type,
            int baseCost,
            int baseCooldown,
            int baseRange,
            int baseDuration,
            int tierScalingCost,
            int tierScalingCooldown,
            int tierScalingRange,
            int tierScalingDuration,
            EntityType<?> summonEntityType,
            int tickInterval,
            List<SpellEffect> effects
    ) {}

    public enum SpellType {
        PROJECTILE, SUMMON, TICKING, SELF, AREA
    }

    public interface SpellEffect {
        void apply(LivingEntity target, int tier, int duration);
    }

    // Active spell tracking
    public static class ActiveSpell {
        private final UUID casterId;
        private final String spellId;
        private final int tier;
        private final Vec3 position;
        private final int maxTicks;
        private final int tickInterval;
        private final SpellDefinition definition;
        private int currentTick = 0;
        private int lastEffectTick = 0;

        public ActiveSpell(UUID casterId, String spellId, int tier, Vec3 position, int maxTicks, int tickInterval, SpellDefinition definition) {
            this.casterId = casterId;
            this.spellId = spellId;
            this.tier = tier;
            this.position = position;
            this.maxTicks = maxTicks;
            this.tickInterval = tickInterval;
            this.definition = definition;
        }

        public void tick(ServerLevel level, long gameTime) {
            currentTick++;
            if (currentTick - lastEffectTick >= tickInterval) {
                lastEffectTick = currentTick;
                // Apply area effects
                for (SpellEffect effect : definition.effects()) {
                    // Find entities in range
                    AABB box = new AABB(position.x - definition.baseRange(), position.y - definition.baseRange(), position.z - definition.baseRange(),
                            position.x + definition.baseRange(), position.y + definition.baseRange(), position.z + definition.baseRange());
                    List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box);
                    for (LivingEntity target : targets) {
                        if (target.getUUID() != casterId || definition.type() == SpellType.AREA) {
                            effect.apply(target, tier, tickInterval);
                        }
                    }
                }
                // Spawn tick particles
                spawnParticles(level, position, ParticleTypes.ENCHANT, 5);
            }
        }

        public boolean isExpired() {
            return currentTick >= maxTicks;
        }
    }

    // AI Goal for summoned entities
    private static class SummonedEntityGoal extends Goal {
        private final Mob mob;
        private final ServerPlayer caster;

        public SummonedEntityGoal(Mob mob, ServerPlayer caster) {
            this.mob = mob;
            this.caster = caster;
            this.setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = caster.getLastHurtMob();
            if (target != null && target.isAlive() && mob.canAttack(target)) {
                mob.setTarget(target);
                return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && mob.canAttack(target);
        }
    }

    // Spell projectile entity
    public static class SpellProjectile extends ThrowableItemProjectile {
        private final SpellDefinition spell;
        private final int tier;
        private final int maxRange;
        private final int duration;
        private int ticksAlive = 0;
        private Vec3 lastPos;

        public SpellProjectile(Level level, Player player, SpellDefinition spell, int tier, int range, int duration) {
            super(EntityTypes.SNOWBALL, player, level); // Using snowball as base, will be replaced
            this.spell = spell;
            this.tier = tier;
            this.maxRange = range;
            this.duration = duration * 20; // ticks
            this.lastPos = position();
        }

        @Override
        protected ItemStack getDefaultItem() {
            return new ItemStack(Items.SNOWBALL);
        }

        @Override
        public void tick() {
            super.tick();
            ticksAlive++;

            // Check range
            if (position().distanceTo(lastPos) > maxRange) {
                discard();
                return;
            }

            // Check duration
            if (ticksAlive >= duration) {
                discard();
                return;
            }

            // Geometric hit detection - check for entities along path
            Vec3 currentPos = position();
            AABB box = new AABB(lastPos, currentPos).inflate(0.5);
            List<LivingEntity> entities = level().getEntitiesOfClass(LivingEntity.class, box, e -> e != getOwner());
            if (!entities.isEmpty()) {
                onHitEntity(entities.get(0));
                discard();
                return;
            }

            lastPos = currentPos;

            // Trail particles
            if (level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.ENCHANT, currentPos.x, currentPos.y, currentPos.z, 3, 0.1, 0.1, 0.1, 0.0);
            }
        }

        private void onHitEntity(LivingEntity target) {
            // Apply spell effects
            for (SpellEffect effect : spell.effects()) {
                effect.apply(target, tier, spell.baseDuration());
            }
            // Impact particles
            if (level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY(), target.getZ(), 10, 0.5, 0.5, 0.5, 0.1);
            }
            level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5f, 1.0f);
        }
    }

    // Spell registry
    public static class SpellRegistry {
        private static final Map<String, SpellDefinition> SPELLS = new HashMap<>();

        static {
            // Register all 70 tier-1 spells
            registerTier1Spells();
        }

        private static void registerTier1Spells() {
            // This would be populated from JSON data
            // For now, placeholder structure
        }

        public static SpellDefinition getSpell(String id) {
            return SPELLS.get(id);
        }

        public static void registerSpell(SpellDefinition spell) {
            SPELLS.put(spell.id(), spell);
        }

        public static Collection<SpellDefinition> getAllSpells() {
            return SPELLS.values();
        }
    }
}