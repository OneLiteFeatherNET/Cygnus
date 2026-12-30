package net.onelitefeather.cygnus.creek.world;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.Instance;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Finds a floor by looking at the blocks of the round's instance.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.15.0
 */
public final class InstanceGround implements Ground {

    /** How far apart the points of a line of sight are checked, in blocks. */
    static final double RAY_STEP = 0.25D;

    /** How many blocks above the candidate the search starts. */
    static final int SEARCH_UP = 4;

    /** How many blocks below the candidate the search goes. */
    static final int SEARCH_DOWN = 8;

    /** How many free blocks the creek needs above its feet. A creaking is almost three blocks tall. */
    static final int HEADROOM = 3;

    private final Supplier<? extends @Nullable Instance> instance;

    /**
     * Sets up the floor search.
     *
     * @param instance supplies the round's instance, or {@code null} while there is none
     */
    public InstanceGround(Supplier<? extends @Nullable Instance> instance) {
        this.instance = instance;
    }

    @Override
    public Optional<Pos> settle(Pos candidate) {
        Instance world = this.instance.get();
        if (world == null || !world.isChunkLoaded(candidate)) return Optional.empty();

        int x = candidate.blockX();
        int z = candidate.blockZ();
        int top = candidate.blockY() + SEARCH_UP;
        // The search goes down, so a floor that was passed over is the ceiling of the next one. Only
        // the blocks from the top upwards were not looked at on the way.
        int ceiling = Integer.MAX_VALUE;
        for (int y = top; y >= candidate.blockY() - SEARCH_DOWN; y--) {
            if (!world.getBlock(x, y - 1, z).solid()) continue;
            if (ceiling >= y + HEADROOM && isFree(world, x, Math.max(y, top), y + HEADROOM, z)) {
                return Optional.of(new Pos(x + 0.5D, y, z + 0.5D));
            }
            ceiling = y - 1;
        }
        return Optional.empty();
    }

    @Override
    public boolean open(Pos from, Pos to) {
        Instance world = this.instance.get();
        if (world == null) return false;
        Vec line = to.sub(from).asVec();
        int steps = (int) Math.ceil(line.length() / RAY_STEP);
        for (int step = 1; step < steps; step++) {
            Pos point = from.add(line.mul((double) step / steps));
            if (!world.isChunkLoaded(point) || world.getBlock(point).solid()) return false;
        }
        return true;
    }

    private static boolean isFree(Instance world, int x, int fromY, int toY, int z) {
        for (int y = fromY; y < toY; y++) {
            if (world.getBlock(x, y, z).solid()) return false;
        }
        return true;
    }
}
