package com.rhett.rhettjs.largestructure.structure;

import com.rhett.rhettjs.largestructure.api.*;
import com.rhett.rhettjs.largestructure.internal.*;
import com.rhett.rhettjs.largestructure.nbt.NbtConversion;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Single {@code .nbt} file operations.
 *
 * <p>Handles load, save, list, capture (via {@link WorldOperations}), place, block analysis,
 * and backup/restore for individual structure files stored in {@code world/generated/}.
 */
public final class StructureNbt {

    private static final Logger LOG = Logger.getLogger(StructureNbt.class.getName());

    private final Path structuresBase;
    private final Executor executor;
    private final TemplateSource templateSource;
    private final WorldOperations worldOps;
    private final StructureBackup backup;

    /**
     * @param structuresBase  {@code world/generated/} path
     * @param backupsBase     {@code world/backups/structures/} path
     * @param executor        Executor for blocking I/O (e.g. wraps {@code server.execute})
     * @param templateSource  Lists all known structure templates
     * @param worldOps        Consumer-provided block capture/place implementation
     */
    public StructureNbt(
            Path structuresBase,
            Path backupsBase,
            Executor executor,
            TemplateSource templateSource,
            WorldOperations worldOps
    ) {
        this.structuresBase = structuresBase;
        this.executor = executor;
        this.templateSource = templateSource;
        this.worldOps = worldOps;
        this.backup = new StructureBackup(structuresBase, backupsBase);
    }

    // ---- Existence / listing ----

    /** @return {@code true} if the structure file exists in {@code world/generated/} */
    public CompletableFuture<Boolean> exists(String name) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            Path path = StructurePaths.getStructurePath(structuresBase, parsed[0], parsed[1]);
            future.complete(Files.isRegularFile(path));
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * List structures from the template registry (all sources: generated, datapacks, mods).
     * Excludes {@code rjs-large/} pieces.
     */
    public CompletableFuture<List<String>> list() {
        return list(null);
    }

    public CompletableFuture<List<String>> list(String namespace) {
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    List<String> results = templateSource.listTemplates().stream()
                            .filter(loc -> namespace == null || namespace.equals(loc.namespace()))
                            .filter(loc -> !loc.path().startsWith(StructurePaths.RJS_LARGE_SUBDIR + "/"))
                            .map(loc -> loc.namespace() + ":" + loc.path())
                            .sorted()
                            .toList();
                    future.complete(results);
                } catch (Exception e) {
                    future.completeExceptionally(e);
                }
            });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * List structures from {@code world/generated/} only. Excludes {@code rjs-large/} pieces.
     */
    public CompletableFuture<List<String>> listGenerated() {
        return listGenerated(null);
    }

    public CompletableFuture<List<String>> listGenerated(String namespace) {
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        try {
            if (!Files.exists(structuresBase)) {
                future.complete(List.of());
                return future;
            }
            List<String> results = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(structuresBase)) {
                walk.filter(p -> p.toString().endsWith(".nbt") && Files.isRegularFile(p))
                    .forEach(p -> {
                        Path rel = structuresBase.relativize(p);
                        List<String> parts = new ArrayList<>();
                        for (Path part : rel) parts.add(part.toString());
                        if (parts.size() < 3) return;
                        String ns = parts.get(0);
                        if (namespace != null && !namespace.equals(ns)) return;
                        String structPath = String.join("/", parts.subList(2, parts.size()));
                        String structName = structPath.endsWith(".nbt")
                                ? structPath.substring(0, structPath.length() - 4)
                                : structPath;
                        if (!structName.startsWith(StructurePaths.RJS_LARGE_SUBDIR + "/")) {
                            results.add(ns + ":" + structName);
                        }
                    });
            }
            results.sort(null);
            future.complete(results);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Load / save / remove ----

    /**
     * Load a structure using the template registry (world/generated, datapacks, mods).
     * Reads the raw .nbt file via {@code NbtIo} rather than StructureTemplateManager
     * so the library remains loader-agnostic.
     */
    public CompletableFuture<StructureData> load(String name) {
        CompletableFuture<StructureData> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    String[] parsed = StructurePaths.parseStructureName(name);
                    Path path = StructurePaths.getStructurePath(structuresBase, parsed[0], parsed[1]);
                    if (!Files.isRegularFile(path)) {
                        future.completeExceptionally(
                                new IllegalArgumentException("Structure not found: " + name));
                        return;
                    }
                    CompoundTag nbt = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
                    future.complete(NbtConversion.parseStructureNbt(nbt));
                } catch (Exception e) {
                    future.completeExceptionally(e);
                }
            });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * Save a structure to {@code world/generated/} (with automatic backup).
     */
    public CompletableFuture<Void> save(String name, StructureData data) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            StructurePaths.validateStructureName(parsed[1]);
            backup.backup(parsed[0], parsed[1]);

            Path path = StructurePaths.getStructurePath(structuresBase, parsed[0], parsed[1]);
            Files.createDirectories(path.getParent());
            CompoundTag nbt = NbtConversion.createStructureNbt(data);
            NbtIo.writeCompressed(nbt, path);

            LOG.fine(() -> "[StructureNbt] Saved " + name + " (" + data.blocks().size() + " blocks)");
            future.complete(null);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Internal save that skips backup (used by large structure piece captures). */
    CompletableFuture<Void> saveSkipBackup(String name, StructureData data) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            StructurePaths.validateStructureName(parsed[1]);

            Path path = StructurePaths.getStructurePath(structuresBase, parsed[0], parsed[1]);
            Files.createDirectories(path.getParent());
            CompoundTag nbt = NbtConversion.createStructureNbt(data);
            NbtIo.writeCompressed(nbt, path);
            future.complete(null);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Delete a structure file. */
    public CompletableFuture<Void> remove(String name) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            Path path = StructurePaths.getStructurePath(structuresBase, parsed[0], parsed[1]);
            if (Files.exists(path)) Files.delete(path);
            future.complete(null);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Get the dimensions of a structure. */
    public CompletableFuture<StructureSize> getSize(String name) {
        return load(name).thenApply(StructureData::size);
    }

    // ---- Capture / Place (delegates to WorldOperations) ----

    /** Capture a region and save it as a named structure (default options). */
    public CompletableFuture<Void> capture(int[] pos1, int[] pos2, String name, String dimension) {
        return capture(pos1, pos2, name, dimension, CaptureOptions.defaults());
    }

    /** Capture a region and save it as a named structure. */
    public CompletableFuture<Void> capture(int[] pos1, int[] pos2, String name, String dimension, CaptureOptions opts) {
        String[] parsed = StructurePaths.parseStructureName(name);
        StructurePaths.validateStructureName(parsed[1]);
        backup.backup(parsed[0], parsed[1]);
        return worldOps.captureBlocks(pos1, pos2, name, dimension);
    }

    /** Place a structure at a position (default options). */
    public CompletableFuture<Void> place(int[] pos, String name, String dimension) {
        return place(pos, name, dimension, PlaceOptions.defaults());
    }

    /** Place a structure at a position. */
    public CompletableFuture<Void> place(int[] pos, String name, String dimension, PlaceOptions opts) {
        return worldOps.placeBlocks(pos, name, dimension, opts);
    }

    // ---- Block operations ----

    /** Count each unique block ID in the structure. */
    public CompletableFuture<Map<String, Integer>> blocksList(String name) {
        return load(name).thenApply(data -> {
            Map<String, Integer> counts = new TreeMap<>();
            for (var block : data.blocks()) counts.merge(block.name(), 1, Integer::sum);
            return counts;
        });
    }

    /** Unique mod namespaces present in the structure. */
    public CompletableFuture<List<String>> blocksNamespaces(String name) {
        return load(name).thenApply(data -> data.blocks().stream()
                .map(b -> b.name().contains(":") ? b.name().substring(0, b.name().indexOf(':')) : b.name())
                .distinct().sorted().toList());
    }

    /** Replace block IDs in a structure file (with automatic backup). */
    public CompletableFuture<Void> blocksReplace(String name, Map<String, String> replacements) {
        return load(name).thenCompose(data -> {
            List<StructureBlock> newBlocks = data.blocks().stream()
                    .map(b -> {
                        String newName = replacements.getOrDefault(b.name(), b.name());
                        if (newName.equals(b.name())) return b;
                        return new StructureBlock(b.x(), b.y(), b.z(), newName, b.properties(), b.blockEntityData());
                    })
                    .toList();
            return save(name, data.withBlocks(newBlocks));
        });
    }

    // ---- Backup / Restore ----

    public CompletableFuture<List<String>> listBackups(String name) {
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            future.complete(backup.listBackups(parsed[0], parsed[1]));
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Restore the most recent backup. */
    public CompletableFuture<Void> restoreBackup(String name) {
        return restoreBackup(name, null);
    }

    public CompletableFuture<Void> restoreBackup(String name, String timestamp) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            boolean ok = backup.restoreBackup(parsed[0], parsed[1], timestamp);
            if (ok) future.complete(null);
            else future.completeExceptionally(
                    new IllegalArgumentException("Backup not found for " + name));
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- package-private accessors used by LargeStructureNbt ----

    Path structuresBase() { return structuresBase; }
}
