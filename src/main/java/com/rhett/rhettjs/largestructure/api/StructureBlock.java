package com.rhett.rhettjs.largestructure.api;

import java.util.Map;

/** A block in a structure at relative coordinates. */
public record StructureBlock(
        int x,
        int y,
        int z,
        String name,
        Map<String, String> properties,
        Map<String, Object> blockEntityData
) {}
