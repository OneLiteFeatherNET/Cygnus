package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Point;
import net.minestom.server.utils.Direction;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.Nullable;

/**
 * The {@link PageResource} class represents a data structure used for spawning a page entity
 * during the GamePhase. The face is the way the builder looked when the page was set up, so the
 * page sits on the opposite side of the block.
 * <p>
 * A face of {@link Direction#DOWN} is a floor page: the builder looked down, so the page lies flat
 * on top of the block. Since a flat page can lie in four ways, it also carries a rotation - the
 * horizontal way the builder looked, which is where the top edge of the page points. Wall pages
 * never carry a rotation, and {@link Direction#UP} is never a valid face.
 * </p>
 *
 * @param position at which to spawn a page
 * @param face     used in the resource setup process
 * @param rotation where the top edge of a floor page points, {@code null} for a wall page
 */
public record PageResource(Point position, Direction face, @Nullable Direction rotation) {

    /**
     * Creates a new resource and checks that face and rotation fit together.
     */
    public PageResource {
        Check.argCondition(face == Direction.UP, "The direction " + face + " is not supported");
        if (face == Direction.DOWN) {
            Check.argCondition(rotation == null || !rotation.horizontal(),
                    "A floor page needs a horizontal rotation, got " + rotation);
        } else {
            Check.argCondition(rotation != null, "Only a floor page has a rotation, got " + rotation + " for " + face);
        }
    }

    /**
     * Creates a wall page resource without a rotation.
     *
     * @param position at which to spawn a page
     * @param face     used in the resource setup process
     */
    public PageResource(Point position, Direction face) {
        this(position, face, null);
    }

    /**
     * Returns whether the page lies flat on top of its block.
     *
     * @return {@code true} for a floor page
     */
    public boolean isFloor() {
        return this.face == Direction.DOWN;
    }
}
