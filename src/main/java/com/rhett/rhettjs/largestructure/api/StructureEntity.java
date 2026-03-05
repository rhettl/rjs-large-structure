package com.rhett.rhettjs.largestructure.api;

import java.util.Map;

/** An entity in a structure at relative coordinates. */
public record StructureEntity(
        int[] blockPos,
        double[] pos,
        Map<String, Object> nbt
) {}
