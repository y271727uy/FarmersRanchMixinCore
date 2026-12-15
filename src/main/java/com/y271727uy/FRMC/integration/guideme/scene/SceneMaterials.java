package com.y271727uy.FRMC.integration.guideme.scene;

import guideme.scene.level.GuidebookLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 统计场景里的方块层与材料。读取的是区块里的真实方块，不受当前层过滤影响。
 */
public final class SceneMaterials {
    public record Entry(ItemStack icon, Component name, int count) {
    }

    private SceneMaterials() {
    }

    /** 场景中出现过方块的所有 Y，从高到低。 */
    public static int[] layers(GuidebookLevel level) {
        TreeSet<Integer> ys = new TreeSet<>(Comparator.reverseOrder());
        level.getFilledBlocks().forEach(pos -> ys.add(pos.getY()));
        int[] result = new int[ys.size()];
        int i = 0;
        for (int y : ys) {
            result[i++] = y;
        }
        return result;
    }

    /** 某一层（或 {@link SceneLevelLayers#ALL}）的材料，按数量从多到少。 */
    public static List<Entry> collect(GuidebookLevel level, int layer) {
        Map<Block, int[]> counts = new LinkedHashMap<>();
        Map<Block, BlockState> samples = new LinkedHashMap<>();
        level.getFilledBlocks().forEach(pos -> {
            if (layer != SceneLevelLayers.ALL && pos.getY() != layer) {
                return;
            }
            BlockState state = realState(level, pos);
            if (state.isAir() || isSecondaryPart(state)) {
                return;
            }
            Block block = state.getBlock();
            counts.computeIfAbsent(block, b -> new int[1])[0]++;
            samples.putIfAbsent(block, state);
        });

        List<Entry> entries = new ArrayList<>(counts.size());
        for (Map.Entry<Block, int[]> e : counts.entrySet()) {
            Block block = e.getKey();
            entries.add(new Entry(iconOf(samples.get(block)), block.getName(), e.getValue()[0]));
        }
        entries.sort(Comparator.comparingInt(Entry::count).reversed()
                .thenComparing(entry -> entry.name().getString()));
        return entries;
    }

    /** 绕过层过滤：直接问区块，GuidebookChunk 没有覆盖 getBlockState。 */
    private static BlockState realState(GuidebookLevel level, BlockPos pos) {
        return level.getChunkAt(pos).getBlockState(pos);
    }

    /** 门、床等两格方块只算一次。 */
    private static boolean isSecondaryPart(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return true;
        }
        return state.hasProperty(BlockStateProperties.BED_PART)
                && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
    }

    private static ItemStack iconOf(BlockState state) {
        var item = state.getBlock().asItem();
        if (item != Items.AIR) {
            return new ItemStack(item);
        }
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            var bucket = fluid.getType().getBucket();
            if (bucket != Items.AIR) {
                return new ItemStack(bucket);
            }
        }
        return ItemStack.EMPTY;
    }
}
