package com.rhett.rhettjs.largestructure.api;

/** Dimensions of a single structure piece in blocks. */
public record PieceSize(int x, int y, int z) {

    /** Creates a cubic piece of {@code size} blocks in all three dimensions. */
    public static PieceSize of(int size) {
        return new PieceSize(size, size, size);
    }

    /** Creates a piece with a square horizontal footprint (x == z) but a custom height. */
    public static PieceSize of(int x, int z) {
        return new PieceSize(x, x, z);
    }
}
