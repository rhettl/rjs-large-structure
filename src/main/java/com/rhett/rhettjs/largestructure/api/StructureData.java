package com.rhett.rhettjs.largestructure.api;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Internal model representing a captured structure. */
public record StructureData(
        StructureSize size,
        List<StructureBlock> blocks,
        List<StructureEntity> entities,
        Map<String, Object> metadata
) {
    public StructureData(StructureSize size, List<StructureBlock> blocks) {
        this(size, blocks, Collections.emptyList(), Collections.emptyMap());
    }

    public StructureData withBlocks(List<StructureBlock> newBlocks) {
        return new StructureData(size, newBlocks, entities, metadata);
    }
}
