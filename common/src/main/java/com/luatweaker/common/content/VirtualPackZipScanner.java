package com.luatweaker.common.content;

import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Handles discovery and streaming of assets and data packed into .zip LuaMods.
 *
 * <p>Listing only inspects zip entry names; bytes are read lazily when Minecraft
 * actually requests a resource, so large textures/sounds are never eagerly loaded
 * during pack discovery.</p>
 */
final class VirtualPackZipScanner {

    private static final String LUAMODS_DIR_NAME = "luamods";
    private static final byte[] EMPTY_BYTES = new byte[0];
    private static final String LOG_PREFIX = "[VirtualPack] ";
    private static final String ENTRY_SEPARATOR = "' entry '";
    private static final String MESSAGE_TAIL = "': ";

    private VirtualPackZipScanner() {
    }

    static List<File> zipFiles(File luaDir) {
        File luamodsDir = LUAMODS_DIR_NAME.equalsIgnoreCase(luaDir.getName())
                ? luaDir
                : new File(luaDir, LUAMODS_DIR_NAME);
        if (!luamodsDir.isDirectory()) {
            return List.of();
        }
        File[] zips = luamodsDir.listFiles(file ->
                file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".zip"));
        if (zips == null) {
            return List.of();
        }
        return Arrays.asList(zips);
    }

    /** True when any zip LuaMod contains the given pack-root-relative path. */
    static boolean hasEntry(File luaDir, String relativePath) {
        for (File zipFile : zipFiles(luaDir)) {
            if (zipHasEntry(zipFile, relativePath)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    static IoSupplier<InputStream> openZipResource(File luaDir, String relativePath) {
        for (File zipFile : zipFiles(luaDir)) {
            if (zipHasEntry(zipFile, relativePath)) {
                return () -> {
                    byte[] bytes = tryReadZipEntry(zipFile, relativePath);
                    return new ByteArrayInputStream(bytes != null ? bytes : EMPTY_BYTES);
                };
            }
        }
        return null;
    }

    private static boolean zipHasEntry(File zipFile, String entryName) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            ZipEntry entry = zip.getEntry(entryName);
            return entry != null && !entry.isDirectory();
        } catch (IOException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Failed to inspect zip '" + zipFile.getName() + MESSAGE_TAIL
                            + e.getMessage());
            return false;
        }
    }

    @Nullable
    static byte[] tryReadZipEntry(File zipFile, String entryName) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry != null && !entry.isDirectory()) {
                try (InputStream in = zip.getInputStream(entry)) {
                    return in.readAllBytes();
                }
            }
        } catch (IOException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Failed to read zip '" + zipFile.getName() + ENTRY_SEPARATOR
                            + entryName + MESSAGE_TAIL + e.getMessage());
        }
        return null;
    }

    static void collectZipNamespaces(File luaDir, PackType type, Set<String> namespaces) {
        for (File zipFile : zipFiles(luaDir)) {
            processZipNamespaces(zipFile, type, namespaces);
        }
    }

    private static void processZipNamespaces(File zipFile, PackType type, Set<String> namespaces) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            var entries = zip.entries();
            String prefix = type.getDirectory() + "/";
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith(prefix)) {
                    String rest = name.substring(prefix.length());
                    int slash = rest.indexOf('/');
                    if (slash > 0) {
                        namespaces.add(rest.substring(0, slash));
                    }
                }
            }
        } catch (IOException e) {
            // A corrupt zip must never break pack discovery for every other mod.
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Skipping unreadable zip '" + zipFile.getName() + MESSAGE_TAIL
                            + e.getMessage());
        }
    }

    static void collectFromZips(File luaDir, PackType type, String namespace, String prefix,
                                BiConsumer<ResourceLocation, IoSupplier<InputStream>> output,
                                IDatapackService datapackService) {
        String dirPrefix = type.getDirectory() + "/" + namespace + "/";
        for (File zipFile : zipFiles(luaDir)) {
            processZipEntries(zipFile, dirPrefix, namespace, prefix, output, datapackService);
        }
    }

    private static void processZipEntries(File zipFile, String dirPrefix, String namespace, String prefix,
                                          BiConsumer<ResourceLocation, IoSupplier<InputStream>> output,
                                          IDatapackService datapackService) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                handleZipEntry(zipFile, entry, dirPrefix, namespace, prefix, output, datapackService);
            }
        } catch (IOException e) {
            // A corrupt zip must never break pack discovery for every other mod.
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Skipping unreadable zip '" + zipFile.getName() + MESSAGE_TAIL
                            + e.getMessage());
        }
    }

    private static void handleZipEntry(File zipFile, ZipEntry entry, String dirPrefix, String namespace,
                                       String prefix, BiConsumer<ResourceLocation, IoSupplier<InputStream>> output,
                                       IDatapackService datapackService) {
        if (entry.isDirectory()) {
            return;
        }
        String name = entry.getName();
        if (!name.startsWith(dirPrefix)) {
            return;
        }
        String relativePath = name.substring(dirPrefix.length());
        if (!VirtualPackDirectoryScanner.matchesPrefix(relativePath, prefix)) {
            return;
        }
        if (datapackService != null && datapackService.hasData(name)) {
            return;
        }
        ResourceLocation rl = VirtualPackDirectoryScanner.safeResourceLocation(namespace, relativePath);
        if (rl != null) {
            output.accept(rl, () -> {
                byte[] bytes = tryReadZipEntry(zipFile, name);
                return new ByteArrayInputStream(bytes != null ? bytes : EMPTY_BYTES);
            });
        }
    }
}
