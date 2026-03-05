package com.rhett.rhettjs.largestructure.nbt;

import com.rhett.rhettjs.largestructure.api.*;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NbtConversionTest {

    @BeforeAll
    static void initMinecraft() {
        // SharedConstants.getCurrentVersion() is called by createStructureNbt()
        // to write DataVersion. This initialises the version registry from the
        // version.json embedded in the Minecraft JAR.
        SharedConstants.tryDetectVersion();
    }

    // ---- round-trip: createStructureNbt → parseStructureNbt ----

    @Test
    void roundTrip_emptyStructure() {
        StructureData original = new StructureData(
                new StructureSize(5, 3, 7),
                List.of());

        StructureData parsed = NbtConversion.parseStructureNbt(
                NbtConversion.createStructureNbt(original));

        assertEquals(5, parsed.size().x());
        assertEquals(3, parsed.size().y());
        assertEquals(7, parsed.size().z());
        assertTrue(parsed.blocks().isEmpty());
        assertTrue(parsed.entities().isEmpty());
    }

    @Test
    void roundTrip_singleBlock() {
        StructureBlock block = new StructureBlock(1, 2, 3,
                "minecraft:stone", Map.of(), null);
        StructureData original = new StructureData(
                new StructureSize(10, 10, 10),
                List.of(block));

        StructureData parsed = NbtConversion.parseStructureNbt(
                NbtConversion.createStructureNbt(original));

        assertEquals(1, parsed.blocks().size());
        StructureBlock b = parsed.blocks().get(0);
        assertEquals(1, b.x());
        assertEquals(2, b.y());
        assertEquals(3, b.z());
        assertEquals("minecraft:stone", b.name());
        assertTrue(b.properties().isEmpty());
        assertNull(b.blockEntityData());
    }

    @Test
    void roundTrip_blockWithProperties() {
        StructureBlock block = new StructureBlock(0, 0, 0,
                "minecraft:oak_stairs",
                Map.of("facing", "north", "half", "bottom", "waterlogged", "false"),
                null);
        StructureData original = new StructureData(
                new StructureSize(1, 1, 1), List.of(block));

        StructureData parsed = NbtConversion.parseStructureNbt(
                NbtConversion.createStructureNbt(original));

        StructureBlock b = parsed.blocks().get(0);
        assertEquals("north",  b.properties().get("facing"));
        assertEquals("bottom", b.properties().get("half"));
        assertEquals("false",  b.properties().get("waterlogged"));
    }

    @Test
    void roundTrip_blockWithBlockEntityData() {
        Map<String, Object> beData = Map.of("CustomName", "My Chest", "Lock", "");
        StructureBlock block = new StructureBlock(0, 0, 0,
                "minecraft:chest", Map.of(), beData);
        StructureData original = new StructureData(
                new StructureSize(1, 1, 1), List.of(block));

        StructureData parsed = NbtConversion.parseStructureNbt(
                NbtConversion.createStructureNbt(original));

        StructureBlock b = parsed.blocks().get(0);
        assertNotNull(b.blockEntityData());
        assertEquals("My Chest", b.blockEntityData().get("CustomName"));
    }

    @Test
    void roundTrip_paletteDeduplication() {
        // Two blocks with the same block ID / properties → should share one palette entry
        StructureBlock b1 = new StructureBlock(0, 0, 0, "minecraft:stone", Map.of(), null);
        StructureBlock b2 = new StructureBlock(1, 0, 0, "minecraft:stone", Map.of(), null);
        StructureData original = new StructureData(
                new StructureSize(2, 1, 1), List.of(b1, b2));

        CompoundTag nbt = NbtConversion.createStructureNbt(original);
        assertEquals(1, nbt.getList("palette", 10).size(), "Two identical blocks share one palette entry");

        StructureData parsed = NbtConversion.parseStructureNbt(nbt);
        assertEquals(2, parsed.blocks().size());
        parsed.blocks().forEach(b -> assertEquals("minecraft:stone", b.name()));
    }

    @Test
    void roundTrip_metadata() {
        StructureData original = new StructureData(
                new StructureSize(1, 1, 1),
                List.of(),
                List.of(),
                Map.of("author", "rhett", "description", "A test structure"));

        StructureData parsed = NbtConversion.parseStructureNbt(
                NbtConversion.createStructureNbt(original));

        assertEquals("rhett", parsed.metadata().get("author"));
        assertEquals("A test structure", parsed.metadata().get("description"));
    }

    @Test
    void createStructureNbt_writesDataVersion() {
        StructureData data = new StructureData(new StructureSize(1, 1, 1), List.of());
        CompoundTag nbt = NbtConversion.createStructureNbt(data);
        assertTrue(nbt.contains("DataVersion"), "DataVersion must be present");
        assertTrue(nbt.getInt("DataVersion") > 0, "DataVersion must be positive");
    }

    // ---- parseStructureNbt accepts list-format size (StructureTemplate.save() output) ----

    @Test
    void parseStructureNbt_acceptsListFormatSize() {
        CompoundTag nbt = new CompoundTag();
        ListTag sizeList = new ListTag();
        sizeList.add(IntTag.valueOf(4));
        sizeList.add(IntTag.valueOf(5));
        sizeList.add(IntTag.valueOf(6));
        nbt.put("size", sizeList);
        nbt.put("palette", new ListTag());
        nbt.put("blocks", new ListTag());

        StructureData parsed = NbtConversion.parseStructureNbt(nbt);
        assertEquals(4, parsed.size().x());
        assertEquals(5, parsed.size().y());
        assertEquals(6, parsed.size().z());
    }

    @Test
    void parseStructureNbt_missingSize_throws() {
        CompoundTag nbt = new CompoundTag();
        nbt.put("palette", new ListTag());
        nbt.put("blocks", new ListTag());
        assertThrows(IllegalArgumentException.class, () -> NbtConversion.parseStructureNbt(nbt));
    }

    // ---- convertNbtTagToMap / convertMapToNbtTag ----

    @Test
    void convertNbtTagToMap_string() {
        assertEquals("hello", NbtConversion.convertNbtTagToMap(StringTag.valueOf("hello")));
    }

    @Test
    void convertNbtTagToMap_int() {
        assertEquals(42, NbtConversion.convertNbtTagToMap(IntTag.valueOf(42)));
    }

    @Test
    void convertNbtTagToMap_compound() {
        CompoundTag tag = new CompoundTag();
        tag.putString("key", "value");
        tag.putInt("num", 7);

        @SuppressWarnings("unchecked")
        var map = (java.util.Map<String, Object>) NbtConversion.convertNbtTagToMap(tag);
        assertEquals("value", map.get("key"));
        assertEquals(7, map.get("num"));
    }

    @Test
    void convertNbtTagToMap_list() {
        ListTag list = new ListTag();
        list.add(IntTag.valueOf(1));
        list.add(IntTag.valueOf(2));
        list.add(IntTag.valueOf(3));

        @SuppressWarnings("unchecked")
        var result = (java.util.List<Object>) NbtConversion.convertNbtTagToMap(list);
        assertEquals(List.of(1, 2, 3), result);
    }

    @Test
    void convertMapToNbtTag_stringAndInt() {
        CompoundTag result = NbtConversion.convertMapToNbtTag(
                Map.of("name", "test", "count", 5));
        assertEquals("test", result.getString("name"));
        assertEquals(5, result.getInt("count"));
    }
}
