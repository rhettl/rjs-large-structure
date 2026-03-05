package com.rhett.rhettjs.largestructure.internal;

import java.nio.file.Path;
import java.util.regex.Pattern;

/** Path constants and helpers for structure file layout. */
public final class StructurePaths {

    /**
     * Runtime-generated structures subdirectory name (plural).
     * Layout: {@code generated/<namespace>/structures/name.nbt}
     */
    public static final String STRUCTURES_DIR = "structures";

    /**
     * Subdirectory for large multi-piece structures.
     * Layout: {@code generated/<namespace>/structures/rjs-large/<name>/<X>_<Y>_<Z>.nbt}
     */
    public static final String RJS_LARGE_SUBDIR = "rjs-large";

    private static final Pattern VALID_NAME = Pattern.compile("^[a-z0-9/._-]+$");

    private StructurePaths() {}

    /**
     * Parse {@code "[namespace:]name"} into a two-element array {@code [namespace, name]}.
     * Defaults to {@code "minecraft"} namespace when omitted.
     */
    public static String[] parseStructureName(String nameWithNamespace) {
        int colon = nameWithNamespace.indexOf(':');
        if (colon >= 0) {
            return new String[]{
                    nameWithNamespace.substring(0, colon),
                    nameWithNamespace.substring(colon + 1)
            };
        }
        return new String[]{"minecraft", nameWithNamespace};
    }

    /**
     * Resolve the file path for a structure within the generated folder.
     * Returns {@code basePath/<namespace>/structures/<name>.nbt}.
     */
    public static Path getStructurePath(Path basePath, String namespace, String name) {
        return basePath.resolve(namespace).resolve(STRUCTURES_DIR).resolve(name + ".nbt");
    }

    /**
     * Validate that a structure name contains only characters valid in a ResourceLocation.
     *
     * @throws IllegalArgumentException if the name is invalid
     */
    public static void validateStructureName(String name) {
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException(
                    "Invalid structure name '" + name + "'. " +
                    "Must contain only lowercase letters, numbers, and /._-");
        }
    }

    /** Returns {@code true} if the name is valid; does not throw. */
    public static boolean isValidStructureName(String name) {
        return VALID_NAME.matcher(name).matches();
    }
}
