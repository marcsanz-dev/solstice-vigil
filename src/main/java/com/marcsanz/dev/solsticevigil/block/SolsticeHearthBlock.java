package com.marcsanz.dev.solsticevigil.block;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.vigil.Embers;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class SolsticeHearthBlock extends BaseEntityBlock implements WorldlyContainerHolder {
    public static final EnumProperty<HearthFire> FIRE = EnumProperty.create("fire", HearthFire.class);
    /** Verdadero mientras hay una Vigil: el bloque no se puede romper. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final VoxelShape SHAPE = Block.column(16.0, 0.0, 10.0);

    public SolsticeHearthBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FIRE, HearthFire.OFF).setValue(ACTIVE, false));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (stack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        boolean fuel = SolsticeHearthBlockEntity.fuelValue(stack) > 0;
        // Con bloques en la mano se construye; con la Brasa ya cogida no hay nada que hacer aquí.
        if (!fuel && (stack.getItem() instanceof BlockItem || Embers.isEmber(stack))) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
            || !(level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity hearth)) {
            return InteractionResult.SUCCESS;
        }
        VigilManager.releaseIfOrphan(level, pos, state);
        if (fuel) {
            if (hearth.canAccept(stack) && hearth.coalWait() > 0) {
                serverPlayer.sendOverlayMessage(Component.translatable("message.solsticevigil.hearth.wait", (hearth.coalWait() + 19) / 20));
                return InteractionResult.SUCCESS;
            }
            int value = SolsticeHearthBlockEntity.fuelValue(stack);
            if (hearth.addFuel(stack)) {
                int wait = hearth.startCoalWait(value);
                for (ServerPlayer near : serverLevel.players()) {
                    // La cortina del propio juego sobre el carbón de la barra. No impide usarlo: eso lo decide el Hogar.
                    if (pos.closerToCenterThan(near.position(), Balance.PRESENT_RADIUS)) near.getCooldowns().addCooldown(stack, wait);
                }
                stack.consume(1, player);
                feedEffects(serverLevel, pos);
                serverPlayer.sendOverlayMessage(Component.translatable("message.solsticevigil.hearth.fuel", hearth.displayFuel(), (int) Balance.MAX_FUEL));
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable("message.solsticevigil.hearth.full"));
            }
        } else {
            use(serverLevel, pos, serverPlayer, hearth);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer
            && level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity hearth) {
            VigilManager.releaseIfOrphan(level, pos, state);
            use(serverLevel, pos, serverPlayer, hearth);
        }
        return InteractionResult.SUCCESS;
    }

    /** Sin Vigil abre la guía para empezar; con ella, da una Brasa o, agachado, la abandona. */
    private static void use(ServerLevel level, BlockPos pos, ServerPlayer player, SolsticeHearthBlockEntity hearth) {
        Vigil vigil = VigilManager.get(level).atHearth(pos);
        if (vigil == null) {
            VigilStarter.openMenu(level, pos, player);
        } else if (player.isShiftKeyDown()) {
            vigil.holdAbandon(level, player);
        } else {
            Embers.take(level, vigil, hearth, player);
        }
    }

    private static void feedEffects(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.4F, 1.4F);
        level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return state.getValue(ACTIVE) ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    /** Ni el Wither ni el dragón pueden llevárselo durante una Vigil. */
    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !state.getValue(ACTIVE) && super.canEntityDestroy(state, level, pos, entity);
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        VigilManager.releaseIfOrphan(level, pos, state);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(FIRE) == HearthFire.VICTORIOUS && !state.getValue(ACTIVE)) {
            level.setBlockAndUpdate(pos, state.setValue(FIRE, HearthFire.OFF));
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        HearthFire fire = state.getValue(FIRE);
        if (fire == HearthFire.OFF) {
            return;
        }
        double x = pos.getX() + 0.5, y = pos.getY() + 0.75, z = pos.getZ() + 0.5;
        if (random.nextInt(8) == 0) {
            level.playLocalSound(x, y, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 0.6F + random.nextFloat() * 0.5F, false);
        }
        if (fire == HearthFire.DYING) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0, 0.03, 0);
            return;
        }
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.6, y + random.nextDouble() * 0.4,
                z + (random.nextDouble() - 0.5) * 0.6, 0, 0.03, 0);
        }
        level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, y + 0.6, z, 0, 0.07, 0);
        if (fire == HearthFire.VICTORIOUS) {
            level.addParticle(ParticleTypes.END_ROD, x + (random.nextDouble() - 0.5), y + 0.5, z + (random.nextDouble() - 0.5), 0, 0.12, 0);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity hearth ? hearth.comparatorSignal() : 0;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FIRE, ACTIVE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SolsticeHearthBlockEntity(pos, state);
    }

    // Tolvas: entra combustible, nunca sale nada, y se cierra durante la Vigil.
    @Override
    public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        return new FuelInput(level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity hearth && !state.getValue(ACTIVE) ? hearth : null);
    }

    private static final class FuelInput extends SimpleContainer implements WorldlyContainer {
        private final @Nullable SolsticeHearthBlockEntity hearth;

        FuelInput(@Nullable SolsticeHearthBlockEntity hearth) {
            super(1);
            this.hearth = hearth;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public int[] getSlotsForFace(Direction direction) {
            return hearth == null ? new int[0] : new int[]{0};
        }

        @Override
        public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction direction) {
            return hearth != null && hearth.canAccept(stack);
        }

        @Override
        public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
            return false;
        }

        @Override
        public void setChanged() {
            ItemStack stack = getItem(0);
            if (!stack.isEmpty() && hearth != null && hearth.addFuel(stack)) {
                removeItemNoUpdate(0);
            }
        }
    }
}
