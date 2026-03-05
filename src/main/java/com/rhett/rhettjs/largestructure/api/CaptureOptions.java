package com.rhett.rhettjs.largestructure.api;

/**
 * Options for a large capture operation.
 *
 * <pre>{@code
 * CaptureOptions opts = CaptureOptions.defaults()
 *     .pieceSize(PieceSize.of(64))
 *     .dimension("minecraft:the_nether");
 * }</pre>
 */
public final class CaptureOptions {
    private final PieceSize pieceSize;
    private final String dimension;

    private CaptureOptions(PieceSize pieceSize, String dimension) {
        this.pieceSize = pieceSize;
        this.dimension = dimension;
    }

    public static CaptureOptions defaults() {
        return new CaptureOptions(PieceSize.of(48), "minecraft:overworld");
    }

    public PieceSize pieceSize() { return pieceSize; }
    public String dimension()    { return dimension; }

    public CaptureOptions pieceSize(PieceSize pieceSize) { return new CaptureOptions(pieceSize, dimension); }
    public CaptureOptions dimension(String dimension)    { return new CaptureOptions(pieceSize, dimension); }
}
