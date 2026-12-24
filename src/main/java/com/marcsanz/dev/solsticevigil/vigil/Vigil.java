package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.block.HearthFire;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import com.marcsanz.dev.solsticevigil.item.EmberData;
import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** Una Vigil en marcha: reloj, calor, derrota, victoria y recompensa. */
public final class Vigil {
    public static final Codec<Vigil> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("id").forGetter(v -> v.id),
        BlockPos.CODEC.fieldOf("hearth").forGetter(v -> v.hearthPos),
        UUIDUtil.CODEC.fieldOf("starter").forGetter(v -> v.starter),
        LinkedBrazier.CODEC.listOf().fieldOf("braziers").forGetter(v -> v.braziers),
        Codec.INT.fieldOf("initial_braziers").forGetter(v -> v.initialBraziers),
        VigilPhase.CODEC.fieldOf("phase").forGetter(v -> v.phase),
        Codec.INT.fieldOf("ticks_left").forGetter(v -> v.ticksLeft),
        UUIDUtil.CODEC_SET.fieldOf("participants").forGetter(v -> v.participants),
        Codec.INT.listOf(LossCause.values().length, LossCause.values().length).fieldOf("loss_counters")
            .forGetter(v -> java.util.Arrays.stream(v.lossCounters).boxed().toList()),
        Codec.INT.fieldOf("reward").forGetter(v -> v.reward),
        VigilMode.CODEC.optionalFieldOf("mode", VigilMode.HAULERS).forGetter(v -> v.mode),
        Config.Rules.CODEC.optionalFieldOf("rules", Config.Rules.DEFAULT).forGetter(v -> v.rules),
        RimeFight.CODEC.optionalFieldOf("boss").forGetter(v -> Optional.ofNullable(v.boss)),
        Codec.BOOL.optionalFieldOf("heart", false).forGetter(v -> v.piece),
        Codec.INT.listOf().optionalFieldOf("counts", List.of()).forGetter(v -> java.util.Arrays.stream(v.counts).boxed().toList())
    ).apply(i, Vigil::new));

    private final UUID id;
    private final BlockPos hearthPos;
    private final UUID starter;
    private final List<LinkedBrazier> braziers;
    private final int initialBraziers;
    private final Set<UUID> participants;
    private final int[] lossCounters;
    private final VigilMode mode;
    private final Config.Rules rules;
    private VigilPhase phase;
    private int ticksLeft;
    /** Ascuas pendientes de aparecer. Se guarda para que un reinicio justo al ganar no las pierda ni las repita. */
    private int reward;
    /** Igual, con la pieza del nivel. */
    private boolean piece;
    private @Nullable RimeFight boss;
    /** Lo ocurrido en este intento, para la hoja de estadísticas. */
    private final int[] counts;

    // Lo que sigue no se guarda: las Brasas y las criaturas no sobreviven a un reinicio.
    private final Map<UUID, ActiveEmber> embers = new HashMap<>();
    private final List<VigilCreature> creatures = new ArrayList<>();
    private final Map<UUID, VigilSyncPayload> lastSent = new HashMap<>();
    private final Map<UUID, int[]> abandonHolds = new HashMap<>();
    private final Map<UUID, Long> robbedAt = new HashMap<>();
    private final Map<UUID, Integer> lastChip = new HashMap<>();
    private final Map<UUID, Integer> freed = new HashMap<>();
    /** Con todo sumado, al ganar; hasta entonces, nulo. */
    private @Nullable Integer finalPoints;
    private int lastSqueal = -Balance.SQUEAL_PAUSE_TICKS;
    private int difficulty = 1;
    private int age;
    private int nextWave = Balance.FIRST_WAVE_TICKS;
    private boolean seenLoaded;
    private boolean finished;

    private record ActiveEmber(UUID holder, long expiresAt) {}

    Vigil(BlockPos hearthPos, UUID starter, List<BlockPos> braziers, VigilMode mode) {
        this(UUID.randomUUID(), hearthPos.immutable(), starter,
            braziers.stream().map(pos -> new LinkedBrazier(pos, Balance.MAX_HEAT)).toList(), braziers.size(),
            VigilPhase.KINDLING, VigilPhase.KINDLING.duration, starter.equals(net.minecraft.util.Util.NIL_UUID) ? Set.of() : Set.of(starter), List.of(0, 0, 0), 0, mode, Config.rules(), Optional.empty(), false, List.of());
    }

    private Vigil(UUID id, BlockPos hearthPos, UUID starter, List<LinkedBrazier> braziers, int initialBraziers, VigilPhase phase,
                  int ticksLeft, Set<UUID> participants, List<Integer> lossCounters, int reward, VigilMode mode, Config.Rules rules, Optional<RimeFight> boss, boolean piece, List<Integer> counts) {
        this.id = id;
        this.hearthPos = hearthPos;
        this.starter = starter;
        this.braziers = new ArrayList<>(braziers);
        this.initialBraziers = initialBraziers;
        this.phase = phase;
        this.ticksLeft = ticksLeft;
        this.participants = new HashSet<>(participants);
        this.lossCounters = lossCounters.stream().mapToInt(Integer::intValue).toArray();
        this.reward = reward;
        this.mode = mode;
        this.rules = rules;
        this.boss = boss.orElse(null);
        this.piece = piece;
        this.counts = java.util.Arrays.copyOf(counts.stream().mapToInt(Integer::intValue).toArray(), Stat.COUNT);
    }

    // ---- Consulta ----

    public UUID id() { return id; }
    public BlockPos hearthPos() { return hearthPos; }
    public VigilPhase phase() { return phase; }
    public int ticksLeft() { return ticksLeft; }
    public List<LinkedBrazier> braziers() { return braziers; }
    public List<VigilCreature> creatures() { return creatures; }
    public Set<UUID> participants() { return participants; }
    public int lossCounter(LossCause cause) { return lossCounters[cause.ordinal()]; }
    public int difficulty() { return difficulty; }
    public VigilMode mode() { return mode; }
    public int initialBraziers() { return initialBraziers; }
    public @Nullable RimeFight boss() { return boss; }
    /** La jefa está en el campo, ni derretida ni pendiente de llegar. */
    public boolean isBossActive() { return boss != null && !boss.isMelted(); }
    public int pendingReward() { return reward; }
    public boolean pendingPiece() { return piece; }
    public boolean isFinished() { return finished; }

    public int litBraziers() {
        int lit = 0;
        for (LinkedBrazier brazier : braziers) {
            if (brazier.isLit()) lit++;
        }
        return lit;
    }

    public @Nullable LinkedBrazier brazierAt(BlockPos pos) {
        for (LinkedBrazier brazier : braziers) {
            if (brazier.pos().equals(pos)) return brazier;
        }
        return null;
    }

    public int maxCreatures() {
        double most = Math.max(2, 2 + braziers.size() / 2 + 2 * (difficulty - 1) + mode.extraCreatures) * rules.creatures();
        return Math.clamp((int) Math.ceil(most), 1, Balance.MAX_CREATURES);
    }

    /** Máximo de Robabrasas, aparte de {@link #maxCreatures()}: así no quitan sitio a las que atacan el fuego. */
    public int maxThieves() {
        int most = mode.thieves(phase);
        return most == 0 ? 0 : Math.clamp((int) Math.ceil((most + difficulty - 1) * rules.creatures()), 1, Balance.MAX_THIEVES);
    }

    /** Lo que dura una fase con las opciones de esta Vigil. */
    public int duration(VigilPhase phase) {
        return phase.isNight() ? (int) Math.round(phase.duration * rules.duration()) : phase.duration;
    }

    // ---- Estadísticas ----

    public int count(Stat stat) { return counts[stat.ordinal()]; }

    /** La hoja con lo que lleva este intento. */
    ScoreSheet liveSheet(ScoreSheet sheet) {
        return sheet.with(mode, counts);
    }

    private VigilSyncPayload.Score score(ServerLevel level) {
        ScoreSheet sheet = VigilManager.get(level).sheet();
        ScoreSheet.Entry entry = sheet.entry(mode);
        boolean open = !entry.won();
        if (finalPoints != null) return new VigilSyncPayload.Score(finalPoints, sheet.score(), entry.score() == finalPoints);
        // Tras perder, el intento ya está apuntado: no se descuenta a sí mismo.
        int defeats = open ? entry.attempts() - (phase == VigilPhase.EMBERS_OUT ? 1 : 0) : 0;
        return new VigilSyncPayload.Score(ScoreSheet.points(counts, Math.max(0, defeats)), sheet.score(), open);
    }

    void add(Stat stat) {
        if (!phase.isEnding()) counts[stat.ordinal()]++;
    }

    /** Una criatura vencida por un jugador: cuenta por tipo y por arma. */
    void addKill(VigilCreature creature, DamageSource source) {
        ItemStack weapon = source.getWeaponItem();
        add(source.getDirectEntity() != source.getEntity() ? Stat.BOW : weapon != null && weapon.is(ItemTags.SWORDS) ? Stat.SWORD : Stat.OTHER);
        add(creature instanceof Cinderthief ? Stat.CINDERTHIEF : creature instanceof Rimehauler ? Stat.RIMEHAULER : Stat.WICKSNUFFER);
    }

    // ---- Brasas ----

    /** Crea una Brasa a nombre de alguien. */
    EmberData kindle(UUID holder, long now) {
        EmberData data = new EmberData(id, UUID.randomUUID(), now + Balance.EMBER_TICKS, Balance.EMBER_TICKS);
        embers.put(data.id(), new ActiveEmber(holder, data.expiresAt()));
        return data;
    }

    /** Cambia de manos sin dejar de consumirse. */
    void passEmber(EmberData data, UUID newHolder) {
        embers.computeIfPresent(data.id(), (key, ember) -> new ActiveEmber(newHolder, ember.expiresAt));
    }

    /** Le quita tiempo de vida y devuelve los datos nuevos para el objeto. */
    EmberData hasten(EmberData data, int ticks) {
        EmberData faster = new EmberData(data.vigil(), data.id(), data.expiresAt() - ticks, data.duration());
        embers.computeIfPresent(data.id(), (key, ember) -> new ActiveEmber(ember.holder, faster.expiresAt()));
        return faster;
    }

    public boolean isEmberAlive(EmberData data, UUID holder, long now) {
        ActiveEmber ember = embers.get(data.id());
        return !finished && !phase.isEnding() && ember != null && ember.holder.equals(holder) && ember.expiresAt > now;
    }

    public boolean hasEmber(UUID holder) {
        for (ActiveEmber ember : embers.values()) {
            if (ember.holder.equals(holder)) return true;
        }
        return false;
    }

    void revokeEmber(UUID emberId) {
        embers.remove(emberId);
    }

    /** Las Brasas en mano que ya no estén en su inventario dejan de valer. */
    void keepOnlyEmber(UUID holder, @Nullable UUID emberId) {
        if (!embers.isEmpty()) {
            embers.entrySet().removeIf(e -> e.getValue().holder.equals(holder) && !e.getKey().equals(emberId));
        }
    }

    void forgetHolder(UUID holder) {
        embers.values().removeIf(ember -> ember.holder.equals(holder));
    }

    void markRobbed(UUID player, long now) {
        robbedAt.put(player, now);
    }

    /** Tras un robo hay un respiro de 8 segundos. */
    boolean wasRobbedRecently(UUID player, long now) {
        return now - robbedAt.getOrDefault(player, Long.MIN_VALUE / 2) < Balance.ROBBED_GRACE_TICKS;
    }

    /** Los Robabrasas chillan poco: solo si están muy cerca, no siempre, y nunca dos seguidos. */
    public boolean maySqueal(ServerLevel level, double distance) {
        if (distance > Balance.SQUEAL_DISTANCE || age - lastSqueal < Balance.SQUEAL_PAUSE_TICKS || level.getRandom().nextInt(3) != 0) return false;
        lastSqueal = age;
        return true;
    }

    // ---- Hielo ----

    /** El hielo apaga el fuego: al romperlo habrá que volver a encenderlo. */
    public void seal(ServerLevel level, LinkedBrazier brazier) {
        if (!brazier.isExposed() || !phase.isNight()) return;
        brazier.setSeal(Balance.SEAL_STRENGTH);
        brazier.setHeat(0);
        add(Stat.FROZEN);
        level.playSound(null, brazier.pos(), ModContent.SOUND_ICE_SEAL.get(), SoundSource.BLOCKS, 1.5F, 1.0F);
        tellNearby(level, Component.translatable("message.solsticevigil.brazier.sealed"));
        showBrazier(level, brazier, true);
    }

    /** Un golpe al hielo de un brasero, con cualquier cosa. */
    public void chip(ServerLevel level, LinkedBrazier brazier, ServerPlayer player, ItemStack tool) {
        if (!brazier.isSealed() || phase.isEnding() || age - lastChip.getOrDefault(player.getUUID(), -100) < Balance.SEAL_HIT_COOLDOWN) return;
        lastChip.put(player.getUUID(), age);
        int hit = tool.is(ItemTags.PICKAXES) ? Balance.SEAL_PICK_HIT : Balance.SEAL_HIT;
        brazier.setSeal(brazier.seal() - hit);
        Vec3 at = brazier.center();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), at.x, at.y + 0.3, at.z, 15, 0.4, 0.4, 0.4, 0.05);
        if (brazier.isSealed()) {
            level.playSound(null, brazier.pos(), SoundEvents.BRITTLE_ICE_CRACK, SoundSource.BLOCKS, 1.0F, 0.8F);
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.brazier.chip", (brazier.seal() + hit - 1) / hit));
        } else {
            unseal(level, brazier, player);
        }
    }

    void unseal(ServerLevel level, LinkedBrazier brazier, ServerPlayer player) {
        brazier.setSeal(0);
        level.playSound(null, brazier.pos(), ModContent.SOUND_ICE_BREAK.get(), SoundSource.BLOCKS, 1.2F, 1.0F);
        player.sendOverlayMessage(Component.translatable("message.solsticevigil.brazier.freed"));
        showBrazier(level, brazier, true);
        if (freed.merge(player.getUUID(), 1, Integer::sum) == 3) {
            Awards.grant(player, "breaking_the_ice");
        }
    }

    public void warm(ServerLevel level, LinkedBrazier brazier, double amount) {
        setHeat(level, brazier, brazier.heat() + amount);
    }

    public void setHeat(ServerLevel level, LinkedBrazier brazier, double heat) {
        boolean wasLit = brazier.isLit();
        brazier.setHeat(heat);
        if (wasLit && !brazier.isLit()) {
            add(Stat.OUT);
            level.playSound(null, brazier.pos(), ModContent.SOUND_BRAZIER_OUT.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            Vec3 at = brazier.center();
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.6, at.z, 25, 0.2, 0.2, 0.2, 0.02);
        }
        showBrazier(level, brazier, true);
    }

    // ---- Ciclo de vida ----

    void begin(ServerLevel level) {
        seenLoaded = true;
        for (LinkedBrazier brazier : braziers) {
            showBrazier(level, brazier, true);
        }
        showHearth(level);
        updatePresence(level);
        announcePhase(level);
        forNearby(level, player -> {
            Awards.grant(player, "root");
            Awards.grant(player, "first_kindling");
        });
        sync(level);
    }

    public void tick(ServerLevel level) {
        if (finished) {
            return;
        }
        if (!isAreaLoaded(level)) {
            tickUnloaded(level);
            return;
        }
        seenLoaded = true;
        age++;

        // 1. Validar
        if (!(level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity hearth)) {
            cancel(level);
            return;
        }
        braziers.removeIf(b -> !level.getBlockState(b.pos()).is(ModContent.VIGIL_BRAZIER.get()));
        if (braziers.isEmpty()) {
            cancel(level);
            return;
        }
        creatures.removeIf(creature -> creature.asMob().isRemoved() || !creature.asMob().isAlive());

        // 2. Presentes
        int present = updatePresence(level);

        if (phase.isNight()) {
            // 3. Consumo
            hearth.setFuel(hearth.fuel() - Balance.HEARTH_FUEL_LOSS * mode.fuelLoss / 20);
            for (LinkedBrazier brazier : braziers) {
                if (brazier.isLit()) {
                    setHeat(level, brazier, brazier.heat() - heatLoss() / 20);
                }
            }
            // 4. Ataques al fuego
            for (VigilCreature creature : creatures) {
                LinkedBrazier target = creature.drainTarget();
                if (target != null && target.isExposed()) {
                    setHeat(level, target, target.heat() - creature.drainPerSecond() / 20);
                }
            }
            if (boss != null) {
                boss.tick(level, this, hearth);
            }
        }

        // 5. Reloj y fase
        ticksLeft--;
        boolean timeUp = false;
        boolean phaseChanged = false;
        if (ticksLeft <= 0) {
            switch (phase) {
                case KINDLING -> phaseChanged = enter(level, VigilPhase.DUSK);
                case DUSK -> phaseChanged = enter(level, VigilPhase.MIDNIGHT);
                case MIDNIGHT -> phaseChanged = enter(level, VigilPhase.COLDEST_HOUR);
                case COLDEST_HOUR -> timeUp = true;
                case DAYBREAK, EMBERS_OUT -> {
                    finish(level);
                    return;
                }
            }
        }

        // 6. Derrota y victoria
        if (phase.isNight() && !phaseChanged) {
            LossCause loss = countLosses(level, hearth.fuel() <= 0, litBraziers() == 0, present == 0);
            if (loss != null) {
                lose(level, loss.key());
            } else if (timeUp) {
                if (litBraziers() > 0) {
                    win(level);
                } else {
                    lose(level, LossCause.BRAZIERS.key());
                }
            }
        }

        // 7. Criaturas
        if (phase.isNight()) {
            VigilSpawner.trimExcess(level, this);
            // Un Robabrasas suelto no amenaza al fuego: no cuenta para retrasar la oleada.
            if (creatures.stream().allMatch(creature -> creature instanceof Cinderthief)) {
                nextWave = Math.min(nextWave, Balance.EMPTY_WAVE_TICKS);
            }
            if (--nextWave <= 0) {
                VigilSpawner.spawnGroup(level, this);
                nextWave = (int) (Balance.SPAWN_INTERVAL_TICKS * mode.waveTime);
            }
        } else if (phase.isEnding()) {
            tickEnding(level);
        }

        // 8. Mundo e interfaz
        showHearth(level);
        sync(level);
    }

    private double heatLoss() {
        return phase.heatLoss * mode.heatLoss * rules.heatLoss();
    }

    private boolean isAreaLoaded(ServerLevel level) {
        if (!level.isLoaded(hearthPos) || !level.shouldTickBlocksAt(hearthPos)) {
            return false;
        }
        for (LinkedBrazier brazier : braziers) {
            if (!level.isLoaded(brazier.pos())) return false;
        }
        return true;
    }

    /**
     * Con la zona descargada todo se detiene salvo la cuenta de abandono: si no, irse muy lejos la congelaría para siempre.
     * Tras un reinicio no cuenta hasta que alguien vuelva a cargar la zona, para dar tiempo a reconectarse.
     */
    private void tickUnloaded(ServerLevel level) {
        creatures.removeIf(creature -> creature.asMob().isRemoved());
        sync(level);
        if (!seenLoaded || phase.isEnding()) {
            return;
        }
        if (++lossCounters[LossCause.ABANDONED.ordinal()] >= LossCause.ABANDONED.limit) {
            // Leer los bloques vuelve a cargar la zona una sola vez, para dejarla apagada y limpia.
            lose(level, LossCause.ABANDONED.key());
            finish(level);
        }
    }

    private int updatePresence(ServerLevel level) {
        Vec3 center = Vec3.atCenterOf(hearthPos);
        int present = 0;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            double distance = player.position().subtract(center).horizontalDistance();
            if (distance <= Balance.JOIN_RADIUS && !phase.isEnding()) {
                participants.add(player.getUUID());
            }
            if (distance < Balance.PRESENT_RADIUS && participants.contains(player.getUUID())) {
                present++;
            }
        }
        if (age % Balance.DIFFICULTY_REFRESH_TICKS == 0) {
            difficulty = Math.clamp(present, 1, Balance.MAX_DIFFICULTY_PLAYERS);
        }
        return present;
    }

    private @Nullable LossCause countLosses(ServerLevel level, boolean noFuel, boolean noFlame, boolean noPlayers) {
        boolean[] failing = {noFuel, noFlame, noPlayers};
        LossCause result = null;
        for (LossCause cause : LossCause.values()) {
            int index = cause.ordinal();
            if (!failing[index]) {
                lossCounters[index] = 0;
                continue;
            }
            int count = ++lossCounters[index];
            if (count == 1) {
                forNearby(level, player -> player.sendOverlayMessage(Component.translatable("message.solsticevigil.warning." + cause.key())));
            }
            if (count % 20 == 1) {
                playToNearby(level, ModContent.SOUND_WARNING.get(), 0.8F, 0.8F + 0.6F * count / cause.limit);
            }
            if (count >= cause.limit && result == null) {
                result = cause;
            }
        }
        return result;
    }

    private boolean enter(ServerLevel level, VigilPhase next) {
        phase = next;
        ticksLeft = duration(next);
        if (rules.boss() && mode.hasBoss(next)) {
            summonBoss(level);
        } else if (next.isNight() && boss != null) {
            boss.leave();
            boss = null;
        }
        announcePhase(level);
        return true;
    }

    /** Falso si ya había una. */
    public boolean summonBoss(ServerLevel level) {
        if (boss != null || !phase.isNight()) return false;
        boss = RimeFight.begin(level, this);
        return true;
    }

    private void announcePhase(ServerLevel level) {
        String hint = phase.isNight() && isBossActive() && boss.received() == 0 && boss.distance() >= Balance.RIME_START_DISTANCE ? "message.solsticevigil.rime.arrives"
            : "message.solsticevigil.phase." + phase.getSerializedName() + ".hint";
        announce(level, phase.getSerializedName(), Component.translatable(hint));
        if (!phase.isEnding()) {
            playToNearby(level, ModContent.SOUND_PHASE.get(), 1.0F, 1.0F - 0.08F * phase.ordinal());
        }
    }

    private void announce(ServerLevel level, String key, Component subtitle) {
        Component title = Component.translatable("message.solsticevigil.phase." + key);
        forNearby(level, player -> {
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
        });
    }

    // ---- Finales ----

    public void win(ServerLevel level) {
        if (phase.isEnding()) return;
        VigilManager manager = VigilManager.get(level);
        boolean melted = boss != null && boss.isMelted(), beaten = melted || mode != VigilMode.LONGEST || !rules.boss();
        // Repetir un nivel ya superado es solo por jugar: ni pieza, ni Ascua, ni puntos.
        piece = beaten && !manager.isCompleted(mode);
        reward = piece ? 1 : 0;
        ScoreSheet sheet = manager.sheet();
        ScoreSheet.Entry entry = sheet.entry(mode);
        boolean counted = beaten && !entry.won();
        if (beaten) finalPoints = ScoreSheet.finalPoints(counts, litBraziers(), entry.won() ? 0 : entry.attempts());
        sheet.record(mode, counts, beaten, litBraziers());
        if (beaten) manager.complete(mode);
        if (counted) {
            tellAll(level, Component.translatable("message.solsticevigil.score", finalPoints, sheet.score()));
            if (sheet.isComplete() && sheet.score() > manager.previousRecord() && manager.sheets().size() > 1) {
                tellAll(level, Component.translatable("message.solsticevigil.score.record", sheet.score()));
            }
        } else if (beaten) {
            tellAll(level, Component.translatable("message.solsticevigil.score.repeat", finalPoints));
        }
        if (!beaten) tellAll(level, Component.translatable("message.solsticevigil.piece.missed"));
        enter(level, VigilPhase.DAYBREAK);
        startEnding();
        if (boss != null) boss.gesture(level, this, true);
        award(level, melted);
        // El primer segundo es silencio: todo queda congelado en el sitio.
        creatures.forEach(creature -> creature.asMob().setNoAi(true));
    }

    public void lose(ServerLevel level, String cause) {
        if (phase.isEnding()) return;
        reward = 0;
        piece = false;
        VigilManager.get(level).sheet().record(mode, counts, false, 0);
        phase = VigilPhase.EMBERS_OUT;
        ticksLeft = phase.duration;
        announce(level, phase.getSerializedName(), Component.translatable("message.solsticevigil.defeat." + cause));
        startEnding();
        if (boss != null) boss.gesture(level, this, false);
        creatures.forEach(VigilCreature::dissolve);
        playToNearby(level, ModContent.SOUND_DEFEAT.get(), 1.0F, 1.0F);
        Vec3 at = Vec3.atCenterOf(hearthPos);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.6, at.z, 60, 0.3, 0.4, 0.3, 0.03);
    }

    /** La jefa cae: lo tienen que notar todos, estén donde estén. */
    void rimeMelted(ServerLevel level) {
        add(Stat.RIME);
        forNearby(level, player -> {
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.solsticevigil.rime.melted.hint")));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.solsticevigil.rime.melted")));
        });
        playToNearby(level, ModContent.SOUND_RIME_MELT.get(), 1.0F, 1.0F);
    }

    /** Logros de partida, para los participantes presentes. */
    private void award(ServerLevel level, boolean melted) {
        boolean untouched = initialBraziers == Balance.MAX_BRAZIERS && litBraziers() == Balance.MAX_BRAZIERS;
        forNearby(level, player -> {
            Awards.grant(player, "made_it_to_dawn");
            if (untouched) Awards.grant(player, "not_one_flame_lost");
            if (melted) Awards.grant(player, "warm_reception");
        });
    }

    private void startEnding() {
        java.util.Arrays.fill(lossCounters, 0);
        embers.clear();
    }

    private void tickEnding(ServerLevel level) {
        int elapsed = phase.duration - ticksLeft;
        if (elapsed == 80 && boss != null) {
            boss.leave();
        }
        if (phase != VigilPhase.DAYBREAK) {
            return;
        }
        Vec3 at = Vec3.atCenterOf(hearthPos);
        if (elapsed == 20) {
            creatures.forEach(VigilCreature::dissolve);
            level.playSound(null, hearthPos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 2.0F, 0.5F);
        }
        if (elapsed >= 20 && elapsed < 160) {
            for (int i = 0; i < 12; i++) {
                double y = at.y + 0.5 + level.getRandom().nextDouble() * 28;
                level.sendParticles(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.FLAME, true, true, at.x, y, at.z, 1, 0.25, 0.5, 0.25, 0.01);
            }
        }
        if (elapsed == 60) {
            playToNearby(level, ModContent.SOUND_VICTORY.get(), 1.0F, 1.0F);
        }
        if (elapsed >= 120) {
            dropReward(level);
        }
    }

    private void dropReward(ServerLevel level) {
        for (; reward > 0; reward--) {
            drop(level, new ItemStack(ModContent.DAWNCOAL.get()));
        }
        if (piece) {
            piece = false;
            ItemStack stack = new ItemStack(mode.piece());
            drop(level, stack);
            int have = Integer.bitCount(VigilManager.get(level).completed());
            VigilMode[] levels = VigilMode.values();
            tellAll(level, Component.translatable("message.solsticevigil.piece", stack.getHoverName(), have, levels.length));
            if (have == levels.length) {
                tellAll(level, Component.translatable("message.solsticevigil.piece.all"));
            } else if (mode.ordinal() + 1 < levels.length) {
                tellAll(level, Component.translatable("message.solsticevigil.unlocked", Component.translatable("mode.solsticevigil." + levels[mode.ordinal() + 1].getSerializedName())));
            }
        }
    }

    private void tellAll(ServerLevel level, Component message) {
        forNearby(level, player -> player.sendSystemMessage(message));
    }

    private void drop(ServerLevel level, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, hearthPos.getX() + 0.2 + level.getRandom().nextDouble() * 0.6, hearthPos.getY() + 1.85,
            hearthPos.getZ() + 0.2 + level.getRandom().nextDouble() * 0.6, stack, 0, 0, 0);
        // Flota sobre las llamas, con el contorno brillante: dentro del fuego no se vería.
        item.setNoGravity(true);
        item.setUnlimitedLifetime();
        item.setPermanentlyInvulnerable(true);
        item.setGlowingTag(true);
        level.addFreshEntity(item);
    }

    /** Termina sin recompensa y limpia todo. */
    public void cancel(ServerLevel level) {
        reward = 0;
        piece = false;
        startEnding();
        finish(level);
    }

    private void finish(ServerLevel level) {
        boolean won = phase == VigilPhase.DAYBREAK;
        dropReward(level);
        finished = true;
        creatures.forEach(VigilCreature::dissolve);
        creatures.clear();
        if (boss != null) boss.leave();
        for (LinkedBrazier brazier : braziers) {
            showBrazier(level, brazier, false);
        }
        BlockState state = level.getBlockState(hearthPos);
        if (state.is(ModContent.SOLSTICE_HEARTH.get())) {
            level.setBlockAndUpdate(hearthPos, state.setValue(SolsticeHearthBlock.ACTIVE, false)
                .setValue(SolsticeHearthBlock.FIRE, won ? HearthFire.VICTORIOUS : HearthFire.OFF));
            if (won) {
                level.scheduleTick(hearthPos, state.getBlock(), Balance.VICTORIOUS_TICKS - Balance.ENDING_TICKS);
            }
        }
        for (UUID player : lastSent.keySet()) {
            sendClear(level, player);
        }
        lastSent.clear();
        forNearby(level, player -> player.sendOverlayMessage(Component.translatable("message.solsticevigil.again")));
        VigilManager.get(level).setDirty();
    }

    /** Se llama con cada clic repetido mientras se mantiene pulsado. */
    public void holdAbandon(ServerLevel level, ServerPlayer player) {
        if (phase.isEnding()) return;
        if (!player.getUUID().equals(starter)) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.abandon.not_starter"));
            return;
        }
        int now = (int) (level.getGameTime() & Integer.MAX_VALUE);
        int[] hold = abandonHolds.computeIfAbsent(player.getUUID(), key -> new int[]{now, now});
        if (now - hold[1] > 8) {
            hold[0] = now;
        }
        hold[1] = now;
        int held = now - hold[0];
        if (held >= Balance.ABANDON_HOLD_TICKS) {
            lose(level, "surrender");
        } else {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.abandon.hold", (Balance.ABANDON_HOLD_TICKS - held + 19) / 20));
        }
    }

    // ---- Depuración ----

    public void jumpTo(ServerLevel level, VigilPhase target) {
        if (target == VigilPhase.DAYBREAK) {
            win(level);
        } else if (target == VigilPhase.EMBERS_OUT) {
            lose(level, LossCause.BRAZIERS.key());
        } else if (!phase.isEnding()) {
            enter(level, target);
        }
    }

    // ---- Mundo ----

    private void showHearth(ServerLevel level) {
        if (!(level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity hearth)) return;
        HearthFire fire = switch (phase) {
            case DAYBREAK -> HearthFire.VICTORIOUS;
            case EMBERS_OUT -> HearthFire.OFF;
            default -> hearth.fuel() > 0 ? HearthFire.LIT : HearthFire.DYING;
        };
        BlockState state = level.getBlockState(hearthPos);
        BlockState wanted = state.setValue(SolsticeHearthBlock.FIRE, fire).setValue(SolsticeHearthBlock.ACTIVE, true);
        if (state != wanted) {
            level.setBlockAndUpdate(hearthPos, wanted);
        }
    }

    private static void showBrazier(ServerLevel level, LinkedBrazier brazier, boolean linked) {
        BlockState state = level.getBlockState(brazier.pos());
        if (!state.is(ModContent.VIGIL_BRAZIER.get())) return;
        BlockState wanted = state.setValue(VigilBrazierBlock.HEAT, VigilBrazierBlock.levelFor(brazier.heat())).setValue(VigilBrazierBlock.LINKED, linked)
            .setValue(VigilBrazierBlock.SEALED, linked && brazier.isSealed());
        if (state != wanted) {
            level.setBlockAndUpdate(brazier.pos(), wanted);
        }
    }

    // ---- Jugadores cercanos ----

    public boolean isNearby(ServerPlayer player) {
        return participants.contains(player.getUUID())
            && player.position().subtract(Vec3.atCenterOf(hearthPos)).horizontalDistance() < Balance.PRESENT_RADIUS;
    }

    void tellNearby(ServerLevel level, Component message) {
        forNearby(level, player -> player.sendOverlayMessage(message));
    }

    private void forNearby(ServerLevel level, java.util.function.Consumer<ServerPlayer> action) {
        for (ServerPlayer player : level.players()) {
            if (isNearby(player)) action.accept(player);
        }
    }

    /** Suena junto a cada participante para que se oiga en todo el campamento. */
    private void playToNearby(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        var holder = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        long seed = level.getRandom().nextLong();
        forNearby(level, player -> player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
            holder, SoundSource.AMBIENT, player.getX(), player.getY() + 1, player.getZ(), volume, pitch, seed)));
    }

    // ---- Sincronización ----

    private VigilSyncPayload snapshot(ServerLevel level) {
        int fuel = level.isLoaded(hearthPos) && level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity hearth ? hearth.displayFuel() : 0;
        long coalAt = level.isLoaded(hearthPos) && level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity fire ? fire.coalAt() : 0;
        int lossKind = -1;
        int lossLeft = 0;
        for (LossCause cause : LossCause.values()) {
            int left = cause.limit - lossCounters[cause.ordinal()];
            if (left < cause.limit && (lossKind < 0 || left < lossLeft)) {
                lossKind = cause.ordinal();
                lossLeft = left;
            }
        }
        int seals = 0;
        for (int i = 0; i < braziers.size(); i++) {
            if (braziers.get(i).isSealed()) seals |= 1 << i;
        }
        List<Integer> heats = braziers.stream().map(b -> (int) Math.ceil(b.heat())).toList();
        return new VigilSyncPayload(id, true, hearthPos, phase, ticksLeft, fuel, lossKind, (lossLeft + 19) / 20, heats,
            braziers.stream().map(LinkedBrazier::pos).toList(), seals, duration(phase), isBossActive() && phase.isNight(), coalAt, score(level));
    }

    /** Solo envía algo cuando cambia lo que ve el jugador; el cliente descuenta el tiempo por su cuenta. */
    private void sync(ServerLevel level) {
        Set<UUID> watching = new HashSet<>();
        VigilSyncPayload now = null;
        for (ServerPlayer player : level.players()) {
            if (!isNearby(player)) continue;
            if (now == null) now = snapshot(level);
            watching.add(player.getUUID());
            VigilSyncPayload last = lastSent.get(player.getUUID());
            if (last == null || !now.sameView(last) || age % 200 == 0) {
                send(player, now);
                lastSent.put(player.getUUID(), now);
            }
        }
        for (Iterator<UUID> iterator = lastSent.keySet().iterator(); iterator.hasNext(); ) {
            UUID player = iterator.next();
            if (!watching.contains(player)) {
                sendClear(level, player);
                iterator.remove();
            }
        }
    }

    private void sendClear(ServerLevel level, UUID playerId) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
        if (player != null) {
            send(player, VigilSyncPayload.clear(id, hearthPos));
        }
    }

    /** Los jugadores falsos de otros mods no entienden nuestros paquetes. */
    private static void send(ServerPlayer player, VigilSyncPayload payload) {
        if (player.connection.hasChannel(VigilSyncPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
