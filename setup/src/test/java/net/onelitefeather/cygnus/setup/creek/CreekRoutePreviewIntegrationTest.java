package net.onelitefeather.cygnus.setup.creek;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.minestom.testing.extension.MicrotusExtension;
import net.onelitefeather.cygnus.common.creek.CreekRoute;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MicrotusExtension.class)
class CreekRoutePreviewIntegrationTest {

    private static final CreekRoute LONG = CreekRoute.ofPositions("A", List.of(new Vec(0, 40, 0), new Vec(200, 40, 0)));
    private static final CreekRoute BRANCH = CreekRoute.ofPositions("B", List.of(new Vec(0, 40, 2), new Vec(0, 40, 20)));

    private Instance instance;
    private TestConnection connection;
    private Player builder;
    private List<CreekRoute> routes;
    private @Nullable String active;
    private double linkDistance;
    private CreekRoutePreview preview;

    @BeforeEach
    void setUp(Env env) {
        this.instance = env.createFlatInstance();
        this.connection = env.createConnection();
        this.builder = this.connection.connect(this.instance, new Pos(0, 40, 0));
        this.routes = List.of(LONG, BRANCH);
        this.active = "A";
        this.linkDistance = 3.0D;
        // A copy every time, like the map builder hands them out.
        this.preview = new CreekRoutePreview(this.builder,
                () -> this.routes.stream().map(route -> new CreekRoute(route.name(), route.points())).toList(),
                () -> this.active, () -> this.linkDistance);
    }

    @AfterEach
    void tearDown(Env env) {
        this.preview.hide();
        env.destroyInstance(this.instance, true);
    }

    @Test
    @DisplayName("Only particles within reach of the builder are sent")
    void drawsOnlyWithinReach() {
        Collector<ParticlePacket> particles = this.connection.trackIncoming(ParticlePacket.class);

        this.preview.draw();

        List<ParticlePacket> sent = particles.collect();
        assertFalse(sent.isEmpty());
        assertTrue(sent.stream().allMatch(packet -> packet.x() <= CreekRoutePreview.REACH));
    }

    @Test
    @DisplayName("The particles follow the builder along the route")
    void followsTheBuilder() {
        this.preview.draw();
        this.builder.teleport(new Pos(200, 40, 0)).join();
        Collector<ParticlePacket> particles = this.connection.trackIncoming(ParticlePacket.class);

        this.preview.draw();

        List<ParticlePacket> sent = particles.collect();
        assertTrue(sent.stream().anyMatch(packet -> packet.x() == 200.0D), "the end of the route");
        assertTrue(sent.stream().allMatch(packet -> packet.x() >= 200.0D - CreekRoutePreview.REACH));
    }

    @Test
    @DisplayName("As long as nothing changes, the drawing is kept")
    void keepsTheDrawing() {
        assertSame(this.preview.drawing(), this.preview.drawing());
    }

    @Test
    @DisplayName("A changed point, link distance or active route makes a new drawing")
    void changesMakeANewDrawing() {
        CreekRoutePreview.Drawing first = this.preview.drawing();
        assertEquals(List.of(new Vec(0, 40, 0)), first.linked());

        this.linkDistance = 1.0D;
        CreekRoutePreview.Drawing apart = this.preview.drawing();
        assertNotSame(first, apart);
        assertEquals(List.of(), apart.linked());

        this.routes = List.of(CreekRoute.ofPositions("A", List.of(new Vec(0, 40, 0), new Vec(1, 40, 0))), BRANCH);
        assertEquals(List.of(new Vec(0.5, 40, 0)), this.preview.drawing().line());

        this.active = "B";
        assertEquals(List.of(new Vec(0, 40, 2), new Vec(0, 40, 20)), this.preview.drawing().points());

        this.active = null;
        assertNull(this.preview.drawing());
    }
}
