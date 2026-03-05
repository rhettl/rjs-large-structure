// NOTE: These example files are NOT compiled as part of the library.
// They reference Minecraft and NeoForge types that require the full server classpath.
// Copy/adapt this code into your own NeoForge mod.

package examples.neoforge;

import com.rhett.rhettjs.largestructure.api.PlaceOptions;
import com.rhett.rhettjs.largestructure.api.WorldOperations;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * NeoForge implementation of {@link WorldOperations}.
 *
 * <p>The library handles all the grid math — which piece to capture, at what world
 * coordinates, how to split a large region. This class handles the actual block I/O:
 * reading blocks out of the world (capture) and writing them back in (place).
 *
 * <p>Both operations run inside server.execute() because Minecraft's level data is
 * not thread-safe. Accessing it from any thread other than the server's main tick
 * thread is a concurrency bug, and MC will throw or corrupt state silently.
 * server.execute() schedules the lambda to run on the next server tick.
 *
 * <p>NeoForge uses Mojang mappings natively, so the block I/O code here is
 * identical to the Fabric version. The only difference between the two loaders
 * is how server lifecycle events are registered (see NeoForgeStructureLibSetup).
 */
public class NeoForgeWorldOperations implements WorldOperations {

    private final MinecraftServer server;

    public NeoForgeWorldOperations(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public CompletableFuture<Void> captureBlocks(int[] pos1, int[] pos2, String name, String dimension) {
        // Return immediately with an incomplete future. The actual work happens
        // on the main server thread. The future completes (or fails) later.
        CompletableFuture<Void> future = new CompletableFuture<>();
        server.execute(() -> {
            try {
                ServerLevel level = getLevel(dimension);
                if (level == null) {
                    future.completeExceptionally(new IllegalArgumentException("Unknown dimension: " + dimension));
                    return;
                }

                // Normalise to min/max — the library may pass corners in any order.
                int minX = Math.min(pos1[0], pos2[0]), maxX = Math.max(pos1[0], pos2[0]);
                int minY = Math.min(pos1[1], pos2[1]), maxY = Math.max(pos1[1], pos2[1]);
                int minZ = Math.min(pos1[2], pos2[2]), maxZ = Math.max(pos1[2], pos2[2]);

                BlockPos origin = new BlockPos(minX, minY, minZ);
                // BlockPos here is size, not a world position — confusing MC overload.
                BlockPos size   = new BlockPos(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);

                // getOrCreate: if the structure already exists in the manager, return it;
                // otherwise allocate a fresh empty template. We then overwrite it with
                // fillFromWorld, so the existing content doesn't matter.
                StructureTemplate template = server.getStructureManager().getOrCreate(parseResourceLocation(name));

                // Read the live world blocks into the in-memory template.
                // includeEntities=true captures paintings, armour stands, etc.
                // The null exclude-block argument means nothing is skipped.
                template.fillFromWorld(level, origin, size, /* includeEntities */ true, null);

                // Persist the in-memory template to world/generated/<namespace>/structures/<name>.nbt.
                // Without this call the capture only exists in memory and is lost on server restart.
                server.getStructureManager().save(parseResourceLocation(name));

                future.complete(null);
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    @Override
    public CompletableFuture<Void> placeBlocks(int[] pos, String name, String dimension, PlaceOptions opts) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        server.execute(() -> {
            try {
                ServerLevel level = getLevel(dimension);
                if (level == null) {
                    future.completeExceptionally(new IllegalArgumentException("Unknown dimension: " + dimension));
                    return;
                }

                // get() (not getOrCreate) — at placement time the file must already exist.
                // If it doesn't exist, we want an explicit error, not a blank template.
                Optional<StructureTemplate> templateOpt =
                        server.getStructureManager().get(parseResourceLocation(name));
                if (templateOpt.isEmpty()) {
                    future.completeExceptionally(
                            new IllegalArgumentException("Structure not found: " + name));
                    return;
                }

                StructurePlaceSettings settings = new StructurePlaceSettings()
                        .setRotation(toRotation(opts.rotation()))
                        // No mirroring — the library doesn't expose mirror as an option.
                        .setMirror(Mirror.NONE)
                        // Place entities (armour stands, item frames, etc.) that were captured.
                        .setIgnoreEntities(false);

                // placeInWorld takes two BlockPos arguments that look identical — they serve
                // different purposes:
                //   arg 3: the world anchor (where the structure's 0,0,0 maps to in the world)
                //   arg 4: the pivot for rotation/mirror transforms
                // By passing the same position for both, rotation happens around the placement
                // origin rather than some separate pivot point.
                templateOpt.get().placeInWorld(
                        level,
                        new BlockPos(pos[0], pos[1], pos[2]),  // world anchor
                        new BlockPos(pos[0], pos[1], pos[2]),  // rotation pivot
                        settings,
                        level.random,
                        // Block update flags. 2 = UPDATE_CLIENTS: sends the block change to
                        // connected players but skips physics neighbour updates (like sand falling).
                        // This avoids cascading block updates when placing large structures.
                        /* flags */ 2
                );

                future.complete(null);
            } catch (Exception e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    // ---- helpers ----

    private ServerLevel getLevel(String dimension) {
        // Minecraft stores each dimension as a separate ServerLevel instance.
        // There's no direct map lookup by string key, so we iterate.
        // getAllLevels() includes overworld, nether, end, and any custom dimensions.
        ResourceLocation dimKey = ResourceLocation.parse(dimension);
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().equals(dimKey)) return level;
        }
        return null;
    }

    private static ResourceLocation parseResourceLocation(String name) {
        // The library passes names as "namespace:path". ResourceLocation.parse() would
        // also work, but fromNamespaceAndPath gives a clearer error if the format is wrong.
        int colon = name.indexOf(':');
        if (colon >= 0) return ResourceLocation.fromNamespaceAndPath(name.substring(0, colon), name.substring(colon + 1));
        return ResourceLocation.withDefaultNamespace(name);
    }

    private static Rotation toRotation(int degrees) {
        // The library stores rotation as an integer for clean math (RotationHelper).
        // Minecraft uses an enum. Normalise first — ((x % 360) + 360) % 360 handles
        // negative values like -90 correctly, unlike plain % alone.
        return switch (((degrees % 360) + 360) % 360) {
            case 90  -> Rotation.CLOCKWISE_90;
            case 180 -> Rotation.CLOCKWISE_180;
            case 270 -> Rotation.COUNTERCLOCKWISE_90;
            default  -> Rotation.NONE;
        };
    }
}
