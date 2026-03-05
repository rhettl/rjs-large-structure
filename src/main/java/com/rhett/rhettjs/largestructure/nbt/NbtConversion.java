package com.rhett.rhettjs.largestructure.nbt;

import com.rhett.rhettjs.largestructure.api.*;
import net.minecraft.nbt.*;

import java.util.*;

/**
 * Utilities for converting between Minecraft NBT format and the library's model types.
 *
 * <p>All methods are static. No instance state.
 */
public final class NbtConversion {

    private NbtConversion() {}

    // ---- Structure NBT ↔ StructureData ----

    /**
     * Parse {@link StructureData} from a Minecraft structure NBT compound.
     * Accepts both the int-array format (our write format) and the list format
     * (used by {@code StructureTemplate.save()}).
     *
     * @throws IllegalArgumentException if required fields are missing or malformed
     */
    public static StructureData parseStructureNbt(CompoundTag nbt) {
        StructureSize size = parseSize(nbt);
        List<StructureBlock> blocks = parseBlocks(nbt);
        List<StructureEntity> entities = parseEntities(nbt);
        Map<String, Object> metadata = parseMetadata(nbt);
        return new StructureData(size, blocks, entities, metadata);
    }

    /**
     * Create a Minecraft structure NBT compound from {@link StructureData}.
     */
    public static CompoundTag createStructureNbt(StructureData data) {
        CompoundTag nbt = new CompoundTag();

        // Size
        nbt.putIntArray("size", new int[]{data.size().x(), data.size().y(), data.size().z()});

        // Palette (unique block states)
        List<PaletteEntry> palette = new ArrayList<>();
        Map<PaletteEntry, Integer> paletteIndex = new LinkedHashMap<>();
        for (StructureBlock block : data.blocks()) {
            PaletteEntry entry = new PaletteEntry(block.name(), block.properties());
            if (!paletteIndex.containsKey(entry)) {
                paletteIndex.put(entry, palette.size());
                palette.add(entry);
            }
        }

        ListTag paletteList = new ListTag();
        for (PaletteEntry entry : palette) {
            CompoundTag blockNbt = new CompoundTag();
            blockNbt.putString("Name", entry.name());
            if (!entry.properties().isEmpty()) {
                CompoundTag props = new CompoundTag();
                entry.properties().forEach(props::putString);
                blockNbt.put("Properties", props);
            }
            paletteList.add(blockNbt);
        }
        nbt.put("palette", paletteList);

        // Blocks
        ListTag blocksList = new ListTag();
        for (StructureBlock block : data.blocks()) {
            CompoundTag blockNbt = new CompoundTag();
            blockNbt.putIntArray("pos", new int[]{block.x(), block.y(), block.z()});
            PaletteEntry entry = new PaletteEntry(block.name(), block.properties());
            blockNbt.putInt("state", paletteIndex.getOrDefault(entry, 0));
            if (block.blockEntityData() != null) {
                blockNbt.put("nbt", convertMapToNbtTag(block.blockEntityData()));
            }
            blocksList.add(blockNbt);
        }
        nbt.put("blocks", blocksList);

        // Entities
        if (!data.entities().isEmpty()) {
            ListTag entitiesList = new ListTag();
            for (StructureEntity entity : data.entities()) {
                CompoundTag entityNbt = new CompoundTag();
                entityNbt.putIntArray("blockPos", entity.blockPos());
                ListTag posList = new ListTag();
                for (double d : entity.pos()) posList.add(DoubleTag.valueOf(d));
                entityNbt.put("pos", posList);
                entityNbt.put("nbt", convertMapToNbtTag(entity.nbt()));
                entitiesList.add(entityNbt);
            }
            nbt.put("entities", entitiesList);
        }

        // Metadata
        if (!data.metadata().isEmpty()) {
            CompoundTag metaNbt = new CompoundTag();
            data.metadata().forEach((k, v) -> metaNbt.putString(k, v.toString()));
            nbt.put("metadata", metaNbt);
        }

        nbt.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());

        return nbt;
    }

    // ---- NBT Tag ↔ Java map / primitives ----

    /**
     * Recursively convert a Minecraft {@link Tag} to plain Java objects
     * ({@link Map}, {@link List}, {@link String}, {@link Number}, etc.).
     */
    public static Object convertNbtTagToMap(Tag tag) {
        if (tag instanceof CompoundTag compound) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (String key : compound.getAllKeys()) {
                Tag child = compound.get(key);
                if (child != null) map.put(key, convertNbtTagToMap(child));
            }
            return map;
        } else if (tag instanceof ListTag list) {
            List<Object> result = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) result.add(convertNbtTagToMap(list.get(i)));
            return result;
        } else if (tag instanceof StringTag s)    { return s.getAsString(); }
        else if (tag instanceof IntTag i)         { return i.getAsInt(); }
        else if (tag instanceof ByteTag b)        { return (int) b.getAsByte(); }
        else if (tag instanceof ShortTag s)       { return (int) s.getAsShort(); }
        else if (tag instanceof LongTag l)        { return l.getAsLong(); }
        else if (tag instanceof FloatTag f)       { return f.getAsFloat(); }
        else if (tag instanceof DoubleTag d)      { return d.getAsDouble(); }
        else if (tag instanceof ByteArrayTag ba)  {
            List<Byte> list = new ArrayList<>();
            for (byte b : ba.getAsByteArray()) list.add(b);
            return list;
        } else if (tag instanceof IntArrayTag ia) {
            List<Integer> list = new ArrayList<>();
            for (int i : ia.getAsIntArray()) list.add(i);
            return list;
        } else if (tag instanceof LongArrayTag la) {
            List<Long> list = new ArrayList<>();
            for (long l : la.getAsLongArray()) list.add(l);
            return list;
        } else if (tag instanceof EndTag) {
            return null;
        } else {
            return tag.getAsString();
        }
    }

    /**
     * Convert a {@code Map<String, Object>} to a Minecraft {@link CompoundTag}.
     */
    public static CompoundTag convertMapToNbtTag(Map<String, Object> map) {
        CompoundTag compound = new CompoundTag();
        map.forEach((key, value) -> {
            if (value instanceof Map<?, ?> m) {
                @SuppressWarnings("unchecked")
                Map<String, Object> typedMap = (Map<String, Object>) m;
                compound.put(key, convertMapToNbtTag(typedMap));
            } else if (value instanceof List<?> list) {
                ListTag listTag = new ListTag();
                for (Object item : list) {
                    if (item instanceof Map<?, ?> m) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> typedMap = (Map<String, Object>) m;
                        listTag.add(convertMapToNbtTag(typedMap));
                    } else if (item instanceof Number n) {
                        listTag.add(IntTag.valueOf(n.intValue()));
                    } else if (item instanceof String s) {
                        listTag.add(StringTag.valueOf(s));
                    }
                    // skip unknown types
                }
                compound.put(key, listTag);
            } else if (value instanceof String s)   { compound.putString(key, s); }
            else if (value instanceof Integer i)    { compound.putInt(key, i); }
            else if (value instanceof Long l)       { compound.putLong(key, l); }
            else if (value instanceof Float f)      { compound.putFloat(key, f); }
            else if (value instanceof Double d)     { compound.putDouble(key, d); }
            else if (value instanceof Boolean b)    { compound.putBoolean(key, b); }
            else if (value instanceof Byte b)       { compound.putByte(key, b); }
            else if (value instanceof Short s)      { compound.putShort(key, s); }
            // skip unknown types
        });
        return compound;
    }

    // ---- private helpers ----

    private static StructureSize parseSize(CompoundTag nbt) {
        if (nbt.contains("size", 11)) { // TAG_INT_ARRAY
            int[] arr = nbt.getIntArray("size");
            return new StructureSize(arr[0], arr[1], arr[2]);
        } else if (nbt.contains("size", 9)) { // TAG_LIST
            ListTag list = nbt.getList("size", 3); // 3 = TAG_INT
            if (list.size() < 3) throw new IllegalArgumentException(
                    "Structure NBT 'size' list has " + list.size() + " elements, expected 3");
            return new StructureSize(list.getInt(0), list.getInt(1), list.getInt(2));
        } else {
            throw new IllegalArgumentException("Structure NBT missing 'size' field");
        }
    }

    private static List<StructureBlock> parseBlocks(CompoundTag nbt) {
        ListTag paletteList = nbt.getList("palette", 10); // 10 = CompoundTag
        List<PaletteEntry> palette = new ArrayList<>();
        for (int i = 0; i < paletteList.size(); i++) {
            CompoundTag blockNbt = paletteList.getCompound(i);
            String name = blockNbt.getString("Name");
            Map<String, String> properties = new LinkedHashMap<>();
            if (blockNbt.contains("Properties")) {
                CompoundTag props = blockNbt.getCompound("Properties");
                for (String key : props.getAllKeys()) properties.put(key, props.getString(key));
            }
            palette.add(new PaletteEntry(name, properties));
        }

        ListTag blocksList = nbt.getList("blocks", 10);
        List<StructureBlock> blocks = new ArrayList<>();
        for (int i = 0; i < blocksList.size(); i++) {
            CompoundTag blockNbt = blocksList.getCompound(i);
            int[] pos = parseIntTriple(blockNbt, "pos");
            if (pos == null) continue;

            int state = blockNbt.getInt("state");
            if (state < 0 || state >= palette.size()) continue;

            PaletteEntry entry = palette.get(state);
            Map<String, Object> blockEntityData = null;
            if (blockNbt.contains("nbt")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> bed = (Map<String, Object>) convertNbtTagToMap(blockNbt.getCompound("nbt"));
                blockEntityData = bed;
            }
            blocks.add(new StructureBlock(pos[0], pos[1], pos[2], entry.name(), entry.properties(), blockEntityData));
        }
        return blocks;
    }

    private static List<StructureEntity> parseEntities(CompoundTag nbt) {
        List<StructureEntity> entities = new ArrayList<>();
        if (!nbt.contains("entities", 9)) return entities;

        ListTag entitiesList = nbt.getList("entities", 10);
        for (int i = 0; i < entitiesList.size(); i++) {
            CompoundTag entityNbt = entitiesList.getCompound(i);

            int[] blockPos = parseIntTriple(entityNbt, "blockPos");
            if (blockPos == null) continue;

            if (!entityNbt.contains("pos", 9)) continue;
            ListTag posList = entityNbt.getList("pos", 6); // 6 = TAG_DOUBLE
            double[] pos = {posList.getDouble(0), posList.getDouble(1), posList.getDouble(2)};

            Map<String, Object> entityData = new LinkedHashMap<>();
            if (entityNbt.contains("nbt")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nd = (Map<String, Object>) convertNbtTagToMap(entityNbt.getCompound("nbt"));
                entityData = nd;
            }
            entities.add(new StructureEntity(blockPos, pos, entityData));
        }
        return entities;
    }

    private static Map<String, Object> parseMetadata(CompoundTag nbt) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (nbt.contains("metadata")) {
            CompoundTag metaNbt = nbt.getCompound("metadata");
            for (String key : metaNbt.getAllKeys()) metadata.put(key, metaNbt.getString(key));
        }
        return metadata;
    }

    /** Returns [x,y,z] from an int-array or list tag, or null if missing. */
    private static int[] parseIntTriple(CompoundTag nbt, String key) {
        if (nbt.contains(key, 11)) { // TAG_INT_ARRAY
            int[] arr = nbt.getIntArray(key);
            return new int[]{arr[0], arr[1], arr[2]};
        } else if (nbt.contains(key, 9)) { // TAG_LIST
            ListTag list = nbt.getList(key, 3); // 3 = TAG_INT
            if (list.size() < 3) return null;
            return new int[]{list.getInt(0), list.getInt(1), list.getInt(2)};
        }
        return null;
    }

    /** Lightweight key for palette deduplication. */
    private record PaletteEntry(String name, Map<String, String> properties) {}
}
