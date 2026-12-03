package com.y271727uy.FRMC.integration.minecraft;

import com.y271727uy.FRMC.FRMCMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.FarmlandWaterManager;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(FRMCMod.MODID)
@PrefixGameTestTemplate(false)
public final class FarmlandWaterGameTest {
    private FarmlandWaterGameTest() {}

    @GameTest(template = "empty")
    public static void farmlandRechecksCachedWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos soil = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos firstWater = soil.east();
        BlockPos secondWater = soil.west();
        RandomSource random = RandomSource.create(0L);

        level.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(firstWater, Blocks.WATER.defaultBlockState());
        level.getBlockState(soil).randomTick(level, soil, random);

        FarmlandWaterCache cache = (FarmlandWaterCache) level.getChunkAt(soil);
        helper.assertTrue(cache.frmc$farmlandWaterSources(false) != null
                && cache.frmc$farmlandWaterSources(false).get(soil.asLong()) == firstWater.asLong(),
            "The search should remember the first water position");
        helper.assertTrue(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 7, "Water should hydrate the soil");

        level.setBlockAndUpdate(secondWater, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true));
        level.getBlockState(soil).randomTick(level, soil, random);
        helper.assertTrue(cache.frmc$farmlandWaterSources(false).get(soil.asLong()) == firstWater.asLong(),
            "A valid cached source should take priority over a new source earlier in the scan");

        level.setBlockAndUpdate(firstWater, Blocks.AIR.defaultBlockState());
        level.getBlockState(soil).randomTick(level, soil, random);
        helper.assertTrue(cache.frmc$farmlandWaterSources(false).get(soil.asLong()) == secondWater.asLong(),
            "A removed source should be replaced with the waterlogged slab");

        level.setBlockAndUpdate(secondWater, Blocks.OAK_SLAB.defaultBlockState());
        level.getBlockState(soil).randomTick(level, soil, random);
        helper.assertTrue(!cache.frmc$farmlandWaterSources(false).containsKey(soil.asLong()),
            "Removing water from the slab should clear the cached source");
        helper.assertTrue(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 6, "The soil should start drying");

        var ticket = FarmlandWaterManager.addAABBTicket(level, new AABB(soil));
        try {
            level.getBlockState(soil).randomTick(level, soil, random);
            helper.assertTrue(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 7,
                "A Forge watering ticket should hydrate soil without a physical source");
            helper.assertTrue(!cache.frmc$farmlandWaterSources(false).containsKey(soil.asLong()),
                "A watering ticket should not be cached as a fluid position");
        } finally {
            ticket.invalidate();
        }
        level.getBlockState(soil).randomTick(level, soil, random);
        helper.assertTrue(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 6,
            "Invalidating the watering ticket should let the soil dry");

        level.setBlockAndUpdate(firstWater, Blocks.WATER.defaultBlockState());
        level.getBlockState(soil).randomTick(level, soil, random);
        helper.assertTrue(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 7, "New water should hydrate the soil again");
        helper.succeed();
    }
}
