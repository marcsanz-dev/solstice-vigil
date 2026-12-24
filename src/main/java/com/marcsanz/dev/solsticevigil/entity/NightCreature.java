package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Lo común a todas las criaturas de la noche: pertenecen a una Vigil, no sueltan nada y se deshacen en copos. */
public abstract class NightCreature extends PathfinderMob implements VigilCreature {
    /** Qué está haciendo; cada criatura da su significado a los valores. */
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(NightCreature.class, EntityDataSerializers.INT);
    public static final int DISSOLVING = -1;

    protected @Nullable Vigil vigil;
    protected @Nullable LinkedBrazier target;
    protected @Nullable Player foe;
    protected int stateTicks;
    protected int attackCooldown;
    protected int stuckTicks;
    protected double bestDistance = Double.MAX_VALUE;
    /** En el cliente: ticks que lleva deshaciéndose. */
    public int dissolveAge;

    protected NightCreature(EntityType<? extends NightCreature> type, Level level) {
        super(type, level);
    }

    /** Un tick de comportamiento, solo en el servidor y mientras haya Vigil. */
    protected abstract void act(ServerLevel level);

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, 0);
    }

    public int action() {
        return entityData.get(ACTION);
    }

    protected void setAction(int action) {
        entityData.set(ACTION, action);
        stateTicks = 0;
    }

    public boolean isDissolving() {
        return action() == DISSOLVING;
    }

    // ---- VigilCreature ----

    @Override
    public Mob asMob() {
        return this;
    }

    @Override
    public void joinVigil(Vigil vigil, @Nullable LinkedBrazier target) {
        this.vigil = vigil;
        setTargetBrazier(target);
    }

    @Override
    public @Nullable LinkedBrazier target() {
        return target;
    }

    @Override
    public @Nullable LinkedBrazier drainTarget() {
        return null;
    }

    @Override
    public double drainPerSecond() {
        return 0;
    }

    @Override
    public void dissolve() {
        if (!isDissolving()) {
            getNavigation().stop();
            setAction(DISSOLVING);
            setNoAi(true);
        }
    }

    /** Lo que tarda en deshacerse. */
    public int dissolveTicks() {
        return Balance.DISSOLVE_TICKS;
    }

    // ---- Vida ----

    @Override
    public void tick() {
        super.tick();
        if (isDissolving()) {
            dissolveAge++;
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.5), getZ(), 3, getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.02);
                if (dissolveAge >= dissolveTicks()) {
                    discard();
                }
            }
        } else if (!level().isClientSide() && (vigil == null || vigil.isFinished())) {
            // Sin Vigil no tiene sentido: por ejemplo, si alguien usa /summon.
            dissolve();
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (vigil == null || isDissolving()) {
            return;
        }
        stateTicks++;
        if (attackCooldown > 0) attackCooldown--;
        act(level);
    }

    protected void setTargetBrazier(@Nullable LinkedBrazier brazier) {
        if (brazier != target) {
            target = brazier;
            resetProgress();
        }
    }

    protected void resetProgress() {
        bestDistance = Double.MAX_VALUE;
        stuckTicks = 0;
    }

    /** Verdadero si lleva demasiado sin acercarse a su objetivo; en ese caso ya se está deshaciendo. */
    protected boolean dissolveIfStuck(double distance) {
        if (distance < bestDistance - 0.5) {
            bestDistance = distance;
            stuckTicks = 0;
        } else if (++stuckTicks >= Balance.STUCK_TICKS) {
            dissolve();
            return true;
        }
        return false;
    }

    /** Da vueltas cerca del Hogar sin tocarlo. */
    protected void wander(int every, double minRadius, double maxRadius, double speed) {
        if (stateTicks % every == 1 && vigil != null) {
            double angle = getRandom().nextDouble() * Math.PI * 2;
            double radius = minRadius + getRandom().nextDouble() * (maxRadius - minRadius);
            BlockPos hearth = vigil.hearthPos();
            getNavigation().moveTo(hearth.getX() + 0.5 + Math.cos(angle) * radius, hearth.getY(), hearth.getZ() + 0.5 + Math.sin(angle) * radius, speed);
        }
    }

    protected void runFrom(Vec3 danger, double distance, double speed) {
        Vec3 away = position().subtract(danger).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
        Vec3 to = position().add(away.scale(distance));
        getNavigation().moveTo(to.x, to.y, to.z, speed);
    }

    /** Persigue y golpea a quien la atacó. Falso cuando ya se ha cansado. */
    protected boolean fightBack(ServerLevel level, int maxTicks, double speed, double reachSqr) {
        if (stateTicks >= maxTicks || foe == null || !foe.isAlive() || foe.level() != level) {
            return false;
        }
        getLookControl().setLookAt(foe, 30, 30);
        if (stateTicks % 5 == 1) {
            getNavigation().moveTo(foe, speed);
        }
        if (attackCooldown == 0 && distanceToSqr(foe) < reachSqr && getSensing().hasLineOfSight(foe)) {
            attackCooldown = 20;
            swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            doHurtTarget(level, foe);
        }
        return true;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.5), getZ(), 25, 0.3, 0.4, 0.3, 0.05);
        }
    }

    // ---- Reglas comunes ----

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public void checkDespawn() {
        // Solo la Vigil decide cuándo desaparece.
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModContent.SOUND_WICKSNUFFER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModContent.SOUND_WICKSNUFFER_HURT.get();
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }
}
