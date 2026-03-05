package com.rhett.rhettjs.largestructure.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StructurePathsTest {

    // ---- parseStructureName ----

    @Test
    void parseWithNamespace() {
        String[] result = StructurePaths.parseStructureName("mymod:castle");
        assertArrayEquals(new String[]{"mymod", "castle"}, result);
    }

    @Test
    void parseWithoutNamespace_defaultsToMinecraft() {
        String[] result = StructurePaths.parseStructureName("castle");
        assertArrayEquals(new String[]{"minecraft", "castle"}, result);
    }

    @Test
    void parseWithSubpath() {
        String[] result = StructurePaths.parseStructureName("mymod:buildings/castle");
        assertArrayEquals(new String[]{"mymod", "buildings/castle"}, result);
    }

    @Test
    void parseUsesFirstColonOnly() {
        // "a:b:c" → namespace="a", name="b:c"  (ResourceLocation convention)
        String[] result = StructurePaths.parseStructureName("a:b:c");
        assertArrayEquals(new String[]{"a", "b:c"}, result);
    }

    // ---- getStructurePath ----

    @Test
    void getStructurePath_simpleFile(@TempDir Path base) {
        Path result = StructurePaths.getStructurePath(base, "mymod", "castle");
        assertEquals(base.resolve("mymod/structures/castle.nbt"), result);
    }

    @Test
    void getStructurePath_subpath(@TempDir Path base) {
        Path result = StructurePaths.getStructurePath(base, "mymod", "buildings/castle");
        assertEquals(base.resolve("mymod/structures/buildings/castle.nbt"), result);
    }

    @Test
    void getStructurePath_largePiece(@TempDir Path base) {
        Path result = StructurePaths.getStructurePath(base, "mymod",
                StructurePaths.RJS_LARGE_SUBDIR + "/castle/0_0_0");
        assertEquals(base.resolve("mymod/structures/rjs-large/castle/0_0_0.nbt"), result);
    }

    // ---- validateStructureName ----

    @Test
    void validateAcceptsLowercase() {
        assertDoesNotThrow(() -> StructurePaths.validateStructureName("castle"));
    }

    @Test
    void validateAcceptsNumbers() {
        assertDoesNotThrow(() -> StructurePaths.validateStructureName("castle123"));
    }

    @Test
    void validateAcceptsSlashDotDashUnderscore() {
        assertDoesNotThrow(() -> StructurePaths.validateStructureName("my/sub.dir-name_1"));
    }

    @Test
    void validateRejectsUppercase() {
        assertThrows(IllegalArgumentException.class,
                () -> StructurePaths.validateStructureName("Castle"));
    }

    @Test
    void validateRejectsSpace() {
        assertThrows(IllegalArgumentException.class,
                () -> StructurePaths.validateStructureName("my castle"));
    }

    @Test
    void validateRejectsSpecialChars() {
        assertThrows(IllegalArgumentException.class,
                () -> StructurePaths.validateStructureName("castle!"));
    }

    // ---- isValidStructureName ----

    @Test
    void isValid_trueForValidName() {
        assertTrue(StructurePaths.isValidStructureName("my_castle.v2"));
    }

    @Test
    void isValid_falseForUppercase() {
        assertFalse(StructurePaths.isValidStructureName("Castle"));
    }

    // ---- constants ----

    @Test
    void constants() {
        assertEquals("structures", StructurePaths.STRUCTURES_DIR);
        assertEquals("rjs-large", StructurePaths.RJS_LARGE_SUBDIR);
    }
}
