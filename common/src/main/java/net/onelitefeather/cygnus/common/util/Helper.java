package net.onelitefeather.cygnus.common.util;

import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.utils.Direction;
import net.onelitefeather.cygnus.common.page.PageResource;
import org.jetbrains.annotations.Contract;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Utility class containing various helpers for coordinates, random calculations,
 * and game-specific identifiers or timings.
 *
 * @author theEvilReaper
 * @version 1.0.2
 * @since 1.0.0
 **/
public final class Helper {

    /**
     * Minecraft time value representing midnight (18000 ticks).
     */
    public static final long MIDNIGHT_TIME = 18000L;

    /**
     * Minecraft time value representing a new moon time (114000 ticks).
     */
    public static final long NEW_MOON_TIME = 114000L;

    /**
     * Pitch that lays the item display of a floor page flat. Checked in game with
     * {@code /testpages}; flip the sign if the page shows its back.
     */
    public static final float FLOOR_PAGE_PITCH = 90f;

    private static final double PAGE_VISIBLE_OFFSET = -0.030;
    private static final double FLOOR_PAGE_LIFT = 0.03;
    private static final float FLOOR_TELEPORT_PITCH = 60f;
    private static final int MIN_OFFSET = 1;
    private static final int MAX_OFFSET = 30;
    private static final float MIN_SOUND_VALUE = 0.1f;
    private static final float MAX_SOUND_VALUE = 1.0f;

    private Helper() {
        // Prevent instantiation of utility class
    }

    /**
     * Calculates a randomized offset time by applying a random percentage increase
     * between {@value #MIN_OFFSET}% and {@value #MAX_OFFSET}% to the base time value.
     *
     * @param timeValue the base time value to calculate the offset for
     * @return the calculated offset time
     */
    public static int calculateOffsetTime(int timeValue) {
        return timeValue + ((timeValue * ThreadLocalRandom.current().nextInt(MIN_OFFSET, MAX_OFFSET)) / 100);
    }

    /**
     * Generates a random pitch value for playing sounds.
     * The value is guaranteed to be between {@value #MIN_SOUND_VALUE} (inclusive)
     * and {@value #MAX_SOUND_VALUE} (exclusive).
     *
     * @return a random float value representing the pitch
     */
    public static float getRandomPitchValue() {
        return ThreadLocalRandom.current().nextFloat(MIN_SOUND_VALUE, MAX_SOUND_VALUE);
    }

    /**
     * Returns a pseudorandom, uniformly distributed integer between {@code 0} (inclusive)
     * and the specified {@code maximumValue} (exclusive).
     *
     * @param maximumValue the exclusive upper bound for the random integer
     * @return a random integer between {@code 0} (inclusive) and {@code maximumValue} (exclusive)
     */
    public static int getRandomInt(int maximumValue) {
        return ThreadLocalRandom.current().nextInt(0, maximumValue);
    }

    /**
     * Adjusts the placement coordinates of a collectible page entity based on the
     * block face/direction it is attached to, ensuring it aligns correctly and remains visible.
     *
     * @param pos       the original position of the page block
     * @param direction the direction the block/wall is facing
     * @return the adjusted coordinates {@link Pos} ready for page spawning
     * @throws IllegalArgumentException if the provided direction is not supported
     */
    @Contract(pure = true)
    public static Pos updatePosition(Pos pos, Direction direction) {
        return switch (direction) {
            case NORTH -> pos.add(0.5, 0.5, 1.0);
            case SOUTH -> pos.add(0.5, 0.5, PAGE_VISIBLE_OFFSET);
            case EAST -> pos.add(PAGE_VISIBLE_OFFSET, 0.5, 0.5).withView(-90, 0);
            case WEST -> pos.add(1.0, 0.5, 0.5).withView(90, 0);
            default -> throw new IllegalArgumentException("Found a direction that is not supported: " + direction);
        };
    }

    /**
     * Returns where the page of the given resource is placed and how it is turned. A wall page
     * uses {@link #updatePosition(Pos, Direction)}, a floor page lies in the middle of the top
     * surface, lifted a little to stay visible, with its top edge pointing along its rotation.
     *
     * @param resource the spot of the page
     * @return the position of the page entity
     */
    @Contract(pure = true)
    public static Pos updatePosition(PageResource resource) {
        Pos block = resource.position().asPos();
        if (!resource.isFloor()) {
            return updatePosition(block, resource.face());
        }
        Direction rotation = Objects.requireNonNull(resource.rotation());
        return block.add(0.5, 1.0 + FLOOR_PAGE_LIFT, 0.5).withView(yawOf(rotation), FLOOR_PAGE_PITCH);
    }

    /**
     * Returns the foot point of the hit box of a page. A wall page's hit box stands half a block
     * below the page so it covers the page, a floor page's hit box stands on the top surface.
     *
     * @param resource the spot of the page
     * @return the position of the hit box entity
     */
    @Contract(pure = true)
    public static Pos hitBoxPosition(PageResource resource) {
        Pos page = updatePosition(resource);
        if (resource.isFloor()) {
            return page.withY(resource.position().blockY() + 1.0);
        }
        return page.sub(0, 0.5, 0);
    }

    /**
     * Calculates the player teleport position standing one block in front of a page,
     * facing towards the page on the block.
     *
     * @param blockPoint the position of the block the page is attached to
     * @param direction  the direction the page faces
     * @return the teleport position with proper orientation
     */
    @Contract(pure = true)
    public static Pos calculatePageTeleportPosition(Point blockPoint, Direction direction) {
        double x = blockPoint.blockX() + 0.5;
        double y = blockPoint.blockY();
        double z = blockPoint.blockZ() + 0.5;

        return switch (direction) {
            case NORTH -> new Pos(x, y, z + 1.0, 180f, 0f);
            case SOUTH -> new Pos(x, y, z - 1.0, 0f, 0f);
            case EAST  -> new Pos(x - 1.0, y, z, -90f, 0f);
            case WEST  -> new Pos(x + 1.0, y, z, 90f, 0f);
            default -> new Pos(x, y, z);
        };
    }

    /**
     * Calculates where a builder is put to look at the page of the given resource. For a floor
     * page this is next to the block, where the builder stood to set it up, looking down at it.
     *
     * @param resource the spot of the page
     * @return the teleport position with proper orientation
     */
    @Contract(pure = true)
    public static Pos calculatePageTeleportPosition(PageResource resource) {
        if (!resource.isFloor()) {
            return calculatePageTeleportPosition(resource.position(), resource.face());
        }
        Direction rotation = Objects.requireNonNull(resource.rotation());
        Point block = resource.position();
        return new Pos(
                block.blockX() + 0.5 - rotation.normalX(),
                block.blockY() + 1.0,
                block.blockZ() + 0.5 - rotation.normalZ(),
                yawOf(rotation),
                FLOOR_TELEPORT_PITCH
        );
    }

    /**
     * Returns the yaw of an entity looking along the given horizontal direction.
     *
     * @param direction the direction to look along
     * @return the yaw
     */
    private static float yawOf(Direction direction) {
        return switch (direction) {
            case NORTH -> 180f;
            case SOUTH -> 0f;
            case EAST -> -90f;
            case WEST -> 90f;
            default -> throw new IllegalArgumentException("Found a direction that is not horizontal: " + direction);
        };
    }
}
