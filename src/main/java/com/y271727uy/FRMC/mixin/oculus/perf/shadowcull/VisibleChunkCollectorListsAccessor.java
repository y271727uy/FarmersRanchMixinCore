package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = VisibleChunkCollector.class, remap = false)
public interface VisibleChunkCollectorListsAccessor {
    @Accessor("sortedRenderLists")
    ObjectArrayList<ChunkRenderList> frmc$getSortedRenderLists();
}
