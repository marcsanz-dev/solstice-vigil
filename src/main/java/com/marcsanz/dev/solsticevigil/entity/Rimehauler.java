package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Cargahielo: lento y fuerte. Lleva un bloque de hielo a la espalda y sella con él el brasero más caliente. */
public class Rimehauler extends NightCreature {
    public static final int WALK = 0, PREPARE = 1, FLEE = 2, DEFEND = 3;

    public Rimehauler(EntityType<? extends Rimehauler> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, Balance.RIMEHAULER_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, Balance.RIMEHAULER_SPEED)
            .add(Attributes.ATTACK_DAMAGE, Balance.RIMEHAULER_DAMAGE)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
            .add(Attributes.STEP_HEIGHT, 1.0)
            .add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void act(ServerLevel level) {
        if (action() != FLEE) {
            Player scary = Embers.repellingPlayer(level, vigil, position());
            if (scary != null) {
                foe = scary;
                setAction(FLEE);
            }
        }
        switch (action()) {
            case WALK -> walk(level);
            case PREPARE -> prepare(level);
            case FLEE -> {
                if (stateTicks >= Balance.WICKSNUFFER_FLEE_TICKS || foe == null) resume();
                else if (stateTicks % 10 == 1) runFrom(foe.position(), 8, 1.2);
            }
            case DEFEND -> {
                if (!fightBack(level, Balance.WICKSNUFFER_DEFEND_TICKS, 1.1, 5)) resume();
            }
            default -> {}
        }
    }

    private void walk(ServerLevel level) {
        if (target == null || !target.isExposed()) {
            setTargetBrazier(hottest());
        }
        if (target == null) {
            wander(80, 5, 9, 0.8);
            return;
        }
        Vec3 fire = target.center();
        double distance = position().subtract(fire).horizontalDistance();
        if (distance <= Balance.RIMEHAULER_RANGE && Math.abs(getY() - fire.y) < 2.5) {
            getNavigation().stop();
            setAction(PREPARE);
            level.playSound(null, blockPosition(), SoundEvents.SNOW_GOLEM_AMBIENT, SoundSource.HOSTILE, 1.5F, 0.5F);
            return;
        }
        if (dissolveIfStuck(distance)) {
            return;
        }
        if (stateTicks % 20 == 1 || getNavigation().isDone() && stateTicks % 5 == 0) {
            getNavigation().moveTo(getNavigation().createPath(target.pos(), 1), 1.0);
        }
        if (getNavigation().isDone() && distance < 5) {
            getMoveControl().setWantedPosition(fire.x, getY(), fire.z, 1.0);
        }
    }

    private void prepare(ServerLevel level) {
        if (target == null || !target.isExposed()) {
            resume();
            return;
        }
        Vec3 fire = target.center();
        getLookControl().setLookAt(fire.x, fire.y, fire.z, 30, 30);
        level.sendParticles(ParticleTypes.SNOWFLAKE, fire.x, fire.y + 0.8, fire.z, 2, 0.5, 0.4, 0.5, 0.01);
        if (stateTicks >= Balance.RIMEHAULER_PREPARE_TICKS) {
            vigil.seal(level, target);
            dissolve();
        }
    }

    private void resume() {
        foe = null;
        resetProgress();
        getNavigation().stop();
        setAction(WALK);
    }

    private @Nullable LinkedBrazier hottest() {
        LinkedBrazier best = null;
        for (LinkedBrazier brazier : vigil.braziers()) {
            if (brazier.isExposed() && (best == null || brazier.heat() > best.heat())) {
                best = brazier;
            }
        }
        return best;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, isFiery(source) ? damage * 2 : damage);
        if (hurt && isAlive() && !isDissolving() && action() != PREPARE && source.getEntity() instanceof Player player) {
            foe = player;
            setAction(DEFEND);
        }
        return hurt;
    }

    private boolean isFiery(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)) return true;
        Entity direct = source.getDirectEntity();
        if (direct != null && direct != source.getEntity() && direct.isOnFire()) return true;
        ItemStack weapon = source.getWeaponItem();
        return weapon != null && level().registryAccess().get(Enchantments.FIRE_ASPECT)
            .map(aspect -> EnchantmentHelper.getItemEnchantmentLevel(aspect, weapon) > 0).orElse(false);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        level().playSound(null, blockPosition(), ModContent.SOUND_ICE_BREAK.get(), SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SNOW_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SNOW_GOLEM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F;
    }
}
