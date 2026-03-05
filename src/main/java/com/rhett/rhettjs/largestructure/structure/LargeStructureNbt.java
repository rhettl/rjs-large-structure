package com.rhett.rhettjs.largestructure.structure;

import com.rhett.rhettjs.largestructure.api.*;
import com.rhett.rhettjs.largestructure.internal.*;
import net.minecraft.nbt.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Multi-piece grid operations for large structures.
 *
 * <p>Large structures are stored as a grid of piece files:
 * <pre>
 *   world/generated/&lt;namespace&gt;/structures/rjs-large/&lt;name&gt;/X_Y_Z.nbt
 * </pre>
 *
 * <p>Delegates single-piece capture/place/load to {@link StructureNbt}.
 * Does NOT need a direct {@link WorldOperations} reference — it goes through {@link StructureNbt}.
 */
public final class LargeStructureNbt {

    private static final Logger LOG = Logger.getLogger(LargeStructureNbt.class.getName());

    private final StructureNbt structureNbt;
    private final Path structuresBase;
    private final Executor executor;
    private final TemplateSource templateSource;
    private final LargeStructureBackup backup;

    /**
     * @param structureNbt    Single-piece operations delegate
     * @param structuresBase  {@code world/generated/} path
     * @param backupsBase     {@code world/backups/structures/} path
     * @param executor        Executor for blocking I/O
     * @param templateSource  Lists all known structure templates
     */
    public LargeStructureNbt(
            StructureNbt structureNbt,
            Path structuresBase,
            Path backupsBase,
            Executor executor,
            TemplateSource templateSource
    ) {
        this.structureNbt = structureNbt;
        this.structuresBase = structuresBase;
        this.executor = executor;
        this.templateSource = templateSource;
        this.backup = new LargeStructureBackup(structuresBase, backupsBase);
    }

    // ---- Capture ----

    /** Capture a large region (default options). */
    public CompletableFuture<Void> capture(int[] pos1, int[] pos2, String name) {
        return capture(pos1, pos2, name, CaptureOptions.defaults());
    }

    /** Capture a large region, splitting it into a grid of piece files. */
    public CompletableFuture<Void> capture(int[] pos1, int[] pos2, String name, CaptureOptions opts) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            String namespace = parsed[0];
            String baseName  = parsed[1];
            StructurePaths.validateStructureName(baseName);

            int minX = Math.min(pos1[0], pos2[0]), maxX = Math.max(pos1[0], pos2[0]);
            int minY = Math.min(pos1[1], pos2[1]), maxY = Math.max(pos1[1], pos2[1]);
            int minZ = Math.min(pos1[2], pos2[2]), maxZ = Math.max(pos1[2], pos2[2]);

            int psx = opts.pieceSize().x(), psy = opts.pieceSize().y(), psz = opts.pieceSize().z();
            int totalX = maxX - minX + 1, totalY = maxY - minY + 1, totalZ = maxZ - minZ + 1;
            int gridMaxX = (totalX - 1) / psx, gridMaxY = (totalY - 1) / psy, gridMaxZ = (totalZ - 1) / psz;

            LOG.fine(() -> "[LargeStructureNbt] Capturing " + name +
                           " — " + totalX + "x" + totalY + "x" + totalZ +
                           " → " + (gridMaxX+1) + "x" + (gridMaxY+1) + "x" + (gridMaxZ+1) + " pieces");

            backup.backup(namespace, baseName);
            clearPieceDir(namespace, baseName);

            List<CompletableFuture<Void>> captureFutures = new ArrayList<>();
            for (int gx = 0; gx <= gridMaxX; gx++) {
                for (int gy = 0; gy <= gridMaxY; gy++) {
                    for (int gz = 0; gz <= gridMaxZ; gz++) {
                        int pMinX = minX + gx * psx, pMinY = minY + gy * psy, pMinZ = minZ + gz * psz;
                        int pMaxX = Math.min(pMinX + psx - 1, maxX);
                        int pMaxY = Math.min(pMinY + psy - 1, maxY);
                        int pMaxZ = Math.min(pMinZ + psz - 1, maxZ);

                        String pieceName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR +
                                           "/" + baseName + "/" + gx + "_" + gy + "_" + gz;
                        captureFutures.add(structureNbt.capture(
                                new int[]{pMinX, pMinY, pMinZ},
                                new int[]{pMaxX, pMaxY, pMaxZ},
                                pieceName, opts.dimension()));
                    }
                }
            }

            CompletableFuture.allOf(captureFutures.toArray(new CompletableFuture[0]))
                    .whenComplete((v, err) -> {
                        if (err != null) { future.completeExceptionally(err); return; }
                        try {
                            patchOriginMetadata(namespace, baseName);
                            future.complete(null);
                        } catch (Exception e) {
                            future.completeExceptionally(e);
                        }
                    });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Place ----

    /** Place a large structure (default options). */
    public CompletableFuture<Void> place(int[] pos, String name) {
        return place(pos, name, PlaceOptions.defaults());
    }

    /** Place a large structure by reassembling and placing each piece. */
    public CompletableFuture<Void> place(int[] pos, String name, PlaceOptions opts) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    String[] parsed = StructurePaths.parseStructureName(name);
                    String namespace = parsed[0], baseName = parsed[1];

                    String prefix = StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/";
                    List<String> pieceNames = templateSource.listTemplates().stream()
                            .filter(loc -> loc.namespace().equals(namespace) && loc.path().startsWith(prefix))
                            .map(loc -> loc.path().substring(prefix.length()))
                            .filter(p -> !p.isBlank())
                            .toList();

                    if (pieceNames.isEmpty()) {
                        future.completeExceptionally(new IllegalArgumentException(
                                "Large structure not found or has no pieces: " + name));
                        return;
                    }

                    continuePlacement(namespace, baseName, pieceNames, pos, opts, future);
                } catch (Exception e) {
                    future.completeExceptionally(e);
                }
            });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Listing ----

    /** List all large structures (all namespaces). */
    public CompletableFuture<List<String>> list() {
        return list(null);
    }

    /** List large structures, optionally filtered by namespace. */
    public CompletableFuture<List<String>> list(String namespace) {
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    String prefix = StructurePaths.RJS_LARGE_SUBDIR + "/";
                    List<String> results = templateSource.listTemplates().stream()
                            .filter(loc -> namespace == null || loc.namespace().equals(namespace))
                            .filter(loc -> loc.path().startsWith(prefix))
                            .map(loc -> {
                                String[] parts = loc.path().split("/");
                                return parts.length >= 2 ? loc.namespace() + ":" + parts[1] : null;
                            })
                            .filter(Objects::nonNull)
                            .distinct()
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

    // ---- Remove ----

    /** Remove all piece files for a large structure (with backup). */
    public CompletableFuture<Void> remove(String name) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            String namespace = parsed[0], baseName = parsed[1];
            Path largeDir = largeDir(namespace, baseName);
            if (!Files.isDirectory(largeDir)) {
                future.complete(null);
                return future;
            }
            backup.backup(namespace, baseName);
            try (Stream<Path> walk = Files.walk(largeDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.delete(p); } catch (IOException ignored) {}
                });
            }
            future.complete(null);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Size ----

    /** Get the total bounding-box size of a large structure. */
    public CompletableFuture<StructureSize> getSize(String name) {
        CompletableFuture<StructureSize> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            String namespace = parsed[0], baseName = parsed[1];
            Path largeDir = largeDir(namespace, baseName);
            if (!Files.isDirectory(largeDir)) {
                future.completeExceptionally(
                        new IllegalArgumentException("Large structure not found: " + name));
                return future;
            }

            String originName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/0_0_0";
            structureNbt.load(originName).whenComplete((originData, err) -> {
                if (err != null) { future.completeExceptionally(err); return; }
                try {
                    int[] maxGrid = maxGridCoords(largeDir);
                    String maxName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName +
                                     "/" + maxGrid[0] + "_" + maxGrid[1] + "_" + maxGrid[2];
                    structureNbt.load(maxName).whenComplete((maxData, err2) -> {
                        if (err2 != null) { future.completeExceptionally(err2); return; }
                        StructureSize os = originData.size(), ms = maxData.size();
                        future.complete(new StructureSize(
                                maxGrid[0] * os.x() + ms.x(),
                                maxGrid[1] * os.y() + ms.y(),
                                maxGrid[2] * os.z() + ms.z()));
                    });
                } catch (Exception e) {
                    future.completeExceptionally(e);
                }
            });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Block operations ----

    /** Replace blocks across all pieces of a large structure. */
    public CompletableFuture<Void> blocksReplace(String name, Map<String, String> replacements) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            String[] parsed = StructurePaths.parseStructureName(name);
            String namespace = parsed[0], baseName = parsed[1];
            Path largeDir = largeDir(namespace, baseName);
            if (!Files.isDirectory(largeDir)) {
                future.completeExceptionally(
                        new IllegalArgumentException("Large structure not found: " + name));
                return future;
            }

            backup.backup(namespace, baseName);
            List<String> pieceNames = listPieceNames(largeDir);
            if (pieceNames.isEmpty()) {
                future.completeExceptionally(
                        new IllegalArgumentException("Large structure has no pieces: " + name));
                return future;
            }

            // Use load + saveSkipBackup per piece — the whole directory is already backed up above,
            // so we must not trigger another per-file backup via the public blocksReplace().
            List<CompletableFuture<Void>> futs = pieceNames.stream()
                    .map(pn -> {
                        String pieceName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/" + pn;
                        return structureNbt.load(pieceName).thenCompose(data -> {
                            List<StructureBlock> newBlocks = data.blocks().stream()
                                    .map(b -> {
                                        String newName = replacements.getOrDefault(b.name(), b.name());
                                        if (newName.equals(b.name())) return b;
                                        return new StructureBlock(b.x(), b.y(), b.z(), newName, b.properties(), b.blockEntityData());
                                    })
                                    .toList();
                            return structureNbt.saveSkipBackup(pieceName, data.withBlocks(newBlocks));
                        });
                    })
                    .toList();

            CompletableFuture.allOf(futs.toArray(new CompletableFuture[0]))
                    .whenComplete((v, err) -> {
                        if (err != null) { future.completeExceptionally(err); return; }
                        try {
                            updateMetadata(namespace, baseName, largeDir);
                            future.complete(null);
                        } catch (Exception e) {
                            future.completeExceptionally(e);
                        }
                    });
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- Backup / Restore ----

    public CompletableFuture<List<String>> listBackups(String name) {
        String[] parsed = StructurePaths.parseStructureName(name);
        return backup.listBackups(parsed[0], parsed[1]);
    }

    public CompletableFuture<Void> restoreBackup(String name) {
        return restoreBackup(name, null);
    }

    public CompletableFuture<Void> restoreBackup(String name, String timestamp) {
        String[] parsed = StructurePaths.parseStructureName(name);
        return backup.restoreBackup(parsed[0], parsed[1], timestamp);
    }

    // ---- private helpers ----

    private void continuePlacement(
            String namespace, String baseName, List<String> pieceNames,
            int[] pos, PlaceOptions opts, CompletableFuture<Void> future
    ) {
        String originName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/0_0_0";
        structureNbt.load(originName).whenComplete((originData, err) -> {
            if (err != null) { future.completeExceptionally(err); return; }
            try {
                StructureSize os = originData.size();
                int[] basePos = pos;
                if (opts.centered()) {
                    int[] maxGrid = maxGridFromNames(pieceNames);
                    // brief blocking load for centering math (same pattern as Kotlin source)
                    String maxName = namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName +
                                     "/" + maxGrid[0] + "_" + maxGrid[1] + "_" + maxGrid[2];
                    StructureSize ms = structureNbt.load(maxName).get().size();
                    int totalX = maxGrid[0] * os.x() + ms.x();
                    int totalZ = maxGrid[2] * os.z() + ms.z();
                    basePos = new int[]{pos[0] - totalX / 2, pos[1], pos[2] - totalZ / 2};
                }

                Function<int[], int[]> posCalc = RotationHelper.createPositionCalculator(
                        basePos, opts.rotation(), new int[]{os.x(), os.y(), os.z()});

                List<CompletableFuture<Void>> placeFutures = new ArrayList<>();
                for (String pieceName : pieceNames) {
                    int[] grid = parseGridCoords(pieceName);
                    if (grid == null) continue;
                    int[] worldPos = posCalc.apply(grid);
                    placeFutures.add(structureNbt.place(
                            worldPos,
                            namespace + ":" + StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/" + pieceName,
                            opts.dimension(), opts));
                }

                CompletableFuture.allOf(placeFutures.toArray(new CompletableFuture[0]))
                        .whenComplete((v, err2) -> {
                            if (err2 != null) future.completeExceptionally(err2);
                            else future.complete(null);
                        });
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
    }

    private Path largeDir(String namespace, String baseName) {
        return structuresBase
                .resolve(namespace)
                .resolve(StructurePaths.STRUCTURES_DIR)
                .resolve(StructurePaths.RJS_LARGE_SUBDIR)
                .resolve(baseName);
    }

    private void clearPieceDir(String namespace, String baseName) throws IOException {
        Path dir = largeDir(namespace, baseName);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> stream = Files.list(dir)) {
                for (Path p : stream.filter(f -> f.toString().endsWith(".nbt")).toList()) {
                    Files.delete(p);
                }
            }
        }
    }

    private List<String> listPieceNames(Path largeDir) {
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(largeDir)) {
            stream.filter(p -> p.toString().endsWith(".nbt") && Files.isRegularFile(p))
                  .map(p -> {
                      String fn = p.getFileName().toString();
                      return fn.endsWith(".nbt") ? fn.substring(0, fn.length() - 4) : fn;
                  })
                  .forEach(names::add);
        } catch (IOException ignored) {}
        return names;
    }

    private int[] maxGridCoords(Path largeDir) {
        int[] max = {0, 0, 0};
        try (Stream<Path> stream = Files.list(largeDir)) {
            stream.filter(p -> p.toString().endsWith(".nbt") && Files.isRegularFile(p))
                  .forEach(p -> {
                      String fn = p.getFileName().toString();
                      String base = fn.endsWith(".nbt") ? fn.substring(0, fn.length() - 4) : fn;
                      int[] grid = parseGridCoords(base);
                      if (grid != null) {
                          max[0] = Math.max(max[0], grid[0]);
                          max[1] = Math.max(max[1], grid[1]);
                          max[2] = Math.max(max[2], grid[2]);
                      }
                  });
        } catch (IOException ignored) {}
        return max;
    }

    private int[] maxGridFromNames(List<String> pieceNames) {
        int[] max = {0, 0, 0};
        for (String pn : pieceNames) {
            int[] g = parseGridCoords(pn);
            if (g != null) {
                max[0] = Math.max(max[0], g[0]);
                max[1] = Math.max(max[1], g[1]);
                max[2] = Math.max(max[2], g[2]);
            }
        }
        return max;
    }

    private static int[] parseGridCoords(String pieceName) {
        String[] parts = pieceName.split("_");
        if (parts.length != 3) return null;
        try {
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Patch 0_0_0.nbt with an empty {@code metadata.requires[]} after capture. */
    private void patchOriginMetadata(String namespace, String baseName) throws Exception {
        Path originPath = StructurePaths.getStructurePath(
                structuresBase, namespace,
                StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/0_0_0");
        if (!Files.isRegularFile(originPath)) {
            throw new IllegalStateException("Origin piece 0_0_0 not created for " + namespace + ":" + baseName);
        }
        CompoundTag nbt = NbtIo.readCompressed(originPath, NbtAccounter.unlimitedHeap());
        CompoundTag metadata = nbt.contains("metadata") ? nbt.getCompound("metadata") : new CompoundTag();
        metadata.put("requires", new ListTag());
        nbt.put("metadata", metadata);
        NbtIo.writeCompressed(nbt, originPath);
    }

    /** Rebuild {@code metadata.requires[]} in 0_0_0.nbt from all piece palettes. */
    private void updateMetadata(String namespace, String baseName, Path largeDir) throws Exception {
        Path originPath = StructurePaths.getStructurePath(
                structuresBase, namespace,
                StructurePaths.RJS_LARGE_SUBDIR + "/" + baseName + "/0_0_0");
        if (!Files.isRegularFile(originPath)) {
            LOG.warning("[LargeStructureNbt] 0_0_0.nbt not found for " + namespace + ":" + baseName);
            return;
        }

        CompoundTag originNbt = NbtIo.readCompressed(originPath, NbtAccounter.unlimitedHeap());
        Set<String> namespaces = new TreeSet<>();

        try (Stream<Path> stream = Files.list(largeDir)) {
            for (Path pieceFile : stream.filter(p -> p.toString().endsWith(".nbt")).toList()) {
                try {
                    CompoundTag pieceNbt = NbtIo.readCompressed(pieceFile, NbtAccounter.unlimitedHeap());
                    ListTag palette = pieceNbt.getList("palette", 10);
                    for (int i = 0; i < palette.size(); i++) {
                        String blockName = palette.getCompound(i).getString("Name");
                        int colon = blockName.indexOf(':');
                        String ns = colon >= 0 ? blockName.substring(0, colon) : blockName;
                        if (!"minecraft".equals(ns)) namespaces.add(ns);
                    }
                } catch (Exception e) {
                    LOG.warning("[LargeStructureNbt] Could not read palette from " + pieceFile.getFileName() + ": " + e.getMessage());
                }
            }
        }

        CompoundTag metadata = originNbt.contains("metadata") ? originNbt.getCompound("metadata") : new CompoundTag();
        ListTag requiresList = new ListTag();
        for (String ns : namespaces) requiresList.add(StringTag.valueOf(ns));
        metadata.put("requires", requiresList);
        originNbt.put("metadata", metadata);
        NbtIo.writeCompressed(originNbt, originPath);

        LOG.fine("[LargeStructureNbt] Updated metadata.requires for " + namespace + ":" + baseName + ": " + namespaces);
    }
}
