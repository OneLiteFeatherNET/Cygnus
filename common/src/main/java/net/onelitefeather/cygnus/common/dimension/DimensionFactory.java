package net.onelitefeather.cygnus.common.dimension;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.util.RGBLike;
import net.minestom.server.MinecraftServer;
import net.minestom.server.color.Color;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.world.clock.WorldClock;
import net.minestom.server.world.DimensionType;
import net.minestom.server.world.attribute.EnvironmentAttribute;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;

/**
 * Small factory class to create custom {@link RegistryKey<DimensionType>} instances from custom
 * dimension presets.
 * <p>
 * Registry data only reaches a client during its configuration phase, so every dimension a player
 * may end up in has to be registered before that player logs in - or the player has to be sent
 * back through a configuration phase, which is what the setup module's atmosphere preview does.
 * </p>
 *
 * @author Joltra
 * @version 2.2.0
 * @since 2.6.6
 */
public final class DimensionFactory {

    /**
     * The share a play map passes: the full horror light of the resource pack.
     */
    public static final float FULL_HORROR_LIGHT = 1f;

    /**
     * The vanilla default of {@code minecraft:visual/night_vision_color}, a neutral grey.
     */
    private static final int VANILLA_NIGHT_VISION = 153;

    private DimensionFactory() {
        throw new UnsupportedOperationException();
    }

    /**
     * Creates and registers a new dimension type under the given registry key.
     *
     * @param registryKey the key the dimension is registered under
     * @param atmosphere  the values the dimension should carry
     * @param horrorLight how far the resource pack darkens the light, see {@link #horrorLightMarker(float)}
     * @return the key of the registered dimension type
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static RegistryKey<DimensionType> create(Key registryKey, DimensionAtmosphere atmosphere, float horrorLight) {
        DimensionType.Builder builder = DimensionType.builder()
                .setAttribute(EnvironmentAttribute.FOG_START_DISTANCE, atmosphere.fogStartDistance())
                .setAttribute(EnvironmentAttribute.FOG_END_DISTANCE, atmosphere.fogEndDistance())
                .setAttribute(EnvironmentAttribute.SKY_FOG_END_DISTANCE, atmosphere.skyFogEndDistance())
                .setAttribute(EnvironmentAttribute.FOG_COLOR, atmosphere.fogColor())
                .setAttribute(EnvironmentAttribute.SKY_COLOR, atmosphere.skyColor())
                .setAttribute(EnvironmentAttribute.SKY_LIGHT_COLOR, atmosphere.skyLightColor())
                .setAttribute(EnvironmentAttribute.SKY_LIGHT_FACTOR, atmosphere.skyLightFactor())
                .setAttribute(EnvironmentAttribute.AMBIENT_LIGHT_COLOR, atmosphere.ambientLightColor())
                .setAttribute(EnvironmentAttribute.NIGHT_VISION_COLOR, horrorLightMarker(horrorLight))
                .setAttribute(EnvironmentAttribute.SUN_ANGLE, 180f)
                .setAttribute(EnvironmentAttribute.MOON_ANGLE, 180f);

        RegistryKey<WorldClock> clock = overworldClock();
        if (clock != null) {
            builder.defaultClock(clock);
        }

        return MinecraftServer.getDimensionTypeRegistry().register(registryKey, builder.build());
    }

    /**
     * Builds the night vision color the resource pack's lightmap reads as its horror light share.
     *
     * <p>On 26.3 the lightmap shader can no longer read the fog color, so a dimension tells it how
     * dark to be through this attribute instead. The shader takes red minus the larger of green and
     * blue: the vanilla grey reads as {@code 0}, so the light stays vanilla, and pure red reads as
     * {@code 1}, the full horror light. Vanilla itself only uses the color while night vision is
     * active, and the horror light ignores it, so the marker changes nothing visible.</p>
     *
     * @param share how far to take the light towards the horror light, clamped to {@code [0, 1]}
     * @return the color between the vanilla grey and pure red
     */
    public static RGBLike horrorLightMarker(float share) {
        float clamped = Math.clamp(share, 0f, 1f);
        int other = Math.round(VANILLA_NIGHT_VISION * (1f - clamped));
        int red = Math.round(VANILLA_NIGHT_VISION + (255 - VANILLA_NIGHT_VISION) * clamped);
        return new Color(red, other, other);
    }

    /**
     * Looks up the clock the overworld runs on, so a custom dimension keeps the day/night cycle
     * players expect instead of whatever the builder happens to default to.
     *
     * <p>The key has to be resolved through the registry: {@code RegistryKey#asValue()} answers
     * {@code null} without a registry to resolve against. If the lookup comes up empty the caller
     * keeps the builder default rather than failing to register a dimension over a clock.</p>
     *
     * @return the overworld's clock, or {@code null} if it cannot be resolved
     */
    private static @Nullable RegistryKey<WorldClock> overworldClock() {
        DimensionType overworld = MinecraftServer.getDimensionTypeRegistry().get(DimensionType.OVERWORLD);
        return overworld == null ? null : overworld.defaultClock();
    }

    /**
     * Creates and registers a new dimension type from the given preset, using the preset's own key
     * inside the {@code cygnus} namespace, with the full horror light of a play map.
     *
     * @param preset which should be created
     * @return the key of the registered dimension type
     */
    @Contract(value = "_ -> new", pure = true)
    public static RegistryKey<DimensionType> create(DimensionPreset preset) {
        return create(Key.key("cygnus", preset.getKey()), preset, FULL_HORROR_LIGHT);
    }
}
