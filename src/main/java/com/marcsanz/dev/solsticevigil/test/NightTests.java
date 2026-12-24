package com.marcsanz.dev.solsticevigil.test;

import net.minecraft.server.level.ServerLevel;
import static com.marcsanz.dev.solsticevigil.test.VigilGameTests.*;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Stat;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.marcsanz.dev.solsticevigil.vigil.VigilSpawner;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Robabrasas, Cargahielo, Vieja Escarcha, premios y logros. */
final class NightTests {
    static void addTo(Map<String, Consumer<GameTestHelper>> tests) {
        tests.put("n_thief_robs_and_pays_back", NightTests::thief);
        tests.put("n_thief_gets_away", NightTests::thiefEscapes);
        tests.put("n_hauler_seals_a_brazier", NightTests::hauler);
        tests.put("n_ice_rules", NightTests::ice);
        tests.put("n_spawn_table", NightTests::spawnTable);
        tests.put("n_many_thieves", NightTests::manyThieves);
        tests.put("n_rime_arrives_in_time", NightTests::rimeArrival);
        tests.put("n_rime_embers", NightTests::rimeEmbers);
        tests.put("n_rime_cannot_be_stopped", NightTests::rimeUnstoppable);
        tests.put("n_rime_save", NightTests::rimeSave);
        tests.put("n_thief_dodges", NightTests::thiefDodges);
        tests.put("n_coal_wait", NightTests::coalWait);
        tests.put("n_sheet", NightTests::sheet);
        tests.put("n_levels", NightTests::levels);
        tests.put("n_rewards", NightTests::rewards);
        tests.put("n_advancements_exist", NightTests::advancements);
    }

    private static Vigil at(GameTestHelper h, VigilPhase phase, int braziers) {
        return at(h, phase, braziers, phase == VigilPhase.COLDEST_HOUR ? VigilMode.LONGEST : VigilMode.HAULERS);
    }

    private static Vigil at(GameTestHelper h, VigilPhase phase, int braziers, VigilMode mode) {
        int[][] spots = {{10, 0}, {-10, 0}, {0, 10}, {0, -10}};
        for (int i = 0; i < braziers; i++) brazier(h, spots[i][0], spots[i][1]);
        Vigil vigil = VigilStarter.start(h.getLevel(), h.absolutePos(HEARTH), UUID.randomUUID(), mode);
        h.assertTrue(vigil != null, "la Vigil debería empezar");
        vigil.jumpTo(h.getLevel(), phase);
        return vigil;
    }

    private static void take(GameTestHelper h, ServerPlayer player) {
        hearth(h).setFuel(200);
        player.getInventory().setSelectedItem(ItemStack.EMPTY);
        click(h, player, h.absolutePos(HEARTH));
        h.assertTrue(Embers.isEmber(player.getMainHandItem()), "debería llevar una Brasa");
    }

    private static int embers(ServerPlayer player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (Embers.isEmber(player.getInventory().getItem(i))) count++;
        }
        return count;
    }

    private static boolean has(ServerPlayer player, String name) {
        var holder = player.level().getServer().getAdvancements().get(SolsticeVigil.id(name));
        return player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    /** Solo cuenta lo que se prueba: fuego lleno y sin más criaturas que la indicada. */
    static void calm(GameTestHelper h, Vigil vigil, Object keep) {
        hearth(h).setFuel(200);
        vigil.creatures().removeIf(c -> {
            if (c == keep) return false;
            c.asMob().discard();
            return true;
        });
    }

    private static void finish(GameTestHelper h, Vigil vigil, ServerPlayer... players) {
        if (!vigil.isFinished()) vigil.cancel(h.getLevel());
        for (ServerPlayer player : players) leave(h, player);
        h.succeed();
    }

    // ---- Robabrasas ----

    private static void thief(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        take(h, player);
        Cinderthief thief = VigilSpawner.spawn(h.getLevel(), vigil, ModContent.CINDERTHIEF.get(), vigil.braziers().getFirst());
        int[] stage = {0};
        long[] when = {0};
        everyTick(h, () -> {
            calm(h, vigil, thief);
            if (stage[0] == 0 && thief.loot() != null) {
                h.assertValueEqual(embers(player), 0, "se la ha quitado");
                h.assertFalse(vigil.hasEmber(player.getUUID()), "ya no es suya");
                h.assertTrue(vigil.isEmberAlive(thief.loot(), thief.getUUID(), h.getLevel().getGameTime()), "sigue viva en sus manos");
                h.assertTrue(thief.isCurrentlyGlowing(), "brilla al huir");
                System.out.println("[MEDIDA] robo a los " + h.getTick() + " ticks");
                stage[0] = 1;
                when[0] = h.getTick();
            } else if (stage[0] == 1 && h.getTick() - when[0] == 60) {
                h.assertTrue(thief.distanceTo(player) > 6, "huye: " + thief.distanceTo(player));
                var loot = thief.loot();
                thief.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 50);
                h.assertValueEqual(embers(player), 1, "la recupera");
                h.assertValueEqual(vigil.isEmberAlive(loot, player.getUUID(), h.getLevel().getGameTime()), true, "con el tiempo que quedaba");
                h.assertTrue(has(player, "give_that_back"), "logro");
                h.assertFalse(Embers.isRobbable(h.getLevel(), vigil, player), "tiene un respiro");
                finish(h, vigil, player);
                stage[0] = 2;
            } else if (stage[0] == 0 && h.getTick() > 900) {
                h.fail("no ha robado: estado " + thief.action() + " a " + thief.distanceTo(player));
            }
        });
    }

    private static void thiefEscapes(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        take(h, player);
        Cinderthief thief = VigilSpawner.spawn(h.getLevel(), vigil, ModContent.CINDERTHIEF.get(), vigil.braziers().getFirst());
        double[] farthest = {0};
        everyTick(h, () -> {
            if (vigil.isFinished()) return;
            calm(h, vigil, thief);
            if (thief.loot() != null) farthest[0] = Math.max(farthest[0], thief.position().distanceTo(Vec3.atCenterOf(h.absolutePos(HEARTH))));
            if (thief.isRemoved()) {
                h.assertTrue(thief.loot() != null && embers(player) == 0 && !vigil.hasEmber(player.getUUID()), "la Brasa se pierde con él");
                h.assertTrue(farthest[0] < 34, "no se pierde en el bosque: " + farthest[0]);
                take(h, player);
                finish(h, vigil, player);
            } else if (h.getTick() > 1800) {
                h.fail("debería haberse ido ya: estado " + thief.action());
            }
        });
    }

    /** Sin Brasa acecha cerca y esquiva a quien se le acerca, pero se cansa; en cuanto hay Brasa, va a por ella. */
    private static void thiefDodges(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        Cinderthief thief = VigilSpawner.spawn(h.getLevel(), vigil, ModContent.CINDERTHIEF.get(), vigil.braziers().getFirst());
        thief.setPos(player.position().add(8, 0, 0));
        int[] dodges = {0, 0, 0};   // esquivas, ticks acechando, ticks acechando a buena distancia
        long[] caught = {0, 0};
        everyTick(h, () -> {
            if (vigil.isFinished()) return;
            calm(h, vigil, thief);
            long tick = h.getTick();
            if (tick < 400) {
                if (tick > 100) {
                    dodges[1]++;
                    if (thief.distanceTo(player) > 3.5 && thief.distanceTo(player) < 14) dodges[2]++;
                }
            } else if (caught[0] == 0) {
                // Corre hacia él mirándolo, como quien quiere darle con la espada
                Vec3 way = thief.position().subtract(player.position()).multiply(1, 0, 1);
                if (thief.action() == Cinderthief.DODGE && dodges[0] == 0) dodges[0] = 1;
                if (way.length() < 2.4) caught[0] = tick;
                else {
                    Vec3 next = player.position().add(way.normalize().scale(5.6 / 20));
                    player.snapTo(next.x, player.getY(), next.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0);
                    player.setYHeadRot(player.getYRot());
                }
                h.assertTrue(tick < 1000, "no hay quien lo alcance: a " + thief.distanceTo(player));
            } else if (caught[1] == 0) {
                System.out.println("[MEDIDA] alcanzado tras " + (caught[0] - 400) + " ticks, acechando bien " + dodges[2] + " de " + dodges[1]);
                h.assertTrue(dodges[0] == 1, "esquiva antes de dejarse alcanzar");
                h.assertTrue(dodges[2] > dodges[1] * 0.8, "ronda cerca: " + dodges[2] + " de " + dodges[1]);
                move(h, player, 2, 0);
                take(h, player);
                caught[1] = tick;
            } else if (thief.loot() != null) {
                h.assertValueEqual(vigil.count(Stat.STOLEN), 1, "robo apuntado");
                thief.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 50);
                h.assertValueEqual(vigil.count(Stat.RECOVERED), 1, "Brasa recuperada apuntada");
                h.assertValueEqual(vigil.count(Stat.CINDERTHIEF), 1, "Robabrasas apuntado");
                finish(h, vigil, player);
            } else {
                h.assertTrue(tick - caught[1] < 400, "no roba: estado " + thief.action());
            }
        });
    }

    // ---- Carbón ----

    private static void coalWait(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.DUSK, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        hearth(h).setFuel(50);
        player.getInventory().setSelectedItem(new ItemStack(Items.COAL, 10));
        for (int i = 0; i < 5; i++) click(h, player, h.absolutePos(HEARTH));
        near(h, hearth(h).fuel(), 70, "de golpe solo entra uno");
        h.assertValueEqual(player.getMainHandItem().getCount(), 9, "y solo gasta uno");
        h.assertTrue(player.getCooldowns().isOnCooldown(player.getMainHandItem()), "se ve la espera en la barra");
        after(h, Balance.COAL_WAIT_TICKS - 5, () -> {
            click(h, player, h.absolutePos(HEARTH));
            h.assertValueEqual(player.getMainHandItem().getCount(), 9, "aún no");
        });
        after(h, Balance.COAL_WAIT_TICKS + 5, () -> {
            click(h, player, h.absolutePos(HEARTH));
            h.assertValueEqual(player.getMainHandItem().getCount(), 8, "ya admite otro");
            // Con margen: aun gastando una Brasa cada 10 s se recupera más de lo que se gasta
            double gain = Balance.FUEL_COAL * 20.0 / Balance.COAL_WAIT_TICKS, spend = Balance.HEARTH_FUEL_LOSS * 1.1 + Balance.EMBER_FUEL_COST / 10.0;
            h.assertTrue(gain > spend * 2, "da " + gain + " por segundo y se gastan " + spend);
            finish(h, vigil, player);
        });
    }

    // ---- Hoja de estadísticas ----

    private static void sheet(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4, VigilMode.SNUFFERS);
        // Espada, arco y puño
        player.getInventory().setSelectedItem(new ItemStack(Items.IRON_SWORD));
        kill(h, vigil, ModContent.WICKSNUFFER.get(), level.damageSources().playerAttack(player));
        // Como en una partida: espadazo del jugador y flecha que vuela hasta la criatura
        Rimehauler hauler = VigilSpawner.spawn(level, vigil, ModContent.RIMEHAULER.get(), vigil.braziers().getFirst());
        hauler.setHealth(0.01F); // el jugador simulado no carga el golpe
        player.attack(hauler);
        h.assertFalse(hauler.isAlive(), "el espadazo lo vence");
        var arrow = net.minecraft.world.entity.EntityTypes.ARROW.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        kill(h, vigil, ModContent.WICKSNUFFER.get(), level.damageSources().arrow(arrow, player));
        player.getInventory().setSelectedItem(ItemStack.EMPTY);
        kill(h, vigil, ModContent.CINDERTHIEF.get(), level.damageSources().playerAttack(player));
        kill(h, vigil, ModContent.WICKSNUFFER.get(), level.damageSources().generic());
        int[] expected = {2, 1, 1, 2, 1, 1, 0, 0, 0, 0, 0};
        for (Stat stat : Stat.values()) h.assertValueEqual(vigil.count(stat), expected[stat.ordinal()], "cuenta de " + stat);
        vigil.setHeat(level, vigil.braziers().getFirst(), 0);
        h.assertValueEqual(vigil.count(Stat.OUT), 1, "brasero apagado");
        VigilManager live = VigilManager.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).result().orElseGet(() -> {
            CompoundTag empty = new CompoundTag();
            empty.put("vigils", new net.minecraft.nbt.ListTag());
            return VigilManager.CODEC.parse(NbtOps.INSTANCE, empty).getOrThrow();
        });
        live.add(vigil);
        var now = live.recentSheets().getLast().entry(VigilMode.SNUFFERS);
        h.assertTrue(now.count(Stat.SWORD) == 2 && now.attempts() == 1 && !now.won() && now.score() == 4 * 10 - 30, "la hoja va al día durante la ronda: " + now.score());
        h.assertFalse(live.sheet().entry(VigilMode.SNUFFERS).played(), "sin apuntarlo hasta el final");
        Rimehauler target = VigilSpawner.spawn(level, vigil, ModContent.RIMEHAULER.get(), vigil.braziers().getFirst());
        target.setHealth(1);
        target.setNoAi(true);
        var flying = new net.minecraft.world.entity.projectile.arrow.Arrow(level, player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        flying.setPos(target.position().add(1.5, 1, 0));
        flying.shoot(-1, 0, 0, 2, 0);
        level.addFreshEntity(flying);
        for (int i = 0; i < 5 && target.isAlive(); i++) flying.tick();
        h.assertTrue(!target.isAlive() && vigil.count(Stat.BOW) == 2, "la flecha cuenta como arco: " + vigil.count(Stat.BOW));
        Vigil loaded = Vigil.CODEC.parse(NbtOps.INSTANCE, Vigil.CODEC.encodeStart(NbtOps.INSTANCE, vigil).getOrThrow()).getOrThrow();
        h.assertValueEqual(loaded.count(Stat.SWORD), 2, "se guarda con la partida");
        vigil.cancel(level);

        // Una partida entera sobre un guardado aparte, para no mezclarla con las otras pruebas
        CompoundTag saved = new CompoundTag();
        saved.put("vigils", new net.minecraft.nbt.ListTag());
        saved.putInt("completed_levels", 1);
        VigilManager manager = VigilManager.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        h.assertTrue(manager.sheet().entry(VigilMode.SNUFFERS).won() && !manager.sheet().entry(VigilMode.SNUFFERS).played(), "un mundo de antes conserva su nivel, sin cifras");
        h.assertFalse(manager.newSheet(), "a medias no se puede empezar otra");
        int[] counts = new int[Stat.COUNT];
        counts[Stat.WICKSNUFFER.ordinal()] = 10;
        counts[Stat.STOLEN.ordinal()] = 2;
        manager.sheet().record(VigilMode.THIEVES, counts, false, 0);
        manager.sheet().record(VigilMode.THIEVES, counts, true, 4);
        manager.sheet().record(VigilMode.THIEVES, counts, true, 4);
        var entry = manager.sheet().entry(VigilMode.THIEVES);
        h.assertValueEqual(entry.attempts(), 2, "ya superado, repetirlo no cuenta");
        h.assertValueEqual(entry.count(Stat.WICKSNUFFER), 20, "suma los dos intentos");
        h.assertValueEqual(entry.score(), 500 + 100 + 200 - 40 - 100, "puntos del intento ganado, menos la derrota");
        for (VigilMode mode : VigilMode.values()) {
            manager.sheet().record(mode, counts, true, 4);
            manager.complete(mode);
        }
        h.assertTrue(manager.newSheet() && manager.sheets().size() == 2 && manager.completed() == 0, "otra partida desde el nivel 1");
        h.assertFalse(VigilManager.isUnlocked(manager.completed(), VigilMode.THIEVES), "los niveles vuelven a cerrarse");
        VigilManager again = VigilManager.CODEC.parse(NbtOps.INSTANCE, VigilManager.CODEC.encodeStart(NbtOps.INSTANCE, manager).getOrThrow()).getOrThrow();
        h.assertTrue(again.sheets().size() == 2 && again.sheets().getFirst().score() == manager.sheets().getFirst().score() && again.sheets().getFirst().isComplete(), "las hojas se guardan");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        var packet = new com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload(again.recentSheets(), again.firstRecentSheet(), true);
        com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload.STREAM_CODEC.encode(buf, packet);
        var read = com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload.STREAM_CODEC.decode(buf);
        h.assertTrue(read.sheets().size() == 2 && read.sheets().getFirst().score() == again.sheets().getFirst().score() && buf.readableBytes() == 0, "viajan bien");
        finish(h, vigil, player);
    }

    private static <T extends net.minecraft.world.entity.Mob & com.marcsanz.dev.solsticevigil.entity.VigilCreature> void kill(GameTestHelper h, Vigil vigil, net.minecraft.world.entity.EntityType<T> type, net.minecraft.world.damagesource.DamageSource source) {
        T creature = VigilSpawner.spawn(h.getLevel(), vigil, type, vigil.braziers().getFirst());
        creature.hurtServer(h.getLevel(), source, 500);
        h.assertFalse(creature.isAlive(), "vencida");
        vigil.creatures().remove(creature);
    }

    // ---- Cargahielo ----

    private static void hauler(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 2);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        vigil.setHeat(h.getLevel(), vigil.braziers().get(1), 60);
        Rimehauler hauler = VigilSpawner.spawn(h.getLevel(), vigil, ModContent.RIMEHAULER.get(), vigil.braziers().getFirst());
        hauler.setPos(Vec3.atBottomCenterOf(h.absolutePos(HEARTH)).add(5, 0, 12));
        long began = h.getTick();
        everyTick(h, () -> {
            if (vigil.isFinished()) return;
            calm(h, vigil, hauler);
            if (vigil.braziers().getFirst().isSealed()) {
                System.out.println("[MEDIDA] sellado tras " + (h.getTick() - began) + " ticks");
                h.assertTrue(hauler.isDissolving(), "desaparece al sellar");
                h.assertTrue(h.getLevel().getBlockState(vigil.braziers().getFirst().pos()).getValue(VigilBrazierBlock.SEALED), "se ve el hielo");
                h.assertFalse(vigil.braziers().get(1).isSealed(), "va al más caliente");
                finish(h, vigil, player);
            } else if (h.getTick() - began > 900) {
                h.fail("no sella: " + hauler.action() + " " + hauler.position());
            }
        });
    }

    private static void ice(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 3);
        ServerPlayer player = PlaythroughTests.survivor(h, 9, 2);
        LinkedBrazier brazier = vigil.braziers().getFirst(), other = vigil.braziers().get(1);
        vigil.seal(h.getLevel(), brazier);
        h.assertFalse(brazier.isLit(), "el hielo lo apaga");
        h.assertValueEqual(vigil.count(Stat.FROZEN), 1, "cuenta como congelado");
        h.assertValueEqual(vigil.count(Stat.OUT), 0, "y no como apagado");
        runPeacefully(h, vigil, 100);
        int hits = 0;
        while (brazier.isSealed() && hits < 20) {
            click(h, player, brazier.pos());
            click(h, player, brazier.pos()); // dos en el mismo tick cuentan como uno
            hits++;
            runPeacefully(h, vigil, Balance.SEAL_HIT_COOLDOWN);
        }
        h.assertValueEqual(hits, 5, "golpes con la mano");
        h.assertFalse(brazier.isLit(), "sigue apagado al romper el hielo");
        vigil.setHeat(h.getLevel(), brazier, 60);
        vigil.seal(h.getLevel(), brazier);
        player.getInventory().setSelectedItem(new ItemStack(Items.IRON_PICKAXE));
        for (hits = 0; brazier.isSealed() && hits < 20; hits++) {
            click(h, player, brazier.pos());
            runPeacefully(h, vigil, Balance.SEAL_HIT_COOLDOWN);
        }
        h.assertValueEqual(hits, 2, "golpes con pico");
        // Se libera con una Brasa y se vuelve a encender con otra
        vigil.setHeat(h.getLevel(), brazier, 60);
        vigil.seal(h.getLevel(), brazier);
        h.assertTrue(brazier.isSealed() && !brazier.isLit(), "helado y apagado");
        move(h, player, 2, 0);
        take(h, player);
        click(h, player, brazier.pos());
        h.assertTrue(!brazier.isSealed() && !brazier.isLit() && embers(player) == 0, "la Brasa funde el hielo sin calentar");
        h.assertTrue(has(player, "breaking_the_ice"), "logro a la tercera");
        take(h, player);
        click(h, player, brazier.pos());
        near(h, brazier.heat(), Balance.EMBER_HEAT, "vuelve a encenderse");
        vigil.seal(h.getLevel(), other);
        vigil.win(h.getLevel());
        run(h, vigil, 2000);
        h.assertFalse(h.getLevel().getBlockState(other.pos()).getValue(VigilBrazierBlock.SEALED), "el hielo se va al terminar");
        finish(h, vigil, player);
    }

    private static void spawnTable(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.DUSK, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        double[][] expected = {{.65, .35}, {.6, .4}, {.55, .45}};
        VigilPhase[] phases = {VigilPhase.DUSK, VigilPhase.MIDNIGHT, VigilPhase.COLDEST_HOUR};
        for (int p = 0; p < 3; p++) {
            vigil.jumpTo(h.getLevel(), phases[p]);
            Map<VigilSpawner.Kind, Integer> seen = new EnumMap<>(VigilSpawner.Kind.class);
            for (int i = 0; i < 20_000; i++) seen.merge(VigilSpawner.pickKind(vigil, h.getLevel().getRandom()), 1, Integer::sum);
            for (VigilSpawner.Kind kind : VigilSpawner.Kind.values()) {
                double share = seen.getOrDefault(kind, 0) / 20_000.0;
                h.assertTrue(Math.abs(share - expected[p][kind.ordinal()]) < 0.02, phases[p] + " " + kind + ": " + share);
            }
        }
        for (int i = 0; i < 3; i++) VigilSpawner.spawn(h.getLevel(), vigil, ModContent.RIMEHAULER.get(), vigil.braziers().get(i));
        for (int i = 0; i < 2000; i++) {
            h.assertTrue(VigilSpawner.pickKind(vigil, h.getLevel().getRandom()) == VigilSpawner.Kind.WICKSNUFFER, "con tres Cargahielos ya fuera, solo Apagavelas");
        }
        finish(h, vigil, player);
    }

    /** Los Robabrasas vienen aparte: cada ronda más, sin quitar sitio a las que atacan el fuego. */
    private static void manyThieves(GameTestHelper h) {
        int[][] expected = {{0, 1, 1}, {3, 5, 6}, {0, 1, 1}, {1, 3, 4}};
        VigilPhase[] phases = {VigilPhase.DUSK, VigilPhase.MIDNIGHT, VigilPhase.COLDEST_HOUR};
        for (VigilMode mode : VigilMode.values()) {
            for (int p = 0; p < 3; p++) h.assertValueEqual(mode.thieves(phases[p]), expected[mode.ordinal()][p], mode + " " + phases[p]);
        }
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4, VigilMode.THIEVES);
        int most = 0, others = 0;
        for (int i = 0; i < 90 * 20; i++) {
            if (i % 200 == 0) warmAll(h, vigil);
            vigil.tick(h.getLevel());
            most = Math.max(most, VigilSpawner.thieves(vigil));
            others = Math.max(others, vigil.creatures().size() - VigilSpawner.thieves(vigil));
        }
        h.assertValueEqual(most, 5, "Robabrasas a la vez");
        h.assertValueEqual(others, vigil.maxCreatures(), "las demás siguen llegando");
        finish(h, vigil, player);
    }

    // ---- Vieja Escarcha ----

    private static void warmAll(GameTestHelper h, Vigil vigil) {
        hearth(h).setFuel(200);
        vigil.braziers().forEach(b -> vigil.setHeat(h.getLevel(), b, 100));
    }

    private static void rimeArrival(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.COLDEST_HOUR, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 0, 25);
        h.assertTrue(vigil.boss() != null, "con 4 braseros viene");
        h.assertValueEqual(vigil.boss().needed(), 10, "Brasas para una persona");
        int ticks = 0;
        while (vigil.boss().distance() > Balance.RIME_REACH && ticks < 3000) {
            warmAll(h, vigil);
            runPeacefully(h, vigil, 1);
            ticks++;
        }
        h.assertTrue(ticks >= 85 * 20 && ticks <= 100 * 20, "tarda entre 85 y 100 s: " + ticks / 20.0);
        // Exhala cada 20 segundos sobre un brasero
        warmAll(h, vigil);
        double lowest = 100;
        for (int i = 0; i < 20 * 20 + 5; i++) {
            hearth(h).setFuel(200);
            runPeacefully(h, vigil, 1);
        }
        for (LinkedBrazier b : vigil.braziers()) lowest = Math.min(lowest, b.heat());
        double normal = 100 - VigilPhase.COLDEST_HOUR.heatLoss * VigilMode.LONGEST.heatLoss * 20.25;
        h.assertTrue(Math.abs(lowest - (normal - 15)) < 1, "exhala una vez: " + lowest + " frente a " + normal);
        // Ahoga el Hogar
        hearth(h).setFuel(100);
        runPeacefully(h, vigil, 100);
        h.assertTrue(hearth(h).fuel() <= 50.5 && hearth(h).fuel() > 40, "quita 10 por segundo: " + hearth(h).fuel());
        finish(h, vigil, player);
    }

    private static void offer(ServerPlayer player, OldMotherRime rime) {
        rime.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }

    private static void besideRime(ServerPlayer player, OldMotherRime rime) {
        player.snapTo(rime.getX() + 2, rime.getY(), rime.getZ());
    }

    private static void rimeEmbers(GameTestHelper h) {
        ServerPlayer first = PlaythroughTests.survivor(h, 2, 0), second = PlaythroughTests.survivor(h, 2, 1);
        Vigil vigil = at(h, VigilPhase.KINDLING, 4, VigilMode.LONGEST);
        runPeacefully(h, vigil, 5);
        vigil.jumpTo(h.getLevel(), VigilPhase.COLDEST_HOUR);
        h.assertValueEqual(vigil.boss().needed(), 13, "Brasas para dos personas");
        runPeacefully(h, vigil, 400);
        int given = 0;
        while (!vigil.boss().isMelted() && given < 20) {
            warmAll(h, vigil);
            move(h, first, 2, 0);
            move(h, second, 2, 1);
            take(h, first);
            take(h, second);
            OldMotherRime rime = vigil.boss().body();
            besideRime(first, rime);
            besideRime(second, rime);
            double before = vigil.boss().distance();
            offer(first, rime);
            offer(second, rime);
            h.assertValueEqual(vigil.boss().received(), ++given, "dos en el mismo tick cuentan una");
            h.assertTrue(embers(first) == 0 && (vigil.boss().isMelted() || embers(second) == 1), "la segunda no se gasta");
            if (!vigil.boss().isMelted()) {
                runPeacefully(h, vigil, 12);
                h.assertTrue(vigil.boss().distance() > Math.min(before + 3.5, 35.5), "retrocede");
                click(h, second, vigil.braziers().getFirst().pos());
                second.getInventory().setSelectedItem(ItemStack.EMPTY);
                runPeacefully(h, vigil, 60);
            }
        }
        h.assertValueEqual(given, 13, "Brasas gastadas");
        h.assertFalse(vigil.isBossActive(), "derretida");
        vigil.win(h.getLevel());
        h.assertTrue(vigil.pendingPiece(), "gana el Corazón");
        h.assertTrue(has(first, "warm_reception") && has(second, "made_it_to_dawn"), "logros");
        run(h, vigil, 2000);
        int hearts = 0;
        for (ItemEntity item : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(4))) {
            if (item.getItem().is(ModContent.FROSTHEART.get())) hearts += item.getItem().getCount();
        }
        h.assertValueEqual(hearts, 1, "un solo Corazón");
        finish(h, vigil, first, second);
    }

    private static void rimeUnstoppable(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.COLDEST_HOUR, 4);
        ServerPlayer player = PlaythroughTests.survivor(h, 0, 25);
        runPeacefully(h, vigil, 1);
        OldMotherRime rime = vigil.boss().body();
        // Un muro grueso y agua en todo su camino
        BlockPos center = h.absolutePos(HEARTH);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-28, 0, -28), center.offset(28, 3, 28))) {
            double d = Math.sqrt(pos.distToCenterSqr(center.getX() + 0.5, pos.getY(), center.getZ() + 0.5));
            if (d > 20 && d < 23) h.getLevel().setBlock(pos.immutable(), Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        var weapon = h.getLevel().damageSources().playerAttack(player);
        boolean[] blizzard = {false};
        int[] ticks = {0};
        everyTick(h, () -> {
            if (vigil.isFinished()) return;
            warmAll(h, vigil);
            calm(h, vigil, null);
            rime.hurtServer(h.getLevel(), weapon, 100);
            rime.push(3, 1, 3);
            blizzard[0] |= rime.isBlizzard();
            if (++ticks[0] % 100 == 0) h.assertTrue(rime.isAlive() && rime.getHealth() == rime.getMaxHealth(), "no le afecta nada");
            Vec3 expected = Vec3.atBottomCenterOf(center);
            h.assertTrue(Math.abs(rime.position().subtract(expected).horizontalDistance() - vigil.boss().distance()) < 0.3, "está donde debe");
            if (ticks[0] == 900) {
                h.assertTrue(vigil.boss().distance() < 18, "ha cruzado el muro");
                h.assertTrue(blizzard[0], "lo cruza como ventisca");
                h.assertTrue(rime.getY() < center.getY() + 5.5, "no se sube a las nubes: " + (rime.getY() - center.getY()));
                rime.discard();
            } else if (ticks[0] == 905) {
                h.assertTrue(vigil.boss().body() != rime && vigil.boss().body().isAlive(), "si desaparece, vuelve");
                finish(h, vigil, player);
            }
        });
    }

    private static void rimeSave(GameTestHelper h) {
        Vigil vigil = at(h, VigilPhase.COLDEST_HOUR, 4, VigilMode.LONGEST);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        h.assertValueEqual(vigil.boss().needed(), 10, "diez para una persona");
        runPeacefully(h, vigil, 200);
        take(h, player);
        besideRime(player, vigil.boss().body());
        offer(player, vigil.boss().body());
        vigil.seal(h.getLevel(), vigil.braziers().get(2));
        CompoundTag tag = (CompoundTag) Vigil.CODEC.encodeStart(NbtOps.INSTANCE, vigil).getOrThrow();
        tag.putString("offering", "old_mother");   // de cuando había ofrendas: se ignora
        Vigil loaded = Vigil.CODEC.parse(NbtOps.INSTANCE, (Tag) tag).getOrThrow();
        near(h, loaded.boss().distance(), vigil.boss().distance(), "distancia");
        h.assertValueEqual(loaded.boss().received(), 1, "Brasas recibidas");
        h.assertValueEqual(loaded.boss().needed(), 10, "Brasas necesarias");
        h.assertTrue(loaded.braziers().get(2).isSealed(), "hielo");
        // Una partida guardada con la versión anterior del mod
        for (String key : List.of("rules", "boss", "heart")) tag.remove(key);
        Vigil old = Vigil.CODEC.parse(NbtOps.INSTANCE, (Tag) tag).getOrThrow();
        h.assertTrue(old.boss() == null && old.phase() == VigilPhase.COLDEST_HOUR, "carga sin los campos nuevos");
        finish(h, vigil, player);
    }

    // ---- Premios ----

    /** Los niveles se abren en orden, dan su pieza y con las cuatro se fabrica el trofeo. */
    private static void levels(GameTestHelper h) {
        VigilMode[] levels = VigilMode.values();
        for (int completed = 0; completed < 16; completed++) {
            for (VigilMode mode : levels) {
                boolean open = mode.ordinal() == 0 || (completed >> mode.ordinal() - 1 & 1) == 1;
                h.assertValueEqual(VigilManager.isUnlocked(completed, mode), open, mode + " con " + completed);
            }
        }
        for (String old : List.of("calm", "normal", "hard", "endless", "???")) {
            VigilMode mode = VigilMode.CODEC.parse(NbtOps.INSTANCE, net.minecraft.nbt.StringTag.valueOf(old)).getOrThrow();
            h.assertTrue(mode != null, "nombre antiguo " + old);
        }
        CompoundTag before = new CompoundTag();
        before.put("vigils", new net.minecraft.nbt.ListTag());
        VigilManager old = VigilManager.CODEC.parse(NbtOps.INSTANCE, before).getOrThrow();
        h.assertValueEqual(old.completed(), 0, "un mundo anterior empieza por el primer nivel");
        h.assertTrue(old.complete(VigilMode.SNUFFERS) && !old.complete(VigilMode.SNUFFERS), "solo es nuevo una vez");
        var saved = VigilManager.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow();
        h.assertValueEqual(VigilManager.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().completed(), 1, "se guarda");
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        for (int round = 0; round < levels.length * 2; round++) {
            VigilMode mode = levels[round / 2];
            boolean first = round % 2 == 0, prize = first && mode != VigilMode.LONGEST;
            Vigil vigil = at(h, VigilPhase.MIDNIGHT, 4, mode);
            if (first) VigilManager.get(h.getLevel()).forget(mode);
            h.assertValueEqual(vigil.boss() != null, mode == VigilMode.LONGEST, "jefa a medianoche en " + mode);
            vigil.win(h.getLevel());
            h.assertValueEqual(vigil.pendingPiece(), prize, "pieza solo la primera vez, y con la jefa derretida");
            run(h, vigil, 2000);
            int pieces = 0, coals = 0;
            for (ItemEntity item : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(4))) {
                if (item.getItem().is(mode.piece())) pieces += item.getItem().getCount();
                if (item.getItem().is(ModContent.DAWNCOAL.get())) coals += item.getItem().getCount();
                item.discard();
            }
            h.assertValueEqual(coals, prize ? 1 : 0, "un Ascua, y solo la primera vez, en " + mode);
            h.assertValueEqual(pieces, prize ? 1 : 0, "una pieza, y solo la primera vez, en " + mode);
            for (LinkedBrazier brazier : vigil.braziers()) h.getLevel().removeBlock(brazier.pos(), false);
        }
        leave(h, player);
        h.succeed();
    }

    private static void rewards(GameTestHelper h) {
        ItemStack dawn = new ItemStack(ModContent.DAWNCOAL.get());
        ExtremeTests.craft(h, 3, List.of(new ItemStack(ModContent.EVERWICK.get()), dawn, new ItemStack(ModContent.STOLEN_SPARK.get()), dawn, ItemStack.EMPTY, dawn,
            new ItemStack(ModContent.GLACIER_SHARD.get()), dawn, new ItemStack(ModContent.FROSTHEART.get())), ModContent.FROSTHEART_TROPHY.get().asItem(), 1);
        long ours = h.getLevel().getServer().getRecipeManager().recipeMap().values().stream().filter(r -> r.id().identifier().getNamespace().equals(SolsticeVigil.MOD_ID)).count();
        h.assertValueEqual((int) ours, 3, "solo se fabrican el Hogar, los braseros y el trofeo");
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        new ItemStack(ModContent.FROSTHEART_TROPHY.get()).onCraftedBy(player, 1);
        h.assertTrue(has(player, "solstice_complete"), "logro final");
        // En modo aventura los premios se colocan y se recogen
        player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        BlockPos floor = h.absolutePos(HEARTH).offset(4, -1, 0);
        for (var item : List.of(ModContent.FROSTHEART_TROPHY.get().asItem())) {
            player.getInventory().setSelectedItem(new ItemStack(item));
            click(h, player, floor);
            h.assertTrue(h.getLevel().getBlockState(floor.above()).isAir(), "de pie se lee, no se coloca");
            player.setShiftKeyDown(true);
            click(h, player, floor);
            player.setShiftKeyDown(false);
            h.assertTrue(h.getLevel().getBlockState(floor.above()).is(net.minecraft.world.level.block.Block.byItem(item)), "se coloca " + item);
            click(h, player, floor.above());
            h.assertTrue(h.getLevel().getBlockState(floor.above()).is(net.minecraft.world.level.block.Block.byItem(item)), "de pie se lee y sigue colocado");
            player.setShiftKeyDown(item == ModContent.FROSTHEART_TROPHY.get().asItem());
            click(h, player, floor.above());
            player.setShiftKeyDown(false);
            h.assertTrue(h.getLevel().getBlockState(floor.above()).isAir() && player.getInventory().countItem(item) == 1, "se recoge " + item);
            player.getInventory().clearContent();
        }
        player.getInventory().setSelectedItem(new ItemStack(Items.STONE));
        click(h, player, floor);
        h.assertTrue(h.getLevel().getBlockState(floor.above()).isAir(), "los demás bloques siguen sin poder colocarse");
        leave(h, player);
        h.succeed();
    }

    private static void advancements(GameTestHelper h) {
        for (String name : List.of("root", "first_kindling", "made_it_to_dawn", "not_one_flame_lost", "give_that_back", "breaking_the_ice", "warm_reception")) {
            h.assertTrue(h.getLevel().getServer().getAdvancements().get(SolsticeVigil.id(name)) != null, "falta el logro " + name);
        }
        h.succeed();
    }

    private NightTests() {}
}
