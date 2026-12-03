package com.y271727uy.FRMC.integration.minecraft;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

public interface FarmlandWaterCache {
    Long2LongOpenHashMap frmc$farmlandWaterSources(boolean create);
}
