// NOTE: These example files are NOT compiled as part of the library.
// They reference Minecraft and Fabric types that require the full server classpath.
// Copy/adapt this code into your own Fabric mod.

package examples.fabric;

import com.rhett.rhettjs.largestructure.structure.StructureLib;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Example: wiring {@link StructureLib} into a Fabric mod's server lifecycle.
 *
 * <p>Call {@code FabricStructureLibSetup.register()} once from your mod initializer.
 * After that, call {@code FabricStructureLibSetup.get()} wherever you need access
 * to the library (command handlers, event listeners, etc.).
 */
public class FabricStructureLibSetup {

    // Held as a static field because the library is server-scoped — one instance
    // per running server. Command handlers and event listeners can't easily receive
    // it as a constructor argument, so a static accessor is the standard Fabric idiom.
    private static StructureLib structureLib;

    public static void register() {
        // SERVER_STARTED fires after all datapacks and mod resources have been loaded.
        // We must NOT use SERVER_STARTING here — the StructureTemplateManager finishes
        // indexing structures during datapack reload, which happens between STARTING
        // and STARTED. Initialising earlier would give incomplete template discovery.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            structureLib = createLib(server);
        });

        // Null out the lib when the server stops. The MinecraftServer instance is
        // torn down after STOPPING, so holding on to structureLib (which holds the
        // server reference) would prevent garbage collection. It would also leave
        // stale state if the server is restarted in the same JVM (common in dev).
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            structureLib = null;
        });
    }

    /** Returns the active {@link StructureLib} instance.
     *  @throws IllegalStateException if called before the server has started. */
    public static StructureLib get() {
        if (structureLib == null) throw new IllegalStateException("Server not started");
        return structureLib;
    }

    private static StructureLib createLib(MinecraftServer server) {
        return new StructureLib(
                // The root of the structure file tree. StructureLib appends namespace/
                // structures/ paths beneath this. LevelResource.ROOT is the world folder
                // (e.g. world/); generated/ is where Minecraft writes runtime structures.
                server.getWorldPath(LevelResource.ROOT).resolve("generated"),

                // The executor tells the library how to schedule blocking work.
                // server::execute queues the runnable to run on the next server tick,
                // which guarantees main-thread access for any world reads/writes.
                server::execute,

                // TemplateSource wraps getStructureManager().listTemplates() so the
                // library can discover structures without depending on Minecraft types.
                new FabricTemplateSource(server),

                // WorldOperations is where the actual block I/O lives — reading blocks
                // out of the world during capture, writing them back in during place.
                new FabricWorldOperations(server)
        );
    }
}
