// NOTE: These example files are NOT compiled as part of the library.
// They reference Minecraft and NeoForge types that require the full server classpath.
// Copy/adapt this code into your own NeoForge mod.

package examples.neoforge;

import com.rhett.rhettjs.largestructure.api.TemplateLocation;
import com.rhett.rhettjs.largestructure.api.TemplateSource;
import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.stream.Collectors;

/**
 * NeoForge implementation of {@link TemplateSource}.
 *
 * <p>The library needs to know which structure files exist across all sources —
 * world/generated/, datapacks, and other mods' resources. Minecraft's
 * StructureTemplateManager already indexes all of these, so we delegate to it
 * rather than scanning the filesystem ourselves.
 *
 * <p>The library can't call server.getStructureManager() directly because it has
 * no compile-time dependency on Minecraft server types. TemplateSource is the
 * seam that lets us bridge that gap: the library defines the interface, and this
 * class (living in your mod) provides the Minecraft-aware implementation.
 *
 * <p>NeoForge uses Mojang mappings natively, so the method names here are identical
 * to the Fabric version — there is no intermediary remapping step to worry about.
 */
public class NeoForgeTemplateSource implements TemplateSource {

    private final MinecraftServer server;

    public NeoForgeTemplateSource(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public List<TemplateLocation> listTemplates() {
        return server.getStructureManager()
                     .listTemplates()
                     // Convert MC's ResourceLocation to the library's own TemplateLocation record.
                     // This prevents Minecraft types from leaking into library code — the library
                     // only ever sees plain strings, never ResourceLocation objects.
                     .map(loc -> new TemplateLocation(loc.getNamespace(), loc.getPath()))
                     .collect(Collectors.toList());
    }
}
