package net.onelitefeather.cygnus.setup.creek;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta;
import net.minestom.server.entity.metadata.display.TextDisplayMeta;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.particle.Particle;
import net.minestom.server.timer.Task;
import net.minestom.server.timer.TaskSchedule;
import net.onelitefeather.cygnus.common.creek.CreekLinks;
import net.onelitefeather.cygnus.common.creek.CreekRoute;
import net.onelitefeather.cygnus.common.creek.CreekWaypoint;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Shows the creek route being edited to the player editing it: particles at every point and along
 * the route, the route's name above its start, and a marker on every point that links to another route.
 * Without a route being edited it shows nothing.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.15.0
 */
public final class CreekRoutePreview {

    /** How often the particles are drawn, in ticks. */
    static final int INTERVAL_TICKS = 10;

    /** Distance between two particles on a line, in blocks. */
    static final double LINE_STEP = 0.5D;

    /**
     * How far away a particle is still sent, in blocks. The client shows none beyond 32 blocks, the
     * rest covers a builder who flies on until the next drawing.
     */
    static final double REACH = 40.0D;

    /** How far above the start point the name floats, in blocks. */
    static final double LABEL_HEIGHT = 2.5D;

    /** How far above its spot a particle floats, in blocks. */
    private static final double LIFT = 0.2D;

    /** The same for the marker of a link, which floats above the particle of its point. */
    private static final double LINK_LIFT = 0.7D;

    private static final Particle POINT_PARTICLE = Particle.FLAME;
    private static final Particle LINE_PARTICLE = Particle.CRIT;
    private static final Particle LINK_PARTICLE = Particle.HAPPY_VILLAGER;

    private final Player player;
    private final Supplier<List<CreekRoute>> routes;
    private final Supplier<@Nullable String> active;
    private final DoubleSupplier linkDistance;
    private final List<Entity> labels = new ArrayList<>();
    private @Nullable Task task;
    private @Nullable Drawing drawing;

    /**
     * Creates the preview.
     *
     * @param player       the player who sees it
     * @param routes       supplies the current routes
     * @param active       supplies the name of the route being edited, or {@code null}
     * @param linkDistance supplies how close an end has to be to a point of another route to link to it, in blocks
     */
    public CreekRoutePreview(Player player, Supplier<List<CreekRoute>> routes, Supplier<@Nullable String> active,
                             DoubleSupplier linkDistance) {
        this.player = player;
        this.routes = routes;
        this.active = active;
        this.linkDistance = linkDistance;
    }

    /**
     * Starts drawing. Does nothing if it is already running.
     */
    public void show() {
        if (this.task != null) return;
        this.refreshLabels();
        this.task = MinecraftServer.getSchedulerManager()
                .buildTask(this::draw)
                .repeat(TaskSchedule.tick(INTERVAL_TICKS))
                .schedule();
    }

    /**
     * Stops drawing and removes the names.
     */
    public void hide() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
        this.labels.forEach(Entity::remove);
        this.labels.clear();
    }

    /**
     * Rebuilds the floating name after the edited route changed. Without a route being edited the
     * name goes away.
     */
    public void refreshLabels() {
        this.labels.forEach(Entity::remove);
        this.labels.clear();
        Instance instance = this.player.getInstance();
        CreekRoute route = this.activeRoute(this.routes.get());
        if (instance == null || route == null || route.points().isEmpty()) return;

        Vec start = route.points().getFirst().position();
        Entity label = new Entity(EntityType.TEXT_DISPLAY);
        TextDisplayMeta meta = (TextDisplayMeta) label.getEntityMeta();
        meta.setText(Component.text(route.name(), NamedTextColor.GREEN));
        meta.setBillboardRenderConstraints(AbstractDisplayMeta.BillboardConstraints.CENTER);
        label.setAutoViewable(false);
        label.setInstance(instance, new Pos(start.x(), start.y() + LABEL_HEIGHT, start.z()))
                .thenRun(() -> label.addViewer(this.player));
        this.labels.add(label);
    }

    void draw() {
        if (!this.player.isOnline()) {
            this.hide();
            return;
        }
        Drawing current = this.drawing();
        if (current == null) return;

        Pos here = this.player.getPosition();
        this.particles(POINT_PARTICLE, current.points(), here);
        this.particles(LINE_PARTICLE, current.line(), here);
        this.particles(LINK_PARTICLE, current.linked(), here);
    }

    /**
     * Works out what to draw. The last drawing is kept until a route, the link distance or the route
     * being edited changes, so the links are not searched again for every drawing.
     *
     * @return the drawing, or {@code null} without a route being edited
     */
    @Nullable Drawing drawing() {
        List<CreekRoute> routes = this.routes.get();
        CreekRoute route = this.activeRoute(routes);
        if (route == null) return null;
        double distance = this.linkDistance.getAsDouble();
        Drawing last = this.drawing;
        if (last != null && last.distance() == distance && last.route().equals(route) && last.routes().equals(routes)) {
            return last;
        }
        Drawing current = Drawing.of(route, routes, distance);
        this.drawing = current;
        return current;
    }

    private @Nullable CreekRoute activeRoute(List<CreekRoute> routes) {
        String activeName = this.active.get();
        if (activeName == null) return null;
        for (CreekRoute route : routes) {
            if (route.name().equals(activeName)) return route;
        }
        return null;
    }

    private void particles(Particle particle, List<Vec> spots, Pos here) {
        double lift = particle == LINK_PARTICLE ? LINK_LIFT : LIFT;
        for (Vec spot : spots) {
            if (spot.distanceSquared(here) > REACH * REACH) continue;
            this.player.sendPacket(new ParticlePacket(particle, spot.x(), spot.y() + lift, spot.z(), 0f, 0f, 0f, 0f, 1));
        }
    }

    /**
     * Returns the spots between two points, one every {@code step} blocks, without the points
     * themselves.
     *
     * @param from the first point
     * @param to   the second point
     * @param step the distance between two spots
     * @return the spots
     */
    static List<Vec> line(Vec from, Vec to, double step) {
        double length = from.distance(to);
        List<Vec> spots = new ArrayList<>();
        for (double travelled = step; travelled < length - 1.0E-9; travelled += step) {
            double share = travelled / length;
            spots.add(from.add(to.sub(from).mul(share)));
        }
        return spots;
    }

    /**
     * Returns the points of a route that link to another route, as {@link CreekLinks} links them
     * for the game.
     *
     * @param route    the route whose points are checked
     * @param routes   all routes of the map, the checked one included
     * @param distance the link distance, in blocks
     * @return the linked points of {@code route}
     */
    static Set<Vec> linkedPoints(CreekRoute route, List<CreekRoute> routes, double distance) {
        int index = routes.indexOf(route);
        if (index < 0) return Set.of();
        CreekLinks links = CreekLinks.of(routes, distance);
        Set<Vec> linked = new HashSet<>();
        for (int point = 0; point < route.points().size(); point++) {
            if (!links.of(new CreekLinks.Node(index, point)).isEmpty()) {
                linked.add(route.points().get(point).position());
            }
        }
        return linked;
    }

    /**
     * Where the particles of a route go, and what that was worked out from.
     *
     * @param route    the route being edited
     * @param routes   all routes
     * @param distance how close an end has to be to a point of another route to link to it, in blocks
     * @param points   the points of the route
     * @param line     the spots between the points
     * @param linked   the points that link to another route
     */
    record Drawing(CreekRoute route, List<CreekRoute> routes, double distance, List<Vec> points, List<Vec> line,
                   List<Vec> linked) {

        private static Drawing of(CreekRoute route, List<CreekRoute> routes, double distance) {
            List<Vec> points = route.points().stream().map(CreekWaypoint::position).toList();
            List<Vec> line = new ArrayList<>();
            for (int i = 0; i + 1 < points.size(); i++) {
                line.addAll(CreekRoutePreview.line(points.get(i), points.get(i + 1), LINE_STEP));
            }
            return new Drawing(route, routes, distance, points, List.copyOf(line),
                    List.copyOf(linkedPoints(route, routes, distance)));
        }
    }
}
