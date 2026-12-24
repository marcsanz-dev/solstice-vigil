package com.marcsanz.dev.solsticevigil.test;

import static com.marcsanz.dev.solsticevigil.test.VigilGameTests.*;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.marcsanz.dev.solsticevigil.vigil.VigilSpawner;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/** Inicio con botón, dificultades, ritmo, Brasa con la mano ocupada y camas. */
final class ExperienceTests {
    static void addTo(Map<String, Consumer<GameTestHelper>> tests) {
        tests.put("e_start_button", ExperienceTests::startButton);
        tests.put("e_modes", ExperienceTests::modes);
        tests.put("e_rhythm", ExperienceTests::rhythm);
        tests.put("e_ember_with_full_hands", ExperienceTests::emberWithFullHands);
        tests.put("e_no_sleep", ExperienceTests::noSleep);
    }

    private static Vigil current(GameTestHelper h) {
        return VigilManager.get(h.getLevel()).atHearth(h.absolutePos(HEARTH));
    }

    /** Nada empieza solo: ni con la mano, ni con el mechero. Solo con el botón, y el servidor lo comprueba todo. */
    private static void startButton(GameTestHelper h) {
        BlockPos hearth = h.absolutePos(HEARTH);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        VigilStarter.tryStart(h.getLevel(), hearth, player, VigilMode.SNUFFERS);
        h.assertTrue(current(h) == null, "sin braseros no empieza");
        brazier(h, 10, 0);
        click(h, player, hearth);
        player.getInventory().setSelectedItem(new ItemStack(Items.FLINT_AND_STEEL));
        click(h, player, hearth);
        h.assertTrue(current(h) == null, "un clic no empieza la Vigil");
        hearth(h).setFuel(99);
        VigilStarter.tryStart(h.getLevel(), hearth, player, VigilMode.SNUFFERS);
        h.assertTrue(current(h) == null, "con 99 de combustible no empieza");
        hearth(h).setFuel(200);
        move(h, player, 25, 0);
        VigilStarter.tryStart(h.getLevel(), hearth, player, VigilMode.SNUFFERS);
        h.assertTrue(current(h) == null, "desde lejos no empieza");
        VigilStarter.tryStart(h.getLevel(), hearth.above(300), player, VigilMode.SNUFFERS);
        move(h, player, 2, 0);
        String failure = VigilStarter.firstFailure(h.getLevel(), hearth);
        VigilStarter.tryStart(h.getLevel(), hearth, player, VigilMode.SNUFFERS);
        Vigil vigil = current(h);
        h.assertTrue((vigil != null) == (failure == null), "empieza si no falta nada: " + failure);
        if (vigil != null) {
            h.assertValueEqual(vigil.mode(), VigilMode.SNUFFERS, "nivel elegido");
            VigilStarter.tryStart(h.getLevel(), hearth, player, VigilMode.THIEVES);
            h.assertTrue(current(h) == vigil && VigilManager.get(h.getLevel()).all().stream().filter(v -> v.hearthPos().equals(hearth)).count() == 1, "pulsar dos veces no crea otra");
            vigil.cancel(h.getLevel());
        }
        leave(h, player);
        h.succeed();
    }

    private static void modes(GameTestHelper h) {
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        for (VigilMode mode : VigilMode.values()) {
            hearth(h).setFuel(200);
            Vigil vigil = start(h, 4, mode);
            vigil.jumpTo(h.getLevel(), VigilPhase.DUSK);
            runPeacefully(h, vigil, 1000);
            near(h, vigil.braziers().get(0).heat(), 100 - 25 * mode.heatLoss, "calor en " + mode);
            near(h, hearth(h).fuel(), 200 - 12.5 * mode.fuelLoss, "combustible en " + mode);
            h.assertValueEqual(vigil.maxCreatures(), Math.max(2, 4 + mode.extraCreatures), "máximo en " + mode);
            var foe = spawnNear(h, vigil, vigil.braziers().get(0), 4, 0);
            near(h, foe.getHealth(), Balance.WICKSNUFFER_HEALTH * mode.health, "vida en " + mode);
            var saved = Vigil.CODEC.encodeStart(NbtOps.INSTANCE, vigil).getOrThrow();
            h.assertValueEqual(Vigil.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().mode(), mode, "se guarda");
            ((net.minecraft.nbt.CompoundTag) saved).remove("mode");
            h.assertValueEqual(Vigil.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().mode(), VigilMode.HAULERS, "partidas antiguas");
            com.marcsanz.dev.solsticevigil.vigil.VigilManager.get(h.getLevel()).forget(vigil.mode());
            vigil.win(h.getLevel());
            h.assertValueEqual(vigil.pendingPiece(), mode != VigilMode.LONGEST, "pieza en " + mode);
            h.assertValueEqual(vigil.pendingReward(), mode != VigilMode.LONGEST ? 1 : 0, "premio en " + mode);
            vigil.cancel(h.getLevel());
        }
        leave(h, player);
        h.succeed();
    }

    /** Desde que cae la última criatura, la siguiente oleada tarda como mucho 3 segundos. */
    private static void rhythm(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        vigil.jumpTo(h.getLevel(), VigilPhase.DUSK);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        int quiet = 0, waves = 0;
        for (int i = 0; i < 60 * 20; i++) {
            vigil.tick(h.getLevel());
            if (vigil.creatures().isEmpty()) {
                h.assertTrue(++quiet <= Balance.EMPTY_WAVE_TICKS + 20, "demasiado tiempo sin enemigos: " + quiet);
            } else {
                h.assertTrue(quiet == 0 || vigil.creatures().size() - VigilSpawner.thieves(vigil) <= 2, "la primera ronda trae oleadas pequeñas");
                for (var creature : vigil.creatures()) {
                    LinkedBrazier target = creature.target();
                    double fromHearth = creature.asMob().position().subtract(net.minecraft.world.phys.Vec3.atCenterOf(vigil.hearthPos())).horizontalDistance();
                    h.assertTrue(target != null && fromHearth > 20, "aparece dentro del campamento, a " + fromHearth);
                    creature.asMob().discard();
                }
                vigil.creatures().clear();
                waves++;
                quiet = 0;
            }
        }
        h.assertTrue(waves >= 15, "solo " + waves + " oleadas en un minuto");
        leave(h, player);
        vigil.cancel(h.getLevel());
        h.succeed();
    }

    private static void emberWithFullHands(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        var inventory = player.getInventory();
        inventory.setSelectedSlot(0);
        inventory.setItem(0, new ItemStack(Items.IRON_SWORD));
        inventory.setItem(1, new ItemStack(Items.BOW));
        click(h, player, h.absolutePos(HEARTH));
        h.assertValueEqual(inventory.getSelectedSlot(), 2, "pasa al primer hueco");
        h.assertTrue(Embers.isEmber(player.getMainHandItem()) && inventory.getItem(0).is(Items.IRON_SWORD), "Brasa en la mano y espada guardada");
        vigil.setHeat(h.getLevel(), vigil.braziers().get(0), 0);
        click(h, player, vigil.braziers().get(0).pos());
        near(h, vigil.braziers().get(0).heat(), 50, "enciende el apagado");
        h.assertValueEqual(inventory.getSelectedSlot(), 0, "vuelve a la espada");
        double fuel = hearth(h).fuel();
        for (int i = 0; i < 9; i++) inventory.setItem(i, new ItemStack(Items.STICK));
        click(h, player, h.absolutePos(HEARTH));
        h.assertTrue(!vigil.hasEmber(player.getUUID()) && hearth(h).fuel() == fuel, "sin huecos no gasta combustible");
        vigil.cancel(h.getLevel());
        leave(h, player);
        h.succeed();
    }

    private static void noSleep(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerPlayer player = PlaythroughTests.survivor(h, 3, 0);
        BlockPos foot = h.absolutePos(HEARTH).offset(4, 0, 0), head = foot.south();
        var bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        h.getLevel().setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), 18);
        h.getLevel().setBlock(head, bed.setValue(BedBlock.PART, BedPart.HEAD), 18);
        click(h, player, foot);
        h.assertTrue(!player.isSleeping() && player.getRespawnConfig() == null, "durante la Vigil no se duerme ni se cambia la reaparición");
        vigil.cancel(h.getLevel());
        leave(h, player);
        h.succeed();
    }

    private ExperienceTests() {}
}
