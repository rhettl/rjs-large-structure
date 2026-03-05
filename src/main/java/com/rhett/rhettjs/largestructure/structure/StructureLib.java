package com.rhett.rhettjs.largestructure.structure;

import com.rhett.rhettjs.largestructure.api.*;

import java.nio.file.Path;
import java.util.concurrent.Executor;

/**
 * Entry point for the rjs-large-structure library.
 *
 * <p>Construct one instance per server and hold on to it:
 * <pre>{@code
 * StructureLib lib = new StructureLib(
 *     server.getWorldPath(LevelResource.ROOT).resolve("generated"),
 *     server::execute,
 *     () -> server.getStructureManager().listTemplates()
 *             .map(loc -> new TemplateLocation(loc.getNamespace(), loc.getPath()))
 *             .collect(Collectors.toList()),
 *     new MyWorldOperations(server)
 * );
 * }</pre>
 *
 * <p>Then access the two sub-APIs:
 * <pre>{@code
 * lib.structure().capture(pos1, pos2, "minecraft:my_house", "minecraft:overworld");
 * lib.large().capture(pos1, pos2, "minecraft:my_large_build");
 * }</pre>
 */
public final class StructureLib {

    private final StructureNbt structureNbt;
    private final LargeStructureNbt largeStructureNbt;

    /**
     * @param worldGeneratedPath {@code server.getWorldPath(LevelResource.ROOT).resolve("generated")}
     * @param executor           Executor for blocking I/O. Use {@code server::execute} for main-thread dispatch.
     * @param templateSource     Lists all known structure templates.
     * @param worldOps           Consumer-provided block capture/place implementation.
     */
    public StructureLib(
            Path worldGeneratedPath,
            Executor executor,
            TemplateSource templateSource,
            WorldOperations worldOps
    ) {
        Path backupsBase = worldGeneratedPath.getParent().resolve("backups").resolve("structures");

        this.structureNbt = new StructureNbt(
                worldGeneratedPath, backupsBase, executor, templateSource, worldOps);
        this.largeStructureNbt = new LargeStructureNbt(
                structureNbt, worldGeneratedPath, backupsBase, executor, templateSource);
    }

    /** Single {@code .nbt} file operations. */
    public StructureNbt structure() { return structureNbt; }

    /** Multi-piece grid operations for large structures. */
    public LargeStructureNbt large() { return largeStructureNbt; }
}
