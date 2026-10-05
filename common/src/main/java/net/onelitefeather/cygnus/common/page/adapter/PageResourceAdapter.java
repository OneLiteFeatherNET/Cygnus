package net.onelitefeather.cygnus.common.page.adapter;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.utils.Direction;
import net.onelitefeather.cygnus.common.page.PageResource;
import net.onelitefeather.cygnus.common.util.DirectionFaceHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Type;

/**
 * Reads and writes a {@link PageResource}. The rotation is only written for a floor page.
 * A floor page without a valid rotation is read as {@code null}; the callers drop those entries.
 *
 * @author theEvilReaper
 * @version 1.1.0
 * @since 1.0.0
 **/
public final class PageResourceAdapter implements JsonSerializer<PageResource>, JsonDeserializer<PageResource> {

    private static final String POSITION_KEY = "position";
    private static final Logger LOGGER = LoggerFactory.getLogger(PageResourceAdapter.class);
    private static final String FACE_KEY = "face";
    private static final String ROTATION_KEY = "rotation";

    @Override
    public @Nullable JsonElement serialize(@Nullable PageResource src, Type typeOfSrc, JsonSerializationContext context) {
        if (src == null) return null;
        JsonObject object = new JsonObject();
        object.addProperty(FACE_KEY, src.face().name());
        object.add(POSITION_KEY, context.serialize(src.position(), Vec.class));
        if (src.rotation() != null) {
            object.addProperty(ROTATION_KEY, src.rotation().name());
        }
        return object;
    }

    @Override
    public @Nullable PageResource deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
        String face = "north";
        Point position;

        JsonObject object = json.getAsJsonObject();

        if (object.has(FACE_KEY)) {
            face = object.get(FACE_KEY).getAsString();
        }

        if (!object.has(POSITION_KEY)) {
            throw new IllegalStateException("The position can't be null");
        }

        position = context.deserialize(object.get(POSITION_KEY), Vec.class);
        Direction direction = DirectionFaceHelper.parseDirection(face);
        if (direction != Direction.DOWN) {
            return new PageResource(position, direction);
        }
        String rotationValue = object.has(ROTATION_KEY) ? object.get(ROTATION_KEY).getAsString() : null;
        Direction rotation = DirectionFaceHelper.parseRotation(rotationValue);
        if (rotation == null) {
            LOGGER.warn("Skipping the floor page at {}: it has no valid rotation ({})", position, rotationValue);
            return null;
        }
        return new PageResource(position, Direction.DOWN, rotation);
    }
}
