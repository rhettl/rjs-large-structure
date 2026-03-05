package com.rhett.rhettjs.largestructure.api;

import java.util.concurrent.CompletableFuture;

/**
 * World I/O operations injected by the consumer.
 *
 * <p>The library handles naming, grid splitting, backup, and metadata; the
 * consumer provides actual block I/O backed by Minecraft's structure system.
 *
 * <p>All methods must be safe to call from any thread; implementations are
 * responsible for dispatching to the server main thread as needed.
 */
public interface WorldOperations {

    /**
     * Capture a region of blocks and save it as a named structure.
     *
     * @param pos1      Min corner [x, y, z]
     * @param pos2      Max corner [x, y, z]
     * @param name      Full structure name including namespace, e.g. {@code "minecraft:rjs-large/castle/0_0_0"}
     * @param dimension Dimension key, e.g. {@code "minecraft:overworld"}
     */
    CompletableFuture<Void> captureBlocks(int[] pos1, int[] pos2, String name, String dimension);

    /**
     * Place a named structure into the world.
     *
     * @param pos       Origin position [x, y, z]
     * @param name      Full structure name including namespace
     * @param dimension Dimension key
     * @param opts      Placement options (rotation, mode, etc.)
     */
    CompletableFuture<Void> placeBlocks(int[] pos, String name, String dimension, PlaceOptions opts);
}
