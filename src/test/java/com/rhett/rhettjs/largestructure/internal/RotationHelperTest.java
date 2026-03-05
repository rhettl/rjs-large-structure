package com.rhett.rhettjs.largestructure.internal;

import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class RotationHelperTest {

    private static final int[] START = {100, 64, 200};
    private static final int[] PIECE = {48};

    // ---- rotation = 0 ----

    @Test
    void rotation0_origin_mapsToStart() {
        var calc = RotationHelper.createPositionCalculator(START, 0, PIECE);
        assertArrayEquals(new int[]{100, 64, 200}, calc.apply(new int[]{0, 0, 0}));
    }

    @Test
    void rotation0_xAxis() {
        var calc = RotationHelper.createPositionCalculator(START, 0, PIECE);
        assertArrayEquals(new int[]{148, 64, 200}, calc.apply(new int[]{1, 0, 0}));
    }

    @Test
    void rotation0_zAxis() {
        var calc = RotationHelper.createPositionCalculator(START, 0, PIECE);
        assertArrayEquals(new int[]{100, 64, 248}, calc.apply(new int[]{0, 0, 1}));
    }

    @Test
    void rotation0_xzDiagonal() {
        var calc = RotationHelper.createPositionCalculator(START, 0, PIECE);
        assertArrayEquals(new int[]{148, 64, 248}, calc.apply(new int[]{1, 0, 1}));
    }

    // ---- rotation = 90 ----

    @Test
    void rotation90_xAxisMapsToPositiveZ() {
        // gx=1 → offsetX=48; rotation 90: rotatedX=-offsetZ=0, rotatedZ=offsetX=48
        var calc = RotationHelper.createPositionCalculator(START, 90, PIECE);
        assertArrayEquals(new int[]{100, 64, 248}, calc.apply(new int[]{1, 0, 0}));
    }

    @Test
    void rotation90_zAxisMapsToNegativeX() {
        // gz=1 → offsetZ=48; rotation 90: rotatedX=-48, rotatedZ=0
        var calc = RotationHelper.createPositionCalculator(START, 90, PIECE);
        assertArrayEquals(new int[]{52, 64, 200}, calc.apply(new int[]{0, 0, 1}));
    }

    // ---- rotation = 180 ----

    @Test
    void rotation180_xAxisNegates() {
        var calc = RotationHelper.createPositionCalculator(START, 180, PIECE);
        assertArrayEquals(new int[]{52, 64, 200}, calc.apply(new int[]{1, 0, 0}));
    }

    @Test
    void rotation180_zAxisNegates() {
        var calc = RotationHelper.createPositionCalculator(START, 180, PIECE);
        assertArrayEquals(new int[]{100, 64, 152}, calc.apply(new int[]{0, 0, 1}));
    }

    // ---- rotation = 270 ----

    @Test
    void rotation270_xAxisMapsToNegativeZ() {
        var calc = RotationHelper.createPositionCalculator(START, 270, PIECE);
        assertArrayEquals(new int[]{100, 64, 152}, calc.apply(new int[]{1, 0, 0}));
    }

    @Test
    void rotation270_zAxisMapsToPositiveX() {
        var calc = RotationHelper.createPositionCalculator(START, 270, PIECE);
        assertArrayEquals(new int[]{148, 64, 200}, calc.apply(new int[]{0, 0, 1}));
    }

    // ---- rotation normalisation ----

    @Test
    void negativeRotationNormalised() {
        var pos270 = RotationHelper.createPositionCalculator(START, 270, PIECE);
        var posNeg90 = RotationHelper.createPositionCalculator(START, -90, PIECE);
        int[] grid = {1, 0, 1};
        assertArrayEquals(pos270.apply(grid), posNeg90.apply(grid));
    }

    @Test
    void rotation360EqualsRotation0() {
        var pos0 = RotationHelper.createPositionCalculator(START, 0, PIECE);
        var pos360 = RotationHelper.createPositionCalculator(START, 360, PIECE);
        int[] grid = {2, 0, 3};
        assertArrayEquals(pos0.apply(grid), pos360.apply(grid));
    }

    @Test
    void rotation450EqualsRotation90() {
        var pos90 = RotationHelper.createPositionCalculator(START, 90, PIECE);
        var pos450 = RotationHelper.createPositionCalculator(START, 450, PIECE);
        int[] grid = {1, 0, 2};
        assertArrayEquals(pos90.apply(grid), pos450.apply(grid));
    }

    // ---- Y axis is never rotated ----

    @Test
    void yAxisUnaffectedByRotation() {
        int[] pieceXYZ = {48, 16, 48};
        for (int rot : new int[]{0, 90, 180, 270}) {
            var calc = RotationHelper.createPositionCalculator(START, rot, pieceXYZ);
            int[] result = calc.apply(new int[]{0, 3, 0});
            assertEquals(64 + 3 * 16, result[1],
                    "Y should be start.y + gridY * pieceSizeY at rotation " + rot);
        }
    }

    // ---- pieceSize variants ----

    @Test
    void pieceSizeLength1_squarePiece() {
        // [48] → pieceSizeX=48, pieceSizeY=0, pieceSizeZ=48
        var calc = RotationHelper.createPositionCalculator(START, 0, new int[]{48});
        assertArrayEquals(new int[]{148, 64, 248}, calc.apply(new int[]{1, 5, 1}));
    }

    @Test
    void pieceSizeLength2_rectangularNoYSplit() {
        // [48, 64] → pieceSizeX=48, pieceSizeY=0, pieceSizeZ=64
        var calc = RotationHelper.createPositionCalculator(START, 0, new int[]{48, 64});
        assertArrayEquals(new int[]{148, 64, 264}, calc.apply(new int[]{1, 0, 1}));
    }

    @Test
    void pieceSizeLength3_fullXYZ() {
        // [48, 16, 64] → pieceSizeX=48, pieceSizeY=16, pieceSizeZ=64
        var calc = RotationHelper.createPositionCalculator(START, 0, new int[]{48, 16, 64});
        assertArrayEquals(new int[]{148, 96, 264}, calc.apply(new int[]{1, 2, 1}));
    }

    // ---- validation ----

    @Test
    void startPosMustHave3Elements() {
        assertThrows(IllegalArgumentException.class, () ->
                RotationHelper.createPositionCalculator(new int[]{0, 0}, 0, PIECE));
    }

    @Test
    void pieceSizeMustHave1to3Elements() {
        assertThrows(IllegalArgumentException.class, () ->
                RotationHelper.createPositionCalculator(START, 0, new int[]{}));
        assertThrows(IllegalArgumentException.class, () ->
                RotationHelper.createPositionCalculator(START, 0, new int[]{1, 2, 3, 4}));
    }

    @Test
    void gridCoordMustHave3Elements() {
        Function<int[], int[]> calc = RotationHelper.createPositionCalculator(START, 0, PIECE);
        assertThrows(IllegalArgumentException.class, () -> calc.apply(new int[]{0, 0}));
    }
}
