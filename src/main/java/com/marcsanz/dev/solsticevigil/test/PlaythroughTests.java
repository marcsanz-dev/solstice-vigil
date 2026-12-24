package com.marcsanz.dev.solsticevigil.test;

import static com.marcsanz.dev.solsticevigil.test.VigilGameTests.*;

import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Vigilias enteras jugadas por bots que corren, reparten Brasas, pelean y alimentan el Hogar como una persona correcta. */
final class PlaythroughTests {
    static void addTo(Map<String, Consumer<GameTestHelper>> tests) {
        tests.put("play_1_brazier_1_player", h -> play(h, 1, 1, true, VigilMode.SNUFFERS));
        tests.put("play_2_braziers_1_player", h -> play(h, 2, 1, false));
        tests.put("play_4_braziers_1_player", h -> play(h, 4, 1, false));
        tests.put("play_4_braziers_2_players", h -> play(h, 4, 2, false));
        tests.put("play_4_braziers_4_players", h -> play(h, 4, 4, false));
        for (VigilMode mode : VigilMode.values()) {
            tests.put("play_mode_" + mode.getSerializedName() + "_1_player", h -> play(h, 4, 1, mode == VigilMode.SNUFFERS, mode));
        }
        tests.put("play_mode_longest_4_players", h -> play(h, 4, 4, false, VigilMode.LONGEST));
        tests.put("play_nobody_acts", PlaythroughTests::nobodyActs);
    }

    /** Tiempo que gastan los Apagavelas en ticks reales, para vigilar el rendimiento. */
    private static long creatureNanos, creatureTicks, tickStart;
    private static boolean measuring;

    private static void measureCreatures() {
        if (measuring) return;
        measuring = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
            if (e.getEntity() instanceof com.marcsanz.dev.solsticevigil.entity.Wicksnuffer) tickStart = System.nanoTime();
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (e.getEntity() instanceof com.marcsanz.dev.solsticevigil.entity.Wicksnuffer) {
                creatureNanos += System.nanoTime() - tickStart;
                creatureTicks++;
            }
        });
    }

    static ServerPlayer survivor(GameTestHelper h, double dx, double dz) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-survivor"), false);
        var server = h.getLevel().getServer();
        ServerPlayer player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        move(h, player, dx, dz);
        return player;
    }

    private static final class Bot {
        static final double SPRINT = 5.6 / 20;
        final ServerPlayer player;
        int cooldown, embers, kills, fuelUsed, fed, freed;
        double lowestHealth = 20;

        Bot(ServerPlayer player) {
            this.player = player;
            // El equipo del campamento
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        }

        boolean walkTo(Vec3 to, double reach) {
            Vec3 way = to.subtract(player.position()).multiply(1, 0, 1);
            if (way.length() <= reach) return true;
            Vec3 next = player.position().add(way.normalize().scale(Math.min(SPRINT, way.length())));
            player.snapTo(next.x, player.getY(), next.z);
            return false;
        }

        void tick(GameTestHelper h, Vigil vigil, List<Bot> team) {
            player.doTick(); // los jugadores sin conexión real no lo reciben solos
            lowestHealth = Math.min(lowestHealth, player.getHealth());
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            BlockPos hearthPos = h.absolutePos(HEARTH);
            boolean carrying = Embers.isEmber(player.getMainHandItem());
            // Con la Vieja Escarcha cerca, la Brasa es para ella
            if (carrying && vigil.isBossActive() && vigil.boss().body() != null && vigil.boss().distance() < 24 && !vigil.boss().isStunned()
                && vigil.braziers().stream().filter(b -> b.heat() > 15).count() >= 2) {
                var rime = vigil.boss().body();
                if (walkTo(rime.position(), 3)) {
                    int before = vigil.boss().received();
                    rime.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
                    if (vigil.boss().received() > before) fed++;
                    cooldown = 6;
                }
                return;
            }
            if (carrying) {
                // Al que menos tenga, dejando que cada compañero elija uno distinto
                LinkedBrazier goal = vigil.braziers().stream().filter(b -> b.heat() < 99)
                    .min(Comparator.comparingDouble(b -> b.heat() + 12 * team.stream().filter(o -> o != this && Embers.isEmber(o.player.getMainHandItem())
                        && o.player.position().distanceTo(b.center()) < player.position().distanceTo(b.center())).count())).orElse(null);
                if (goal != null && walkTo(goal.center(), 2.5) && goal.heat() <= 62) {
                    click(h, player, goal.pos());
                    if (!Embers.isEmber(player.getMainHandItem())) embers++;
                    cooldown = 6;
                }
                return;
            }
            LinkedBrazier frozen = vigil.braziers().stream().filter(LinkedBrazier::isSealed)
                .min(Comparator.comparingDouble(b -> b.center().distanceTo(player.position()))).orElse(null);
            if (frozen != null) {
                if (walkTo(frozen.center(), 2.5)) {
                    player.getInventory().setSelectedItem(new ItemStack(Items.IRON_PICKAXE));
                    click(h, player, frozen.pos());
                    player.getInventory().setSelectedItem(ItemStack.EMPTY);
                    if (!frozen.isSealed()) freed++;
                    cooldown = 9;
                }
                return;
            }
            VigilCreature enemy = vigil.creatures().stream().filter(c -> c.asMob().isAlive() && c.target() != null
                    && c.asMob().position().distanceTo(c.target().center()) < 6)
                .min(Comparator.comparingDouble(c -> c.asMob().distanceToSqr(player))).orElse(null);
            boolean urgent = vigil.braziers().stream().anyMatch(b -> b.heat() < 25);
            if (enemy != null && !urgent && enemy.asMob().distanceTo(player) < 26) {
                if (walkTo(enemy.asMob().position(), 2.4)) {
                    enemy.asMob().hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 6);
                    if (!enemy.asMob().isAlive()) kills++;
                    cooldown = 13;
                }
                return;
            }
            if (walkTo(Vec3.atCenterOf(hearthPos), 2.5)) {
                if (hearth(h).fuel() <= 180 && hearth(h).coalWait() == 0) {
                    player.getInventory().setSelectedItem(new ItemStack(Items.COAL));
                    click(h, player, hearthPos);
                    player.getInventory().setSelectedItem(ItemStack.EMPTY);
                    fuelUsed += 20;
                } else {
                    click(h, player, hearthPos);
                }
                cooldown = 5;
            }
        }
    }

    private static void play(GameTestHelper h, int braziers, int people, boolean mustWin) {
        play(h, braziers, people, mustWin, VigilMode.HAULERS);
    }

    private static void play(GameTestHelper h, int braziers, int people, boolean mustWin, VigilMode mode) {
        Vigil vigil = start(h, braziers, mode);
        int[] quiet = {0, 0, 0};
        List<Bot> bots = new ArrayList<>();
        measureCreatures();
        for (int i = 0; i < people; i++) bots.add(new Bot(survivor(h, 2 + i, 1)));
        int[] lit = {braziers}, most = {0};
        long began = h.getTick();
        everyTick(h, () -> {
            if (!vigil.phase().isEnding()) {
                lit[0] = vigil.litBraziers();
                most[0] = Math.max(most[0], vigil.creatures().size());
                if (vigil.phase().isNight() && vigil.creatures().isEmpty()) {
                    quiet[0]++;
                    quiet[2] = Math.max(quiet[2], ++quiet[1]);
                } else {
                    quiet[1] = 0;
                }
                for (Bot bot : bots) bot.tick(h, vigil, bots);
                return;
            }
            if (!vigil.isFinished()) return;
            System.out.printf("[PARTIDA] %s, %d braseros, %d jugadores: sin enemigos %d s en total y %d s seguidos como mucho; %s tras %d s, %d encendidos, Brasas %d, criaturas vencidas %d, máximo a la vez %d, combustible echado %d, vida mínima %.0f, hielos rotos %d, Brasas a la jefa %d, jefa %s%n",
                mode, braziers, people, quiet[0] / 20, quiet[2] / 20, vigil.phase(), (h.getTick() - began) / 20, lit[0], bots.stream().mapToInt(b -> b.embers).sum(),
                bots.stream().mapToInt(b -> b.kills).sum(), most[0], bots.stream().mapToInt(b -> b.fuelUsed).sum(), bots.stream().mapToDouble(b -> b.lowestHealth).min().orElse(0),
                bots.stream().mapToInt(b -> b.freed).sum(), bots.stream().mapToInt(b -> b.fed).sum(),
                vigil.boss() == null ? "-" : vigil.boss().isMelted() ? "derretida" : "a " + Math.round(vigil.boss().distance()) + " m");
            System.out.printf("[MEDIDA] Apagavelas: %.4f ms por criatura y tick (%d muestras)%n", creatureNanos / 1.0E6 / Math.max(1, creatureTicks), creatureTicks);
            bots.forEach(b -> leave(h, b.player));
            h.assertTrue(!mustWin || vigil.phase() == VigilPhase.DAYBREAK, "un jugador correcto debería ganar con " + braziers);
            h.succeed();
        });
    }

    private static void nobodyActs(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer idle = survivor(h, 2, 1);
        long began = h.getTick();
        everyTick(h, () -> {
            if (!vigil.isFinished()) return;
            System.out.printf("[PARTIDA] nadie hace nada: %s tras %d s%n", vigil.phase(), (h.getTick() - began) / 20);
            leave(h, idle);
            h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "sin hacer nada se pierde");
            h.succeed();
        });
    }

    private PlaythroughTests() {}
}
