// NOTE: These example files are NOT compiled as part of the library.
// They reference Minecraft and NeoForge types that require the full server classpath.
// Copy/adapt this code into your own NeoForge mod.

package examples.neoforge;

import com.rhett.rhettjs.largestructure.structure.StructureLib;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Example: wiring {@link StructureLib} into a NeoForge mod's server lifecycle.
 *
 * <p>Call {@code NeoForgeStructureLibSetup.register(modEventBus)} once from your
 * mod constructor. After that, call {@code NeoForgeStructureLibSetup.get()} wherever
 * you need access to the library (command handlers, event listeners, etc.).
 */
public class NeoForgeStructureLibSetup {

    // Held as a static field because the library is server-scoped — one instance
    // per running server. Command handlers and event listeners can't easily receive
    // it as a constructor argument, so a static accessor is the standard NeoForge idiom.
    private static StructureLib structureLib;

    public static void register(IEventBus modEventBus) {
        // NeoForge has two separate event buses:
        //   - modEventBus: mod lifecycle events (FMLCommonSetupEvent, etc.) — fires once at startup
        //   - NeoForge.EVENT_BUS: game events (ServerStartedEvent, etc.) — fires each server run
        //
        // Server lifecycle events must go on NeoForge.EVENT_BUS, not modEventBus.
        // Registering on modEventBus would silently do nothing for these events.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NeoForgeStructureLibSetup::onServerStarted);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NeoForgeStructureLibSetup::onServerStopping);
    }

    /** Returns the active {@link StructureLib} instance.
     *  @throws IllegalStateException if called before the server has started. */
    public static StructureLib get() {
        if (structureLib == null) throw new IllegalStateException("Server not started");
        return structureLib;
    }

    private static void onServerStarted(ServerStartedEvent event) {
        // SERVER_STARTED fires after all datapacks and mod resources have been loaded.
        // We must NOT use ServerAboutToStartEvent here — the StructureTemplateManager
        // finishes indexing structures during datapack reload, which happens between
        // AboutToStart and Started. Initialising earlier would give incomplete template
        // discovery results from listTemplates().
        MinecraftServer server = event.getServer();
        structureLib = new StructureLib(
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
                new NeoForgeTemplateSource(server),

                // WorldOperations is where the actual block I/O lives — reading blocks
                // out of the world during capture, writing them back in during place.
                new NeoForgeWorldOperations(server)
        );
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        // Null out the lib when the server stops. The MinecraftServer instance is
        // torn down after STOPPING, so holding on to structureLib (which holds the
        // server reference) would prevent garbage collection. It would also leave
        // stale state if the server is restarted in the same JVM (common in dev).
        structureLib = null;
    }
}
