package com.rhett.rhettjs.largestructure.internal;

import java.util.function.Function;

/**
 * Pure rotation math for grid-based structure placement.
 * No Minecraft types — fully testable in isolation.
 */
public final class RotationHelper {

    private RotationHelper() {}

    /**
     * Create a position calculator for grid-based placement.
     *
     * <p>Given a world start position, rotation, and piece size, returns a function
     * that maps grid coordinates to world coordinates.
     *
     * @param startPos  World position of the structure origin [x, y, z]
     * @param rotation  Rotation in degrees (0, 90, 180, 270)
     * @param pieceSize Piece dimensions. Accepts:
     *                  <ul>
     *                  <li>[size] — square pieces (sizeX = sizeZ = size, no Y splitting)</li>
     *                  <li>[sizeX, sizeZ] — rectangular pieces, no Y splitting</li>
     *                  <li>[sizeX, sizeY, sizeZ] — full 3-D splitting</li>
     *                  </ul>
     * @return Function mapping grid coordinates [gridX, gridY, gridZ] to world position [x, y, z]
     */
    public static Function<int[], int[]> createPositionCalculator(
            int[] startPos,
            int rotation,
            int[] pieceSize
    ) {
        if (startPos.length != 3) throw new IllegalArgumentException("startPos must have 3 elements [x, y, z]");
        if (pieceSize.length < 1 || pieceSize.length > 3)
            throw new IllegalArgumentException("pieceSize must have 1–3 elements");

        int startX = startPos[0];
        int startY = startPos[1];
        int startZ = startPos[2];

        int pieceSizeX = pieceSize[0];
        int pieceSizeY = (pieceSize.length >= 3) ? pieceSize[1] : 0;
        int pieceSizeZ = switch (pieceSize.length) {
            case 1  -> pieceSize[0];
            case 2  -> pieceSize[1];
            default -> pieceSize[2];
        };

        int normalizedRotation = ((rotation % 360) + 360) % 360;

        return gridCoord -> {
            if (gridCoord.length != 3) throw new IllegalArgumentException("gridCoord must have 3 elements [gridX, gridY, gridZ]");

            int offsetX = gridCoord[0] * pieceSizeX;
            int offsetY = gridCoord[1] * pieceSizeY;
            int offsetZ = gridCoord[2] * pieceSizeZ;

            int rotatedOffsetX;
            int rotatedOffsetZ;
            switch (normalizedRotation) {
                case 90  -> { rotatedOffsetX = -offsetZ; rotatedOffsetZ =  offsetX; }
                case 180 -> { rotatedOffsetX = -offsetX; rotatedOffsetZ = -offsetZ; }
                case 270 -> { rotatedOffsetX =  offsetZ; rotatedOffsetZ = -offsetX; }
                default  -> { rotatedOffsetX =  offsetX; rotatedOffsetZ =  offsetZ; }
            }

            return new int[]{
                    startX + rotatedOffsetX,
                    startY + offsetY,
                    startZ + rotatedOffsetZ
            };
        };
    }
}
