package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * El avance de la Vieja Escarcha: una distancia al Hogar en una dirección fija. El cuerpo solo la muestra, así que no hay
 * agua, pistón ni pared que la detenga, y basta guardar dos números para que un reinicio la deje donde estaba.
 */
public final class RimeFight {
    public static final Codec<RimeFight> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.DOUBLE.fieldOf("angle").forGetter(f -> f.angle),
        Codec.DOUBLE.fieldOf("distance").forGetter(f -> f.distance),
        Codec.INT.fieldOf("received").forGetter(f -> f.received),
        Codec.INT.fieldOf("needed").forGetter(f -> f.needed)
    ).apply(i, RimeFight::new));

    private final double angle;
    /** Brasas para derretirla. Se fija al aparecer. */
    private final int needed;
    private double distance;
    private int received;

    private @Nullable OldMotherRime body;
    private @Nullable ServerBossEvent bar;
    private double groundY = Double.NaN;
    private double y = Double.NaN;
    private int push;
    private int stun;
    private int nextExhale = Balance.RIME_EXHALE_TICKS;
    private int age;
    private int meltAge;

    private RimeFight(double angle, double distance, int received, int needed) {
        this.angle = angle;
        this.distance = distance;
        this.received = received;
        this.needed = needed;
    }

    static RimeFight begin(ServerLevel level, Vigil vigil) {
        int needed = Math.min(Balance.RIME_MAX_EMBERS, Balance.RIME_EMBERS + Balance.RIME_EMBERS_PER_PLAYER * (vigil.difficulty() - 1));
        return new RimeFight(level.getRandom().nextDouble() * Math.PI * 2, Balance.RIME_START_DISTANCE, 0, needed);
    }

    public double distance() { return distance; }
    public int received() { return received; }
    public int needed() { return needed; }
    public boolean isMelted() { return received >= needed; }
    public boolean isStunned() { return stun > 0; }
    public @Nullable OldMotherRime body() { return body; }

    void tick(ServerLevel level, Vigil vigil, SolsticeHearthBlockEntity hearth) {
        if (isMelted()) {
            melt(level);
            return;
        }
        if (!embody(level, vigil)) {
            return;
        }
        age++;
        Vec3 fire = Vec3.atBottomCenterOf(vigil.hearthPos());
        int action = OldMotherRime.WALK;
        if (push > 0) {
            push--;
            distance = Math.min(Balance.RIME_MAX_DISTANCE, distance + Balance.RIME_PUSH / Balance.RIME_PUSH_TICKS);
        }
        if (stun > 0) {
            stun--;
            action = OldMotherRime.STUNNED;
        } else {
            distance = Math.max(Balance.RIME_REACH, distance - Balance.RIME_SPEED / 20);
            if (distance <= Balance.RIME_REACH) {
                action = OldMotherRime.SNUFF;
                hearth.setFuel(hearth.fuel() - Balance.RIME_FUEL_DRAIN / 20);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, fire.x, fire.y + 0.9, fire.z, 1, 0.2, 0.1, 0.2, 0.02);
                if (age % 40 == 0) {
                    vigil.tellNearby(level, Component.translatable("message.solsticevigil.rime.at_hearth"));
                }
            }
            if (exhale(level, vigil)) {
                action = OldMotherRime.EXHALE;
            }
        }
        body.place(position(level, vigil), fire, action);
        chill(level, vigil);
        updateBar(level, vigil);
    }

    /** Su cuerpo no se guarda: se crea de nuevo si falta. */
    private boolean embody(ServerLevel level, Vigil vigil) {
        if (body != null && !body.isRemoved()) {
            return true;
        }
        OldMotherRime created = ModContent.OLD_MOTHER_RIME.get().create(level, EntitySpawnReason.EVENT);
        if (created == null) {
            return false;
        }
        created.joinVigil(vigil, null);
        created.place(position(level, vigil), Vec3.atBottomCenterOf(vigil.hearthPos()), OldMotherRime.WALK);
        if (!level.addFreshEntity(created)) {
            return false;
        }
        body = created;
        body.sing(level);
        return true;
    }

    // ---- Posición ----

    private Vec3 position(ServerLevel level, Vigil vigil) {
        if (Double.isNaN(groundY)) {
            // Sigue el terreno desde el Hogar hasta ella, para no confundir la copa de un árbol con el suelo.
            groundY = vigil.hearthPos().getY();
            for (double d = 1; d < distance; d++) {
                groundY = floorNear(level, vigil, d, groundY);
            }
        }
        groundY = floorNear(level, vigil, distance, groundY);
        y = Double.isNaN(y) ? groundY : y + Math.clamp(groundY - y, -0.2, 0.2);
        BlockPos hearth = vigil.hearthPos();
        return new Vec3(hearth.getX() + 0.5 + Math.cos(angle) * distance, y, hearth.getZ() + 0.5 + Math.sin(angle) * distance);
    }

    private double floorNear(ServerLevel level, Vigil vigil, double distance, double from) {
        int x = Mth.floor(vigil.hearthPos().getX() + 0.5 + Math.cos(angle) * distance);
        int z = Mth.floor(vigil.hearthPos().getZ() + 0.5 + Math.sin(angle) * distance);
        int base = Mth.floor(from);
        for (int step = 0; step <= 8; step++) {
            BlockPos pos = new BlockPos(x, base + (step % 2 == 0 ? -step / 2 : (step + 1) / 2), z);
            if (level.isLoaded(pos) && isGround(level, pos.below()) && !isGround(level, pos)) {
                return pos.getY();
            }
        }
        return from;
    }

    private static boolean isGround(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(Blocks.BARRIER) && state.isCollisionShapeFullBlock(level, pos);
    }

    // ---- Poderes ----

    /** Verdadero mientras coge aire: avisa durante dos segundos antes de soplar. */
    private boolean exhale(ServerLevel level, Vigil vigil) {
        nextExhale--;
        if (nextExhale > Balance.RIME_EXHALE_WARNING) {
            return false;
        }
        LinkedBrazier target = null;
        for (LinkedBrazier brazier : vigil.braziers()) {
            if (brazier.isLit() && (target == null || brazier.center().distanceToSqr(body.position()) < target.center().distanceToSqr(body.position()))) {
                target = brazier;
            }
        }
        if (target == null) {
            nextExhale = Balance.RIME_EXHALE_WARNING + 1;
            return false;
        }
        if (nextExhale == Balance.RIME_EXHALE_WARNING) {
            level.playSound(null, body.blockPosition(), ModContent.SOUND_RIME_EXHALE.get(), SoundSource.HOSTILE, 2.5F, 1.0F);
        }
        Vec3 mouth = body.position().add(0, 2.9, 0);
        Vec3 way = target.center().subtract(mouth);
        if (nextExhale <= 10) {
            for (int i = 0; i < 8; i++) {
                Vec3 at = mouth.add(way.scale(level.getRandom().nextDouble()));
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0.02);
            }
        }
        if (nextExhale <= 0) {
            vigil.setHeat(level, target, target.heat() - Balance.RIME_EXHALE_HEAT);
            nextExhale = Balance.RIME_EXHALE_TICKS;
        }
        return true;
    }

    /** El frío a su alrededor frena, congela y consume las Brasas al doble de velocidad. */
    private void chill(ServerLevel level, Vigil vigil) {
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative() || Math.abs(player.getY() - body.getY()) > 6
                || player.position().subtract(body.position()).horizontalDistance() > Balance.RIME_AURA) {
                continue;
            }
            if (age % 10 == 0) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, true, false));
                Embers.hasten(player, vigil, 10);
            }
            if (player.canFreeze()) {
                player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 10, player.getTicksFrozen() + Balance.RIME_FREEZE_PER_TICK));
            }
        }
    }

    /** Un jugador le ofrece una Brasa. */
    public void feed(ServerLevel level, Vigil vigil, ServerPlayer player, ItemStack stack) {
        if (body == null || isMelted() || !vigil.phase().isNight()
            || player.position().subtract(body.position()).horizontalDistance() > Balance.RIME_FEED_RANGE) {
            return;
        }
        if (stun > 0) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.rime.stunned"));
            return;
        }
        if (!Embers.spend(level, vigil, player, stack)) {
            return;
        }
        received++;
        push = Balance.RIME_PUSH_TICKS;
        stun = Balance.RIME_STUN_TICKS;
        nextExhale = Balance.RIME_EXHALE_TICKS;
        level.playSound(null, body.blockPosition(), ModContent.SOUND_RIME_EMBER.get(), SoundSource.HOSTILE, 2.0F, 1.0F);
        level.sendParticles(ParticleTypes.FLAME, body.getX(), body.getY() + 1.8, body.getZ(), 40, 0.4, 0.7, 0.4, 0.08);
        level.sendParticles(ParticleTypes.CLOUD, body.getX(), body.getY() + 1.8, body.getZ(), 20, 0.4, 0.7, 0.4, 0.05);
        if (isMelted()) {
            level.sendParticles(ParticleTypes.FALLING_WATER, body.getX(), body.getY() + 1.5, body.getZ(), 80, 0.6, 1, 0.6, 0);
            vigil.rimeMelted(level);
            leave();
        } else {
            vigil.tellNearby(level, Component.translatable("message.solsticevigil.rime.fed", received, needed));
        }
    }

    // ---- Barra y despedida ----

    /** Se derrite durante cuatro segundos: vapor, agua y, al final, un estallido de luz. */
    private void melt(ServerLevel level) {
        if (body == null || meltAge > Balance.RIME_MELT_TICKS) return;
        double x = body.getX(), y = body.getY(), z = body.getZ();
        if (++meltAge < Balance.RIME_MELT_TICKS) {
            double height = 3.3 * (1 - meltAge / (double) Balance.RIME_MELT_TICKS);
            level.sendParticles(ParticleTypes.FALLING_WATER, true, true, x, y + height, z, 6, 0.6, 0.3, 0.6, 0);
            level.sendParticles(ParticleTypes.CLOUD, true, true, x, y + height, z, 3, 0.4, 0.3, 0.4, 0.05);
            level.sendParticles(ParticleTypes.FLAME, true, true, x, y + 0.3, z, 4, 0.8, 0.2, 0.8, 0.03);
        } else {
            level.sendParticles(ParticleTypes.END_ROD, true, true, x, y + 1, z, 120, 0.3, 0.8, 0.3, 0.25);
            level.sendParticles(ParticleTypes.SNOWFLAKE, true, true, x, y + 1, z, 150, 0.5, 0.8, 0.5, 0.3);
            meltAge++;
        }
    }

    private void updateBar(ServerLevel level, Vigil vigil) {
        if (bar == null) {
            bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.translatable("entity.solsticevigil.old_mother_rime"),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
        }
        bar.setProgress(1 - received / (float) needed);
        if (age % 10 == 1) {
            for (ServerPlayer player : level.players()) {
                if (vigil.isNearby(player)) bar.addPlayer(player);
            }
            java.util.List.copyOf(bar.getPlayers()).stream().filter(p -> p.level() != level || !vigil.isNearby(p)).forEach(bar::removePlayer);
        }
    }

    /** Gesto final: se inclina si pierde, o apaga el Hogar con la mano si gana. */
    void gesture(ServerLevel level, Vigil vigil, boolean dawn) {
        hideBar();
        if (body != null && !body.isRemoved() && !body.isDissolving()) {
            if (!dawn) {
                distance = Balance.RIME_REACH;
            }
            body.place(position(level, vigil), Vec3.atBottomCenterOf(vigil.hearthPos()), dawn ? OldMotherRime.BOW : OldMotherRime.SNUFF);
        }
    }

    void leave() {
        hideBar();
        if (body != null) {
            body.dissolve();
        }
    }

    private void hideBar() {
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
    }
}
