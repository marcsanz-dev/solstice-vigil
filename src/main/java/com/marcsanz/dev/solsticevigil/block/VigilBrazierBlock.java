package com.marcsanz.dev.solsticevigil.block;

import net.minecraft.world.item.BlockItem;
import net.minecraft.network.chat.Component;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;
import org.jspecify.annotations.Nullable;

/** El calor exacto lo guarda la Vigil; el bloque solo muestra su nivel. */
public class VigilBrazierBlock extends Block {
    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 0, 4);
    /** Verdadero mientras pertenece a una Vigil. */
    public static final BooleanProperty LINKED = BooleanProperty.create("linked");
    /** Cubierto de hielo por un Cargahielo. */
    public static final BooleanProperty SEALED = BooleanProperty.create("sealed");
    /** Con hielo se puede golpear todo el bloque de hielo, que sobresale por arriba. */
    private static final VoxelShape ICE_SHAPE = Block.column(16.0, 0.0, 23.0);
    private static final VoxelShape SHAPE = Block.column(12.0, 0.0, 14.0);
    private static final int[] LIGHT = {0, 6, 10, 13, 15};

    public VigilBrazierBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HEAT, 0).setValue(LINKED, false).setValue(SEALED, false));
    }

    public static int light(int level) {
        return LIGHT[level];
    }

    public static int levelFor(double heat) {
        return heat <= 0 ? 0 : Math.clamp(Mth.ceil(heat / 25), 1, 4);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (Embers.isEmber(stack)) {
            if (hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
                Embers.giveToBrazier(serverLevel, pos, serverPlayer, stack);
            }
            return InteractionResult.SUCCESS;
        }
        if (state.getValue(LINKED) && hand == InteractionHand.MAIN_HAND && (state.getValue(SEALED) || !(stack.getItem() instanceof BlockItem))) {
            explain(level, pos, state, player);
            return InteractionResult.SUCCESS;
        }
        boolean igniter = stack.is(ModContent.IGNITERS);
        boolean shovel = stack.canPerformAction(ItemAbilities.SHOVEL_DOUSE);
        if (!igniter && !shovel) {
            return InteractionResult.PASS;
        }
        if (state.getValue(LINKED)) {
            return InteractionResult.CONSUME;
        }
        boolean lit = state.getValue(HEAT) > 0;
        if (igniter == lit) {
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide()) {
            level.setBlockAndUpdate(pos, state.setValue(HEAT, igniter ? 4 : 0));
            level.playSound(null, pos, igniter ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1.0F);
            if (stack.isDamageableItem()) {
                stack.hurtAndBreak(1, player, hand.asEquipmentSlot());
            } else {
                stack.consume(1, player);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Durante la Vigil, cualquier clic sin Brasa dice cómo está y cómo se reaviva. */
    private static void explain(Level level, BlockPos pos, BlockState state, Player player) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Vigil vigil = VigilManager.get(serverLevel).withBrazier(pos);
        if (vigil == null) {
            VigilManager.releaseIfOrphan(level, pos, state);
            return;
        }
        LinkedBrazier brazier = vigil.brazierAt(pos);
        if (brazier != null && brazier.isSealed()) {
            vigil.chip(serverLevel, brazier, serverPlayer, serverPlayer.getMainHandItem());
            return;
        }
        if (brazier != null && !vigil.phase().isEnding()) {
            serverPlayer.sendOverlayMessage(brazier.isLit()
                ? Component.translatable("message.solsticevigil.brazier.lit", Mth.ceil(brazier.heat()))
                : Component.translatable("message.solsticevigil.brazier.out"));
        }
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return state.getValue(LINKED) ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return state.getValue(LINKED) ? 3_600_000F : super.getExplosionResistance(state, level, pos, explosion);
    }

    /** Ni el Wither ni el dragón pueden llevárselo durante una Vigil. */
    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !state.getValue(LINKED) && super.canEntityDestroy(state, level, pos, entity);
    }

    @Override
    public @Nullable PushReaction getPistonPushReaction(BlockState state) {
        return state.getValue(LINKED) ? PushReaction.IMMOVEABLE : null;
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        VigilManager.releaseIfOrphan(level, pos, state);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int heat = state.getValue(HEAT);
        if (state.getValue(SEALED)) {
            level.addParticle(ParticleTypes.SNOWFLAKE, pos.getX() + random.nextDouble(), pos.getY() + 1.1, pos.getZ() + random.nextDouble(), 0, 0, 0);
        }
        if (heat == 0) {
            return;
        }
        double x = pos.getX() + 0.5, y = pos.getY() + 0.95, z = pos.getZ() + 0.5;
        if (random.nextInt(14) == 0) {
            level.playLocalSound(x, y, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.3F + heat * 0.1F, 0.8F + random.nextFloat() * 0.4F, false);
        }
        if (random.nextInt(5) < heat) {
            level.addParticle(heat == 1 ? ParticleTypes.SMOKE : ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.4,
                y + random.nextDouble() * 0.1 * heat, z + (random.nextDouble() - 0.5) * 0.4, 0, 0.02, 0);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(SEALED) ? ICE_SHAPE : SHAPE;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEAT, LINKED, SEALED);
    }
}
