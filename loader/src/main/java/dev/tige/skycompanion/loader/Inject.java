package dev.tige.skycompanion.loader;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.entrypoint.EntrypointStorage;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.ModMetadataParser;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.Config;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Adds a mod jar to the running Fabric Loader after mod discovery, the way Fabric itself adds a mod
 * found in the mods folder: same metadata parser, same container class, its classes on the game class
 * path, its mixin configs and its entrypoints. Fabric has no public way to do this, so this class uses
 * Fabric Loader internals (written against 0.20.1). If a loader update changes them this throws, and
 * the loader falls back to putting the jar in the mods folder for the next start.
 * Must run in preLaunch: before any Minecraft class or mixin target is loaded and before the client
 * entrypoints and resource packs are set up.
 */
final class Inject {
	private Inject() {}

	/** Returns the mod id that was added. */
	@SuppressWarnings("unchecked")
	static String add(Path jar) throws Exception {
		FabricLoaderImpl loader = FabricLoaderImpl.INSTANCE;
		LoaderModMetadata meta;
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry e = zip.getEntry("fabric.mod.json");
			if (e == null) throw new IllegalStateException("no fabric.mod.json in " + jar.getFileName());
			try (InputStream in = zip.getInputStream(e)) {
				meta = ModMetadataParser.parseMetadata(in, jar.toString(), List.of(), new VersionOverrides(), loader.getDependencyOverrides(), false);
			}
		}
		String id = meta.getId();
		if (loader.isModLoaded(id)) throw new IllegalStateException(id + " is already loaded");

		Method createPlain = ModCandidateImpl.class.getDeclaredMethod("createPlain", List.class, LoaderModMetadata.class, boolean.class, Collection.class);
		createPlain.setAccessible(true);
		ModCandidateImpl candidate = (ModCandidateImpl) createPlain.invoke(null, List.of(jar), meta, false, List.of());
		ModContainerImpl container = new ModContainerImpl(candidate);

		List<ModContainerImpl> mods = (List<ModContainerImpl>) field(FabricLoaderImpl.class, "mods").get(loader);
		Map<String, ModContainerImpl> modMap = (Map<String, ModContainerImpl>) field(FabricLoaderImpl.class, "modMap").get(loader);
		EntrypointStorage entrypoints = (EntrypointStorage) field(FabricLoaderImpl.class, "entrypointStorage").get(loader);
		Map<String, net.fabricmc.loader.api.LanguageAdapter> adapters =
				(Map<String, net.fabricmc.loader.api.LanguageAdapter>) field(FabricLoaderImpl.class, "adapterMap").get(loader);

		FabricLauncherBase.getLauncher().addToClassPath(jar);
		mods.add(container);
		modMap.put(id, container);
		for (String provided : meta.getProvides()) modMap.put(provided, container);

		Collection<String> mixinConfigs = meta.getMixinConfigs(EnvType.CLIENT);
		for (String cfg : mixinConfigs) Mixins.addConfiguration(cfg);
		for (Config c : Mixins.getConfigs()) {
			if (!mixinConfigs.contains(c.getName())) continue;
			c.getConfig().decorate(FabricUtil.KEY_MOD_ID, id);
			c.getConfig().decorate(FabricUtil.KEY_COMPATIBILITY, FabricUtil.COMPATIBILITY_LATEST);
		}

		for (String key : meta.getEntrypointKeys()) {
			for (EntrypointMetadata ep : meta.getEntrypoints(key)) entrypoints.add(container, key, ep, adapters);
		}
		return id;
	}

	private static Field field(Class<?> c, String name) throws NoSuchFieldException {
		Field f = c.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}
}
