package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Oleadas de criaturas menores. */
public final class VigilSpawner {
    static void spawnGroup(ServerLevel level, Vigil vigil) {
        int size = vigil.mode().groupSize(vigil.phase());
        if (vigil.isBossActive()) size = Math.max(1, size - 1);
        for (int i = 0; i < size && vigil.creatures().size() - thieves(vigil) < vigil.maxCreatures(); i++) {
            LinkedBrazier target = pickBrazier(vigil, level.getRandom());
            if (target == null) continue;
            switch (pickKind(vigil, level.getRandom())) {
                case HAULER -> spawn(level, vigil, ModContent.RIMEHAULER.get(), target);
                default -> spawn(level, vigil, ModContent.WICKSNUFFER.get(), target);
            }
        }
        for (int i = 0; i < Balance.THIEVES_PER_WAVE && thieves(vigil) < vigil.maxThieves(); i++) {
            LinkedBrazier near = pickBrazier(vigil, level.getRandom());
            if (near != null) spawn(level, vigil, ModContent.CINDERTHIEF.get(), near);
        }
    }

    public enum Kind { WICKSNUFFER, HAULER }

    public static int thieves(Vigil vigil) {
        return count(vigil, Cinderthief.class);
    }

    /** Reparto según el nivel y la ronda. Si ya hay bastantes de un tipo, viene un Apagavelas. */
    public static Kind pickKind(Vigil vigil, RandomSource random) {
        if (random.nextDouble() >= vigil.mode().haulerShare(vigil.phase())) {
            return Kind.WICKSNUFFER;
        }
        int most = vigil.mode().haulers(vigil.phase()) + (vigil.difficulty() >= 4 ? 1 : 0);
        return count(vigil, Rimehauler.class) < most ? Kind.HAULER : Kind.WICKSNUFFER;
    }

    private static int count(Vigil vigil, Class<?> type) {
        int count = 0;
        for (VigilCreature creature : vigil.creatures()) {
            if (type.isInstance(creature)) count++;
        }
        return count;
    }

    /** Si baja el máximo porque alguien se va, sobran las últimas en llegar. */
    static void trimExcess(ServerLevel level, Vigil vigil) {
        List<VigilCreature> creatures = vigil.creatures();
        int thieves = thieves(vigil), others = creatures.size() - thieves;
        for (int i = creatures.size() - 1; i >= 0; i--) {
            if (creatures.get(i) instanceof Cinderthief thief) {
                // El que ya lleva una Brasa termina su huida.
                if (thieves <= vigil.maxThieves() || thief.loot() != null) continue;
                thieves--;
            } else {
                if (others <= vigil.maxCreatures()) continue;
                others--;
            }
            creatures.remove(i).dissolve();
        }
    }

    /** Al azar entre los encendidos, con más peso para los menos atacados. */
    public static @Nullable LinkedBrazier pickBrazier(Vigil vigil, RandomSource random) {
        double total = 0;
        for (LinkedBrazier brazier : vigil.braziers()) {
            total += weight(vigil, brazier);
        }
        double roll = random.nextDouble() * total;
        for (LinkedBrazier brazier : vigil.braziers()) {
            double weight = weight(vigil, brazier);
            if (weight > 0 && (roll -= weight) <= 0) {
                return brazier;
            }
        }
        return null;
    }

    private static double weight(Vigil vigil, LinkedBrazier brazier) {
        if (!brazier.isLit()) return 0;
        int attackers = 0;
        for (VigilCreature creature : vigil.creatures()) {
            if (creature.target() == brazier) attackers++;
        }
        return (brazier.isSealed() ? 0.1 : 1.0) / (1 + attackers);
    }

    public static <T extends Mob & VigilCreature> @Nullable T spawn(ServerLevel level, Vigil vigil, EntityType<T> type, LinkedBrazier target) {
        for (int attempt = 0; attempt < Balance.SPAWN_ATTEMPTS; attempt++) {
            Vec3 pos = tryPosition(level, type, target.pos(), vigil.hearthPos());
            if (pos != null) {
                return spawnAt(level, vigil, type, target, pos);
            }
        }
        return null;
    }

    public static <T extends Mob & VigilCreature> @Nullable T spawnAt(ServerLevel level, Vigil vigil, EntityType<T> type, LinkedBrazier target, Vec3 pos) {
        T creature = type.create(level, EntitySpawnReason.EVENT);
        if (creature == null) {
            return null;
        }
        creature.snapTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360, 0);
        creature.joinVigil(vigil, target);
        var health = creature.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * vigil.mode().health);
            creature.setHealth(creature.getMaxHealth());
        }
        if (!level.addFreshEntity(creature)) {
            return null;
        }
        vigil.creatures().add(creature);
        level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 0.6, pos.z, 20, 0.3, 0.5, 0.3, 0.03);
        return creature;
    }

    private static @Nullable Vec3 tryPosition(ServerLevel level, EntityType<?> type, BlockPos brazier, BlockPos hearth) {
        RandomSource random = level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = Balance.SPAWN_MIN_DISTANCE + 0.75 + random.nextDouble() * (Balance.SPAWN_MAX_DISTANCE - Balance.SPAWN_MIN_DISTANCE - 1.5);
        int x = (int) Math.floor(brazier.getX() + 0.5 + Math.cos(angle) * distance);
        int z = (int) Math.floor(brazier.getZ() + 0.5 + Math.sin(angle) * distance);
        // Siempre llegan de fuera, nunca de en medio del campamento.
        double outside = Math.sqrt(VigilStarter.horizontalDistanceSqr(hearth, brazier)) + Balance.SPAWN_OUTSIDE;
        if (VigilStarter.horizontalDistanceSqr(hearth, new BlockPos(x, 0, z)) < outside * outside) {
            return null;
        }
        // Prefiere la altura más parecida a la del brasero.
        for (int step = 0; step <= 16; step++) {
            BlockPos pos = new BlockPos(x, brazier.getY() + (step % 2 == 0 ? -step / 2 : (step + 1) / 2), z);
            if (!level.isLoaded(pos)) {
                return null;
            }
            if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) || !level.getFluidState(pos).isEmpty()) {
                continue;
            }
            Vec3 at = Vec3.atBottomCenterOf(pos);
            AABB box = type.getDimensions().makeBoundingBox(at);
            if (level.noCollision(box) && isFarFromPlayers(level, at)) {
                return at;
            }
        }
        return null;
    }

    private static boolean isFarFromPlayers(ServerLevel level, Vec3 pos) {
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.position().subtract(pos).horizontalDistance() <= Balance.SPAWN_PLAYER_DISTANCE) {
                return false;
            }
        }
        return true;
    }

    private VigilSpawner() {}
}
