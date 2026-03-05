package com.rhett.rhettjs.largestructure.internal;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Backup and restore for large multi-piece structure directories.
 *
 * <p>Unlike single-file structure backups, this creates timestamped <em>directory</em> copies.
 * Retention policy: keeps the 5 most recent backups per structure.
 *
 * <p>Backup layout: {@code backupsBase/rjs-large/<name>.<timestamp>/X_Y_Z.nbt}
 *
 * <p>No Minecraft dependencies — pure {@code java.nio.file.*}.
 */
public final class LargeStructureBackup {

    private static final Logger LOG = Logger.getLogger(LargeStructureBackup.class.getName());
    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final int MAX_BACKUPS = 5;

    private final Path structuresBase;
    private final Path backupsBase;

    public LargeStructureBackup(Path structuresBase, Path backupsBase) {
        this.structuresBase = structuresBase;
        this.backupsBase = backupsBase;
    }

    /**
     * Back up a large structure directory before modification.
     * No-ops silently if the structure does not exist yet.
     *
     * @return {@code true} if a backup was created or there was nothing to back up;
     *         {@code false} on error
     */
    public boolean backup(String namespace, String baseName) {
        Path sourceDir = largeDir(namespace, baseName);
        if (!Files.isDirectory(sourceDir)) return true;

        List<Path> nbtFiles = new ArrayList<>();
        try (Stream<Path> stream = Files.list(sourceDir)) {
            stream.filter(p -> p.toString().endsWith(".nbt") && Files.isRegularFile(p))
                  .forEach(nbtFiles::add);
        } catch (IOException e) {
            LOG.warning("[LargeStructureBackup] Failed to list source dir — " + e.getMessage());
            return false;
        }
        if (nbtFiles.isEmpty()) return true;

        try {
            String timestamp = LocalDateTime.now().format(TS_FMT);
            Path backupDir = largBackupsBase().resolve(baseName + "." + timestamp);
            Files.createDirectories(backupDir);

            for (Path file : nbtFiles) {
                Files.copy(file, backupDir.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }

            LOG.fine(() -> "[LargeStructureBackup] Backed up " + namespace + ":" + baseName +
                           " → " + baseName + "." + timestamp + " (" + nbtFiles.size() + " pieces)");
            pruneBackups(baseName);
            return true;
        } catch (IOException e) {
            LOG.warning("[LargeStructureBackup] Failed to back up " + namespace + ":" + baseName + " — " + e.getMessage());
            return false;
        }
    }

    /**
     * List available backup timestamps for a large structure, newest first.
     */
    public CompletableFuture<List<String>> listBackups(String namespace, String baseName) {
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        try {
            Path base = largBackupsBase();
            if (!Files.exists(base)) {
                future.complete(List.of());
                return future;
            }
            String prefix = baseName + ".";
            List<String> timestamps = new ArrayList<>();
            try (Stream<Path> stream = Files.list(base)) {
                stream
                        .filter(Files::isDirectory)
                        .map(p -> p.getFileName().toString())
                        .filter(fn -> fn.startsWith(prefix))
                        .map(fn -> fn.substring(prefix.length()))
                        .sorted(Comparator.reverseOrder())
                        .forEach(timestamps::add);
            }
            future.complete(timestamps);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /**
     * Restore a large structure from a backup directory.
     *
     * @param timestamp specific timestamp, or {@code null} for the most recent backup
     */
    public CompletableFuture<Void> restoreBackup(String namespace, String baseName, String timestamp) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            Path base = largBackupsBase();
            if (!Files.exists(base)) {
                future.completeExceptionally(
                        new IllegalArgumentException("No backups found for " + namespace + ":" + baseName));
                return future;
            }

            Path backupDir;
            if (timestamp != null) {
                backupDir = base.resolve(baseName + "." + timestamp);
            } else {
                String prefix = baseName + ".";
                try (Stream<Path> stream = Files.list(base)) {
                    backupDir = stream
                            .filter(Files::isDirectory)
                            .filter(p -> p.getFileName().toString().startsWith(prefix))
                            .max(Comparator.comparing(p -> p.getFileName().toString()))
                            .orElse(null);
                }
            }

            if (backupDir == null || !Files.exists(backupDir)) {
                future.completeExceptionally(
                        new IllegalArgumentException("Backup not found for " + namespace + ":" + baseName));
                return future;
            }

            Path targetDir = largeDir(namespace, baseName);
            if (!Files.exists(targetDir)) Files.createDirectories(targetDir);

            // Remove existing pieces
            try (Stream<Path> stream = Files.list(targetDir)) {
                stream.filter(p -> p.toString().endsWith(".nbt") && Files.isRegularFile(p))
                      .forEach(p -> { try { Files.delete(p); } catch (IOException ignored) {} });
            }

            // Copy backup pieces
            try (Stream<Path> stream = Files.list(backupDir)) {
                for (Path file : stream.filter(p -> p.toString().endsWith(".nbt")).toList()) {
                    Files.copy(file, targetDir.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            LOG.fine(() -> "[LargeStructureBackup] Restored " + namespace + ":" + baseName +
                           " from " + backupDir.getFileName());
            future.complete(null);
        } catch (Exception e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    // ---- private ----

    private Path largeDir(String namespace, String baseName) {
        return structuresBase
                .resolve(namespace)
                .resolve(StructurePaths.STRUCTURES_DIR)
                .resolve(StructurePaths.RJS_LARGE_SUBDIR)
                .resolve(baseName);
    }

    private Path largBackupsBase() {
        return backupsBase.resolve(StructurePaths.RJS_LARGE_SUBDIR);
    }

    private void pruneBackups(String baseName) {
        Path base = largBackupsBase();
        if (!Files.exists(base)) return;

        String prefix = baseName + ".";
        List<Path> all = new ArrayList<>();
        try (Stream<Path> stream = Files.list(base)) {
            stream
                    .filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().startsWith(prefix))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .forEach(all::add);
        } catch (IOException e) {
            return;
        }

        for (int i = MAX_BACKUPS; i < all.size(); i++) {
            Path old = all.get(i);
            try (Stream<Path> walk = Files.walk(old)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.delete(p); } catch (IOException ignored) {}
                });
            } catch (IOException ignored) {}
            LOG.fine(() -> "[LargeStructureBackup] Pruned old backup: " + old.getFileName());
        }
    }
}
