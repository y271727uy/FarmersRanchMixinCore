package com.y271727uy.frmc.forgeturbo.modlauncher;

import com.y271727uy.frmc.forgeturbo.hook.ModuleAccess;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.module.ModuleReader;
import java.lang.module.ModuleReference;
import java.lang.module.ResolvedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

final class ModLauncherBridge implements DirectPreloadWorker.Backend {
    static final String TCL = "cpw.mods.modlauncher.TransformingClassLoader";
    static final String MCL = "cpw.mods.cl.ModuleClassLoader";
    static final String PDH = "cpw.mods.cl.ProtectionDomainHelper";
    static final String JMR = "cpw.mods.cl.JarModuleFinder$JarModuleReference";
    static final String MDP = "cpw.mods.jarhandling.SecureJar$ModuleDataProvider";
    static final String JMDP = "cpw.mods.jarhandling.impl.Jar$JarModuleDataProvider";
    static final String JAR_IMPL = "cpw.mods.jarhandling.impl.Jar";
    static final String UFS = "cpw.mods.niofs.union.UnionFileSystem";

    static final String CT = "cpw.mods.modlauncher.ClassTransformer";
    static final String TS = "cpw.mods.modlauncher.TransformStore";
    static final String LPH = "cpw.mods.modlauncher.LaunchPluginHandler";
    static final String LPS_SPI = "cpw.mods.modlauncher.serviceapi.ILaunchPluginService";

    static final String MIXIN_LEGACY = "org.spongepowered.asm.launch.MixinLaunchPluginLegacy";
    static final String MIXIN_PLUGIN = "org.spongepowered.asm.launch.MixinLaunchPlugin";
    static final String MIXIN_HANDLER = "org.spongepowered.asm.service.modlauncher.MixinTransformationHandler";
    static final String MIXIN_TRACKER = "org.spongepowered.asm.service.modlauncher.ModLauncherClassTracker";

    static final String FORGE_DIST_CLEANER = "net.minecraftforge.fml.loading.RuntimeDistCleaner";
    static final String FORGE_ENUM_EXTENDER = "net.minecraftforge.fml.common.asm.RuntimeEnumExtender";
    static final String FORGE_OBJECT_HOLDER = "net.minecraftforge.fml.common.asm.ObjectHolderDefinalize";
    static final String FORGE_CAP_TOKEN = "net.minecraftforge.fml.common.asm.CapabilityTokenSubclass";
    static final String FORGE_SLF4J = "net.minecraftforge.fml.loading.log4j.SLF4JFixerLaunchPluginService";
    static final String FORGE_EVENTBUS = "net.minecraftforge.eventbus.service.ModLauncherService";
    static final String FORGE_AT_SERVICE = "net.minecraftforge.accesstransformer.service.AccessTransformerService";
    static final String FORGE_AT_ENGINE = "net.minecraftforge.accesstransformer.AccessTransformerEngine";

    static final String CONNECTOR_ENUM_EXTENDER = "org.sinytra.connector.service.hacks.LenientRuntimeEnumExtender";
    static final String CONNECTOR_PRE_LAUNCH = "org.sinytra.connector.service.ConnectorPreLaunchPlugin";

    private static final int WITNESS_CANDIDATE_LIMIT = 64;
    private static final int ASM9 = 0x90000;
    private static final int EXPAND_FRAMES = 8;

    static final class BindOutcome {
        final ModLauncherBridge bridge;
        final String refusalReason;

        private BindOutcome(ModLauncherBridge bridge, String refusalReason) {
            this.bridge = bridge;
            this.refusalReason = refusalReason;
        }

        static BindOutcome ok(ModLauncherBridge bridge) {
            return new BindOutcome(bridge, null);
        }

        static BindOutcome refuse(String reason) {
            return new BindOutcome(null, reason);
        }
    }

    static final class ModuleEntry {
        final String name;
        final ModuleReference ref;
        final Object provider;
        final Manifest manifest;
        final AttrLookup attrLookup;
        final boolean signed;
        final Set<String> multiReleaseClasses;
        final String excludedReason;
        String[] witnessCandidates = new String[0];
        volatile ProtectionDomain pd;

        ModuleEntry(String name, ModuleReference ref, Object provider, Manifest manifest,
                    boolean signed, Set<String> multiReleaseClasses, String excludedReason) {
            this.name = name;
            this.ref = ref;
            this.provider = provider;
            this.manifest = manifest;
            this.attrLookup = new AttrLookup(manifest);
            this.signed = signed;
            this.multiReleaseClasses = multiReleaseClasses;
            this.excludedReason = excludedReason;
        }
    }

    static final class MixinFilter {
        final Set<String> targets;
        final String[] targetArray;
        final String[] packages;
        final Set<String> coprocessorTargets;
        volatile Set<String> potentialNestHosts;

        MixinFilter(Set<String> targets, String[] packages, Set<String> coprocessorTargets) {
            this.targets = Collections.unmodifiableSet(targets);
            this.targetArray = targets.toArray(new String[0]);
            this.packages = packages;
            this.coprocessorTargets = Collections.unmodifiableSet(coprocessorTargets);
            this.potentialNestHosts = Collections.unmodifiableSet(computeOuterPrefixes(targets));
        }

        boolean couldTransform(String binaryName) {
            if (coprocessorTargets.contains(binaryName) || targets.contains(binaryName)) {
                return true;
            }
            for (int i = 0; i < packages.length; i++) {
                if (binaryName.startsWith(packages[i])) {
                    return true;
                }
            }
            return false;
        }

        boolean isPotentialNestHost(String binaryName) {
            return potentialNestHosts.contains(binaryName);
        }

        private static Set<String> computeOuterPrefixes(Set<String> targets) {
            Set<String> out = new HashSet<>();
            for (String t : targets) {
                String p = t;
                int dollar;
                while ((dollar = p.lastIndexOf('$')) > 0) {
                    p = p.substring(0, dollar);
                    out.add(p);
                }
            }
            return out;
        }
    }

    static final class AttrLookup implements Function<String, Attributes> {
        private final Manifest manifest;

        AttrLookup(Manifest manifest) {
            this.manifest = manifest;
        }

        @Override
        public Attributes apply(String name) {
            return manifest == null ? null : manifest.getAttributes(name);
        }
    }

    static final class PackageDefiner implements Function<String[], Package> {
        private final MethodHandle definePackageHandle;
        private final ClassLoader loader;

        PackageDefiner(MethodHandle definePackageHandle, ClassLoader loader) {
            this.definePackageHandle = definePackageHandle;
            this.loader = loader;
        }

        @Override
        public Package apply(String[] args) {
            try {
                return (Package) definePackageHandle.invokeExact(loader, args);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
    }

    final ClassLoader gameLoader;
    final MethodHandle findLoadedH;
    final MethodHandle loadingLockH;
    final MethodHandle defineClassH;
    final MethodHandle getClassBytesH;
    final MethodHandle fallbackLoaderH;
    final MethodHandle tryDefinePackageH;
    final MethodHandle trySetPackageModH;
    final MethodHandle verifySignersH;
    final PackageDefiner packageDefiner;

    final MethodHandle asmNewReaderH;
    final MethodHandle asmNewNodeH;
    final MethodHandle asmAcceptH;

    final Map<?, ?> packageLookup;
    final Map<?, ?> resolvedRoots;
    final Map<?, ?> parentLoaders;
    final Map<String, ModuleEntry> modules;
    final List<Path> jarPaths;
    final int virtualModuleCount;
    final int excludedModuleCount;

    final MethodHandle transformerGetter;
    final MethodHandle pluginsGetter;
    final Object classTransformer;
    final Object pluginHandler;
    final Map<?, ?> pluginsMap;
    final int initialPluginsSize;
    final Set<?> transformNeedsSet;
    final int initialTransformNeedsSize;
    final Map<?, ?> atTargetsMap;
    final int initialAtMapSize;
    final List<?> mixinProcessors;
    final int initialMixinProcessorsSize;
    final List<?> mixinConfigs;
    final int initialMixinConfigsSize;
    final Set<String> invalidClasses;
    final Set<String> loadedClasses;
    final int initialInvalidSize;

    final MixinFilter mixinFilter;
    final Set<String> excludedClasses;
    final String[] excludedPrefixes;
    final String oppositeDist;
    final Class<?> jfrEventClass;
    final Class<?> forgeEventClass;
    final boolean connectorDetected;
    final int maxClassMajor;
    final boolean previewEnabled;
    final String summary;

    private ModLauncherBridge(
            ClassLoader gameLoader,
            MethodHandle findLoadedH, MethodHandle loadingLockH, MethodHandle defineClassH,
            MethodHandle getClassBytesH, MethodHandle fallbackLoaderH,
            MethodHandle tryDefinePackageH, MethodHandle trySetPackageModH,
            MethodHandle verifySignersH, PackageDefiner packageDefiner,
            MethodHandle asmNewReaderH, MethodHandle asmNewNodeH, MethodHandle asmAcceptH,
            Map<?, ?> packageLookup, Map<?, ?> resolvedRoots, Map<?, ?> parentLoaders,
            Map<String, ModuleEntry> modules, List<Path> jarPaths, int virtualModuleCount, int excludedModuleCount,
            MethodHandle transformerGetter, MethodHandle pluginsGetter,
            Object classTransformer, Object pluginHandler, Map<?, ?> pluginsMap, int initialPluginsSize,
            Set<?> transformNeedsSet, int initialTransformNeedsSize,
            Map<?, ?> atTargetsMap, int initialAtMapSize,
            List<?> mixinProcessors, int initialMixinProcessorsSize,
            List<?> mixinConfigs, int initialMixinConfigsSize,
            Set<String> invalidClasses, Set<String> loadedClasses, int initialInvalidSize,
            MixinFilter mixinFilter, Set<String> excludedClasses, String[] excludedPrefixes,
            String oppositeDist, Class<?> jfrEventClass, Class<?> forgeEventClass,
            boolean connectorDetected, int maxClassMajor, boolean previewEnabled, String summary) {
        this.gameLoader = gameLoader;
        this.findLoadedH = findLoadedH;
        this.loadingLockH = loadingLockH;
        this.defineClassH = defineClassH;
        this.getClassBytesH = getClassBytesH;
        this.fallbackLoaderH = fallbackLoaderH;
        this.tryDefinePackageH = tryDefinePackageH;
        this.trySetPackageModH = trySetPackageModH;
        this.verifySignersH = verifySignersH;
        this.packageDefiner = packageDefiner;
        this.asmNewReaderH = asmNewReaderH;
        this.asmNewNodeH = asmNewNodeH;
        this.asmAcceptH = asmAcceptH;
        this.packageLookup = packageLookup;
        this.resolvedRoots = resolvedRoots;
        this.parentLoaders = parentLoaders;
        this.modules = modules;
        this.jarPaths = jarPaths;
        this.virtualModuleCount = virtualModuleCount;
        this.excludedModuleCount = excludedModuleCount;
        this.transformerGetter = transformerGetter;
        this.pluginsGetter = pluginsGetter;
        this.classTransformer = classTransformer;
        this.pluginHandler = pluginHandler;
        this.pluginsMap = pluginsMap;
        this.initialPluginsSize = initialPluginsSize;
        this.transformNeedsSet = transformNeedsSet;
        this.initialTransformNeedsSize = initialTransformNeedsSize;
        this.atTargetsMap = atTargetsMap;
        this.initialAtMapSize = initialAtMapSize;
        this.mixinProcessors = mixinProcessors;
        this.initialMixinProcessorsSize = initialMixinProcessorsSize;
        this.mixinConfigs = mixinConfigs;
        this.initialMixinConfigsSize = initialMixinConfigsSize;
        this.invalidClasses = invalidClasses;
        this.loadedClasses = loadedClasses;
        this.initialInvalidSize = initialInvalidSize;
        this.mixinFilter = mixinFilter;
        this.excludedClasses = excludedClasses;
        this.excludedPrefixes = excludedPrefixes;
        this.oppositeDist = oppositeDist;
        this.jfrEventClass = jfrEventClass;
        this.forgeEventClass = forgeEventClass;
        this.connectorDetected = connectorDetected;
        this.maxClassMajor = maxClassMajor;
        this.previewEnabled = previewEnabled;
        this.summary = summary;
    }

    static BindOutcome bindAndSnapshot(Instrumentation inst, ClassLoader gameLoader, List<String> plannedList) {
        try {
            if (gameLoader == null) {
                return BindOutcome.refuse("game classloader is null");
            }
            if (!gameLoader.isRegisteredAsParallelCapable()) {
                return BindOutcome.refuse("game classloader is not parallel-capable");
            }
            if (Boolean.getBoolean("securejarhandler.debugVerifier")) {
                return BindOutcome.refuse("securejarhandler.debugVerifier enabled");
            }
            Class<?> tclClass = gameLoader.getClass();
            if (!TCL.equals(tclClass.getName())) {
                return BindOutcome.refuse("unsupported game loader: " + tclClass.getName());
            }
            Class<?> mclClass = tclClass.getSuperclass();
            if (mclClass == null || !MCL.equals(mclClass.getName()) || mclClass.getSuperclass() != ClassLoader.class) {
                return BindOutcome.refuse("unexpected classloader hierarchy: " + tclClass.getName());
            }
            for (Class<?> k = tclClass; k != ClassLoader.class; k = k.getSuperclass()) {
                for (Method m : k.getDeclaredMethods()) {
                    if (!"definePackage".equals(m.getName())) {
                        continue;
                    }
                    Class<?>[] params = m.getParameterTypes();
                    boolean isSjhArray = params.length == 1 && params[0] == String[].class && k == mclClass;
                    if (!isSjhArray) {
                        return BindOutcome.refuse("unexpected definePackage override in " + k.getName());
                    }
                }
            }

            MethodHandles.Lookup clLookup = openAndLookup(inst, ClassLoader.class);
            MethodHandle findLoadedH = clLookup.findVirtual(ClassLoader.class, "findLoadedClass",
                    MethodType.methodType(Class.class, String.class));
            MethodHandle loadingLockH = clLookup.findVirtual(ClassLoader.class, "getClassLoadingLock",
                    MethodType.methodType(Object.class, String.class));
            MethodHandle defineClassH = clLookup.findVirtual(ClassLoader.class, "defineClass",
                    MethodType.methodType(Class.class, String.class, byte[].class, int.class, int.class, ProtectionDomain.class));

            MethodHandles.Lookup mclLookup = openAndLookup(inst, mclClass);
            MethodHandle getClassBytesH = mclLookup.findVirtual(mclClass, "getClassBytes",
                    MethodType.methodType(byte[].class, ModuleReader.class, ModuleReference.class, String.class))
                    .asType(MethodType.methodType(byte[].class, ClassLoader.class, ModuleReader.class, ModuleReference.class, String.class));
            MethodHandle definePkgH = mclLookup.findSpecial(mclClass, "definePackage",
                    MethodType.methodType(Package.class, String[].class), mclClass)
                    .asType(MethodType.methodType(Package.class, ClassLoader.class, String[].class));
            MethodHandle fallbackH = mclLookup.findGetter(mclClass, "fallbackClassLoader", ClassLoader.class)
                    .asType(MethodType.methodType(ClassLoader.class, Object.class));

            Map<?, ?> packageLookup = (Map<?, ?>) mclLookup.findGetter(mclClass, "packageLookup", Map.class).invoke(gameLoader);
            Map<?, ?> resolvedRoots = (Map<?, ?>) mclLookup.findGetter(mclClass, "resolvedRoots", Map.class).invoke(gameLoader);
            Map<?, ?> parentLoaders = (Map<?, ?>) mclLookup.findGetter(mclClass, "parentLoaders", Map.class).invoke(gameLoader);
            if (!(packageLookup instanceof HashMap) || !(resolvedRoots instanceof HashMap) || !(parentLoaders instanceof HashMap)) {
                return BindOutcome.refuse("SJH module maps are not plain HashMaps");
            }

            ClassLoader sjhLoader = mclClass.getClassLoader();
            Class<?> pdhClass = Class.forName(PDH, false, sjhLoader);
            MethodHandles.Lookup pdhLookup = openAndLookup(inst, pdhClass);
            MethodHandle tryDefinePackageH = pdhLookup.findStatic(pdhClass, "tryDefinePackage",
                    MethodType.methodType(Package.class, ClassLoader.class, String.class, Manifest.class, Function.class, Function.class));
            MethodHandle trySetPackageModH = null;
            try {
                trySetPackageModH = pdhLookup.findStatic(pdhClass, "trySetPackageModule",
                        MethodType.methodType(void.class, Package.class, Module.class));
            } catch (NoSuchMethodException ignored) {
            }

            ClassLoader bootLoader = tclClass.getClassLoader();
            MethodHandles.Lookup tclLookup = openAndLookup(inst, tclClass);
            Class<?> ctClass = Class.forName(CT, false, bootLoader);
            Class<?> tsClass = Class.forName(TS, false, bootLoader);
            Class<?> lphClass = Class.forName(LPH, false, bootLoader);

            MethodHandle transformerGetter = fieldGetter(tclLookup, tclClass, "classTransformer", CT);
            Object classTransformer = transformerGetter.invokeExact((Object) gameLoader);
            if (classTransformer == null || classTransformer.getClass() != ctClass) {
                return BindOutcome.refuse("unexpected ClassTransformer");
            }
            MethodHandles.Lookup ctLookup = openAndLookup(inst, ctClass);
            Object transformStore = fieldGetter(ctLookup, ctClass, "transformers", TS).invokeExact(classTransformer);
            Object pluginHandler = fieldGetter(ctLookup, ctClass, "pluginHandler", LPH).invokeExact(classTransformer);
            if (transformStore == null || transformStore.getClass() != tsClass
                    || pluginHandler == null || pluginHandler.getClass() != lphClass) {
                return BindOutcome.refuse("unexpected TransformStore or LaunchPluginHandler");
            }

            MethodHandles.Lookup tsLookup = openAndLookup(inst, tsClass);
            Set<?> transformNeedsSet = (Set<?>) fieldGetter(tsLookup, tsClass, "classNeedsTransforming", "java.util.Set")
                    .invokeExact(transformStore);
            if (!(transformNeedsSet instanceof HashSet)) {
                return BindOutcome.refuse("classNeedsTransforming is not HashSet");
            }

            MethodHandles.Lookup lphLookup = openAndLookup(inst, lphClass);
            MethodHandle pluginsGetter = fieldGetter(lphLookup, lphClass, "plugins", "java.util.Map");
            Map<?, ?> pluginsMap = (Map<?, ?>) pluginsGetter.invokeExact(pluginHandler);
            if (pluginsMap == null) {
                return BindOutcome.refuse("LaunchPluginHandler.plugins is null");
            }

            Class<?> jmrClass = Class.forName(JMR, false, sjhLoader);
            Class<?> mdpClass = Class.forName(MDP, false, sjhLoader);
            Class<?> jmdpClass = Class.forName(JMDP, false, sjhLoader);
            Class<?> jarClass = Class.forName(JAR_IMPL, false, sjhLoader);
            Class<?> ufsClass = Class.forName(UFS, false, sjhLoader);

            MethodHandles.Lookup jmrLookup = openAndLookup(inst, jmrClass);
            MethodHandles.Lookup mdpLookup = openAndLookup(inst, mdpClass);
            MethodHandles.Lookup jmdpLookup = openAndLookup(inst, jmdpClass);
            MethodHandles.Lookup jarLookup = openAndLookup(inst, jarClass);
            MethodHandles.Lookup ufsLookup = openAndLookup(inst, ufsClass);

            MethodHandle refJarH = jmrLookup.findVirtual(jmrClass, "jar", MethodType.methodType(mdpClass))
                    .asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle manifestOfH = mdpLookup.findVirtual(mdpClass, "getManifest", MethodType.methodType(Manifest.class))
                    .asType(MethodType.methodType(Manifest.class, Object.class));
            MethodHandle verifySignersH = mdpLookup.findVirtual(mdpClass, "verifyAndGetSigners",
                    MethodType.methodType(CodeSigner[].class, String.class, byte[].class))
                    .asType(MethodType.methodType(Object.class, Object.class, String.class, byte[].class));
            MethodHandle jarOfProviderH = fieldGetter(jmdpLookup, jmdpClass, "jar", JAR_IMPL);
            MethodHandle hasSecurityH = jarLookup.findVirtual(jarClass, "hasSecurityData", MethodType.methodType(boolean.class))
                    .asType(MethodType.methodType(boolean.class, Object.class));

            MethodHandle jarFsGetter;
            MethodHandle jarOverridesGetter;
            Field directFsField = findField(jarClass, "filesystem");
            if (directFsField != null) {
                jarFsGetter = jarLookup.unreflectGetter(directFsField).asType(MethodType.methodType(Object.class, Object.class));
                Field directOver = findField(jarClass, "nameOverrides");
                jarOverridesGetter = directOver == null ? null
                        : jarLookup.unreflectGetter(directOver).asType(MethodType.methodType(Object.class, Object.class));
            } else {
                Field contentsField = findField(jarClass, "contents");
                if (contentsField == null) {
                    return BindOutcome.refuse("cannot locate Jar filesystem/contents field");
                }
                Class<?> jciClass = contentsField.getType();
                MethodHandles.Lookup jciLookup = openAndLookup(inst, jciClass);
                MethodHandle contentsH = jarLookup.unreflectGetter(contentsField).asType(MethodType.methodType(Object.class, Object.class));
                MethodHandle innerFsH = jciLookup.unreflectGetter(jciClass.getDeclaredField("filesystem"))
                        .asType(MethodType.methodType(Object.class, Object.class));
                jarFsGetter = MethodHandles.filterReturnValue(contentsH, innerFsH);
                Field innerOver = findField(jciClass, "nameOverrides");
                jarOverridesGetter = innerOver == null ? null
                        : MethodHandles.filterReturnValue(contentsH,
                        jciLookup.unreflectGetter(innerOver).asType(MethodType.methodType(Object.class, Object.class)));
            }

            MethodHandle pathFilterH = ufsLookup.unreflectGetter(ufsClass.getDeclaredField("pathFilter"))
                    .asType(MethodType.methodType(Object.class, Object.class));
            MethodHandle basepathsH = ufsLookup.unreflectGetter(ufsClass.getDeclaredField("basepaths"))
                    .asType(MethodType.methodType(Object.class, Object.class));

            Map<String, ModuleEntry> modules = new HashMap<>();
            TreeSet<String> sortedJarPaths = new TreeSet<>();
            int virtualCount = 0;
            int excludedModCount = 0;

            for (Map.Entry<?, ?> entry : resolvedRoots.entrySet()) {
                String modName = (String) entry.getKey();
                Object refObj = entry.getValue();
                if (refObj == null || refObj.getClass() != jmrClass) {
                    return BindOutcome.refuse("module " + modName + " is not an SJH JarModuleReference");
                }
                Object provider = refJarH.invokeExact(refObj);
                if (provider == null || provider.getClass() != jmdpClass) {
                    virtualCount++;
                    continue;
                }
                Object jarObj = jarOfProviderH.invokeExact(provider);
                Object fsObj = jarObj == null || jarObj.getClass() != jarClass ? null : jarFsGetter.invokeExact(jarObj);
                if (fsObj == null || fsObj.getClass() != ufsClass) {
                    excludedModCount++;
                    modules.put(modName, new ModuleEntry(modName, (ModuleReference) refObj, provider, null,
                            false, Collections.emptySet(), "non-union filesystem"));
                    continue;
                }

                List<?> bases = (List<?>) basepathsH.invokeExact(fsObj);
                boolean hasDirBase = false;
                if (bases != null) {
                    for (Object b : bases) {
                        Path p = (Path) b;
                        if (p.getFileSystem() == FileSystems.getDefault()) {
                            if (Files.isRegularFile(p)) {
                                sortedJarPaths.add(p.toAbsolutePath().toString());
                            } else {
                                hasDirBase = true;
                            }
                        } else if (Files.isDirectory(p)) {
                            hasDirBase = true;
                        }
                    }
                }

                Object filter = pathFilterH.invokeExact(fsObj);
                if (filter != null) {
                    excludedModCount++;
                    modules.put(modName, new ModuleEntry(modName, (ModuleReference) refObj, provider, null,
                            false, Collections.emptySet(), "union path filter"));
                    continue;
                }
                if (hasDirBase) {
                    excludedModCount++;
                    modules.put(modName, new ModuleEntry(modName, (ModuleReference) refObj, provider, null,
                            false, Collections.emptySet(), "directory base path"));
                    continue;
                }

                boolean signed = (boolean) hasSecurityH.invokeExact(jarObj);
                Set<String> multiRelease = Collections.emptySet();
                if (jarOverridesGetter != null) {
                    Map<?, ?> over = (Map<?, ?>) jarOverridesGetter.invokeExact(jarObj);
                    if (over != null && !over.isEmpty()) {
                        Set<String> mr = new HashSet<>();
                        for (Object k : over.keySet()) {
                            String s = String.valueOf(k);
                            if (s.startsWith("/")) {
                                s = s.substring(1);
                            }
                            if (s.endsWith(".class")) {
                                mr.add(s.substring(0, s.length() - 6).replace('/', '.'));
                            }
                        }
                        multiRelease = Collections.unmodifiableSet(mr);
                    }
                }
                Manifest manifest = (Manifest) manifestOfH.invokeExact(provider);
                String manifestProblem = verifyManifestShape(manifest);
                if (manifestProblem != null) {
                    excludedModCount++;
                }
                modules.put(modName, new ModuleEntry(modName, (ModuleReference) refObj, provider, manifest,
                        signed, multiRelease, manifestProblem));
            }

            List<Path> jarPaths = new ArrayList<>(sortedJarPaths.size());
            for (String s : sortedJarPaths) {
                jarPaths.add(Path.of(s));
            }

            Set<String> excludedClasses = new HashSet<>();
            for (Object o : transformNeedsSet) {
                excludedClasses.add(String.valueOf(o).replace('/', '.'));
            }
            List<String> excludedPrefixList = new ArrayList<>();
            Map<String, Object> extraPlugins = new LinkedHashMap<>();
            String oppositeDist = null;
            Object mixinPlugin = null;
            Map<?, ?> atTargetsMap = null;
            int initialAtMapSize = 0;
            boolean connectorDetected = false;
            StringBuilder pluginSummary = new StringBuilder();

            for (Map.Entry<?, ?> e : pluginsMap.entrySet()) {
                String pluginName = String.valueOf(e.getKey());
                Object plugin = e.getValue();
                if (plugin == null) {
                    continue;
                }
                String clsName = plugin.getClass().getName();
                if ("mixin".equals(pluginName)) {
                    if (!MIXIN_LEGACY.equals(clsName) && !MIXIN_PLUGIN.equals(clsName)) {
                        return BindOutcome.refuse("unexpected mixin plugin: " + clsName);
                    }
                    mixinPlugin = plugin;
                    appendSummary(pluginSummary, "mixin");
                } else if ("accesstransformer".equals(pluginName)) {
                    if (!FORGE_AT_SERVICE.equals(clsName)) {
                        return BindOutcome.refuse("unexpected accesstransformer plugin: " + clsName);
                    }
                    Class<?> atEngineClass = Class.forName(FORGE_AT_ENGINE, false, plugin.getClass().getClassLoader());
                    MethodHandles.Lookup atLookup = openAndLookup(inst, atEngineClass);
                    Object engineInst = atLookup.findStaticGetter(atEngineClass, "INSTANCE", atEngineClass).invoke();
                    Object masterList = fieldGetter(atLookup, atEngineClass, "masterList",
                            "net.minecraftforge.accesstransformer.parser.AccessTransformerList").invokeExact(engineInst);
                    MethodHandles.Lookup mlLookup = openAndLookup(inst, masterList.getClass());
                    atTargetsMap = (Map<?, ?>) fieldGetter(mlLookup, masterList.getClass(), "accessTransformers", "java.util.Map")
                            .invokeExact(masterList);
                    initialAtMapSize = atTargetsMap.size();
                    for (Object target : atTargetsMap.keySet()) {
                        Method getClassName = target.getClass().getMethod("getClassName");
                        Object targetName = openAndLookup(inst, getClassName.getDeclaringClass()).unreflect(getClassName).invoke(target);
                        if (targetName != null) {
                            excludedClasses.add(String.valueOf(targetName).replace('/', '.'));
                        }
                    }
                    appendSummary(pluginSummary, "at(" + initialAtMapSize + ")");
                } else if ("runtimedistcleaner".equals(pluginName)) {
                    if (!FORGE_DIST_CLEANER.equals(clsName)) {
                        return BindOutcome.refuse("unexpected runtimedistcleaner plugin: " + clsName);
                    }
                    MethodHandles.Lookup dcLookup = openAndLookup(inst, plugin.getClass());
                    Field distField = plugin.getClass().getDeclaredField("DIST");
                    String dist = (String) dcLookup.unreflectGetter(distField).invoke();
                    if ("CLIENT".equals(dist)) {
                        oppositeDist = "DEDICATED_SERVER";
                    } else if ("DEDICATED_SERVER".equals(dist)) {
                        oppositeDist = "CLIENT";
                    } else if (dist != null) {
                        return BindOutcome.refuse("unexpected RuntimeDistCleaner.DIST=" + dist);
                    }
                    appendSummary(pluginSummary, "dist=" + dist);
                } else if ("runtime_enum_extender".equals(pluginName)) {
                    if (FORGE_ENUM_EXTENDER.equals(clsName)) {
                        appendSummary(pluginSummary, "enum");
                    } else if (CONNECTOR_ENUM_EXTENDER.equals(clsName) && extendsClass(plugin.getClass(), FORGE_ENUM_EXTENDER)) {
                        connectorDetected = true;
                        appendSummary(pluginSummary, "enum(connector)");
                    } else {
                        return BindOutcome.refuse("unexpected runtime_enum_extender plugin: " + clsName);
                    }
                } else if ("object_holder_definalize".equals(pluginName)) {
                    if (!FORGE_OBJECT_HOLDER.equals(clsName)) {
                        return BindOutcome.refuse("unexpected object_holder_definalize plugin: " + clsName);
                    }
                    MethodHandles.Lookup ohLookup = openAndLookup(inst, plugin.getClass());
                    Field vanillaHoldersField = plugin.getClass().getDeclaredField("VANILLA_OBJECT_HOLDERS");
                    Map<?, ?> vanillaHolders = (Map<?, ?>) ohLookup.unreflectGetter(vanillaHoldersField).invoke();
                    if (vanillaHolders != null) {
                        for (Object k : vanillaHolders.keySet()) {
                            excludedClasses.add(String.valueOf(k).replace('/', '.'));
                        }
                    }
                    appendSummary(pluginSummary, "objectholder");
                } else if ("capability_token_subclass".equals(pluginName)) {
                    if (!FORGE_CAP_TOKEN.equals(clsName)) {
                        return BindOutcome.refuse("unexpected capability_token_subclass plugin: " + clsName);
                    }
                    appendSummary(pluginSummary, "captoken");
                } else if ("eventbus".equals(pluginName)) {
                    if (!FORGE_EVENTBUS.equals(clsName)) {
                        return BindOutcome.refuse("unexpected eventbus plugin: " + clsName);
                    }
                    appendSummary(pluginSummary, "eventbus");
                } else if ("slf4jfixer".equals(pluginName)) {
                    if (!FORGE_SLF4J.equals(clsName)) {
                        return BindOutcome.refuse("unexpected slf4jfixer plugin: " + clsName);
                    }
                    appendSummary(pluginSummary, "slf4jfixer");
                } else if ("connector_pre_launch".equals(pluginName) && CONNECTOR_PRE_LAUNCH.equals(clsName)) {
                    connectorDetected = true;
                    excludedPrefixList.add("net.minecraft.");
                    probeLaunchPlugin(inst, plugin, plannedList, excludedPrefixList, excludedClasses);
                    appendSummary(pluginSummary, "connector_pre_launch");
                } else {
                    extraPlugins.put(pluginName, plugin);
                }
            }

            if (mixinPlugin == null) {
                return BindOutcome.refuse("mixin launch plugin missing");
            }

            for (Map.Entry<String, Object> extra : extraPlugins.entrySet()) {
                String pName = extra.getKey();
                Object plugin = extra.getValue();
                String checkErr = verifyPureHandlesClass(plugin.getClass());
                if (checkErr != null) {
                    return BindOutcome.refuse("unverified extra launch plugin '" + pName + "' ("
                            + plugin.getClass().getName() + "): " + checkErr);
                }
                probeLaunchPlugin(inst, plugin, plannedList, excludedPrefixList, excludedClasses);
                appendSummary(pluginSummary, pName + "(probed)");
            }

            String[] excludedPrefixes = excludedPrefixList.toArray(new String[0]);
            if (plannedList != null && !plannedList.isEmpty()) {
                int hit = 0;
                for (String n : plannedList) {
                    if (excludedClasses.contains(n) || hasPrefix(n, excludedPrefixes)) {
                        hit++;
                    }
                }
                if (hit * 3 > plannedList.size() * 2) {
                    return BindOutcome.refuse("launch plugins exclude " + hit + "/" + plannedList.size() + " planned classes");
                }
            }

            ClassLoader mixinLoader = mixinPlugin.getClass().getClassLoader();
            Class<?> legacyPluginClass = Class.forName(MIXIN_LEGACY, false, mixinLoader);
            MethodHandles.Lookup mpLookup = openAndLookup(inst, legacyPluginClass);
            List<?> mixinProcessors = (List<?>) fieldGetter(mpLookup, legacyPluginClass, "processors", "java.util.List")
                    .invokeExact(mixinPlugin);
            if (!(mixinProcessors instanceof ArrayList)) {
                return BindOutcome.refuse("Mixin processors is not ArrayList");
            }
            Object handler;
            Object tracker;
            synchronized (mixinProcessors) {
                if (mixinProcessors.size() != 2) {
                    return BindOutcome.refuse("unexpected Mixin processor count: " + mixinProcessors.size());
                }
                handler = mixinProcessors.get(0);
                tracker = mixinProcessors.get(1);
            }
            if (handler == null || !MIXIN_HANDLER.equals(handler.getClass().getName())
                    || tracker == null || !MIXIN_TRACKER.equals(tracker.getClass().getName())) {
                return BindOutcome.refuse("unexpected Mixin processors: " + handler + ", " + tracker);
            }

            MethodHandles.Lookup handlerLookup = openAndLookup(inst, handler.getClass());
            Object mixinTransformer = fieldGetter(handlerLookup, handler.getClass(), "transformer",
                    "org.spongepowered.asm.mixin.transformer.IMixinTransformer").invokeExact(handler);
            if (mixinTransformer == null) {
                return BindOutcome.refuse("Mixin transformer is null");
            }

            MethodHandles.Lookup trackerLookup = openAndLookup(inst, tracker.getClass());
            @SuppressWarnings("unchecked")
            Set<String> invalidClasses = (Set<String>) fieldGetter(trackerLookup, tracker.getClass(), "invalidClasses", "java.util.Set")
                    .invokeExact(tracker);
            @SuppressWarnings("unchecked")
            Set<String> loadedClasses = (Set<String>) fieldGetter(trackerLookup, tracker.getClass(), "loadedClasses", "java.util.Set")
                    .invokeExact(tracker);
            if (!(invalidClasses instanceof HashSet) || !(loadedClasses instanceof HashSet)) {
                return BindOutcome.refuse("Mixin tracker sets are not HashSets");
            }
            int initialInvalidSize;
            synchronized (invalidClasses) {
                initialInvalidSize = invalidClasses.size();
            }

            Class<?> envClass = Class.forName("org.spongepowered.asm.mixin.MixinEnvironment", false, mixinLoader);
            MethodHandles.Lookup envLookup = openAndLookup(inst, envClass);
            Object currentEnv = envLookup.unreflect(envClass.getMethod("getCurrentEnvironment")).invoke();
            Object defaultEnv = envLookup.unreflect(envClass.getMethod("getDefaultEnvironment")).invoke();
            Object activeTrans = envLookup.unreflect(envClass.getMethod("getActiveTransformer")).invoke(currentEnv);
            if (currentEnv != defaultEnv || activeTrans != mixinTransformer) {
                return BindOutcome.refuse("Mixin environment not in active DEFAULT state");
            }
            Class<?> mixinsApi = Class.forName("org.spongepowered.asm.mixin.Mixins", false, mixinLoader);
            MethodHandles.Lookup mixinsLookup = openAndLookup(inst, mixinsApi);
            int unvisited = (int) mixinsLookup.unreflect(mixinsApi.getMethod("getUnvisitedCount")).invoke();
            if (unvisited != 0) {
                return BindOutcome.refuse("Mixin has " + unvisited + " unvisited configs");
            }

            MethodHandles.Lookup mtLookup = openAndLookup(inst, mixinTransformer.getClass());
            Object processor = mtLookup.unreflectGetter(findDeclaredFieldHierarchy(mixinTransformer.getClass(), "processor"))
                    .invoke(mixinTransformer);
            MethodHandles.Lookup procLookup = openAndLookup(inst, processor.getClass());
            MethodHandle procEnvH = procLookup.unreflectGetter(processor.getClass().getDeclaredField("currentEnvironment"));
            MethodHandle procCountH = procLookup.unreflectGetter(processor.getClass().getDeclaredField("transformedCount"));
            MethodHandle procErrorH = procLookup.unreflectGetter(processor.getClass().getDeclaredField("errorState"));
            MethodHandle procConfigsH = procLookup.unreflectGetter(processor.getClass().getDeclaredField("configs"));
            MethodHandle procCoprocH = procLookup.unreflectGetter(processor.getClass().getDeclaredField("coprocessors"));

            Set<String> mixinTargets = new HashSet<>();
            List<String> mixinPackages = new ArrayList<>();
            Set<String> coprocTargets = new HashSet<>();
            List<?> mixinConfigs;
            int initialMixinConfigsSize;

            synchronized (processor) {
                if (procEnvH.invoke(processor) != defaultEnv) {
                    return BindOutcome.refuse("MixinProcessor not yet switched to DEFAULT");
                }
                int transformedCount = (int) procCountH.invoke(processor);
                boolean errorState = (boolean) procErrorH.invoke(processor);
                if (transformedCount <= 0 || errorState) {
                    return BindOutcome.refuse("MixinProcessor not ready (transformedCount=" + transformedCount
                            + ", errorState=" + errorState + ")");
                }
                mixinConfigs = (List<?>) procConfigsH.invoke(processor);
                initialMixinConfigsSize = mixinConfigs.size();
                for (Object cfg : mixinConfigs) {
                    MethodHandles.Lookup cfgLookup = openAndLookup(inst, cfg.getClass());
                    String pkg = (String) cfgLookup.unreflectGetter(findDeclaredFieldHierarchy(cfg.getClass(), "mixinPackage")).invoke(cfg);
                    if (pkg != null && !pkg.isEmpty()) {
                        mixinPackages.add(pkg.replace('/', '.'));
                    }
                    Map<?, ?> mapping = (Map<?, ?>) cfgLookup.unreflectGetter(findDeclaredFieldHierarchy(cfg.getClass(), "mixinMapping")).invoke(cfg);
                    if (mapping != null) {
                        for (Object k : mapping.keySet()) {
                            mixinTargets.add(String.valueOf(k).replace('/', '.'));
                        }
                    }
                }
                Iterable<?> coprocessors = (Iterable<?>) procCoprocH.invoke(processor);
                for (Object cp : coprocessors) {
                    String cpName = cp.getClass().getName();
                    MethodHandles.Lookup cpLookup = openAndLookup(inst, cp.getClass());
                    if ("org.spongepowered.asm.mixin.transformer.MixinCoprocessorNestHost".equals(cpName)) {
                        Map<?, ?> map = (Map<?, ?>) cpLookup.unreflectGetter(cp.getClass().getDeclaredField("nestHosts")).invoke(cp);
                        addDottedAll(coprocTargets, map.keySet());
                    } else if ("org.spongepowered.asm.mixin.transformer.MixinCoprocessorAccessor".equals(cpName)) {
                        Map<?, ?> map = (Map<?, ?>) cpLookup.unreflectGetter(cp.getClass().getDeclaredField("accessorMixins")).invoke(cp);
                        addDottedAll(coprocTargets, map.keySet());
                    } else if ("org.spongepowered.asm.mixin.transformer.MixinCoprocessorSyntheticInner".equals(cpName)) {
                        Collection<?> col = (Collection<?>) cpLookup.unreflectGetter(cp.getClass().getDeclaredField("syntheticInnerClasses")).invoke(cp);
                        addDottedAll(coprocTargets, col);
                    } else if (!"org.spongepowered.asm.mixin.transformer.MixinCoprocessorPassthrough".equals(cpName)) {
                        return BindOutcome.refuse("unknown Mixin coprocessor: " + cpName);
                    }
                }
            }

            MixinFilter mixinFilter = new MixinFilter(mixinTargets, mixinPackages.toArray(new String[0]), coprocTargets);

            ClassLoader asmLoader = classTransformer.getClass().getClassLoader();
            Class<?> asmReaderClass = Class.forName("org.objectweb.asm.ClassReader", false, asmLoader);
            Class<?> asmVisitorClass = Class.forName("org.objectweb.asm.ClassVisitor", false, asmLoader);
            Class<?> asmNodeClass = Class.forName("org.objectweb.asm.tree.ClassNode", false, asmLoader);
            MethodHandles.Lookup asmRLookup = openAndLookup(inst, asmReaderClass);
            MethodHandles.Lookup asmNLookup = openAndLookup(inst, asmNodeClass);
            MethodHandle asmNewReaderH = asmRLookup.findConstructor(asmReaderClass, MethodType.methodType(void.class, byte[].class))
                    .asType(MethodType.methodType(Object.class, byte[].class));
            MethodHandle asmNewNodeH = asmNLookup.findConstructor(asmNodeClass, MethodType.methodType(void.class, int.class))
                    .asType(MethodType.methodType(Object.class, int.class));
            MethodHandle asmAcceptH = asmRLookup.findVirtual(asmReaderClass, "accept",
                    MethodType.methodType(void.class, asmVisitorClass, int.class))
                    .asType(MethodType.methodType(void.class, Object.class, Object.class, int.class));

            populateWitnessCandidates(modules, packageLookup, plannedList);

            Class<?> jfrEventClass = null;
            try {
                jfrEventClass = Class.forName("jdk.internal.event.Event", false, null);
            } catch (ClassNotFoundException | LinkageError ignored) {
            }
            Class<?> forgeEventClass = (Class<?>) findLoadedH.invokeExact(gameLoader, ClassFileInspector.FORGE_EVENT);
            if (forgeEventClass == null) {
                try {
                    forgeEventClass = Class.forName(ClassFileInspector.FORGE_EVENT, false, gameLoader);
                } catch (Throwable ignored) {
                }
            }
            int maxMajor = ClassFileInspector.currentJvmMaxMajor();
            boolean previewEnabled = isPreviewEnabled();

            String summary = "java" + Runtime.version().feature()
                    + (trySetPackageModH != null ? "/sjh3" : "/sjh2")
                    + ", plugins=[" + pluginSummary + "]"
                    + ", modules=" + modules.size() + " (virtual=" + virtualCount + ", excluded=" + excludedModCount + ")"
                    + ", mixinConfigs=" + initialMixinConfigsSize + "/targets=" + mixinTargets.size()
                    + ", excludedClasses=" + excludedClasses.size()
                    + (connectorDetected ? ", connector=compat" : "");

            return BindOutcome.ok(new ModLauncherBridge(
                    gameLoader, findLoadedH, loadingLockH, defineClassH, getClassBytesH, fallbackH,
                    tryDefinePackageH, trySetPackageModH, verifySignersH,
                    new PackageDefiner(definePkgH, gameLoader),
                    asmNewReaderH, asmNewNodeH, asmAcceptH,
                    packageLookup, resolvedRoots, parentLoaders,
                    modules, Collections.unmodifiableList(jarPaths), virtualCount, excludedModCount,
                    transformerGetter, pluginsGetter,
                    classTransformer, pluginHandler, pluginsMap, pluginsMap.size(),
                    transformNeedsSet, transformNeedsSet.size(),
                    atTargetsMap, initialAtMapSize,
                    mixinProcessors, 2,
                    mixinConfigs, initialMixinConfigsSize,
                    invalidClasses, loadedClasses, initialInvalidSize,
                    mixinFilter, Collections.unmodifiableSet(excludedClasses), excludedPrefixes,
                    oppositeDist, jfrEventClass, forgeEventClass,
                    connectorDetected, maxMajor, previewEnabled, summary));
        } catch (Throwable t) {
            return BindOutcome.refuse("bind failed: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    @Override
    public Class<?> findLoaded(String binaryName) throws Throwable {
        return (Class<?>) findLoadedH.invokeExact(gameLoader, binaryName);
    }

    @Override
    public Object loadingLock(String binaryName) throws Throwable {
        return loadingLockH.invokeExact(gameLoader, binaryName);
    }

    @Override
    public int admitName(String binaryName) {
        if (isExcludedByPrefix(binaryName)) {
            return DirectPreloadWorker.SKIP_TRANSFORM;
        }
        if (mixinFilter.couldTransform(binaryName)) {
            return DirectPreloadWorker.SKIP_MIXIN;
        }
        if (mixinFilter.isPotentialNestHost(binaryName)) {
            return DirectPreloadWorker.SKIP_NEST_HOST;
        }
        if (excludedClasses.contains(binaryName)) {
            return DirectPreloadWorker.SKIP_TRANSFORM;
        }
        String pkg = packageOf(binaryName);
        Object resolved = pkg == null ? null : packageLookup.get(pkg);
        if (!(resolved instanceof ResolvedModule rm)) {
            return DirectPreloadWorker.SKIP_NOT_IN_LOADER;
        }
        ModuleEntry mod = modules.get(rm.name());
        if (mod == null || mod.excludedReason != null) {
            return DirectPreloadWorker.SKIP_MODULE_EXCLUDED;
        }
        if (mod.signed && hasDigestInManifest(mod.manifest, binaryName)) {
            return DirectPreloadWorker.SKIP_SIGNED;
        }
        if (mod.multiReleaseClasses.contains(binaryName)) {
            return DirectPreloadWorker.SKIP_MULTI_RELEASE;
        }
        if (isInvalidClass(binaryName)) {
            return DirectPreloadWorker.SKIP_INVALID;
        }
        return DirectPreloadWorker.ADMIT_OK;
    }

    @Override
    public byte[] readRawBytes(String binaryName) throws Throwable {
        ModuleEntry mod = moduleForClass(binaryName);
        return mod == null ? null : readRawBytes(mod, binaryName);
    }

    @Override
    public String[] mixinTargetArray() {
        return mixinFilter.targetArray;
    }

    @Override
    public void mergeNestHosts(Set<String> extraNestHosts) {
        Set<String> merged = new HashSet<>(mixinFilter.potentialNestHosts);
        merged.addAll(extraNestHosts);
        mixinFilter.potentialNestHosts = Collections.unmodifiableSet(merged);
    }

    @Override
    public int maxClassMajor() {
        return maxClassMajor;
    }

    @Override
    public boolean previewEnabled() {
        return previewEnabled;
    }

    @Override
    public String oppositeDist() {
        return oppositeDist;
    }

    @Override
    public boolean asmParses(byte[] bytes) {
        try {
            Object reader = asmNewReaderH.invokeExact(bytes);
            Object node = asmNewNodeH.invokeExact(ASM9);
            asmAcceptH.invokeExact(reader, node, EXPAND_FRAMES);
            return true;
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public boolean verifyUnsignedEntry(String binaryName, byte[] bytes) throws Throwable {
        ModuleEntry mod = moduleForClass(binaryName);
        return mod != null && verifyUnsignedEntry(mod, binaryName, bytes);
    }

    @Override
    public boolean parentAlreadyLoaded(String binaryName) throws Throwable {
        String pkg = packageOf(binaryName);
        if (pkg == null || packageLookup.containsKey(pkg)) {
            return false;
        }
        Object p = parentLoaders.get(pkg);
        ClassLoader parent = (p instanceof ClassLoader cl) ? cl : (ClassLoader) fallbackLoaderH.invokeExact((Object) gameLoader);
        return parent != null && ((Class<?>) findLoadedH.invokeExact(parent, binaryName)) != null;
    }

    @Override
    public void initiateFromParent(String binaryName) throws Throwable {
        Class.forName(binaryName, false, gameLoader);
    }

    @Override
    public boolean isEventSubclass(Class<?> superClass) {
        if (superClass == null) {
            return false;
        }
        if (jfrEventClass != null && jfrEventClass.isAssignableFrom(superClass)) {
            return true;
        }
        Class<?> fe = forgeEventClass;
        if (fe != null && fe.isAssignableFrom(superClass)) {
            return true;
        }
        if (fe == null) {
            for (Class<?> c = superClass; c != null; c = c.getSuperclass()) {
                if (ClassFileInspector.FORGE_EVENT.equals(c.getName())) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public String pendingModuleGate(String binaryName) throws Throwable {
        ModuleEntry mod = moduleForClass(binaryName);
        if (mod == null) {
            return null;
        }
        return findWitnessPd(mod) != null ? null : mod.name;
    }

    @Override
    public boolean isModuleGateReady(String moduleName) throws Throwable {
        ModuleEntry mod = modules.get(moduleName);
        return mod != null && findWitnessPd(mod) != null;
    }

    @Override
    public void ensurePackageDefined(String binaryName) throws Throwable {
        ModuleEntry mod = moduleForClass(binaryName);
        if (mod != null) {
            ensurePackageDefined(mod, binaryName);
        }
    }

    @Override
    public boolean recordTrackerBeforeDefine(String binaryName) {
        synchronized (invalidClasses) {
            if (invalidClasses.contains(binaryName)) {
                return false;
            }
        }
        synchronized (loadedClasses) {
            loadedClasses.add(binaryName);
        }
        return true;
    }

    @Override
    public Class<?> defineDirect(String binaryName, byte[] bytes) throws Throwable {
        ModuleEntry mod = moduleForClass(binaryName);
        if (mod == null) {
            return null;
        }
        return defineDirect(mod, binaryName, bytes);
    }

    @Override
    public boolean isInvalidClass(String binaryName) {
        synchronized (invalidClasses) {
            return invalidClasses.contains(binaryName);
        }
    }

    @Override
    public boolean stateChanged() throws Throwable {
        if (transformerGetter.invokeExact((Object) gameLoader) != classTransformer) {
            return true;
        }
        Object currentPlugins = pluginsGetter.invokeExact(pluginHandler);
        if (currentPlugins != pluginsMap || pluginsMap.size() != initialPluginsSize) {
            return true;
        }
        if (transformNeedsSet.size() != initialTransformNeedsSize) {
            return true;
        }
        if (atTargetsMap != null && atTargetsMap.size() != initialAtMapSize) {
            return true;
        }
        if (mixinProcessors.size() != initialMixinProcessorsSize || mixinConfigs.size() != initialMixinConfigsSize) {
            return true;
        }
        synchronized (invalidClasses) {
            return invalidClasses.size() != initialInvalidSize;
        }
    }

    ModuleEntry moduleForClass(String binaryName) {
        String pkg = packageOf(binaryName);
        if (pkg == null) {
            return null;
        }
        Object resolved = packageLookup.get(pkg);
        if (!(resolved instanceof ResolvedModule rm)) {
            return null;
        }
        return modules.get(rm.name());
    }

    boolean isExcludedByPrefix(String binaryName) {
        return hasPrefix(binaryName, excludedPrefixes);
    }

    byte[] readRawBytes(ModuleEntry mod, String binaryName) throws Throwable {
        ModuleReader reader = mod.ref.open();
        try {
            return (byte[]) getClassBytesH.invokeExact(gameLoader, reader, mod.ref, binaryName);
        } finally {
            reader.close();
        }
    }

    boolean verifyUnsignedEntry(ModuleEntry mod, String binaryName, byte[] bytes) throws Throwable {
        if (!mod.signed) {
            return true;
        }
        String entryName = binaryName.replace('.', '/') + ".class";
        Object signers = verifySignersH.invokeExact(mod.provider, entryName, bytes);
        return signers == null;
    }

    ProtectionDomain findWitnessPd(ModuleEntry mod) throws Throwable {
        ProtectionDomain cached = mod.pd;
        if (cached != null) {
            return cached;
        }
        String[] candidates = mod.witnessCandidates;
        for (int i = 0; i < candidates.length; i++) {
            Class<?> c = (Class<?>) findLoadedH.invokeExact(gameLoader, candidates[i]);
            if (c != null && c.getClassLoader() == gameLoader && mod.name.equals(c.getModule().getName())) {
                ProtectionDomain pd = c.getProtectionDomain();
                mod.pd = pd;
                return pd;
            }
        }
        return null;
    }

    void ensurePackageDefined(ModuleEntry mod, String binaryName) throws Throwable {
        String pkg = packageOf(binaryName);
        if (pkg == null || gameLoader.getDefinedPackage(pkg) != null) {
            return;
        }
        @SuppressWarnings("unused")
        Package ignored = (Package) tryDefinePackageH.invokeExact(
                gameLoader, binaryName, mod.manifest, (Function<String, Attributes>) mod.attrLookup,
                (Function<String[], Package>) packageDefiner);
    }

    Class<?> defineDirect(ModuleEntry mod, String binaryName, byte[] bytes) throws Throwable {
        ProtectionDomain pd = mod.pd;
        Class<?> defined = (Class<?>) defineClassH.invokeExact(gameLoader, binaryName, bytes, 0, bytes.length, pd);
        if (trySetPackageModH != null && defined != null) {
            trySetPackageModH.invokeExact(defined.getPackage(), defined.getModule());
        }
        return defined;
    }

    void prewarmOnMain() {
        try {
            @SuppressWarnings("unused")
            Class<?> c = (Class<?>) findLoadedH.invokeExact(gameLoader, "java.lang.Object");
            @SuppressWarnings("unused")
            Object l = loadingLockH.invokeExact(gameLoader, "java.lang.Object");
            @SuppressWarnings("unused")
            ClassLoader fb = (ClassLoader) fallbackLoaderH.invokeExact((Object) gameLoader);
            stateChanged();
        } catch (Throwable ignored) {
        }
    }

    static MethodHandles.Lookup openAndLookup(Instrumentation inst, Class<?> target) throws IllegalAccessException {
        return ModuleAccess.openAndLookup(inst, target);
    }

    static String packageOf(String binaryName) {
        int dot = binaryName.lastIndexOf('.');
        return dot <= 0 ? null : binaryName.substring(0, dot);
    }

    static boolean hasDigestInManifest(Manifest manifest, String binaryName) {
        if (manifest == null) {
            return false;
        }
        Attributes attrs = manifest.getAttributes(binaryName.replace('.', '/') + ".class");
        if (attrs == null) {
            return false;
        }
        for (Object k : attrs.keySet()) {
            if (String.valueOf(k).toUpperCase(Locale.ROOT).endsWith("-DIGEST")) {
                return true;
            }
        }
        return false;
    }

    static String verifyPureHandlesClass(Class<?> pluginClass) {
        String resource = pluginClass.getName().replace('.', '/') + ".class";
        ClassLoader cl = pluginClass.getClassLoader();
        try (InputStream in = cl == null ? ClassLoader.getSystemResourceAsStream(resource) : cl.getResourceAsStream(resource)) {
            if (in == null) {
                return "bytecode unreadable";
            }
            ClassNode cn = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(cn, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            MethodNode target = findMethod(cn, "handlesClass", "(Lorg/objectweb/asm/Type;ZLjava/lang/String;)Ljava/util/EnumSet;");
            if (target == null) {
                target = findMethod(cn, "handlesClass", "(Lorg/objectweb/asm/Type;Z)Ljava/util/EnumSet;");
            }
            if (target == null) {
                return "handlesClass not declared on class";
            }
            return verifyMethodPure(cn, target, 0, new HashSet<>());
        } catch (Throwable t) {
            return "audit error: " + t.getClass().getSimpleName();
        }
    }

    private static String verifyMethodPure(ClassNode cn, MethodNode m, int depth, Set<String> visited) {
        if (depth > 4) {
            return "helper call depth exceeded";
        }
        String sig = m.name + m.desc;
        if (!visited.add(sig)) {
            return "recursive call in " + sig;
        }
        if ((m.access & (Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_NATIVE)) != 0) {
            return "synchronized/native method " + sig;
        }
        for (AbstractInsnNode insn : m.instructions) {
            int op = insn.getOpcode();
            if (op == Opcodes.PUTFIELD || op == Opcodes.PUTSTATIC
                    || op == Opcodes.MONITORENTER || op == Opcodes.MONITOREXIT
                    || op == Opcodes.INVOKEDYNAMIC) {
                return "side-effect or indy opcode " + op + " in " + sig;
            }
            if (insn instanceof MethodInsnNode call) {
                if (call.owner.equals(cn.name)) {
                    MethodNode helper = findMethod(cn, call.name, call.desc);
                    if (helper == null) {
                        return "inherited/unknown self call " + call.name + call.desc;
                    }
                    String err = verifyMethodPure(cn, helper, depth + 1, visited);
                    if (err != null) {
                        return err;
                    }
                } else if (!isAllowedPureCall(call.owner, call.name)) {
                    return "disallowed call " + call.owner + "." + call.name;
                }
            }
        }
        return null;
    }

    private static boolean isAllowedPureCall(String owner, String name) {
        return switch (owner) {
            case "org/objectweb/asm/Type" -> name.equals("getClassName") || name.equals("getInternalName")
                    || name.equals("getDescriptor") || name.equals("equals") || name.equals("hashCode");
            case "java/lang/String", "java/lang/CharSequence" -> name.equals("startsWith") || name.equals("endsWith")
                    || name.equals("contains") || name.equals("equals") || name.equals("equalsIgnoreCase")
                    || name.equals("indexOf") || name.equals("lastIndexOf") || name.equals("substring")
                    || name.equals("length") || name.equals("isEmpty") || name.equals("charAt") || name.equals("replace");
            case "java/util/Objects" -> name.equals("equals") || name.equals("nonNull") || name.equals("isNull");
            case "java/util/Set", "java/util/HashSet", "java/util/Collection", "java/util/List", "java/util/ArrayList" ->
                    name.equals("contains") || name.equals("isEmpty") || name.equals("size") || name.equals("iterator");
            case "java/util/Map", "java/util/HashMap", "java/util/concurrent/ConcurrentHashMap" ->
                    name.equals("containsKey") || name.equals("get") || name.equals("getOrDefault") || name.equals("isEmpty");
            case "java/util/Iterator" -> name.equals("hasNext") || name.equals("next");
            case "java/util/EnumSet" -> name.equals("of") || name.equals("noneOf") || name.equals("allOf") || name.equals("copyOf");
            case "java/lang/Object" -> name.equals("equals") || name.equals("hashCode");
            default -> false;
        };
    }

    private static void probeLaunchPlugin(Instrumentation inst, Object plugin, List<String> plannedList,
                                          List<String> excludedPrefixes, Set<String> excludedClasses) throws Throwable {
        if (plannedList == null || plannedList.isEmpty()) {
            return;
        }
        ClassLoader spiLoader = findInterfaceLoader(plugin.getClass(), LPS_SPI);
        if (spiLoader == null) {
            spiLoader = plugin.getClass().getClassLoader();
        }
        Class<?> spi = Class.forName(LPS_SPI, false, spiLoader);
        Class<?> asmType = Class.forName("org.objectweb.asm.Type", false, spiLoader);
        MethodHandle getObjectType = openAndLookup(inst, asmType)
                .findStatic(asmType, "getObjectType", MethodType.methodType(asmType, String.class));
        MethodHandle handles = openAndLookup(inst, spi)
                .findVirtual(spi, "handlesClass", MethodType.methodType(EnumSet.class, asmType, boolean.class, String.class));

        String[] prefixes = excludedPrefixes.toArray(new String[0]);
        for (String name : plannedList) {
            if (excludedClasses.contains(name) || hasPrefix(name, prefixes)) {
                continue;
            }
            try {
                Object typeObj = getObjectType.invoke(name.replace('.', '/'));
                Object phases = handles.invoke(plugin, typeObj, false, "classloading");
                if (!(phases instanceof Set<?> set) || !set.isEmpty()) {
                    excludedClasses.add(name);
                }
            } catch (VirtualMachineError e) {
                throw e;
            } catch (Throwable t) {
                excludedClasses.add(name);
            }
        }
    }

    private static ClassLoader findInterfaceLoader(Class<?> cls, String ifaceName) {
        for (Class<?> k = cls; k != null; k = k.getSuperclass()) {
            for (Class<?> iface : k.getInterfaces()) {
                ClassLoader found = findIfaceRecursive(iface, ifaceName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static ClassLoader findIfaceRecursive(Class<?> iface, String ifaceName) {
        if (ifaceName.equals(iface.getName())) {
            return iface.getClassLoader();
        }
        for (Class<?> parent : iface.getInterfaces()) {
            ClassLoader found = findIfaceRecursive(parent, ifaceName);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static void populateWitnessCandidates(Map<String, ModuleEntry> modules, Map<?, ?> packageLookup,
                                                  List<String> plannedList) {
        if (plannedList == null || plannedList.isEmpty()) {
            return;
        }
        Map<String, List<String>> map = new HashMap<>();
        for (String name : plannedList) {
            String pkg = packageOf(name);
            if (pkg == null) {
                continue;
            }
            Object rm = packageLookup.get(pkg);
            if (!(rm instanceof ResolvedModule resolved)) {
                continue;
            }
            String modName = resolved.name();
            ModuleEntry entry = modules.get(modName);
            if (entry == null || entry.excludedReason != null) {
                continue;
            }
            List<String> list = map.computeIfAbsent(modName, k -> new ArrayList<>());
            if (list.size() < WITNESS_CANDIDATE_LIMIT) {
                list.add(name);
            }
        }
        for (Map.Entry<String, List<String>> e : map.entrySet()) {
            ModuleEntry mod = modules.get(e.getKey());
            if (mod != null) {
                mod.witnessCandidates = e.getValue().toArray(new String[0]);
            }
        }
    }

    private static String verifyManifestShape(Manifest man) {
        if (man == null) {
            return null;
        }
        if (man.getClass() != Manifest.class) {
            return "custom Manifest subclass: " + man.getClass().getName();
        }
        Attributes main = man.getMainAttributes();
        if (main == null || main.getClass() != Attributes.class) {
            return "custom main Attributes";
        }
        Map<String, Attributes> entries = man.getEntries();
        if (entries.getClass() != HashMap.class) {
            return "custom manifest entries map";
        }
        for (Object a : entries.values()) {
            if (a == null || a.getClass() != Attributes.class) {
                return "custom entry Attributes";
            }
        }
        return null;
    }

    private static boolean extendsClass(Class<?> cls, String superName) {
        for (Class<?> k = cls.getSuperclass(); k != null; k = k.getSuperclass()) {
            if (superName.equals(k.getName())) {
                return true;
            }
        }
        return false;
    }

    private static MethodHandle fieldGetter(MethodHandles.Lookup lookup, Class<?> owner, String name, String expectedType)
            throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        if (Modifier.isStatic(f.getModifiers()) || !expectedType.equals(f.getType().getName())) {
            throw new NoSuchFieldException(owner.getName() + "." + name + " has type " + f.getType().getName());
        }
        return lookup.unreflectGetter(f).asType(MethodType.methodType(Object.class, Object.class));
    }

    private static Field findField(Class<?> cls, String name) {
        try {
            return cls.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Field findDeclaredFieldHierarchy(Class<?> cls, String name) throws NoSuchFieldException {
        for (Class<?> k = cls; k != null; k = k.getSuperclass()) {
            try {
                return k.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(cls.getName() + "." + name);
    }

    private static MethodNode findMethod(ClassNode cn, String name, String desc) {
        for (MethodNode m : cn.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) {
                return m;
            }
        }
        return null;
    }

    private static void addDottedAll(Set<String> out, Collection<?> items) {
        if (items == null) {
            return;
        }
        for (Object o : items) {
            out.add(String.valueOf(o).replace('/', '.'));
        }
    }

    private static boolean hasPrefix(String name, String[] prefixes) {
        for (int i = 0; i < prefixes.length; i++) {
            if (name.startsWith(prefixes[i])) {
                return true;
            }
        }
        return false;
    }

    private static void appendSummary(StringBuilder sb, String part) {
        if (sb.length() > 0) {
            sb.append(", ");
        }
        sb.append(part);
    }

    private static boolean isPreviewEnabled() {
        try {
            for (String arg : java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if ("--enable-preview".equals(arg)) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }
}
