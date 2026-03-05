package com.rhett.rhettjs.largestructure.api;

/**
 * Options for a structure placement operation.
 *
 * <pre>{@code
 * PlaceOptions opts = PlaceOptions.defaults()
 *     .rotation(90)
 *     .centered(true)
 *     .mode("keep_air");
 * }</pre>
 */
public final class PlaceOptions {
    private final int rotation;
    private final boolean centered;
    private final String mode;
    private final String dimension;

    private PlaceOptions(int rotation, boolean centered, String mode, String dimension) {
        this.rotation = rotation;
        this.centered = centered;
        this.mode = mode;
        this.dimension = dimension;
    }

    public static PlaceOptions defaults() {
        return new PlaceOptions(0, false, "replace", "minecraft:overworld");
    }

    public int rotation()     { return rotation; }
    public boolean centered() { return centered; }
    public String mode()      { return mode; }
    public String dimension() { return dimension; }

    public PlaceOptions rotation(int rotation)     { return new PlaceOptions(rotation, centered, mode, dimension); }
    public PlaceOptions centered(boolean centered) { return new PlaceOptions(rotation, centered, mode, dimension); }
    public PlaceOptions mode(String mode)          { return new PlaceOptions(rotation, centered, mode, dimension); }
    public PlaceOptions dimension(String dimension) { return new PlaceOptions(rotation, centered, mode, dimension); }
}
