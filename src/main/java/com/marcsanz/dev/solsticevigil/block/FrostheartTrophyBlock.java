package com.marcsanz.dev.solsticevigil.block;

import com.marcsanz.dev.solsticevigil.item.TrophyItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Trofeo colocado: nieva un poco a su alrededor y al tocarlo enseña las hojas de estadísticas. */
public class FrostheartTrophyBlock extends Block {
    private static final VoxelShape SHAPE = Block.column(14.0, 0.0, 15.0);

    public FrostheartTrophyBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() && takeBack(level, pos, player)) {
            return InteractionResult.SUCCESS;
        }
        return TrophyItem.open(player);
    }

    /** En modo aventura no se puede romper: se recoge agachado y con la mano vacía. */
    private static boolean takeBack(Level level, BlockPos pos, Player player) {
        if (player.mayBuild() || player.isSpectator() || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        if (!level.isClientSide()) {
            net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(level.getBlockState(pos).getBlock());
            level.removeBlock(pos, false);
            player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        return true;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        level.addParticle(ParticleTypes.SNOWFLAKE, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 4, pos.getY() + 1 + random.nextDouble() * 2.5,
            pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 4, 0, -0.03, 0);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
