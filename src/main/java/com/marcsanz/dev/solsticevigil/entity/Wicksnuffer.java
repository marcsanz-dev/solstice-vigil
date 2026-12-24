package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Apagavelas: camina hasta un brasero, coge aire y lo sopla. */
public class Wicksnuffer extends NightCreature {
    public enum State { ADVANCE, INHALE, BLOW, FLEE, DEFEND, DISSOLVE }

    private static final State[] STATES = State.values();

    public Wicksnuffer(EntityType<? extends Wicksnuffer> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, Balance.WICKSNUFFER_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, Balance.WICKSNUFFER_SPEED)
            .add(Attributes.ATTACK_DAMAGE, Balance.WICKSNUFFER_DAMAGE)
            .add(Attributes.FOLLOW_RANGE, 48);
    }

    public State state() {
        return isDissolving() ? State.DISSOLVE : STATES[Math.clamp(action(), 0, STATES.length - 1)];
    }

    private void setState(State state) {
        setAction(state.ordinal());
        if (state != State.ADVANCE && state != State.FLEE && state != State.DEFEND) {
            getNavigation().stop();
        }
    }

    // ---- VigilCreature ----

    @Override
    public @Nullable LinkedBrazier drainTarget() {
        return state() == State.BLOW ? target : null;
    }

    @Override
    public double drainPerSecond() {
        return Balance.WICKSNUFFER_DRAIN;
    }

    // ---- Comportamiento ----

    @Override
    protected void act(ServerLevel level) {
        if (state() != State.FLEE) {
            Player scary = Embers.repellingPlayer(level, vigil, position());
            if (scary != null) {
                foe = scary;
                setState(State.FLEE);
            }
        }
        switch (state()) {
            case ADVANCE -> advance(level);
            case INHALE -> inhale(level);
            case BLOW -> blow(level);
            case FLEE -> flee();
            case DEFEND -> defend(level);
            case DISSOLVE -> {}
        }
    }

    private void advance(ServerLevel level) {
        if (target == null || !target.isExposed()) {
            setTargetBrazier(findBrazier(false));
        }
        if (target == null) {
            wander(60, 4, 7, 0.8);
            return;
        }
        Vec3 fire = target.center();
        getLookControl().setLookAt(fire.x, fire.y + 0.4, fire.z);
        if (canReach(level, target)) {
            stuckTicks = 0;
            if (blowersAt(target) < Balance.MAX_BLOWERS_PER_BRAZIER) {
                setState(State.INHALE);
                level.playSound(null, blockPosition(), ModContent.SOUND_WICKSNUFFER_INHALE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                return;
            }
            getNavigation().stop();
            LinkedBrazier other = stateTicks % 20 == 0 ? findBrazier(true) : null;
            if (other != null) {
                setTargetBrazier(other);
            }
            return;
        }
        double distance = position().distanceTo(fire);
        if (dissolveIfStuck(distance)) {
            return;
        }
        if (stateTicks % 20 == 1 || getNavigation().isDone() && stateTicks % 5 == 0) {
            getNavigation().moveTo(getNavigation().createPath(target.pos(), 1), 1.0);
        }
        if (getNavigation().isDone() && distance < 4) {
            // El último paso: la ruta puede acabar justo fuera de alcance.
            getMoveControl().setWantedPosition(fire.x, getY(), fire.z, 1.0);
        }
    }

    private void inhale(ServerLevel level) {
        if (!keepBlowing(level)) {
            return;
        }
        Vec3 fire = target.center();
        Vec3 pull = getEyePosition().subtract(fire).normalize().scale(0.12);
        level.sendParticles(ParticleTypes.SMOKE, fire.x, fire.y + 0.5, fire.z, 0, pull.x, pull.y, pull.z, 1);
        if (stateTicks >= Balance.WICKSNUFFER_INHALE_TICKS) {
            setState(State.BLOW);
        }
    }

    private void blow(ServerLevel level) {
        if (!keepBlowing(level)) {
            return;
        }
        if (stateTicks % 20 == 1) {
            level.playSound(null, blockPosition(), ModContent.SOUND_WICKSNUFFER_BLOW.get(), SoundSource.HOSTILE, 1.0F, 0.95F + getRandom().nextFloat() * 0.1F);
        }
        Vec3 mouth = getEyePosition().subtract(0, 0.1, 0);
        Vec3 push = target.center().add(0, 0.4, 0).subtract(mouth).normalize().scale(0.22);
        level.sendParticles(ParticleTypes.SNOWFLAKE, mouth.x, mouth.y, mouth.z, 0, push.x, push.y, push.z, 1);
    }

    private boolean keepBlowing(ServerLevel level) {
        if (target == null || !target.isExposed() || !canReach(level, target)) {
            setState(State.ADVANCE);
            return false;
        }
        Vec3 fire = target.center();
        getLookControl().setLookAt(fire.x, fire.y + 0.4, fire.z, 30, 30);
        return true;
    }

    private void flee() {
        if (stateTicks >= Balance.WICKSNUFFER_FLEE_TICKS || foe == null) {
            resumeAdvance();
            return;
        }
        if (stateTicks % 10 == 1) {
            runFrom(foe.position(), 8, 1.3);
        }
    }

    private void defend(ServerLevel level) {
        if (!fightBack(level, Balance.WICKSNUFFER_DEFEND_TICKS, 1.1, 2.2)) {
            resumeAdvance();
        }
    }

    private void resumeAdvance() {
        foe = null;
        resetProgress();
        getNavigation().stop();
        setState(State.ADVANCE);
    }

    private @Nullable LinkedBrazier findBrazier(boolean onlyWithRoom) {
        LinkedBrazier best = null;
        for (LinkedBrazier brazier : vigil.braziers()) {
            if (brazier.isExposed() && !(onlyWithRoom && blowersAt(brazier) >= Balance.MAX_BLOWERS_PER_BRAZIER)
                && (best == null || brazier.center().distanceToSqr(position()) < best.center().distanceToSqr(position()))) {
                best = brazier;
            }
        }
        return best;
    }

    private int blowersAt(LinkedBrazier brazier) {
        int count = 0;
        for (VigilCreature creature : vigil.creatures()) {
            if (creature != this && creature instanceof Wicksnuffer other && other.target == brazier
                && (other.state() == State.INHALE || other.state() == State.BLOW)) {
                count++;
            }
        }
        return count;
    }

    /** Al lado y sin una pared en medio. */
    private boolean canReach(ServerLevel level, LinkedBrazier brazier) {
        Vec3 fire = brazier.center();
        Vec3 offset = position().subtract(fire);
        if (offset.horizontalDistance() > Balance.WICKSNUFFER_RANGE || Math.abs(offset.y) > 2.5) {
            return false;
        }
        BlockHitResult hit = level.clip(new ClipContext(getEyePosition(), fire, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(brazier.pos());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && isAlive() && state() != State.DISSOLVE) {
            if (source.getEntity() instanceof Player player) {
                foe = player;
                setState(State.DEFEND);
            } else if (state() == State.INHALE || state() == State.BLOW) {
                setState(State.ADVANCE);
            }
        }
        return hurt;
    }
}
