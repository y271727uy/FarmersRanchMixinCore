package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.embeddium.perf.IrisShadowStateBridge;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowFrustumClassifier;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskAccess;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowRegionMaskVersion;
import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegionManager;
import me.jellysquid.mods.sodium.client.render.viewport.CameraTransform;
import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import org.embeddedt.embeddium.api.render.chunk.RenderSectionDistanceFilter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(value = RenderSectionManager.class, priority = 1100, remap = false)
public abstract class RenderSectionManagerShadowCullMixin {
    @Unique
    private static final float FRMC_SECTION_PAD = 1.125f;

    @Unique
    private static final long[] FRMC_OCTANT_MASKS = {
        0x0000333300003333L,
        0x0000CCCC0000CCCCL,
        0x3333000033330000L,
        0xCCCC0000CCCC0000L
    };

    @Shadow
    @Final
    private RenderRegionManager regions;

    @Unique
    private final ShadowFrustumClassifier frmc$shadowFrustum = new ShadowFrustumClassifier();

    @Unique
    private boolean frmc$preserveRebuildListsThisCall;

    @Unique
    private static RenderSectionDistanceFilter frmc$cachedDistanceFilter;

    @Unique
    private final ShadowFrustumClassifier.Snapshot frmc$cachedShadowFrustum = new ShadowFrustumClassifier.Snapshot();
    @Unique
    private boolean frmc$shadowCacheValid;
    @Unique
    private int frmc$cachedCamIntX;
    @Unique
    private int frmc$cachedCamIntY;
    @Unique
    private int frmc$cachedCamIntZ;
    @Unique
    private int frmc$cachedCamFracXBits;
    @Unique
    private int frmc$cachedCamFracYBits;
    @Unique
    private int frmc$cachedCamFracZBits;
    @Unique
    private int frmc$cachedSearchDistBits;
    @Unique
    private RenderSectionDistanceFilter frmc$cachedDistFilterRef;
    @Unique
    private int frmc$cachedRegionCount;
    @Unique
    private long frmc$cachedMaskVersion;
    @Unique
    private final IdentityHashMap<RenderRegion, ChunkRenderList> frmc$shadowListPool = new IdentityHashMap<>();
    @Unique
    private final ObjectArrayList<ChunkRenderList> frmc$cachedShadowRenderLists = new ObjectArrayList<>();

    @Inject(method = "checkTranslucencyChange()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void frmc$skipShadowTranslucencyCheck(CallbackInfo ci) {
        if (EmbeddiumPortConfig.shadowPassFastCulling() && IrisShadowStateBridge.isShadowPassActive()) {
            ci.cancel();
        }
    }

    @WrapWithCondition(
        method = "createTerrainRenderList(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;IZ)V",
        at = @At(
            value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/occlusion/OcclusionCuller;findVisible(Lme/jellysquid/mods/sodium/client/render/chunk/occlusion/OcclusionCuller$Visitor;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;FZI)V"
        ),
        require = 0
    )
    private boolean frmc$fastShadowRegionCull(
        OcclusionCuller culler,
        OcclusionCuller.Visitor visitor,
        Viewport viewport,
        float searchDistance,
        boolean useOcclusionCulling,
        int frame
    ) {
        this.frmc$preserveRebuildListsThisCall = false;
        if (useOcclusionCulling
            || !EmbeddiumPortConfig.shadowPassFastCulling()
            || !IrisShadowStateBridge.isShadowPassActive()) {
            return true;
        }
        this.frmc$findVisibleShadowRegions(visitor, viewport, searchDistance, frame);
        return false;
    }

    @WrapWithCondition(
        method = "createTerrainRenderList(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/render/viewport/Viewport;IZ)V",
        at = @At(
            value = "FIELD",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;rebuildLists:Ljava/util/Map;",
            opcode = Opcodes.PUTFIELD
        ),
        require = 0
    )
    private boolean frmc$guardShadowRebuildListsWrite(RenderSectionManager instance, Map<?, ?> value) {
        boolean preserve = this.frmc$preserveRebuildListsThisCall;
        this.frmc$preserveRebuildListsThisCall = false;
        return !preserve;
    }

    @Unique
    private void frmc$findVisibleShadowRegions(
        OcclusionCuller.Visitor visitor,
        Viewport viewport,
        float searchDistance,
        int frame
    ) {
        this.frmc$preserveRebuildListsThisCall = true;

        ShadowFrustumClassifier classifier = this.frmc$shadowFrustum;
        classifier.prepare(((ViewportFrustumAccessor) (Object) viewport).frmc$getFrustum());
        if (classifier.isCullEverything()) {
            return;
        }

        RenderSectionDistanceFilter distanceFilter = frmc$getDistanceFilter();
        boolean isDefaultDistFilter = (distanceFilter == RenderSectionDistanceFilter.DEFAULT);
        float searchDistSq = searchDistance * searchDistance;
        ObjectArrayList<ChunkRenderList> sortedRenderLists = visitor instanceof VisibleChunkCollectorListsAccessor lists
            ? lists.frmc$getSortedRenderLists()
            : null;

        Long2ReferenceOpenHashMap<RenderRegion> regionMap = ((RenderRegionManagerAccessor) this.regions).frmc$getRegions();
        CameraTransform transform = viewport.getTransform();
        float fracX = transform.fracX;
        float fracY = transform.fracY;
        float fracZ = transform.fracZ;
        float regionBoundDist = searchDistance + 16.0f;

        boolean canCache = sortedRenderLists != null && classifier.canCacheExactKey();
        int fracXBits = Float.floatToRawIntBits(fracX);
        int fracYBits = Float.floatToRawIntBits(fracY);
        int fracZBits = Float.floatToRawIntBits(fracZ);
        int searchDistBits = Float.floatToRawIntBits(searchDistance);
        int regionCount = regionMap.size();
        long maskVersion = ShadowRegionMaskVersion.get();

        if (canCache
            && this.frmc$shadowCacheValid
            && this.frmc$cachedCamIntX == transform.intX
            && this.frmc$cachedCamIntY == transform.intY
            && this.frmc$cachedCamIntZ == transform.intZ
            && this.frmc$cachedCamFracXBits == fracXBits
            && this.frmc$cachedCamFracYBits == fracYBits
            && this.frmc$cachedCamFracZBits == fracZBits
            && this.frmc$cachedSearchDistBits == searchDistBits
            && this.frmc$cachedDistFilterRef == distanceFilter
            && this.frmc$cachedRegionCount == regionCount
            && this.frmc$cachedMaskVersion == maskVersion
            && classifier.matchesSnapshot(this.frmc$cachedShadowFrustum)) {
            sortedRenderLists.addAll(this.frmc$cachedShadowRenderLists);
            return;
        }

        for (RenderRegion region : regionMap.values()) {
            if (region == null || region.isEmpty()) {
                continue;
            }
            ShadowRegionMaskAccess maskAccess = (ShadowRegionMaskAccess) region;
            if (!maskAccess.frmc$hasAnyNonEmptySection()) {
                continue;
            }

            int dxMin = region.getOriginX() - transform.intX;
            int dyMin = region.getOriginY() - transform.intY;
            int dzMin = region.getOriginZ() - transform.intZ;
            int dx = frmc$nearestToZero(dxMin, dxMin + (RenderRegion.REGION_WIDTH << 4));
            int dy = frmc$nearestToZero(dyMin, dyMin + (RenderRegion.REGION_HEIGHT << 4));
            int dz = frmc$nearestToZero(dzMin, dzMin + (RenderRegion.REGION_LENGTH << 4));
            if (Math.abs(dx) > regionBoundDist || Math.abs(dy) > regionBoundDist || Math.abs(dz) > regionBoundDist) {
                continue;
            }

            float regBaseX = dxMin - fracX;
            float regBaseY = dyMin - fracY;
            float regBaseZ = dzMin - fracZ;

            int regionClass = classifier.classifyBox(
                regBaseX - FRMC_SECTION_PAD,
                regBaseY - FRMC_SECTION_PAD,
                regBaseZ - FRMC_SECTION_PAD,
                regBaseX + 128.0f + FRMC_SECTION_PAD,
                regBaseY + 64.0f + FRMC_SECTION_PAD,
                regBaseZ + 128.0f + FRMC_SECTION_PAD
            );
            if (regionClass == ShadowFrustumClassifier.OUTSIDE) {
                continue;
            }

            boolean regionFullyInDist = false;
            if (isDefaultDistFilter) {
                float farX = Math.max(Math.abs(regBaseX), Math.abs(regBaseX + 128.0f));
                float farY = Math.max(Math.abs(regBaseY), Math.abs(regBaseY + 64.0f));
                float farZ = Math.max(Math.abs(regBaseZ), Math.abs(regBaseZ + 128.0f));
                regionFullyInDist = (farX * farX + farZ * farZ < searchDistSq) && (farY < searchDistance);
            }

            long m0 = maskAccess.frmc$getNonEmptyMask0();
            long m1 = maskAccess.frmc$getNonEmptyMask1();
            long m2 = maskAccess.frmc$getNonEmptyMask2();
            long m3 = maskAccess.frmc$getNonEmptyMask3();
            RenderSection[] sections = ((RenderRegionSectionsAccessor) region).frmc$getSections();
            ChunkRenderList renderList = canCache
                ? this.frmc$shadowListPool.computeIfAbsent(region, ChunkRenderList::new)
                : region.getRenderList();
            boolean listInitialized = false;

            if (regionClass == ShadowFrustumClassifier.INSIDE) {
                if (regionFullyInDist && sortedRenderLists != null) {
                    if (m0 != 0L) {
                        listInitialized = frmc$emitWordUnchecked(m0, 0, sections, renderList, sortedRenderLists, listInitialized, frame);
                    }
                    if (m1 != 0L) {
                        listInitialized = frmc$emitWordUnchecked(m1, 64, sections, renderList, sortedRenderLists, listInitialized, frame);
                    }
                    if (m2 != 0L) {
                        listInitialized = frmc$emitWordUnchecked(m2, 128, sections, renderList, sortedRenderLists, listInitialized, frame);
                    }
                    if (m3 != 0L) {
                        frmc$emitWordUnchecked(m3, 192, sections, renderList, sortedRenderLists, listInitialized, frame);
                    }
                } else {
                    if (m0 != 0L) {
                        listInitialized = frmc$emitWord(m0, 0, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, false);
                    }
                    if (m1 != 0L) {
                        listInitialized = frmc$emitWord(m1, 64, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, false);
                    }
                    if (m2 != 0L) {
                        listInitialized = frmc$emitWord(m2, 128, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, false);
                    }
                    if (m3 != 0L) {
                        frmc$emitWord(m3, 192, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, false);
                    }
                }
                continue;
            }

            for (int halfX = 0; halfX < 2; halfX++) {
                long wordA = halfX == 0 ? m0 : m2;
                long wordB = halfX == 0 ? m1 : m3;
                if ((wordA | wordB) == 0L) {
                    continue;
                }
                int offsetA = halfX << 7;
                int offsetB = offsetA | 64;
                float octBaseX = regBaseX + (halfX << 6);

                for (int q = 0; q < 4; q++) {
                    long octMask = FRMC_OCTANT_MASKS[q];
                    long a = wordA & octMask;
                    long b = wordB & octMask;
                    if ((a | b) == 0L) {
                        continue;
                    }

                    int oz = (q & 2) << 1;
                    int oy = (q & 1) << 1;
                    float octBaseZ = regBaseZ + (oz << 4);
                    float octBaseY = regBaseY + (oy << 4);

                    int octClass = classifier.classifyBox(
                        octBaseX - FRMC_SECTION_PAD,
                        octBaseY - FRMC_SECTION_PAD,
                        octBaseZ - FRMC_SECTION_PAD,
                        octBaseX + 64.0f + FRMC_SECTION_PAD,
                        octBaseY + 32.0f + FRMC_SECTION_PAD,
                        octBaseZ + 64.0f + FRMC_SECTION_PAD
                    );
                    if (octClass == ShadowFrustumClassifier.OUTSIDE) {
                        continue;
                    }

                    boolean checkSecFrustum = (octClass == ShadowFrustumClassifier.INTERSECT);
                    if (!checkSecFrustum && regionFullyInDist && sortedRenderLists != null) {
                        if (a != 0L) {
                            listInitialized = frmc$emitWordUnchecked(a, offsetA, sections, renderList, sortedRenderLists, listInitialized, frame);
                        }
                        if (b != 0L) {
                            listInitialized = frmc$emitWordUnchecked(b, offsetB, sections, renderList, sortedRenderLists, listInitialized, frame);
                        }
                    } else {
                        if (a != 0L) {
                            listInitialized = frmc$emitWord(a, offsetA, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, checkSecFrustum);
                        }
                        if (b != 0L) {
                            listInitialized = frmc$emitWord(b, offsetB, sections, renderList, sortedRenderLists, visitor, listInitialized, frame, dxMin, dyMin, dzMin, fracX, fracY, fracZ, regBaseX, regBaseY, regBaseZ, searchDistance, searchDistSq, regionFullyInDist, isDefaultDistFilter, distanceFilter, classifier, checkSecFrustum);
                        }
                    }
                }
            }
        }

        if (canCache) {
            this.frmc$cachedShadowRenderLists.clear();
            this.frmc$cachedShadowRenderLists.addAll(sortedRenderLists);
            this.frmc$cachedCamIntX = transform.intX;
            this.frmc$cachedCamIntY = transform.intY;
            this.frmc$cachedCamIntZ = transform.intZ;
            this.frmc$cachedCamFracXBits = fracXBits;
            this.frmc$cachedCamFracYBits = fracYBits;
            this.frmc$cachedCamFracZBits = fracZBits;
            this.frmc$cachedSearchDistBits = searchDistBits;
            this.frmc$cachedDistFilterRef = distanceFilter;
            this.frmc$cachedRegionCount = regionCount;
            this.frmc$cachedMaskVersion = maskVersion;
            classifier.copyToSnapshot(this.frmc$cachedShadowFrustum);
            this.frmc$shadowCacheValid = true;
            if (this.frmc$shadowListPool.size() > regionCount + 32) {
                this.frmc$shadowListPool.keySet().removeIf(r -> r == null || r.isEmpty());
            }
        } else {
            this.frmc$shadowCacheValid = false;
        }
    }

    @Inject(method = "destroy()V", at = @At("HEAD"), require = 0)
    private void frmc$clearShadowListCacheOnDestroy(CallbackInfo ci) {
        this.frmc$shadowCacheValid = false;
        this.frmc$cachedShadowRenderLists.clear();
        this.frmc$shadowListPool.clear();
    }

    @Unique
    private static boolean frmc$emitWordUnchecked(
        long bits,
        int wordOffset,
        RenderSection[] sections,
        ChunkRenderList renderList,
        ObjectArrayList<ChunkRenderList> sortedRenderLists,
        boolean listInitialized,
        int frame
    ) {
        while (bits != 0L) {
            int bit = Long.numberOfTrailingZeros(bits);
            bits &= bits - 1L;
            RenderSection section = sections[wordOffset + bit];
            if (section == null) {
                continue;
            }
            section.setLastVisibleFrame(frame);
            if (!listInitialized) {
                renderList.reset(frame);
                sortedRenderLists.add(renderList);
                listInitialized = true;
            }
            if (section.getFlags() != 0) {
                renderList.add(section);
            }
        }
        return listInitialized;
    }

    @Unique
    private static boolean frmc$emitWord(
        long bits,
        int wordOffset,
        RenderSection[] sections,
        ChunkRenderList renderList,
        ObjectArrayList<ChunkRenderList> sortedRenderLists,
        OcclusionCuller.Visitor visitor,
        boolean listInitialized,
        int frame,
        int dxMin,
        int dyMin,
        int dzMin,
        float fracX,
        float fracY,
        float fracZ,
        float regBaseX,
        float regBaseY,
        float regBaseZ,
        float searchDistance,
        float searchDistSq,
        boolean regionFullyInDist,
        boolean isDefaultDistFilter,
        RenderSectionDistanceFilter distanceFilter,
        ShadowFrustumClassifier classifier,
        boolean checkSectionFrustum
    ) {
        boolean hasSortedLists = (sortedRenderLists != null);
        while (bits != 0L) {
            int bit = Long.numberOfTrailingZeros(bits);
            bits &= bits - 1L;
            int idx = wordOffset + bit;

            int lx = idx >>> 5;
            int lz = (idx >>> 2) & 7;
            int ly = idx & 3;

            if (!regionFullyInDist) {
                int secDxMin = dxMin + (lx << 4);
                int secDyMin = dyMin + (ly << 4);
                int secDzMin = dzMin + (lz << 4);
                float sx = frmc$nearestToZero(secDxMin, secDxMin + 16) - fracX;
                float sy = frmc$nearestToZero(secDyMin, secDyMin + 16) - fracY;
                float sz = frmc$nearestToZero(secDzMin, secDzMin + 16) - fracZ;
                if (isDefaultDistFilter) {
                    if ((sx * sx + sz * sz >= searchDistSq) || Math.abs(sy) >= searchDistance) {
                        continue;
                    }
                } else if (!distanceFilter.isWithinDistance(sx, sy, sz, searchDistance)) {
                    continue;
                }
            }

            if (checkSectionFrustum) {
                float secBaseX = regBaseX + (lx << 4);
                float secBaseY = regBaseY + (ly << 4);
                float secBaseZ = regBaseZ + (lz << 4);
                if (!classifier.testBox(
                    secBaseX - FRMC_SECTION_PAD,
                    secBaseY - FRMC_SECTION_PAD,
                    secBaseZ - FRMC_SECTION_PAD,
                    secBaseX + 16.0f + FRMC_SECTION_PAD,
                    secBaseY + 16.0f + FRMC_SECTION_PAD,
                    secBaseZ + 16.0f + FRMC_SECTION_PAD
                )) {
                    continue;
                }
            }

            RenderSection section = sections[idx];
            if (section == null) {
                continue;
            }
            section.setLastVisibleFrame(frame);
            if (hasSortedLists) {
                if (!listInitialized) {
                    renderList.reset(frame);
                    sortedRenderLists.add(renderList);
                    listInitialized = true;
                }
                if (section.getFlags() != 0) {
                    renderList.add(section);
                }
            } else {
                visitor.visit(section, true);
            }
        }
        return listInitialized;
    }

    @Unique
    private static RenderSectionDistanceFilter frmc$getDistanceFilter() {
        RenderSectionDistanceFilter filter = frmc$cachedDistanceFilter;
        if (filter != null) {
            return filter;
        }
        try {
            Class<?> holder = Class.forName(
                "me.jellysquid.mods.sodium.client.render.chunk.occlusion.OcclusionCuller$DistanceFilterHolder");
            Field field = holder.getDeclaredField("INSTANCE");
            field.setAccessible(true);
            filter = (RenderSectionDistanceFilter) field.get(null);
        } catch (Throwable ignored) {
            filter = null;
        }
        if (filter == null) {
            filter = RenderSectionDistanceFilter.DEFAULT;
        }
        frmc$cachedDistanceFilter = filter;
        return filter;
    }

    @Unique
    private static int frmc$nearestToZero(int min, int max) {
        if (min > 0) {
            return min;
        }
        return max < 0 ? max : 0;
    }
}
