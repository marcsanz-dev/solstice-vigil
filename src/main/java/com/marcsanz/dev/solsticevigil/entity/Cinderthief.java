package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.item.EmberData;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Robabrasas: chilla, corre hacia quien lleva una Brasa, se la quita y huye con ella. Mientras nadie lleva una, acecha cerca y esquiva a quien se le acerca. */
public class Cinderthief extends NightCreature {
    public static final int ROAM = 0, SCREECH = 1, CHASE = 2, ESCAPE = 3, DODGE = 4;
    private static final int CHASE_TICKS = 12 * 20;

    private @Nullable EmberData loot;
    private @Nullable UUID victim;
    private @Nullable Player hunter;
    /** Mientras quede, está cansado y no esquiva. */
    private int tired;

    public Cinderthief(EntityType<? extends Cinderthief> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, Balance.CINDERTHIEF_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, Balance.CINDERTHIEF_SPEED)
            .add(Attributes.ATTACK_DAMAGE, 0)
            .add(Attributes.FOLLOW_RANGE, 48);
    }

    public @Nullable EmberData loot() {
        return loot;
    }

    @Override
    protected void act(ServerLevel level) {
        if (tired > 0) tired--;
        switch (action()) {
            case ROAM -> {
                if (!spotEmber(level) && !dodge(threat(level))) stalk(level);
            }
            case DODGE -> {
                if (spotEmber(level)) return;
                if (stateTicks >= Balance.CINDERTHIEF_DODGE_TICKS || hunter == null) {
                    tired = Balance.CINDERTHIEF_TIRED_TICKS;
                    setAction(ROAM);
                } else if (stateTicks % 6 == 1) {
                    runFrom(hunter.position(), 6, 1.1);
                }
            }
            case SCREECH -> {
                if (foe != null) getLookControl().setLookAt(foe, 60, 60);
                if (stateTicks >= Balance.CINDERTHIEF_SCREECH_TICKS) {
                    setAction(CHASE);
                }
            }
            case CHASE -> chase(level);
            case ESCAPE -> escape(level);
            default -> {}
        }
    }

    /** En cuanto alguien coge una Brasa va a por ella, haga lo que haga. */
    private boolean spotEmber(ServerLevel level) {
        if (stateTicks % 5 != 0) return false;
        foe = Embers.robbablePlayer(level, vigil, position(), Balance.CINDERTHIEF_SIGHT);
        if (foe == null) return false;
        getNavigation().stop();
        setAction(SCREECH);
        if (vigil.maySqueal(level, distanceTo(foe))) {
            level.playSound(null, blockPosition(), ModContent.SOUND_CINDERTHIEF_SCREECH.get(), SoundSource.HOSTILE, 0.45F, 1.0F);
        }
        return true;
    }

    private @Nullable Player nearest(ServerLevel level, double range) {
        Player best = null;
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && distanceTo(player) < range && (best == null || distanceTo(player) < distanceTo(best))) best = player;
        }
        return best;
    }

    /** Alguien que se acerca mirándolo. */
    private @Nullable Player threat(ServerLevel level) {
        Player near = nearest(level, Balance.CINDERTHIEF_DODGE_DISTANCE);
        return near != null && near.getLookAngle().multiply(1, 0, 1).normalize().dot(position().subtract(near.position()).multiply(1, 0, 1).normalize()) > 0.5 ? near : null;
    }

    private boolean dodge(@Nullable Player from) {
        if (from == null || tired > 0) return false;
        hunter = from;
        setAction(DODGE);
        return true;
    }

    /** Ronda alrededor del jugador más cercano, ni lejos ni a tiro, sin salir del campamento. */
    private void stalk(ServerLevel level) {
        Player prey = nearest(level, 40);
        Vec3 hearth = Vec3.atCenterOf(vigil.hearthPos());
        if (prey == null || prey.position().subtract(hearth).horizontalDistance() > 26) {
            wander(50, 5, 13, 0.6);
            return;
        }
        getLookControl().setLookAt(prey, 30, 30);
        if (stateTicks % 25 == 1) {
            double angle = Math.atan2(getZ() - prey.getZ(), getX() - prey.getX()) + (getRandom().nextDouble() - 0.5) * 1.6;
            double radius = Balance.CINDERTHIEF_STALK_MIN + getRandom().nextDouble() * (Balance.CINDERTHIEF_STALK_MAX - Balance.CINDERTHIEF_STALK_MIN);
            getNavigation().moveTo(prey.getX() + Math.cos(angle) * radius, prey.getY(), prey.getZ() + Math.sin(angle) * radius, 0.85);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && isAlive() && !isDissolving() && action() == ROAM && source.getEntity() instanceof Player player) dodge(player);
        return hurt;
    }

    private void chase(ServerLevel level) {
        if (!(foe instanceof ServerPlayer player) || stateTicks > CHASE_TICKS || !Embers.isRobbable(level, vigil, player)) {
            calmDown();
            return;
        }
        getLookControl().setLookAt(player, 60, 60);
        if (stateTicks % 4 == 1) {
            getNavigation().moveTo(player, 1.0);
        }
        if (position().subtract(player.position()).horizontalDistance() < Balance.CINDERTHIEF_REACH && Math.abs(getY() - player.getY()) < 2
            && getSensing().hasLineOfSight(player)) {
            loot = Embers.steal(level, vigil, player, getUUID());
            if (loot == null) {
                calmDown();
                return;
            }
            victim = player.getUUID();
            swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            setAction(ESCAPE);
            setGlowingTag(true);
            level.playSound(null, blockPosition(), ModContent.SOUND_CINDERTHIEF_LAUGH.get(), SoundSource.HOSTILE, 0.7F, 1.2F);
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.stolen"));
        }
    }

    private void escape(ServerLevel level) {
        if (loot == null || !vigil.isEmberAlive(loot, getUUID(), level.getGameTime())) {
            level.playSound(null, blockPosition(), ModContent.SOUND_CINDERTHIEF_LAUGH.get(), SoundSource.HOSTILE, 0.4F, 1.0F);
            dissolve();
            return;
        }
        if (stateTicks % 4 == 0) {
            level.sendParticles(ParticleTypes.SMALL_FLAME, getX(), getY() + 0.8, getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        }
        if (stateTicks % 10 == 1 || getNavigation().isDone()) {
            ServerPlayer chaser = level.getNearestPlayer(this, 12) instanceof ServerPlayer near ? near : null;
            double fromHearth = position().subtract(net.minecraft.world.phys.Vec3.atCenterOf(vigil.hearthPos())).horizontalDistance();
            if (chaser != null && fromHearth < 26) {
                runFrom(chaser.position(), 9, 1.0);
            }
            if (getNavigation().isDone()) {
                // Acorralado o ya lejos: corre alrededor del campamento en vez de perderse en el bosque.
                double angle = Math.atan2(getZ() - vigil.hearthPos().getZ(), getX() - vigil.hearthPos().getX()) + (getRandom().nextBoolean() ? 0.7 : -0.7);
                getNavigation().moveTo(vigil.hearthPos().getX() + Math.cos(angle) * 17, vigil.hearthPos().getY(), vigil.hearthPos().getZ() + Math.sin(angle) * 17, 1.0);
            }
        }
    }

    private void calmDown() {
        foe = null;
        getNavigation().stop();
        setAction(ROAM);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server && loot != null && vigil != null && victim != null) {
            Embers.giveBack(server, vigil, loot, getUUID(), victim);
            loot = null;
        }
    }
}
