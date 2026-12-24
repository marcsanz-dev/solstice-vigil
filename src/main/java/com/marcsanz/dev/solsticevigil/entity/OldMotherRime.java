package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/** La Vieja Escarcha. Solo es el cuerpo: dónde está y qué hace lo decide {@code vigil.RimeFight}, así nada puede atascarla ni empujarla. */
public class OldMotherRime extends NightCreature {
    public static final int WALK = 0, EXHALE = 1, STUNNED = 2, SNUFF = 3, BOW = 4;
    /** Atraviesa un obstáculo convertida en ventisca. */
    private static final EntityDataAccessor<Boolean> BLIZZARD = SynchedEntityData.defineId(OldMotherRime.class, EntityDataSerializers.BOOLEAN);

    public OldMotherRime(EntityType<? extends OldMotherRime> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 100)
            .add(Attributes.MOVEMENT_SPEED, 0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {}

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BLIZZARD, false);
    }

    @Override
    public int dissolveTicks() {
        return Balance.RIME_MELT_TICKS;
    }

    public boolean isBlizzard() {
        return entityData.get(BLIZZARD);
    }

    /** La coloca mirando a un punto. */
    public void place(Vec3 pos, Vec3 facing, int action) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(facing.x - pos.x), facing.z - pos.z));
        setDeltaMovement(Vec3.ZERO);
        setPos(pos);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        if (action() != action && !isDissolving()) {
            setAction(action);
        }
        // Un escalón no es un obstáculo: se mira solo por encima de las rodillas.
        entityData.set(BLIZZARD, !level().noCollision(getBoundingBox().deflate(0.25, 0, 0.25).setMinY(pos.y + 1.1)));
    }

    @Override
    protected void act(ServerLevel level) {}

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int amount = isBlizzard() ? 14 : 2;
            for (int i = 0; i < amount; i++) {
                level().addParticle(ParticleTypes.SNOWFLAKE, getRandomX(0.9), getRandomY(), getRandomZ(0.9),
                    (getRandom().nextDouble() - 0.5) * 0.15, 0.02, (getRandom().nextDouble() - 0.5) * 0.15);
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level() instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
            if (!Embers.isEmber(stack)) {
                serverPlayer.sendOverlayMessage(Component.translatable("message.solsticevigil.rime.needs_ember"));
            } else if (vigil != null && vigil.boss() != null) {
                vigil.boss().feed(level, vigil, serverPlayer, stack);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, damage);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.6), getZ(), 15, 0.4, 0.6, 0.4, 0.1);
            level.playSound(null, blockPosition(), SoundEvents.BRITTLE_ICE_CRACK, SoundSource.HOSTILE, 1.0F, 0.6F);
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.rime.needs_ember"));
        }
        return false;
    }

    // Nada la mueve.

    @Override
    public void travel(Vec3 input) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE_ENTITY;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    public void sing(ServerLevel level) {
        level.playSound(null, blockPosition(), ModContent.SOUND_RIME_ARRIVE.get(), SoundSource.HOSTILE, 3.0F, 1.0F);
    }
}
