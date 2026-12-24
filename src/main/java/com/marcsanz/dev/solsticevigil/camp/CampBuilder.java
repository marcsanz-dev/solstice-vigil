package com.marcsanz.dev.solsticevigil.camp;

import com.marcsanz.dev.solsticevigil.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Levanta el campamento: claro llano, bosque en cuesta alrededor y un cerco invisible entre los árboles. */
final class CampBuilder {
    static final BlockPos SPAWN = Camp.HEARTH.offset(0, 0, 8);
    private static final int RADIUS = 80;
    private static final double CLEARING = 25;
    private static final double FENCE = 44;
    private static final int BRAZIER_DISTANCE = 11;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final ServerLevel level;
    private final RandomSource random = RandomSource.create(1221);

    private CampBuilder(ServerLevel level) {
        this.level = level;
    }

    /** Devuelve el punto de aparición. */
    static BlockPos build(ServerLevel level) {
        int chunks = (RADIUS >> 4) + 2;
        for (int x = -chunks; x <= chunks; x++) {
            for (int z = -chunks; z <= chunks; z++) level.getChunk(x, z);
        }
        CampBuilder builder = new CampBuilder(level);
        builder.ground();
        builder.forest();
        builder.paths();
        builder.fireplace();
        builder.tent();
        builder.woodpile();
        builder.supplies();
        builder.snowman();
        builder.scatter();
        builder.snow();
        builder.fence();
        return SPAWN;
    }

    // ---- Terreno ----

    /** Ondulación suave y siempre igual, entre -1 y 1. */
    private static double wave(double x, double z) {
        return (Math.sin(x * 0.11 + z * 0.05) + Math.sin(z * 0.13 - x * 0.04 + 1.7) + Math.sin((x + z) * 0.21 + 0.6) * 0.5) / 2.5;
    }

    private static double clearingEdge(int x, int z) {
        double angle = Math.atan2(z, x);
        return CLEARING + 1.6 * Math.sin(angle * 3 + 0.8) + 1.2 * Math.sin(angle * 7);
    }

    /** Altura del suelo sobre el claro. Sube hacia fuera, así el horizonte siempre es bosque. */
    private static int rise(int x, int z) {
        double t = Math.clamp((Math.hypot(x, z) - 27) / 34, 0, 1);
        return (int) Math.round(t * t * (3 - 2 * t) * (11 + 4 * wave(x, z)));
    }

    private static BlockPos at(int x, int y, int z) {
        return Camp.HEARTH.offset(x, y, z);
    }

    private void set(int x, int y, int z, BlockState state) {
        level.setBlock(at(x, y, z), state, FLAGS);
    }

    private void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    private void ground() {
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                int top = rise(x, z);
                if (top == 0) continue;
                for (int y = -1; y < top - 1; y++) set(x, y, z, Blocks.DIRT);
                set(x, top - 1, z, Blocks.GRASS_BLOCK);
            }
        }
    }

    private void forest() {
        List<int[]> trees = new ArrayList<>();
        for (int tries = 0; tries < 9_000; tries++) {
            int x = random.nextInt(RADIUS * 2 - 7) - RADIUS + 4, z = random.nextInt(RADIUS * 2 - 7) - RADIUS + 4;
            double distance = Math.hypot(x, z);
            if (distance < clearingEdge(x, z) + 2 || distance > RADIUS - 3) continue;
            double spacing = distance < 40 ? 4.2 : 4.8;
            if (trees.stream().anyMatch(t -> Math.hypot(t[0] - x, t[1] - z) < spacing)) continue;
            trees.add(new int[]{x, z});
        }
        for (int[] tree : trees) {
            double distance = Math.hypot(tree[0], tree[1]);
            float roll = random.nextFloat();
            place(distance > 36 && roll < 0.07F ? TreeFeatures.MEGA_SPRUCE : distance > 30 && roll < 0.2F ? TreeFeatures.PINE : TreeFeatures.SPRUCE, tree[0], tree[1]);
        }
        for (int i = 0; i < 900; i++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = CLEARING - 1 + random.nextDouble() * 30;
            int x = (int) (Math.cos(angle) * distance), z = (int) (Math.sin(angle) * distance), y = rise(x, z);
            if (!level.getBlockState(at(x, y, z)).isAir() || !level.getBlockState(at(x, y - 1, z)).is(Blocks.GRASS_BLOCK)) continue;
            if (random.nextInt(4) == 0 && level.getBlockState(at(x, y + 1, z)).isAir()) {
                set(x, y, z, Blocks.LARGE_FERN);
                set(x, y + 1, z, Blocks.LARGE_FERN.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
            } else {
                set(x, y, z, Blocks.FERN);
            }
        }
    }

    private void place(ResourceKey<Feature> feature, int x, int z) {
        level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(feature).value()
            .place(level, level.getChunkSource().getGenerator(), random, at(x, rise(x, z), z));
    }

    /** Suelo pisado: un círculo alrededor del fuego y un camino a cada brasero. */
    private static boolean isTrodden(int x, int z) {
        double distance = Math.hypot(x, z) + wave(x * 9, z * 9) * 0.8;
        double track = 1.5 + wave(x * 7, z * 7) * 0.6;
        return distance < 7.4 || distance < BRAZIER_DISTANCE + 1.5 && Math.min(Math.abs(x), Math.abs(z)) < track;
    }

    private void paths() {
        Block[] worn = {Blocks.COARSE_DIRT, Blocks.COARSE_DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.PODZOL};
        for (int x = -14; x <= 14; x++) {
            for (int z = -14; z <= 14; z++) {
                if (isTrodden(x, z)) set(x, -1, z, worn[random.nextInt(worn.length)]);
            }
        }
    }

    // ---- Campamento ----

    private void fireplace() {
        Block[] stones = {Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE};
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) + Math.abs(z) <= 3) set(x, -1, z, stones[random.nextInt(stones.length)]);
            }
        }
        level.setBlockAndUpdate(Camp.HEARTH, ModContent.SOLSTICE_HEARTH.get().defaultBlockState());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int x = side.getStepX() * BRAZIER_DISTANCE, z = side.getStepZ() * BRAZIER_DISTANCE;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 || dz == 0 || random.nextInt(3) > 0) set(x + dx, -1, z + dz, stones[random.nextInt(stones.length)]);
                }
            }
            level.setBlockAndUpdate(at(x, 0, z), ModContent.VIGIL_BRAZIER.get().defaultBlockState());
        }
        // Cuatro sofás en molinillo: cada uno mira al fuego y los caminos quedan libres.
        sofa(5, -4, Direction.EAST, Direction.SOUTH, DyeColor.RED, DyeColor.WHITE);
        sofa(4, 5, Direction.SOUTH, Direction.WEST, DyeColor.WHITE, DyeColor.RED);
        sofa(-5, 4, Direction.WEST, Direction.NORTH, DyeColor.RED, DyeColor.WHITE);
        sofa(-4, -5, Direction.NORTH, Direction.EAST, DyeColor.WHITE, DyeColor.RED);
        // Mesitas entre los sofás
        for (int[] corner : new int[][]{{5, 5}, {-5, 5}, {-5, -5}, {5, -5}}) {
            set(corner[0], 0, corner[1], Blocks.STRIPPED_SPRUCE_LOG);
            set(corner[0], 1, corner[1], Blocks.LANTERN);
        }
    }

    /** Dos plazas: escaleras de respaldo, carteles de reposabrazos y un cojín en cada asiento. */
    private void sofa(int x, int z, Direction back, Direction along, DyeColor... cushions) {
        BlockState seat = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back);
        BlockState arm = Blocks.SPRUCE_WALL_SIGN.defaultBlockState();
        for (int i = 0; i < cushions.length; i++) {
            int sx = x + along.getStepX() * i, sz = z + along.getStepZ() * i;
            set(sx, 0, sz, seat);
            Cushion cushion = EntityTypes.CUSHION.create(level, EntitySpawnReason.STRUCTURE);
            if (cushion != null) {
                BlockPos pos = at(sx, 0, sz);
                cushion.setColor(cushions[i]);
                // Centrado en el asiento y girado hacia el respaldo, como los colocó el autor en el juego.
                cushion.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, back.toYRot(), 0);
                level.addFreshEntity(cushion);
            }
        }
        set(x - along.getStepX(), 0, z - along.getStepZ(), arm.setValue(WallSignBlock.FACING, along.getOpposite()));
        set(x + along.getStepX() * cushions.length, 0, z + along.getStepZ() * cushions.length, arm.setValue(WallSignBlock.FACING, along));
    }

    /** Tienda de lona al suroeste, abierta hacia el fuego. */
    private void tent() {
        int cx = -14, front = 10, back = 15;
        Block canvas = Blocks.WOOL.pick(DyeColor.WHITE), trim = Blocks.WOOL.pick(DyeColor.RED);
        int[] heights = {3, 3, 2, 1};
        for (int z = front; z <= back; z++) {
            Block cloth = z == front || z == back ? trim : canvas;
            for (int dx = -3; dx <= 3; dx++) {
                int side = Math.abs(dx);
                set(cx + dx, -1, z, side == 3 ? Blocks.DIRT : Blocks.SPRUCE_PLANKS);
                set(cx + dx, heights[side], z, cloth);
                if (side == 3) set(cx + dx, 0, z, cloth);
                if (z == back) {
                    for (int y = 0; y < heights[side]; y++) set(cx + dx, y, z, canvas);
                }
            }
        }
        for (int dx : new int[]{-2, 2}) {
            BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
            set(cx + dx, 0, back - 2, bed.setValue(BedBlock.PART, BedPart.FOOT));
            set(cx + dx, 0, back - 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
        }
        set(cx, 0, back - 1, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        set(cx, 2, back - 3, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int z = front + 1; z < back - 1; z++) set(cx, 0, z, Blocks.CARPET.pick(DyeColor.BROWN));
    }

    private void woodpile() {
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (int row = 0; row < 3; row++) {
            for (int z = 0; z < 4 - row; z++) {
                for (int x = 0; x < 3; x++) set(13 + x, row, -15 + z, log);
            }
        }
        set(12, 0, -10, Blocks.STRIPPED_SPRUCE_LOG);
        set(14, 0, -9, Blocks.SPRUCE_LOG);
        lanternPost(10, -13);
        // Tronco caído para dar vida al borde
        for (int i = 0; i < 6; i++) set(17, 0, 3 + i, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
    }

    private void supplies() {
        set(-13, 0, -13, Blocks.CRAFTING_TABLE);
        set(-14, 0, -12, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        set(-14, 0, -13, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.EAST));
        set(-14, 1, -13, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        set(-12, 0, -14, Blocks.HAY_BLOCK);
        set(-11, 0, -14, Blocks.HAY_BLOCK);
        set(-12, 1, -14, Blocks.HAY_BLOCK);
        lanternPost(-9, -13);
    }

    private void lanternPost(int x, int z) {
        for (int y = 0; y < 3; y++) set(x, y, z, Blocks.SPRUCE_FENCE);
        int towards = -Integer.signum(x);
        set(x, 2, z, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(towards > 0 ? FenceBlock.EAST : FenceBlock.WEST, true));
        set(x + towards, 2, z, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(towards > 0 ? FenceBlock.WEST : FenceBlock.EAST, true));
        set(x + towards, 1, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void snowman() {
        set(12, 0, 12, Blocks.SNOW_BLOCK);
        set(12, 1, 12, Blocks.SNOW_BLOCK);
        set(12, 2, 12, Blocks.PUMPKIN);
    }

    /** Rocas y tocones cerca del borde, fuera de los caminos. */
    private void scatter() {
        int[][] rocks = {{20, -8}, {-20, 6}, {7, 21}, {-8, -21}, {21, 13}, {-19, -9}};
        for (int[] rock : rocks) {
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        if (Math.abs(x) + y + Math.abs(z) <= 1 + random.nextInt(2)) {
                            set(rock[0] + x, y, rock[1] + z, random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : random.nextBoolean() ? Blocks.ANDESITE : Blocks.STONE);
                        }
                    }
                }
            }
        }
        for (int[] stump : new int[][]{{-21, -3}, {16, 18}, {3, -20}, {-6, 20}}) set(stump[0], 0, stump[1], Blocks.SPRUCE_LOG);
    }

    // ---- Remates ----

    private void snow() {
        BlockState layer = Blocks.SNOW.defaultBlockState();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                BlockPos ground = at(x, rise(x, z), z);
                boolean indoors = Math.abs(x + 14) < 3 && z >= 10 && z <= 15;
                if (!indoors && !isTrodden(x, z) && level.getBlockState(ground).isAir() && layer.canSurvive(level, ground)) {
                    boolean drift = Math.hypot(x, z) > 18 && wave(x * 2.3, z * 2.3) > 0.45;
                    level.setBlock(ground, drift ? layer.setValue(SnowLayerBlock.LAYERS, 2) : layer, FLAGS);
                    BlockState below = level.getBlockState(ground.below());
                    if (below.hasProperty(SnowyBlock.SNOWY)) level.setBlock(ground.below(), below.setValue(SnowyBlock.SNOWY, true), FLAGS);
                }
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, ground);
                if (top.getY() > ground.getY() && level.getBlockState(top).isAir() && layer.canSurvive(level, top)) {
                    level.setBlock(top, layer, FLAGS);
                }
            }
        }
    }

    /** Cerco invisible dentro del bosque: el mundo es solo este claro. */
    private void fence() {
        for (int x = -50; x <= 50; x++) {
            for (int z = -50; z <= 50; z++) {
                double distance = Math.hypot(x, z);
                if (distance < FENCE || distance >= FENCE + 1.5) continue;
                for (int y = rise(x, z); y < rise(x, z) + 40; y++) {
                    BlockState state = level.getBlockState(at(x, y, z));
                    // También en lugar de helechos: por uno alto se podría pasar.
                    if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) set(x, y, z, Blocks.BARRIER);
                }
            }
        }
    }
}
