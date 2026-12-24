package com.marcsanz.dev.solsticevigil.test;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.HearthFire;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import com.marcsanz.dev.solsticevigil.entity.Wicksnuffer;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.LossCause;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.marcsanz.dev.solsticevigil.vigil.VigilSpawner;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Las pruebas principales de la vigilia. Se lanzan con {@code gradlew runGameTestServer}. */
public final class VigilGameTests {
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();
    static final BlockPos HEARTH = new BlockPos(0, 1, 0);
    private static final int WARMUP = 40;

    static {
        ExtremeTests.addTo(TESTS);
        PlaythroughTests.addTo(TESTS);
        ExperienceTests.addTo(TESTS);
        NightTests.addTo(TESTS);
        TESTS.put("fuel_clamps_at_200", VigilGameTests::fuelClamps);
        TESTS.put("only_four_braziers_link", VigilGameTests::onlyFourLink);
        TESTS.put("brazier_distance_limits", VigilGameTests::distanceLimits);
        TESTS.put("linked_blocks_resist", VigilGameTests::linkedBlocksResist);
        TESTS.put("ember_rules", VigilGameTests::emberRules);
        TESTS.put("ember_vanishes_outside_inventory", VigilGameTests::emberVanishes);
        TESTS.put("untended_braziers_die_at_3_13", VigilGameTests::untendedTiming);
        TESTS.put("save_roundtrip", VigilGameTests::saveRoundtrip);
        TESTS.put("absence_loses_at_30_seconds", VigilGameTests::absence);
        TESTS.put("abandon_by_holding", VigilGameTests::abandonByHolding);
        TESTS.put("rewards", VigilGameTests::rewards);
        TESTS.put("creature_cap_and_cleanup", VigilGameTests::creatureCap);
        TESTS.put("wicksnuffer_drains_brazier", VigilGameTests::wicksnufferDrains);
        TESTS.put("walled_camp_does_not_pile_up", VigilGameTests::walledCamp);
    }

    public static void init(IEventBus bus) {
        // SV_TESTS admite una expresión regular para lanzar solo una parte
        String filter = System.getenv("SV_TESTS");
        if (filter != null) {
            TESTS.keySet().removeIf(name -> !name.matches(filter));
        }
        DeferredRegister<Consumer<GameTestHelper>> functions = DeferredRegister.create(Registries.TEST_FUNCTION, SolsticeVigil.MOD_ID);
        TESTS.forEach((name, test) -> functions.register(name, () -> helper -> prepare(helper, test)));
        functions.register(bus);
        bus.addListener(VigilGameTests::register);
    }

    private static void register(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(SolsticeVigil.id("default"));
        for (String name : TESTS.keySet()) {
            event.registerTest(SolsticeVigil.id(name), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, SolsticeVigil.id(name)),
                new TestData<>(environment, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"), 12_000, 0, true, Rotation.NONE, false, 1, 1, true, 100)));
        }
    }

    // ---- Preparación ----

    record Task(long tick, Runnable action) {}

    /**
     * Tareas programadas de cada prueba. No se usa runAfterDelay desde dentro de otra tarea: Minecraft las guarda en un
     * mapa hash que recorre mientras crece, y a veces ejecuta alguna dos veces.
     */
    static final Map<GameTestHelper, List<Task>> TASKS = new WeakHashMap<>();

    static void after(GameTestHelper h, int delay, Runnable action) {
        TASKS.get(h).add(new Task(h.getTick() + delay, action));
    }

    static void everyTick(GameTestHelper h, Runnable action) {
        after(h, 1, () -> {
            action.run();
            everyTick(h, action);
        });
    }

    static void runTasks(GameTestHelper h) {
        List<Task> tasks = TASKS.get(h);
        for (Task task : List.copyOf(tasks)) {
            if (task.tick <= h.getTick() && tasks.remove(task)) {
                task.action.run();
            }
        }
    }

    static void prepare(GameTestHelper h, Consumer<GameTestHelper> test) {
        TASKS.put(h, new ArrayList<>());
        h.onEachTick(() -> runTasks(h));
        BlockPos center = h.absolutePos(HEARTH);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                h.getLevel().setChunkForced((center.getX() >> 4) + x, (center.getZ() >> 4) + z, true);
            }
        }
        whenLoaded(h, center, () -> {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-34, -1, -34), center.offset(34, -1, 34))) {
                h.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            }
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-34, 0, -34), center.offset(34, 3, 34))) {
                h.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            h.getLevel().setBlockAndUpdate(center, ModContent.SOLSTICE_HEARTH.get().defaultBlockState());
            hearth(h).setFuel(200);
            test.accept(h);
        });
    }

    static void whenLoaded(GameTestHelper h, BlockPos center, Runnable action) {
        after(h, WARMUP, () -> {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    BlockPos pos = center.offset(x * 16, 0, z * 16);
                    if (!h.getLevel().isLoaded(pos) || !h.getLevel().shouldTickBlocksAt(pos)) {
                        whenLoaded(h, center, action);
                        return;
                    }
                }
            }
            action.run();
        });
    }

    static SolsticeHearthBlockEntity hearth(GameTestHelper h) {
        return h.getBlockEntity(HEARTH, SolsticeHearthBlockEntity.class);
    }

    static BlockPos brazier(GameTestHelper h, int x, int z) {
        BlockPos pos = h.absolutePos(HEARTH).offset(x, 0, z);
        h.getLevel().setBlockAndUpdate(pos, ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        return pos;
    }

    static Vigil start(GameTestHelper h, int braziers) {
        return start(h, braziers, VigilMode.HAULERS);
    }

    static Vigil start(GameTestHelper h, int braziers, VigilMode mode) {
        int[][] spots = {{10, 0}, {-10, 0}, {0, 10}, {0, -10}};
        for (int i = 0; i < braziers; i++) {
            brazier(h, spots[i][0], spots[i][1]);
        }
        return startHere(h, mode);
    }

    static Vigil startHere(GameTestHelper h) {
        return startHere(h, VigilMode.HAULERS);
    }

    static Vigil startHere(GameTestHelper h, VigilMode mode) {
        Vigil vigil = VigilStarter.start(h.getLevel(), h.absolutePos(HEARTH), UUID.randomUUID(), mode);
        h.assertTrue(vigil != null, "la Vigil debería empezar");
        return vigil;
    }

    static ServerPlayer player(GameTestHelper h, double dx, double dz) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        move(h, player, dx, dz);
        return player;
    }

    static void move(GameTestHelper h, ServerPlayer player, double dx, double dz) {
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(HEARTH)).add(dx, 0, dz);
        player.snapTo(at.x, at.y, at.z);
    }

    static void leave(GameTestHelper h, ServerPlayer player) {
        h.getLevel().getServer().getPlayerList().remove(player);
    }

    static void click(GameTestHelper h, ServerPlayer player, BlockPos pos) {
        player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    static void run(GameTestHelper h, Vigil vigil, int ticks) {
        for (int i = 0; i < ticks && !vigil.isFinished(); i++) {
            vigil.tick(h.getLevel());
        }
    }

    /** Avanza sin que las criaturas intervengan. */
    static void runPeacefully(GameTestHelper h, Vigil vigil, int ticks) {
        for (int i = 0; i < ticks && !vigil.isFinished(); i++) {
            vigil.tick(h.getLevel());
            vigil.creatures().forEach(creature -> creature.asMob().discard());
            vigil.creatures().clear();
        }
    }

    static void near(GameTestHelper h, double actual, double expected, String what) {
        h.assertTrue(Math.abs(actual - expected) < 0.01, what + ": esperaba " + expected + " y hay " + actual);
    }

    // ---- Hogar y braseros ----

    private static void fuelClamps(GameTestHelper h) {
        SolsticeHearthBlockEntity hearth = hearth(h);
        ItemStack log = new ItemStack(Items.COAL);
        hearth.setFuel(199);
        h.assertTrue(hearth.addFuel(log), "con 199 el carbón se acepta");
        near(h, hearth.fuel(), 200, "combustible");
        h.assertFalse(hearth.addFuel(log), "con 200 el carbón se rechaza");
        hearth.setFuel(0);
        hearth.addFuel(new ItemStack(Items.CHARCOAL));
        near(h, hearth.fuel(), 20, "carbón vegetal");
        hearth.addFuel(new ItemStack(Items.COAL_BLOCK));
        near(h, hearth.fuel(), 200, "bloque de carbón");

        // Tolva encima: mete exactamente un carbón
        hearth.setFuel(100);
        BlockPos hopper = h.absolutePos(HEARTH).above();
        h.getLevel().setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState());
        ((HopperBlockEntity) h.getLevel().getBlockEntity(hopper)).setItem(0, new ItemStack(Items.COAL));
        after(h, 30, () -> {
            near(h, hearth.fuel(), 120, "combustible con tolva");
            h.assertTrue(((HopperBlockEntity) h.getLevel().getBlockEntity(hopper)).isEmpty(), "la tolva se vacía");
            h.succeed();
        });
    }

    private static void onlyFourLink(GameTestHelper h) {
        int[][] spots = {{20, 0}, {12, 0}, {-12, 0}, {0, 12}, {0, -12}, {9, 0}};
        for (int[] spot : spots) brazier(h, spot[0], spot[1]);
        List<BlockPos> first = VigilStarter.findBraziers(h.getLevel(), h.absolutePos(HEARTH));
        h.assertValueEqual(first.size(), 6, "braseros válidos");
        Vigil vigil = startHere(h);
        h.assertValueEqual(vigil.braziers().stream().map(LinkedBrazier::pos).toList(), first.subList(0, 4), "vinculados");
        h.assertValueEqual(first.get(0), h.absolutePos(HEARTH).offset(9, 0, 0), "el más cercano primero");
        vigil.cancel(h.getLevel());
        h.assertValueEqual(VigilStarter.findBraziers(h.getLevel(), h.absolutePos(HEARTH)), first, "mismo orden al repetir");
        h.succeed();
    }

    private static void distanceLimits(GameTestHelper h) {
        brazier(h, 7, 0);
        brazier(h, -25, 0);
        BlockPos covered = brazier(h, 0, 15);
        h.getLevel().setBlockAndUpdate(covered.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(VigilStarter.findBraziers(h.getLevel(), h.absolutePos(HEARTH)).isEmpty(), "ni a 7, ni a 25, ni tapado");
        brazier(h, 8, 0);
        brazier(h, -24, 0);
        h.assertValueEqual(VigilStarter.findBraziers(h.getLevel(), h.absolutePos(HEARTH)).size(), 2, "a 8 y a 24");
        h.succeed();
    }

    private static void linkedBlocksResist(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerPlayer player = player(h, 3, 0);
        BlockPos hearth = h.absolutePos(HEARTH), brazier = vigil.braziers().get(0).pos();
        player.gameMode.destroyBlock(hearth);
        player.gameMode.destroyBlock(brazier);
        h.getLevel().explode(null, brazier.getX() + 1.5, brazier.getY() + 0.5, brazier.getZ() + 0.5, 6, Level.ExplosionInteraction.TNT);
        h.assertTrue(h.getLevel().getBlockState(hearth).is(ModContent.SOLSTICE_HEARTH.get()), "el Hogar resiste");
        h.assertTrue(h.getLevel().getBlockState(brazier).is(ModContent.VIGIL_BRAZIER.get()), "el brasero resiste");
        vigil.cancel(h.getLevel());
        h.assertFalse(h.getLevel().getBlockState(brazier).getValue(VigilBrazierBlock.LINKED), "el brasero queda libre");
        h.assertTrue(player.gameMode.destroyBlock(brazier), "y ya se puede romper");
        leave(h, player);
        h.succeed();
    }

    // ---- Brasa ----

    private static void emberRules(GameTestHelper h) {
        Vigil vigil = start(h, 2);
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 2, 0);
        BlockPos hearthPos = h.absolutePos(HEARTH);
        LinkedBrazier brazier = vigil.braziers().get(0);

        click(h, player, hearthPos);
        ItemStack ember = player.getMainHandItem();
        h.assertTrue(Embers.isEmber(ember), "se recibe una Brasa");
        near(h, hearth(h).fuel(), 195, "coste de la Brasa");
        ItemStack copy = ember.copy();

        click(h, player, brazier.pos());
        h.assertTrue(Embers.isEmber(player.getMainHandItem()), "un brasero lleno no gasta la Brasa");

        player.getInventory().setItem(5, copy.copy());
        Embers.tickPlayer(player);
        h.assertTrue(player.getInventory().getItem(5).isEmpty() != player.getMainHandItem().isEmpty(), "una copia desaparece");

        player.getInventory().setItem(5, ItemStack.EMPTY);
        player.getInventory().setSelectedItem(ember);
        vigil.setHeat(level, brazier, 0);
        h.assertValueEqual(level.getBlockState(brazier.pos()).getValue(VigilBrazierBlock.HEAT), 0, "brasero apagado");
        click(h, player, brazier.pos());
        near(h, brazier.heat(), 50, "se reenciende a 50");
        h.assertTrue(player.getMainHandItem().isEmpty(), "la Brasa se gasta");
        player.getInventory().setSelectedItem(copy.copy());
        click(h, player, brazier.pos());
        near(h, brazier.heat(), 50, "una copia gastada no calienta");
        Embers.tickPlayer(player);
        h.assertTrue(player.getMainHandItem().isEmpty(), "la copia gastada desaparece");

        hearth(h).setFuel(4.9);
        click(h, player, hearthPos);
        h.assertTrue(player.getMainHandItem().isEmpty(), "sin 5 de combustible no hay Brasa");

        // Una Brasa de otra Vigil no vale
        hearth(h).setFuel(100);
        click(h, player, hearthPos);
        ItemStack old = player.getMainHandItem().copy();
        h.assertTrue(Embers.isEmber(old), "segunda Brasa");
        vigil.cancel(level);
        Vigil next = startHere(h);
        next.setHeat(level, next.braziers().get(0), 10);
        player.getInventory().setSelectedItem(old);
        click(h, player, next.braziers().get(0).pos());
        near(h, next.braziers().get(0).heat(), 10, "la Brasa antigua no calienta");
        Embers.tickPlayer(player);
        h.assertTrue(player.getMainHandItem().isEmpty(), "la Brasa antigua desaparece");
        next.cancel(level);
        leave(h, player);
        h.succeed();
    }

    private static void emberVanishes(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 2, 0);
        BlockPos hearthPos = h.absolutePos(HEARTH);

        click(h, player, hearthPos);
        ItemStack ember = player.getMainHandItem().copy();
        h.assertFalse(level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), ember.copy())), "no existe en el suelo");

        // Sale del inventario: deja de valer aunque vuelva
        player.getInventory().setSelectedItem(ItemStack.EMPTY);
        Embers.tickPlayer(player);
        h.assertFalse(vigil.hasEmber(player.getUUID()), "la Vigil la da por perdida");
        player.getInventory().setSelectedItem(ember.copy());
        Embers.tickPlayer(player);
        h.assertTrue(player.getMainHandItem().isEmpty(), "volver a tenerla no la revive");

        // Mesa de trabajo del propio inventario
        click(h, player, hearthPos);
        player.containerMenu.getSlot(1).set(player.getMainHandItem().copyAndClear());
        Embers.tickPlayer(player);
        h.assertTrue(player.containerMenu.getSlot(1).getItem().isEmpty(), "se pierde en cualquier contenedor");

        click(h, player, hearthPos);
        Embers.revokeAll(player);
        Embers.tickPlayer(player);
        h.assertTrue(player.getMainHandItem().isEmpty(), "se pierde al morir o salir");

        click(h, player, hearthPos);
        everyTick(h, () -> NightTests.calm(h, vigil, null));
        after(h, Balance.EMBER_TICKS - 10, () -> h.assertTrue(isHeldAndValid(player), "sigue viva a los 29,5 s"));
        after(h, Balance.EMBER_TICKS + 1, () -> {
            h.assertFalse(isHeldAndValid(player), "se apaga a los 30 s");
            vigil.cancel(level);
            leave(h, player);
            h.succeed();
        });
    }

    private static boolean isHeldAndValid(ServerPlayer player) {
        Embers.tickPlayer(player);
        return Embers.isEmber(player.getMainHandItem());
    }

    // ---- Ciclo de la noche ----

    private static void untendedTiming(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer player = player(h, 2, 0);
        int ticks = 0;
        while (vigil.litBraziers() > 0 && ticks < 10_000) {
            runPeacefully(h, vigil, 1);
            ticks++;
        }
        h.assertTrue(Math.abs(ticks - (Balance.KINDLING_TICKS + 193.33 * 20)) <= 2, "apagados a los " + ticks / 20.0 + " s en vez de 203,3");
        runPeacefully(h, vigil, Balance.NO_FLAME_LOSS_TICKS - 5);
        h.assertValueEqual(vigil.phase(), VigilPhase.MIDNIGHT, "todavía no se ha perdido");
        runPeacefully(h, vigil, 6);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "derrota a los 20 s sin llamas");
        double expectedFuel = 200 - 0.25 * (ticks - Balance.KINDLING_TICKS + 400) / 20.0;
        h.assertTrue(Math.abs(hearth(h).fuel() - expectedFuel) < 0.05, "el Hogar conserva su combustible: " + hearth(h).fuel());
        run(h, vigil, Balance.ENDING_TICKS + 1);
        h.assertTrue(vigil.isFinished(), "termina a los 10 s");
        h.assertValueEqual(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.FIRE), HearthFire.OFF, "Hogar apagado");
        leave(h, player);
        h.succeed();
    }

    private static void saveRoundtrip(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer player = player(h, 2, 0);
        for (VigilPhase phase : List.of(VigilPhase.KINDLING, VigilPhase.DUSK, VigilPhase.MIDNIGHT, VigilPhase.COLDEST_HOUR, VigilPhase.DAYBREAK)) {
            vigil.jumpTo(h.getLevel(), phase);
            hearth(h).setFuel(phase == VigilPhase.MIDNIGHT ? 0 : 100);
            runPeacefully(h, vigil, 77);
            var tag = Vigil.CODEC.encodeStart(NbtOps.INSTANCE, vigil).getOrThrow();
            Vigil loaded = Vigil.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
            h.assertValueEqual(loaded.id(), vigil.id(), "identificador");
            h.assertValueEqual(loaded.phase(), phase, "fase");
            h.assertValueEqual(loaded.ticksLeft(), vigil.ticksLeft(), "tiempo");
            h.assertValueEqual(loaded.participants(), vigil.participants(), "participantes");
            h.assertValueEqual(loaded.pendingReward(), vigil.pendingReward(), "recompensa pendiente");
            for (LossCause cause : LossCause.values()) {
                h.assertValueEqual(loaded.lossCounter(cause), vigil.lossCounter(cause), "contador " + cause);
            }
            for (int i = 0; i < 4; i++) {
                near(h, loaded.braziers().get(i).heat(), vigil.braziers().get(i).heat(), "calor");
            }
            if (phase == VigilPhase.MIDNIGHT) {
                h.assertTrue(loaded.lossCounter(LossCause.HEARTH) >= 77, "cuenta del Hogar en marcha");
            }
        }
        vigil.cancel(h.getLevel());
        leave(h, player);
        h.succeed();
    }

    private static void absence(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer player = player(h, 2, 0);
        run(h, vigil, 1);
        h.assertTrue(vigil.participants().contains(player.getUUID()), "participa al acercarse");
        vigil.jumpTo(h.getLevel(), VigilPhase.DUSK);
        move(h, player, 70, 0);
        runPeacefully(h, vigil, 29 * 20);
        h.assertValueEqual(vigil.phase(), VigilPhase.DUSK, "29 s fuera no pierde");
        move(h, player, 2, 0);
        runPeacefully(h, vigil, 1);
        h.assertValueEqual(vigil.lossCounter(LossCause.ABANDONED), 0, "volver reinicia la cuenta");
        move(h, player, 70, 0);
        runPeacefully(h, vigil, 30 * 20);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "30 s fuera pierde");
        vigil.cancel(h.getLevel());
        leave(h, player);
        h.succeed();
    }

    private static void abandonByHolding(GameTestHelper h) {
        brazier(h, 10, 0);
        ServerPlayer starter = player(h, 2, 0), guest = player(h, 0, 2);
        BlockPos hearth = h.absolutePos(HEARTH);
        Vigil vigil = VigilStarter.start(h.getLevel(), hearth, starter.getUUID());
        starter.setShiftKeyDown(true);
        guest.setShiftKeyDown(true);
        // El cliente repite el clic cada 4 ticks mientras se mantiene pulsado
        for (int t = 0; t <= 80; t += 4) after(h, 1 + t, () -> click(h, guest, hearth));
        for (int t = 0; t <= 40; t += 4) after(h, 1 + t, () -> click(h, starter, hearth));
        for (int t = 60; t <= 120; t += 4) after(h, 1 + t, () -> click(h, starter, hearth));
        after(h, 117, () -> h.assertValueEqual(vigil.phase(), VigilPhase.KINDLING, "soltar reinicia la cuenta y un invitado no puede"));
        after(h, 123, () -> {
            h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "3 s seguidos abandonan");
            vigil.cancel(h.getLevel());
            leave(h, starter);
            leave(h, guest);
            h.succeed();
        });
    }

    // ---- Premios ----

    private static void rewards(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer player = player(h, 6, 6);
        vigil.jumpTo(h.getLevel(), VigilPhase.COLDEST_HOUR);
        for (LinkedBrazier brazier : vigil.braziers()) vigil.setHeat(h.getLevel(), brazier, 100);
        // Se pierde 1/s, y la Vieja Escarcha quita más y ahoga el Hogar: hay que alimentarlos, como haría un jugador
        for (int i = 0; i < 4; i++) {
            if (i == 3) com.marcsanz.dev.solsticevigil.vigil.VigilManager.get(h.getLevel()).forget(vigil.mode());
            runPeacefully(h, vigil, 30 * 20);
            if (i == 3) break;
            hearth(h).setFuel(200);
            for (LinkedBrazier brazier : vigil.braziers()) vigil.warm(h.getLevel(), brazier, Balance.EMBER_HEAT);
        }
        h.assertValueEqual(vigil.phase(), VigilPhase.DAYBREAK, "victoria al acabarse el tiempo");
        h.assertValueEqual(vigil.pendingReward(), 1, "recompensa guardada");
        run(h, vigil, Balance.ENDING_TICKS + 5);
        h.assertTrue(vigil.isFinished(), "termina");
        h.assertValueEqual(vigil.pendingReward(), 0, "recompensa entregada");
        h.assertValueEqual(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.FIRE), HearthFire.VICTORIOUS, "Hogar victorioso");
        after(h, 20, () -> {
            int coal = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(6),
                e -> e.getItem().is(ModContent.DAWNCOAL.get())).stream().mapToInt(e -> e.getItem().getCount()).sum();
            h.assertValueEqual(coal, 1, "Ascuas en el suelo");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(6)).stream().allMatch(e -> e.isCurrentlyGlowing()), "los premios brillan");
            leave(h, player);
            h.succeed();
        });
    }

    // ---- Criaturas ----

    private static void creatureCap(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        List<ServerPlayer> players = List.of(player(h, 2, 0), player(h, 0, 2), player(h, -2, 0));
        vigil.jumpTo(h.getLevel(), VigilPhase.COLDEST_HOUR);
        int most = 0;
        for (int i = 0; i < 80 * 20; i++) {
            if (i % 200 == 0) {
                for (LinkedBrazier brazier : vigil.braziers()) vigil.setHeat(h.getLevel(), brazier, 100);
            }
            vigil.tick(h.getLevel());
            int thieves = com.marcsanz.dev.solsticevigil.vigil.VigilSpawner.thieves(vigil);
            most = Math.max(most, vigil.creatures().size() - thieves);
            h.assertTrue(thieves <= vigil.maxThieves() && vigil.creatures().size() - thieves <= vigil.maxCreatures(), "se supera el máximo");
        }
        h.assertValueEqual(vigil.maxCreatures(), 8, "máximo con 3 presentes");
        h.assertValueEqual(most, 8, "se alcanza el máximo");
        for (VigilCreature creature : vigil.creatures()) {
            double distance = creature.target().center().subtract(creature.asMob().position()).horizontalDistance();
            h.assertTrue(distance > 15 && distance < 25, "aparece a " + distance);
        }
        leave(h, players.get(0));
        leave(h, players.get(1));
        run(h, vigil, Balance.DIFFICULTY_REFRESH_TICKS + 1);
        h.assertTrue(vigil.creatures().size() - VigilSpawner.thieves(vigil) <= 4, "al irse jugadores baja a 4");
        vigil.cancel(h.getLevel());
        after(h, Balance.DISSOLVE_TICKS + 10, () -> {
            h.assertTrue(creaturesAround(h).isEmpty(), "no queda ninguna criatura");
            leave(h, players.get(2));
            h.succeed();
        });
    }

    static List<Wicksnuffer> creaturesAround(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(Wicksnuffer.class, new AABB(h.absolutePos(HEARTH)).inflate(45), e -> !e.isRemoved());
    }

    static Wicksnuffer spawnNear(GameTestHelper h, Vigil vigil, LinkedBrazier target, double dx, double dz) {
        return VigilSpawner.spawnAt(h.getLevel(), vigil, ModContent.WICKSNUFFER.get(), target,
            Vec3.atBottomCenterOf(target.pos()).add(dx, 0, dz));
    }

    private static void wicksnufferDrains(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerPlayer player = player(h, -20, 0);
        LinkedBrazier target = vigil.braziers().get(0);
        vigil.jumpTo(h.getLevel(), VigilPhase.DUSK);
        Wicksnuffer first = spawnNear(h, vigil, target, 12, 0);
        spawnNear(h, vigil, target, 12, 2);
        spawnNear(h, vigil, target, 12, -2);
        int[] mostBlowing = {0};
        everyTick(h, () -> mostBlowing[0] = Math.max(mostBlowing[0],
            (int) vigil.creatures().stream().filter(c -> c.drainTarget() != null).count()));
        after(h, 15 * 20, () -> {
            h.assertValueEqual(mostBlowing[0], 2, "soplan dos a la vez, el tercero espera");
            h.assertTrue(target.heat() < 80, "el brasero pierde calor: " + target.heat());
            VigilCreature blowing = vigil.creatures().stream().filter(c -> c.drainTarget() != null).findFirst().orElseThrow();
            blowing.asMob().hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 1);
            h.assertTrue(blowing.drainTarget() == null, "un golpe interrumpe el soplido");
            // Una Brasa en la mano los ahuyenta
            click(h, player, h.absolutePos(HEARTH));
            Vec3 at = target.center();
            player.snapTo(at.x + 1.5, at.y - 0.5, at.z + 1.5);
        });
        after(h, 15 * 20 + 40, () -> {
            for (VigilCreature creature : vigil.creatures()) {
                h.assertTrue(creature.drainTarget() == null, "con una Brasa cerca nadie sopla");
            }
            h.assertTrue(first.isAlive(), "sigue vivo");
            vigil.cancel(h.getLevel());
            leave(h, player);
            h.succeed();
        });
    }

    private static void walledCamp(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerPlayer player = player(h, 0, 0);
        BlockPos center = h.absolutePos(HEARTH);
        for (int i = -14; i <= 14; i++) {
            for (int y = 0; y < 3; y++) {
                for (BlockPos pos : List.of(center.offset(i, y, 14), center.offset(i, y, -14), center.offset(14, y, i), center.offset(-14, y, i))) {
                    h.getLevel().setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
                }
            }
        }
        vigil.jumpTo(h.getLevel(), VigilPhase.DUSK);
        LinkedBrazier target = vigil.braziers().get(0);
        Wicksnuffer outside = spawnNear(h, vigil, target, 14, 0);
        // Dentro del recinto también aparecen: esos sí pueden soplar
        everyTick(h, () -> {
            for (VigilCreature creature : vigil.creatures()) {
                Vec3 at = creature.asMob().position().subtract(Vec3.atBottomCenterOf(center));
                boolean inside = Math.abs(at.x) < 14 && Math.abs(at.z) < 14;
                h.assertTrue(inside || creature.drainTarget() == null, "sopla a través del muro desde " + at);
            }
        });
        after(h, 35 * 20, () -> {
            h.assertTrue(outside.isRemoved(), "tras 15 s atascado desaparece");
            vigil.cancel(h.getLevel());
            leave(h, player);
            h.succeed();
        });
    }

    private VigilGameTests() {}
}
