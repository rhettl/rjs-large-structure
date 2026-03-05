package com.rhett.rhettjs.largestructure.structure;

import com.rhett.rhettjs.largestructure.api.*;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class StructureNbtTest {

    // Run I/O synchronously so tests don't need thread coordination.
    private static final java.util.concurrent.Executor SYNC = Runnable::run;

    // Stub: no world access needed for file-only tests.
    private static final WorldOperations NO_OP_WORLD = new WorldOperations() {
        @Override
        public CompletableFuture<Void> captureBlocks(int[] pos1, int[] pos2, String name, String dimension) {
            return CompletableFuture.completedFuture(null);
        }
        @Override
        public CompletableFuture<Void> placeBlocks(int[] pos, String name, String dimension, PlaceOptions opts) {
            return CompletableFuture.completedFuture(null);
        }
    };

    @TempDir Path tempDir;

    private Path generatedDir;
    private Path backupsDir;
    private StructureNbt sut;

    @BeforeAll
    static void initMinecraft() {
        SharedConstants.tryDetectVersion();
    }

    @BeforeEach
    void setUp() {
        generatedDir = tempDir.resolve("generated");
        backupsDir   = tempDir.resolve("backups/structures");
        // TemplateSource returns empty list — tests that need it provide their own instance
        sut = new StructureNbt(generatedDir, backupsDir, SYNC, List::of, NO_OP_WORLD);
    }

    // ---- exists ----

    @Test
    void exists_falseWhenNotSaved() throws Exception {
        assertFalse(sut.exists("mymod:castle").get());
    }

    @Test
    void exists_trueAfterSave() throws Exception {
        sut.save("mymod:castle", simpleData()).get();
        assertTrue(sut.exists("mymod:castle").get());
    }

    // ---- save + load round-trip ----

    @Test
    void saveAndLoad_preservesSize() throws Exception {
        StructureData data = new StructureData(new StructureSize(10, 5, 8), List.of());
        sut.save("mymod:house", data).get();

        StructureData loaded = sut.load("mymod:house").get();
        assertEquals(10, loaded.size().x());
        assertEquals(5,  loaded.size().y());
        assertEquals(8,  loaded.size().z());
    }

    @Test
    void saveAndLoad_preservesBlocks() throws Exception {
        StructureBlock block = new StructureBlock(2, 1, 3,
                "minecraft:oak_log", Map.of("axis", "y"), null);
        StructureData data = new StructureData(new StructureSize(5, 5, 5), List.of(block));
        sut.save("mymod:log_test", data).get();

        StructureData loaded = sut.load("mymod:log_test").get();
        assertEquals(1, loaded.blocks().size());
        StructureBlock b = loaded.blocks().get(0);
        assertEquals("minecraft:oak_log", b.name());
        assertEquals("y", b.properties().get("axis"));
        assertEquals(2, b.x()); assertEquals(1, b.y()); assertEquals(3, b.z());
    }

    @Test
    void load_throwsForMissingStructure() {
        var future = sut.load("mymod:nonexistent");
        assertThrows(Exception.class, future::get);
    }

    // ---- remove ----

    @Test
    void remove_deletesFile() throws Exception {
        sut.save("mymod:to-delete", simpleData()).get();
        assertTrue(sut.exists("mymod:to-delete").get());

        sut.remove("mymod:to-delete").get();
        assertFalse(sut.exists("mymod:to-delete").get());
    }

    @Test
    void remove_silentForMissing() {
        assertDoesNotThrow(() -> sut.remove("mymod:ghost").get());
    }

    // ---- getSize ----

    @Test
    void getSize_returnsCorrectDimensions() throws Exception {
        sut.save("mymod:sized", new StructureData(new StructureSize(3, 7, 11), List.of())).get();
        StructureSize size = sut.getSize("mymod:sized").get();
        assertEquals(3, size.x()); assertEquals(7, size.y()); assertEquals(11, size.z());
    }

    // ---- blocksList ----

    @Test
    void blocksList_countsCorrectly() throws Exception {
        List<StructureBlock> blocks = List.of(
                new StructureBlock(0, 0, 0, "minecraft:stone", Map.of(), null),
                new StructureBlock(1, 0, 0, "minecraft:stone", Map.of(), null),
                new StructureBlock(2, 0, 0, "minecraft:dirt",  Map.of(), null)
        );
        sut.save("mymod:mix", new StructureData(new StructureSize(3, 1, 1), blocks)).get();

        Map<String, Integer> counts = sut.blocksList("mymod:mix").get();
        assertEquals(2, counts.get("minecraft:stone"));
        assertEquals(1, counts.get("minecraft:dirt"));
    }

    // ---- blocksReplace ----

    @Test
    void blocksReplace_substitutesBlockName() throws Exception {
        List<StructureBlock> blocks = List.of(
                new StructureBlock(0, 0, 0, "minecraft:stone",    Map.of(), null),
                new StructureBlock(1, 0, 0, "minecraft:oak_log",  Map.of(), null),
                new StructureBlock(2, 0, 0, "minecraft:stone",    Map.of(), null)
        );
        sut.save("mymod:replace_test", new StructureData(
                new StructureSize(3, 1, 1), blocks)).get();

        sut.blocksReplace("mymod:replace_test",
                Map.of("minecraft:stone", "minecraft:cobblestone")).get();

        StructureData updated = sut.load("mymod:replace_test").get();
        long cobble = updated.blocks().stream()
                .filter(b -> b.name().equals("minecraft:cobblestone")).count();
        long log = updated.blocks().stream()
                .filter(b -> b.name().equals("minecraft:oak_log")).count();
        assertEquals(2, cobble);
        assertEquals(1, log);
    }

    @Test
    void blocksReplace_unmappedBlocksUnchanged() throws Exception {
        StructureBlock block = new StructureBlock(0, 0, 0, "minecraft:dirt", Map.of(), null);
        sut.save("mymod:unchanged", new StructureData(
                new StructureSize(1, 1, 1), List.of(block))).get();

        sut.blocksReplace("mymod:unchanged", Map.of("minecraft:stone", "minecraft:cobblestone")).get();

        StructureData updated = sut.load("mymod:unchanged").get();
        assertEquals("minecraft:dirt", updated.blocks().get(0).name());
    }

    // ---- list / listGenerated ----

    @Test
    void listGenerated_includesSavedStructure() throws Exception {
        sut.save("mymod:visible", simpleData()).get();
        List<String> names = sut.listGenerated("mymod").get();
        assertTrue(names.contains("mymod:visible"));
    }

    @Test
    void listGenerated_excludesRjsLargePieces() throws Exception {
        // Save a piece under the rjs-large prefix — should not appear in regular list
        sut.save("mymod:rjs-large/castle/0_0_0", simpleData()).get();
        List<String> names = sut.listGenerated("mymod").get();
        assertTrue(names.stream().noneMatch(n -> n.contains("rjs-large")));
    }

    @Test
    void list_usesTemplateSource() throws Exception {
        // TemplateSource that reports one template
        TemplateSource ts = () -> List.of(new TemplateLocation("mymod", "castle"));
        StructureNbt withSource = new StructureNbt(
                generatedDir, backupsDir, SYNC, ts, NO_OP_WORLD);

        List<String> names = withSource.list().get();
        assertEquals(List.of("mymod:castle"), names);
    }

    // ---- helpers ----

    private static StructureData simpleData() {
        return new StructureData(new StructureSize(1, 1, 1), List.of());
    }
}
