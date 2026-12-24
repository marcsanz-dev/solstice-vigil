package com.marcsanz.dev.solsticevigil.test;

import static com.marcsanz.dev.solsticevigil.test.VigilGameTests.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.marcsanz.dev.solsticevigil.Balance;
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
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.marcsanz.dev.solsticevigil.vigil.VigilSpawner;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Intentos deliberados de romper el mod. */
final class ExtremeTests {
    static void addTo(Map<String, Consumer<GameTestHelper>> tests) {
        tests.put("x_wither_and_dragon", ExtremeTests::witherAndDragon);
        tests.put("x_pistons", ExtremeTests::pistons);
        tests.put("x_ember_entities", ExtremeTests::emberEntities);
        tests.put("x_ember_two_players", ExtremeTests::emberTwoPlayers);
        tests.put("x_loss_edges", ExtremeTests::lossEdges);
        tests.put("x_end_of_time", ExtremeTests::endOfTime);
        tests.put("x_blocks_removed", ExtremeTests::blocksRemoved);
        tests.put("x_orphan_blocks", ExtremeTests::orphans);
        tests.put("x_corrupt_saves", ExtremeTests::corruptSaves);
        tests.put("x_reward_across_restarts", ExtremeTests::rewardAcrossRestarts);
        tests.put("x_trapped_creatures", ExtremeTests::trappedCreatures);
        tests.put("x_no_ground", ExtremeTests::noGround);
        tests.put("x_heights", ExtremeTests::heights);
        tests.put("x_many_players", ExtremeTests::manyPlayers);
        tests.put("x_hoppers", ExtremeTests::hoppers);
        tests.put("x_igniters", ExtremeTests::igniters);
        tests.put("x_recipes_and_loot", ExtremeTests::recipesAndLoot);
        tests.put("x_commands", ExtremeTests::commands);
        for (int seed = 1; seed <= 6; seed++) {
            int s = seed;
            tests.put("x_chaos_" + s, h -> chaos(h, s));
        }
    }

    private static ItemStack takeEmber(GameTestHelper h, ServerPlayer player) {
        player.getInventory().setSelectedItem(ItemStack.EMPTY);
        click(h, player, h.absolutePos(HEARTH));
        h.assertTrue(Embers.isEmber(player.getMainHandItem()), "debería recibir una Brasa");
        return player.getMainHandItem();
    }

    private static <T extends Entity> T entity(GameTestHelper h, EntityType<T> type, Vec3 at) {
        T entity = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        entity.snapTo(at.x, at.y, at.z);
        h.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static void done(GameTestHelper h, Vigil vigil, ServerPlayer... players) {
        vigil.cancel(h.getLevel());
        for (ServerPlayer player : players) leave(h, player);
        h.succeed();
    }

    // ---- Bloques ----

    private static void witherAndDragon(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerLevel level = h.getLevel();
        BlockPos hearth = h.absolutePos(HEARTH), brazier = vigil.braziers().get(0).pos();
        Entity wither = EntityTypes.WITHER.create(level, EntitySpawnReason.COMMAND);
        Entity dragon = EntityTypes.ENDER_DRAGON.create(level, EntitySpawnReason.COMMAND);
        WitherSkull skull = EntityTypes.WITHER_SKULL.create(level, EntitySpawnReason.COMMAND);
        skull.setDangerous(true);
        for (BlockPos pos : List.of(hearth, brazier)) {
            for (Entity attacker : List.of(wither, dragon, skull)) {
                h.assertFalse(level.getBlockState(pos).canEntityDestroy(level, pos, attacker), attacker.getType() + " no debe romper " + level.getBlockState(pos));
            }
            level.explode(skull, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 4, Level.ExplosionInteraction.MOB);
            level.explode(null, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, Level.ExplosionInteraction.BLOCK);
            h.assertFalse(level.getBlockState(pos).isAir(), "resiste calaveras y explosiones enormes");
        }
        vigil.cancel(level);
        h.assertTrue(level.getBlockState(brazier).canEntityDestroy(level, brazier, wither), "fuera de la Vigil es un bloque normal");
        h.succeed();
    }

    private static void pistons(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerLevel level = h.getLevel();
        BlockPos hearth = h.absolutePos(HEARTH), brazier = vigil.braziers().get(0).pos();
        for (BlockPos pos : List.of(hearth, brazier)) {
            level.setBlockAndUpdate(pos.north(), Blocks.STICKY_PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(pos.north(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
        }
        after(h, 10, () -> {
            h.assertTrue(level.getBlockState(hearth).is(ModContent.SOLSTICE_HEARTH.get()), "el pistón no mueve el Hogar");
            h.assertTrue(level.getBlockState(brazier).is(ModContent.VIGIL_BRAZIER.get()), "el pistón no mueve el brasero");
            done(h, vigil);
        });
    }

    private static void blocksRemoved(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 2, 0);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        run(h, vigil, 1);
        // Un comando se lleva un brasero: sigue con tres, y ya no se puede lograr el premio completo
        level.setBlockAndUpdate(vigil.braziers().get(0).pos(), Blocks.AIR.defaultBlockState());
        run(h, vigil, 1);
        h.assertValueEqual(vigil.braziers().size(), 3, "quedan tres braseros");
        com.marcsanz.dev.solsticevigil.vigil.VigilManager.get(level).forget(vigil.mode());
        vigil.win(level);
        h.assertValueEqual(vigil.pendingReward(), 1, "un Ascua por victoria");
        vigil.cancel(level);

        // Desaparece el Hogar
        level.setBlockAndUpdate(h.absolutePos(HEARTH).offset(10, 0, 0), ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        Vigil second = startHere(h);
        BlockPos brazier = second.braziers().get(0).pos();
        takeEmber(h, player);
        second.jumpTo(level, VigilPhase.DUSK);
        Wicksnuffer creature = spawnNear(h, second, second.braziers().get(0), 5, 0);
        level.setBlockAndUpdate(h.absolutePos(HEARTH), Blocks.AIR.defaultBlockState());
        run(h, second, 1);
        h.assertTrue(second.isFinished(), "sin Hogar se cancela");
        h.assertFalse(level.getBlockState(brazier).getValue(VigilBrazierBlock.LINKED), "los braseros quedan libres");
        Embers.tickPlayer(player);
        h.assertTrue(player.getMainHandItem().isEmpty(), "la Brasa desaparece");

        // Desaparecen todos los braseros
        level.setBlockAndUpdate(h.absolutePos(HEARTH), ModContent.SOLSTICE_HEARTH.get().defaultBlockState());
        ((SolsticeHearthBlockEntity) level.getBlockEntity(h.absolutePos(HEARTH))).setFuel(100);
        Vigil third = startHere(h);
        for (LinkedBrazier b : List.copyOf(third.braziers())) level.setBlockAndUpdate(b.pos(), Blocks.AIR.defaultBlockState());
        run(h, third, 1);
        h.assertTrue(third.isFinished(), "sin braseros se cancela");
        h.assertFalse(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.ACTIVE), "el Hogar queda libre");
        after(h, Balance.DISSOLVE_TICKS + 5, () -> {
            h.assertTrue(creature.isRemoved(), "la criatura se deshace");
            leave(h, player);
            h.succeed();
        });
    }

    /** Un corte de luz puede guardar los bloques pero no la Vigil. */
    private static void orphans(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos hearth = h.absolutePos(HEARTH), brazier = brazier(h, 10, 0);
        level.setBlockAndUpdate(brazier, level.getBlockState(brazier).setValue(VigilBrazierBlock.LINKED, true).setValue(VigilBrazierBlock.HEAT, 3));
        level.setBlockAndUpdate(hearth, level.getBlockState(hearth).setValue(SolsticeHearthBlock.ACTIVE, true).setValue(SolsticeHearthBlock.FIRE, HearthFire.LIT));
        ServerPlayer player = player(h, 2, 0);
        player.getInventory().setSelectedItem(new ItemStack(Items.IRON_SHOVEL));
        click(h, player, brazier);
        h.assertFalse(level.getBlockState(brazier).getValue(VigilBrazierBlock.LINKED), "usarlo libera un brasero huérfano");
        level.setBlockAndUpdate(brazier, level.getBlockState(brazier).setValue(VigilBrazierBlock.LINKED, true));
        h.assertValueEqual(VigilStarter.findBraziers(level, hearth).size(), 1, "un brasero huérfano cuenta como válido");
        player.getInventory().setSelectedItem(ItemStack.EMPTY);
        click(h, player, hearth);
        h.assertFalse(level.getBlockState(hearth).getValue(SolsticeHearthBlock.ACTIVE), "usarlo libera un Hogar huérfano");
        done(h, startHere(h), player);
    }

    private static void heights(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos hearth = h.absolutePos(HEARTH);
        level.setBlockAndUpdate(hearth.offset(10, 8, 0), ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        level.setBlockAndUpdate(hearth.offset(-10, 9, 0), ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        List<BlockPos> found = VigilStarter.findBraziers(level, hearth);
        level.setBlockAndUpdate(hearth.offset(-10, 9, 0), Blocks.AIR.defaultBlockState());
        h.assertValueEqual(found, List.of(hearth.offset(10, 8, 0)), "8 de altura vale, 9 no");
        // En el límite de altura del mundo
        BlockPos top = new BlockPos(hearth.getX(), level.getMaxY(), hearth.getZ());
        level.setBlockAndUpdate(top, ModContent.SOLSTICE_HEARTH.get().defaultBlockState());
        level.setBlockAndUpdate(top.offset(9, 0, 0), ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        ((SolsticeHearthBlockEntity) level.getBlockEntity(top)).setFuel(200);
        Vigil vigil = VigilStarter.start(level, top, UUID.randomUUID());
        h.assertTrue(vigil != null, "se puede empezar en lo más alto del mundo");
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        run(h, vigil, 300);
        vigil.cancel(level);
        for (BlockPos pos : List.of(top, top.offset(9, 0, 0), hearth.offset(10, 8, 0))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    private static void hoppers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos hearthPos = h.absolutePos(HEARTH);
        hearth(h).setFuel(0);
        h.assertValueEqual(hearth(h).comparatorSignal(), 0, "comparador vacío");
        hearth(h).setFuel(0.5);
        h.assertValueEqual(hearth(h).comparatorSignal(), 1, "comparador con casi nada");
        hearth(h).setFuel(200);
        h.assertValueEqual(hearth(h).comparatorSignal(), 15, "comparador lleno");
        hearth(h).setFuel(150);
        BlockPos above = hearthPos.above(), below = hearthPos.below();
        level.setBlockAndUpdate(above, Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(below, Blocks.HOPPER.defaultBlockState());
        HopperBlockEntity in = (HopperBlockEntity) level.getBlockEntity(above);
        in.setItem(0, new ItemStack(Items.DIRT, 64));
        in.setItem(1, new ItemStack(Items.COAL, 64));
        in.setItem(2, new ItemStack(Items.OAK_LOG, 64));
        after(h, 120, () -> {
            near(h, hearth(h).fuel(), 200, "se llena");
            h.assertValueEqual(in.getItem(1).getCount(), 61, "gasta 3 carbones justos");
            h.assertValueEqual(in.getItem(0).getCount(), 64, "la tierra no entra");
            h.assertValueEqual(in.getItem(2).getCount(), 64, "los troncos tampoco");
            h.assertTrue(((HopperBlockEntity) level.getBlockEntity(below)).isEmpty(), "no se puede extraer nada");
            brazier(h, 10, 0);
            Vigil vigil = startHere(h);
            hearth(h).setFuel(100);
            after(h, 60, () -> {
                near(h, hearth(h).fuel(), 100, "la tolva se cierra durante la Vigil");
                vigil.cancel(level);
                after(h, 60, () -> {
                    h.assertTrue(hearth(h).fuel() > 100, "y se reabre al terminar");
                    h.succeed();
                });
            });
        });
    }

    private static void igniters(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos brazier = brazier(h, 10, 0);
        ServerPlayer player = PlaythroughTests.survivor(h, 2, 0);
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        player.getInventory().setSelectedItem(flint);
        click(h, player, brazier);
        h.assertValueEqual(level.getBlockState(brazier).getValue(VigilBrazierBlock.HEAT), 4, "el mechero lo enciende de adorno");
        h.assertValueEqual(flint.getDamageValue(), 1, "gasta 1 de durabilidad");
        click(h, player, brazier);
        h.assertValueEqual(flint.getDamageValue(), 1, "encendido no gasta más");
        player.getInventory().setSelectedItem(new ItemStack(Items.WOODEN_SHOVEL));
        click(h, player, brazier);
        h.assertValueEqual(level.getBlockState(brazier).getValue(VigilBrazierBlock.HEAT), 0, "la pala lo apaga");
        ItemStack charges = new ItemStack(Items.FIRE_CHARGE, 3);
        player.getInventory().setSelectedItem(charges);
        click(h, player, brazier);
        h.assertValueEqual(charges.getCount(), 2, "gasta una carga ígnea");
        Vigil vigil = startHere(h);
        vigil.setHeat(level, vigil.braziers().get(0), 0);
        click(h, player, brazier);
        h.assertValueEqual(charges.getCount(), 2, "vinculado no admite mechero");
        near(h, vigil.braziers().get(0).heat(), 0, "sigue apagado");
        player.getInventory().setSelectedItem(new ItemStack(Items.FLINT_AND_STEEL));
        click(h, player, h.absolutePos(HEARTH));
        h.assertValueEqual(player.getMainHandItem().getDamageValue(), 0, "mechero sobre un Hogar en marcha: nada");
        done(h, vigil, player);
    }

    // ---- Brasa ----

    private static void emberEntities(GameTestHelper h) {
        Vigil vigil = start(h, 1);
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 3, 0);
        Vec3 near = player.position().add(1, 0, 0);
        var stand = entity(h, EntityTypes.ARMOR_STAND, near);
        var allay = entity(h, EntityTypes.ALLAY, near);
        BlockPos wall = BlockPos.containing(near).north(2);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, wall.south(), Direction.SOUTH);
        level.addFreshEntity(frame);
        for (Entity target : List.of(stand, allay, frame)) {
            takeEmber(h, player);
            player.interactOn(target, InteractionHand.MAIN_HAND, Vec3.ZERO);
            h.assertTrue(Embers.isEmber(player.getMainHandItem()), target.getType() + " no acepta la Brasa");
            player.getInventory().setSelectedItem(ItemStack.EMPTY);
            Embers.tickPlayer(player);
        }
        for (Block block : List.of(Blocks.DECORATED_POT, Blocks.CAMPFIRE, Blocks.JUKEBOX, Blocks.CHISELED_BOOKSHELF, Blocks.LECTERN, Blocks.COMPOSTER, Blocks.FLOWER_POT)) {
            BlockPos pos = h.absolutePos(HEARTH).offset(4, 0, 2);
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            takeEmber(h, player);
            click(h, player, pos);
            h.assertTrue(Embers.isEmber(player.getMainHandItem()), block + " no acepta la Brasa");
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            player.getInventory().setSelectedItem(ItemStack.EMPTY);
            Embers.tickPlayer(player);
        }
        // Bolsa y caja de shulker
        ItemStack ember = takeEmber(h, player);
        h.assertFalse(ember.canFitInsideContainerItems(), "no cabe en bolsas ni cajas");
        // En la otra mano sigue viva, pero no ahuyenta ni sirve
        player.setItemInHand(InteractionHand.OFF_HAND, ember.copyAndClear());
        Embers.tickPlayer(player);
        h.assertTrue(Embers.isEmber(player.getOffhandItem()), "la otra mano la conserva");
        h.assertTrue(Embers.repellingPlayer(level, vigil, player.position()) == null, "en la otra mano no ahuyenta");
        click(h, player, h.absolutePos(HEARTH));
        h.assertTrue(player.getMainHandItem().isEmpty(), "con una en la otra mano no se da otra");
        // Tirarla con Q
        player.setItemInHand(InteractionHand.MAIN_HAND, player.getOffhandItem().copyAndClear());
        player.drop(true);
        Embers.tickPlayer(player);
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(8), e -> Embers.isEmber(e.getItem())).isEmpty(), "tirada, desaparece");
        h.assertFalse(vigil.hasEmber(player.getUUID()), "y se puede coger otra");
        // Muerte
        takeEmber(h, player);
        player.die(level.damageSources().genericKill());
        h.assertFalse(vigil.hasEmber(player.getUUID()), "morir la apaga");
        done(h, vigil, player);
    }

    private static void emberTwoPlayers(GameTestHelper h) {
        Vigil vigil = start(h, 2);
        ServerPlayer a = player(h, 2, 0), b = player(h, 0, 2);
        LinkedBrazier brazier = vigil.braziers().get(0);
        takeEmber(h, a);
        takeEmber(h, b);
        // Un clic doble en el mismo tick no da dos
        double fuel = hearth(h).fuel();
        ItemStack first = a.getMainHandItem();
        a.getInventory().setItem(8, first.copyAndClear());
        click(h, a, h.absolutePos(HEARTH));
        near(h, hearth(h).fuel(), fuel, "la segunda no se entrega ni se cobra");
        a.getInventory().setSelectedItem(a.getInventory().getItem(8).copyAndClear());
        // Los dos entregan en el mismo tick a un brasero con 60
        vigil.setHeat(h.getLevel(), brazier, 60);
        click(h, a, brazier.pos());
        click(h, b, brazier.pos());
        near(h, brazier.heat(), 100, "se recorta a 100");
        h.assertTrue(a.getMainHandItem().isEmpty(), "la primera se gasta");
        h.assertTrue(Embers.isEmber(b.getMainHandItem()), "la segunda se conserva");
        // La Brasa de otro jugador no vale
        a.getInventory().setSelectedItem(b.getMainHandItem().copyAndClear());
        vigil.setHeat(h.getLevel(), brazier, 10);
        click(h, a, brazier.pos());
        near(h, brazier.heat(), 10, "la Brasa ajena no calienta");
        Embers.tickPlayer(a);
        h.assertTrue(a.getMainHandItem().isEmpty(), "y desaparece");
        // Coste exacto: con 5 justos se puede y deja el Hogar a 0
        Embers.tickPlayer(b);
        hearth(h).setFuel(5);
        takeEmber(h, b);
        near(h, hearth(h).fuel(), 0, "deja el Hogar vacío");
        done(h, vigil, a, b);
    }

    // ---- Derrota y victoria ----

    private static void lossEdges(GameTestHelper h) {
        Vigil vigil = start(h, 2);
        ServerPlayer player = player(h, 2, 0);
        ServerLevel level = h.getLevel();
        vigil.jumpTo(level, VigilPhase.DUSK);
        hearth(h).setFuel(0);
        runPeacefully(h, vigil, 399);
        h.assertValueEqual(vigil.phase(), VigilPhase.DUSK, "19,95 s sin combustible aún no pierde");
        h.assertValueEqual(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.FIRE), HearthFire.DYING, "Hogar agonizante");
        hearth(h).addFuel(new ItemStack(Items.COAL));
        runPeacefully(h, vigil, 1);
        h.assertValueEqual(vigil.lossCounter(LossCause.HEARTH), 0, "un carbón en el último instante salva");
        h.assertValueEqual(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.FIRE), HearthFire.LIT, "vuelve a arder");
        for (LinkedBrazier b : vigil.braziers()) vigil.setHeat(level, b, 0);
        runPeacefully(h, vigil, 399);
        vigil.warm(level, vigil.braziers().get(1), Balance.EMBER_HEAT);
        runPeacefully(h, vigil, 1);
        h.assertValueEqual(vigil.phase(), VigilPhase.DUSK, "una Brasa en el último instante salva");
        // Espectador o muerto no cuentan como presentes
        vigil.setHeat(level, vigil.braziers().get(0), 100);
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        ServerPlayer ghost = PlaythroughTests.survivor(h, 3, 0);
        runPeacefully(h, vigil, 1);
        ghost.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        move(h, player, 80, 0);
        runPeacefully(h, vigil, 599);
        h.assertValueEqual(vigil.phase(), VigilPhase.DUSK, "599 ticks con un espectador no pierde");
        runPeacefully(h, vigil, 1);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "un espectador no cuenta como presente");
        done(h, vigil, player, ghost);
    }

    private static void endOfTime(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 2, 0);
        // Se apaga todo justo al final: derrota aunque la cuenta de 20 s no haya terminado
        Vigil vigil = start(h, 1);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        runPeacefully(h, vigil, Balance.COLDEST_HOUR_TICKS - 2400 + 2390);
        vigil.setHeat(level, vigil.braziers().get(0), 0);
        runPeacefully(h, vigil, 10);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "sin llamas al acabar el tiempo se pierde");
        vigil.cancel(level);
        // Una llama mínima basta
        vigil = startHere(h);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        runPeacefully(h, vigil, 2390);
        vigil.setHeat(level, vigil.braziers().get(0), 0.6);
        runPeacefully(h, vigil, 10);
        h.assertValueEqual(vigil.phase(), VigilPhase.DAYBREAK, "con 0,1 de calor se gana");
        h.assertValueEqual(vigil.pendingReward(), 1, "una Ascua");
        vigil.cancel(level);
        // La cuenta del Hogar termina en el mismo tick que el tiempo: manda la derrota
        vigil = startHere(h);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        runPeacefully(h, vigil, 2000);
        vigil.setHeat(level, vigil.braziers().get(0), 100);
        hearth(h).setFuel(0);
        runPeacefully(h, vigil, 400);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "empate: derrota");
        // Los comandos no pueden convertir una derrota en victoria
        vigil.win(level);
        vigil.jumpTo(level, VigilPhase.DUSK);
        h.assertValueEqual(vigil.phase(), VigilPhase.EMBERS_OUT, "el final no se cambia");
        h.assertValueEqual(vigil.pendingReward(), 0, "sin recompensa");
        done(h, vigil, player);
    }

    /** Guarda y carga en cada tick del final: ni se pierden ni se repiten Ascuas. */
    private static void rewardAcrossRestarts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 6, 0);
        Vigil vigil = start(h, 4);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        com.marcsanz.dev.solsticevigil.vigil.VigilManager.get(level).forget(vigil.mode());
        vigil.win(level);
        int ticks = 0;
        while (!vigil.isFinished() && ticks++ < 400) {
            vigil.tick(level);
            if (!vigil.isFinished()) {
                vigil = Vigil.CODEC.parse(JsonOps.INSTANCE, Vigil.CODEC.encodeStart(JsonOps.INSTANCE, vigil).getOrThrow()).getOrThrow();
            }
        }
        h.assertTrue(vigil.isFinished(), "termina aunque se reinicie en cada tick");
        for (Vigil left : List.copyOf(com.marcsanz.dev.solsticevigil.vigil.VigilManager.get(level).all())) {
            if (left.hearthPos().equals(h.absolutePos(HEARTH)) && !left.isFinished()) left.cancel(level);
        }
        after(h, 5, () -> {
            h.assertValueEqual(countCoal(h), 1, "Ascuas");
            leave(h, player);
            h.succeed();
        });
    }

    private static int countCoal(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(8), e -> e.getItem().is(ModContent.DAWNCOAL.get()))
            .stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void corruptSaves(GameTestHelper h) {
        Vigil vigil = start(h, 2);
        JsonObject good = Vigil.CODEC.encodeStart(JsonOps.INSTANCE, vigil).getOrThrow().getAsJsonObject();
        for (String key : List.copyOf(good.keySet())) {
            for (JsonElement bad : new JsonElement[]{null, new com.google.gson.JsonPrimitive("basura"), new com.google.gson.JsonArray(), new com.google.gson.JsonPrimitive(-999_999)}) {
                JsonObject copy = good.deepCopy();
                copy.remove(key);
                if (bad != null) copy.add(key, bad);
                // Puede rechazarse o aceptarse, pero nunca reventar al cargar ni al avanzar
                Vigil.CODEC.parse(JsonOps.INSTANCE, copy).result().ifPresent(loaded -> {
                    for (int i = 0; i < 3; i++) loaded.tick(h.getLevel());
                });
            }
        }
        // Calor imposible
        JsonObject copy = good.deepCopy();
        copy.getAsJsonArray("braziers").get(0).getAsJsonObject().addProperty("heat", 1.0E300);
        copy.getAsJsonArray("braziers").get(1).getAsJsonObject().addProperty("heat", -5);
        Vigil loaded = Vigil.CODEC.parse(JsonOps.INSTANCE, copy).getOrThrow();
        near(h, loaded.braziers().get(0).heat(), 100, "calor recortado");
        near(h, loaded.braziers().get(1).heat(), 0, "calor recortado");
        done(h, vigil);
    }

    // ---- Criaturas ----

    private static void trappedCreatures(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerPlayer player = player(h, 0, 0);
        ServerLevel level = h.getLevel();
        vigil.jumpTo(level, VigilPhase.DUSK);
        LinkedBrazier target = vigil.braziers().get(0);
        Wicksnuffer sailor = spawnNear(h, vigil, target, 12, 0);
        Entity boat = entity(h, EntityTypes.OAK_BOAT, sailor.position());
        sailor.startRiding(boat, true, true);
        Wicksnuffer walled = spawnNear(h, vigil, target, 12, 6);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(walled.blockPosition().relative(d), Blocks.OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(walled.blockPosition().relative(d).above(), Blocks.OBSIDIAN.defaultBlockState());
        }
        Wicksnuffer webbed = spawnNear(h, vigil, target, 12, -6);
        level.setBlockAndUpdate(webbed.blockPosition(), Blocks.COBWEB.defaultBlockState());
        Wicksnuffer fallen = spawnNear(h, vigil, target, 9, 9);
        fallen.snapTo(fallen.getX(), level.getMinY() - 100, fallen.getZ());
        after(h, 25 * 20, () -> {
            h.assertTrue(sailor.isRemoved(), "en una barca desaparece");
            h.assertTrue(walled.isRemoved(), "emparedada desaparece");
            h.assertTrue(webbed.isRemoved() || webbed.position().distanceTo(target.center()) < 12, "en telaraña avanza o desaparece");
            h.assertTrue(fallen.isRemoved(), "caída al vacío desaparece");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(HEARTH)).inflate(30)).isEmpty(), "no sueltan nada");
            done(h, vigil, player);
        });
    }

    private static void noGround(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = player(h, 0, 0);
        BlockPos hearth = h.absolutePos(HEARTH);
        brazier(h, 10, 0);
        // Isla: solo hay suelo bajo el Hogar y el brasero
        for (BlockPos pos : BlockPos.betweenClosed(hearth.offset(-34, -40, -34), hearth.offset(36, -1, 34))) {
            double dx = pos.getX() - hearth.getX(), dz = pos.getZ() - hearth.getZ();
            if (dx * dx + dz * dz > 144 && pos.getY() >= level.getMinY()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        Vigil vigil = startHere(h);
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        for (int i = 0; i < 1200; i++) {
            vigil.tick(level);
            for (VigilCreature creature : vigil.creatures()) {
                double d = creature.asMob().position().subtract(Vec3.atCenterOf(hearth)).horizontalDistance();
                h.assertTrue(d < 14, "nadie aparece sobre el vacío");
            }
        }
        done(h, vigil, player);
    }

    private static void manyPlayers(GameTestHelper h) {
        Vigil vigil = start(h, 4);
        ServerLevel level = h.getLevel();
        List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 12; i++) players.add(player(h, Math.cos(i) * 3, Math.sin(i) * 3));
        vigil.jumpTo(level, VigilPhase.COLDEST_HOUR);
        long worst = 0, total = 0;
        int count = 0, most = 0;
        for (int i = 0; i < 2000; i++) {
            if (i % 100 == 0) for (LinkedBrazier b : vigil.braziers()) vigil.setHeat(level, b, 100);
            hearth(h).setFuel(200);
            long before = System.nanoTime();
            vigil.tick(level);
            for (ServerPlayer p : players) Embers.tickPlayer(p);
            long spent = System.nanoTime() - before;
            if (i > 1200) {
                total += spent;
                count++;
                worst = Math.max(worst, spent);
            }
            most = Math.max(most, vigil.creatures().size());
        }
        h.assertValueEqual(vigil.difficulty(), 8, "la dificultad se limita a 8 jugadores");
        h.assertValueEqual(most, 14 + vigil.maxThieves(), "tope absoluto de criaturas");
        // Ahora con el comportamiento de todas las criaturas funcionando de verdad
        double engine = total / 1.0E6 / count;
        System.out.printf("[MEDIDA] motor con todas las criaturas y 12 jugadores: media %.4f ms, peor %.3f ms%n", engine, worst / 1.0E6);
        List<net.minecraft.world.entity.Mob> creatures = new ArrayList<>();
        for (VigilCreature c : vigil.creatures()) creatures.add(c.asMob());
        long start = System.nanoTime();
        for (int i = 0; i < 200; i++) for (var w : creatures) if (!w.isRemoved()) w.tick();
        System.out.printf("[MEDIDA] Comportamiento de todas las criaturas: media %.4f ms por tick%n", (System.nanoTime() - start) / 1.0E6 / 200);
        h.assertTrue(engine < 1, "menos de 1 ms por tick");
        // Se van todos menos uno
        for (int i = 1; i < 12; i++) leave(h, players.get(i));
        run(h, vigil, 101);
        h.assertTrue(vigil.creatures().size() - VigilSpawner.thieves(vigil) <= 4, "baja a 4 al quedarse uno solo");
        done(h, vigil, players.get(0));
    }

    // ---- Datos ----

    private static void recipesAndLoot(GameTestHelper h) {
        ItemStack log = new ItemStack(Items.SPRUCE_LOG), fire = new ItemStack(Items.CAMPFIRE), iron = new ItemStack(Items.IRON_INGOT),
            brick = new ItemStack(Items.STONE_BRICKS), coal = new ItemStack(Items.COAL), charcoal = new ItemStack(Items.CHARCOAL),
            none = ItemStack.EMPTY;
        craft(h, 3, List.of(log, fire, log, iron, brick, iron, brick, brick, brick), ModContent.SOLSTICE_HEARTH.get().asItem(), 1);
        craft(h, 3, List.of(iron, coal, iron, none, iron, none, brick, none, brick), ModContent.VIGIL_BRAZIER.get().asItem(), 2);
        craft(h, 3, List.of(iron, charcoal, iron, none, iron, none, brick, none, brick), ModContent.VIGIL_BRAZIER.get().asItem(), 2);

        ServerLevel level = h.getLevel();
        ItemStack pick = new ItemStack(Items.WOODEN_PICKAXE);
        for (Block block : List.of(ModContent.SOLSTICE_HEARTH.get(), ModContent.VIGIL_BRAZIER.get())) {
            BlockState state = block.defaultBlockState();
            h.assertTrue(pick.isCorrectToolForDrops(state), "un pico de madera sirve para " + block);
            List<ItemStack> drops = Block.getDrops(state, level, h.absolutePos(HEARTH), null, null, pick);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1, block + " se suelta a sí mismo");
        }
        h.assertValueEqual(SolsticeHearthBlockEntity.fuelValue(new ItemStack(Items.CHERRY_LOG)), 0, "la madera no es combustible");
        h.succeed();
    }

    static void craft(GameTestHelper h, int width, List<ItemStack> grid, Item expected, int count) {
        CraftingInput input = CraftingInput.of(width, grid.size() / width, grid);
        var manager = h.getLevel().getServer().getRecipeManager();
        long matches = manager.recipeMap().byType(RecipeType.CRAFTING).stream().filter(r -> r.value().matches(input, h.getLevel())).count();
        h.assertValueEqual((int) matches, 1, "recetas que coinciden con " + expected);
        ItemStack result = manager.getRecipeFor(RecipeType.CRAFTING, input, h.getLevel()).orElseThrow().value().assemble(input);
        h.assertTrue(result.is(expected) && result.getCount() == count, "sale " + result);
    }

    private static void commands(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        BlockPos hearth = h.absolutePos(HEARTH);
        var source = server.createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(hearth)).withSuppressedOutput();
        Consumer<String> ok = c -> h.assertTrue(succeeds(source, c), "debería funcionar: " + c);
        Consumer<String> bad = c -> h.assertFalse(succeeds(source, c), "debería fallar: " + c);
        bad.accept("start");
        brazier(h, 10, 0);
        ok.accept("fuel 0");
        ok.accept("fuel 200");
        bad.accept("fuel 201");
        bad.accept("fuel -1");
        ok.accept("start");
        bad.accept("start");
        for (String phase : List.of("dusk", "midnight", "coldest_hour", "kindling")) ok.accept("phase " + phase);
        bad.accept("phase daybreak");
        ok.accept("heat 0");
        bad.accept("spawn wicksnuffer");
        ok.accept("heat 100");
        ok.accept("status");
        ok.accept("win");
        ok.accept("status");
        ok.accept("stop");
        h.assertFalse(h.getBlockState(HEARTH).getValue(SolsticeHearthBlock.ACTIVE), "stop libera el Hogar");
        ok.accept("start");
        ok.accept("lose");
        ok.accept("stop");
        ServerPlayer nobody = PlaythroughTests.survivor(h, 2, 0);
        for (String c : List.of("status", "start", "win", "fuel 200")) {
            h.assertFalse(succeeds(nobody.createCommandSourceStack().withSuppressedOutput(), c), "sin ser operador no se puede usar " + c);
        }
        leave(h, nobody);
        h.succeed();
    }

    private static boolean succeeds(net.minecraft.commands.CommandSourceStack source, String command) {
        boolean[] success = {false};
        source.getServer().getCommands().performPrefixedCommand(source.withCallback((worked, result) -> success[0] |= worked), "solsticevigil " + command);
        return success[0];
    }

    // ---- Azar ----

    /** Miles de acciones al azar, muchas absurdas, comprobando siempre lo que nunca puede pasar. */
    private static void chaos(GameTestHelper h, int seed) {
        RandomSource random = RandomSource.create(seed * 7919L);
        ServerLevel level = h.getLevel();
        BlockPos hearthPos = h.absolutePos(HEARTH);
        List<BlockPos> spots = List.of(brazier(h, 9, 0), brazier(h, -10, 0), brazier(h, 0, 11), brazier(h, 0, -12), brazier(h, 13, 13));
        List<ServerPlayer> players = List.of(player(h, 2, 0), player(h, -2, 0), player(h, 0, 2));
        Vigil[] vigil = {null};
        int[] started = {0}, step = {0};
        everyTick(h, () -> {
            if (step[0]++ >= 2500) return;
            for (int k = 0; k < 4; k++) {
                ServerPlayer p = players.get(random.nextInt(3));
                switch (random.nextInt(24)) {
                    case 0, 1, 2, 3 -> click(h, p, hearthPos);
                    case 4, 5, 6, 7 -> click(h, p, spots.get(random.nextInt(5)));
                    case 8 -> p.drop(random.nextBoolean());
                    case 9 -> p.getInventory().setSelectedItem(ItemStack.EMPTY);
                    case 10 -> {
                        ItemStack moved = p.getMainHandItem().copyAndClear();
                        p.getInventory().setItem(random.nextInt(36), moved);
                    }
                    case 11 -> p.getInventory().setItem(random.nextInt(36), p.getMainHandItem().copy());
                    case 12 -> players.get(random.nextInt(3)).getInventory().setSelectedItem(p.getMainHandItem().copy());
                    case 13 -> move(h, p, random.nextInt(160) - 80, random.nextInt(60) - 30);
                    case 14 -> move(h, p, random.nextInt(24) - 12, random.nextInt(24) - 12);
                    case 15 -> hearthEntity(level, hearthPos).ifPresent(e -> e.addFuel(new ItemStack(Items.COAL_BLOCK)));
                    case 16 -> {
                        if (random.nextInt(4) == 0) hearthEntity(level, hearthPos).ifPresent(e -> e.setFuel(random.nextInt(12)));
                    }
                    case 17 -> {
                        if (vigil[0] != null && random.nextInt(10) == 0) vigil[0].jumpTo(level, VigilPhase.values()[random.nextInt(VigilPhase.values().length)]);
                    }
                    case 18 -> {
                        if (random.nextInt(15) == 0) level.setBlockAndUpdate(spots.get(random.nextInt(5)), Blocks.AIR.defaultBlockState());
                    }
                    case 19 -> {
                        BlockPos spot = spots.get(random.nextInt(5));
                        if (level.getBlockState(spot).isAir()) level.setBlockAndUpdate(spot, ModContent.VIGIL_BRAZIER.get().defaultBlockState());
                    }
                    case 20 -> {
                        if (random.nextInt(60) == 0) level.setBlockAndUpdate(hearthPos, Blocks.AIR.defaultBlockState());
                    }
                    case 21 -> {
                        if (level.getBlockState(hearthPos).isAir()) level.setBlockAndUpdate(hearthPos, ModContent.SOLSTICE_HEARTH.get().defaultBlockState());
                    }
                    case 22 -> level.explode(null, hearthPos.getX() + random.nextInt(20) - 10, hearthPos.getY() + 1, hearthPos.getZ() + random.nextInt(20) - 10, 3, Level.ExplosionInteraction.NONE);
                    case 23 -> {
                        if (vigil[0] != null) for (VigilCreature c : List.copyOf(vigil[0].creatures())) {
                            if (random.nextInt(3) == 0) c.asMob().hurtServer(level, level.damageSources().playerAttack(p), random.nextInt(20));
                        }
                    }
                    default -> {}
                }
            }
            if (vigil[0] == null || vigil[0].isFinished()) {
                if (random.nextInt(20) == 0) {
                    vigil[0] = VigilStarter.start(level, hearthPos, players.get(0).getUUID());
                    if (vigil[0] != null) {
                        started[0]++;
                        vigil[0].jumpTo(level, VigilPhase.values()[random.nextInt(4)]);
                    }
                }
                return;
            }
            Vigil v = vigil[0];
            h.assertTrue(v.creatures().size() <= Balance.MAX_CREATURES, "demasiadas criaturas");
            h.assertTrue(v.braziers().size() <= 4, "demasiados braseros");
            for (LinkedBrazier b : v.braziers()) h.assertTrue(b.heat() >= 0 && b.heat() <= 100, "calor " + b.heat());
            hearthEntity(level, hearthPos).ifPresent(e -> h.assertTrue(e.fuel() >= 0 && e.fuel() <= 200, "combustible " + e.fuel()));
            h.assertTrue(v.pendingReward() >= 0 && v.pendingReward() <= 1, "recompensa");
            for (ServerPlayer p : players) {
                Embers.tickPlayer(p);
                int embers = 0;
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Embers.isEmber(p.getInventory().getItem(i))) embers++;
                h.assertTrue(embers <= 1, "un jugador lleva " + embers + " Brasas");
            }
        });
        after(h, 2520, () -> {
            h.assertTrue(started[0] >= 2, "solo empezaron " + started[0]);
            if (vigil[0] != null && !vigil[0].isFinished()) vigil[0].cancel(level);
            TASKS.get(h).clear();
            after(h, 50, () -> {
                h.assertTrue(creaturesAround(h).isEmpty(), "quedan criaturas");
                for (BlockPos spot : spots) {
                    BlockState state = level.getBlockState(spot);
                    h.assertFalse(state.getValueOrElse(VigilBrazierBlock.LINKED, false), "queda un brasero vinculado");
                }
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(hearthPos).inflate(90), e -> Embers.isEmber(e.getItem())).isEmpty(), "hay Brasas en el suelo");
                System.out.println("[MEDIDA] caos " + seed + ": " + started[0] + " Vigils empezadas");
                players.forEach(p -> leave(h, p));
                h.succeed();
            });
        });
    }

    private static java.util.Optional<SolsticeHearthBlockEntity> hearthEntity(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity e ? java.util.Optional.of(e) : java.util.Optional.empty();
    }

    private ExtremeTests() {}
}
