package com.rhett.rhettjs.largestructure.internal;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Backup and restore for single-file structure NBT files.
 *
 * <p>Backup convention: {@code backupsBase/<namespace>/<name>.<timestamp>.nbt}
 *
 * <p>No Minecraft dependencies — pure {@code java.nio.file.*}.
 */
public final class StructureBackup {

    private static final Logger LOG = Logger.getLogger(StructureBackup.class.getName());
    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final int MAX_BACKUPS = 5;

    private final Path structuresBase;
    private final Path backupsBase;

    public StructureBackup(Path structuresBase, Path backupsBase) {
        this.structuresBase = structuresBase;
        this.backupsBase = backupsBase;
    }

    /**
     * Back up an existing structure file before modification.
     * No-ops silently if the file does not exist.
     *
     * @return {@code true} if a backup was created or there was nothing to back up;
     *         {@code false} on I/O error
     */
    public boolean backup(String namespace, String name) {
        Path source = StructurePaths.getStructurePath(structuresBase, namespace, name);
        if (!Files.exists(source) || !Files.isRegularFile(source)) return true;

        try {
            String timestamp = LocalDateTime.now().format(TS_FMT);
            Path backupDir = backupsBase.resolve(namespace);
            Files.createDirectories(backupDir);

            String backupFileName = name.replace("/", "__") + "." + timestamp + ".nbt";
            Path backupFile = backupDir.resolve(backupFileName);
            Files.copy(source, backupFile, StandardCopyOption.REPLACE_EXISTING);

            LOG.fine(() -> "[StructureBackup] Backed up " + namespace + ":" + name + " → " + backupFileName);
            pruneBackups(namespace, name);
            return true;
        } catch (IOException e) {
            LOG.warning("[StructureBackup] Failed to back up " + namespace + ":" + name + " — " + e.getMessage());
            return false;
        }
    }

    /**
     * List available backup timestamps for a structure, newest first.
     */
    public List<String> listBackups(String namespace, String name) {
        Path backupDir = backupsBase.resolve(namespace);
        if (!Files.exists(backupDir)) return List.of();

        String prefix = name.replace("/", "__") + ".";
        List<String> timestamps = new ArrayList<>();
        try (Stream<Path> stream = Files.list(backupDir)) {
            stream
                    .filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(fn -> fn.startsWith(prefix) && fn.endsWith(".nbt"))
                    .map(fn -> fn.substring(prefix.length(), fn.length() - ".nbt".length()))
                    .sorted(Comparator.reverseOrder())
                    .forEach(timestamps::add);
        } catch (IOException e) {
            LOG.warning("[StructureBackup] Failed to list backups for " + namespace + ":" + name + " — " + e.getMessage());
        }
        return timestamps;
    }

    /**
     * Restore a backup, overwriting the current structure file.
     *
     * @param timestamp specific timestamp, or {@code null} for the most recent backup
     * @return {@code true} on success, {@code false} if backup not found or I/O error
     */
    public boolean restoreBackup(String namespace, String name, String timestamp) {
        Path backupDir = backupsBase.resolve(namespace);
        if (!Files.exists(backupDir)) return false;

        String prefix = name.replace("/", "__") + ".";
        Path backupFile;
        if (timestamp != null) {
            backupFile = backupDir.resolve(prefix + timestamp + ".nbt");
        } else {
            try (Stream<Path> stream = Files.list(backupDir)) {
                backupFile = stream
                        .filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().startsWith(prefix) &&
                                     p.getFileName().toString().endsWith(".nbt"))
                        .max(Comparator.comparing(p -> p.getFileName().toString()))
                        .orElse(null);
            } catch (IOException e) {
                LOG.warning("[StructureBackup] Failed to find latest backup — " + e.getMessage());
                return false;
            }
        }

        if (backupFile == null || !Files.exists(backupFile)) return false;

        Path target = StructurePaths.getStructurePath(structuresBase, namespace, name);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(backupFile, target, StandardCopyOption.REPLACE_EXISTING);
            LOG.fine(() -> "[StructureBackup] Restored " + namespace + ":" + name +
                           " from " + backupFile.getFileName());
            return true;
        } catch (IOException e) {
            LOG.warning("[StructureBackup] Failed to restore " + namespace + ":" + name + " — " + e.getMessage());
            return false;
        }
    }

    // ---- private ----

    private void pruneBackups(String namespace, String name) {
        Path backupDir = backupsBase.resolve(namespace);
        if (!Files.exists(backupDir)) return;

        String prefix = name.replace("/", "__") + ".";
        List<Path> all = new ArrayList<>();
        try (Stream<Path> stream = Files.list(backupDir)) {
            stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith(prefix) &&
                                 p.getFileName().toString().endsWith(".nbt"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .forEach(all::add);
        } catch (IOException e) {
            return;
        }

        for (int i = MAX_BACKUPS; i < all.size(); i++) {
            Path old = all.get(i);
            try {
                Files.delete(old);
                LOG.fine(() -> "[StructureBackup] Pruned old backup: " + old.getFileName());
            } catch (IOException ignored) {}
        }
    }
}
