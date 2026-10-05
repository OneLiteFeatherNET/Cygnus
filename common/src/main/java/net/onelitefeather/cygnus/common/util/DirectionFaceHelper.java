package net.onelitefeather.cygnus.common.util;

import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * The {@link DirectionFaceHelper} class provides utility methods to handle the direction of a face.
 * It's used to parse a face from a string and to check if a face is valid.
 *
 * @version 1.0.0
 * @since 1.0.0
 */
public final class DirectionFaceHelper {

    private static final double MAX_WALL_PITCH = 50;

    /**
     * Parses a face from a string. Besides the four horizontal faces this knows {@link Direction#DOWN},
     * the face of a floor page. Anything else, including an empty string, yields {@link Direction#NORTH}.
     *
     * @param face the face to parse
     * @return the parsed face
     */
    public static Direction parseDirection(String face) {
        if (Direction.DOWN.name().equals(face)) return Direction.DOWN;
        Direction rotation = parseRotation(face);
        return rotation == null ? Direction.NORTH : rotation;
    }

    /**
     * Parses the rotation of a floor page. Only the four horizontal directions are valid.
     *
     * @param rotation the rotation to parse
     * @return the parsed rotation, or {@code null} if the value is missing or not a horizontal direction
     */
    public static @Nullable Direction parseRotation(@Nullable String rotation) {
        if (rotation == null) return null;
        for (Direction direction : Direction.HORIZONTAL) {
            if (direction.name().equals(rotation)) return direction;
        }
        return null;
    }

    /**
     * Checks if the given pitch is valid for a face.
     *
     * @param pitch the pitch to check
     * @return true if the pitch is valid, otherwise false
     */
    public static boolean isValidFace(double pitch) {
        return pitch >= -MAX_WALL_PITCH && pitch <= MAX_WALL_PITCH;
    }

    /**
     * Checks if the given pitch looks down steeply enough to set up a floor page.
     *
     * @param pitch the pitch to check, positive when looking down
     * @return true if the pitch belongs to a floor page
     */
    public static boolean isFloorFace(double pitch) {
        return pitch > MAX_WALL_PITCH;
    }

    /**
     * Gets the invalid direction for a given pitch.
     *
     * @param pitch the pitch to check
     * @return the invalid direction
     */
    public static Direction getInvalidDirection(double pitch) {
        return pitch > MAX_WALL_PITCH ? Direction.DOWN : Direction.UP;
    }

    private DirectionFaceHelper() {
        // Prevent instantiation
    }
}
