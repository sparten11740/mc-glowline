package dev.glowline.compat;

import dev.glowline.Glowline;
import dev.glowline.Platform;
import java.util.List;
import java.util.function.Consumer;

/**
 * The other mods Glowline works with (docs/plan.md 8), each optional: an integration, in {@code dev.glowline.compat}
 * under the mod's own package, is entered only when its mod is loaded, and is named here by its class's name, so a node
 * built without the mod (its integration's sources left out, see integrations.gradle.kts) and a game without it never
 * load a class that names the mod's. An integration that the mod present does not fit, as an older version with other
 * classes would not, is skipped with a warning rather than stopping the game.
 */
public final class Compat {
    /**
     * An integration: the mod's id, and the class that enters it, which has a constructor taking nothing and takes the
     * platform, to register what it adds.
     */
    private record Integration(String modId, String className) {
    }

    /** Every integration. */
    private static final List<Integration> INTEGRATIONS = List.of(
        new Integration("create", "dev.glowline.compat.create.CreateCompat"),
        new Integration("computercraft", "dev.glowline.compat.computercraft.PanelPeripheral"));

    private Compat() {
    }

    /** Enters every integration whose mod is loaded, as the {@link Consumer} of the platform it is. */
    public static void init(Platform platform) {
        INTEGRATIONS.stream().filter(integration -> platform.isModLoaded(integration.modId()))
            .forEach(integration -> enter(integration, platform));
    }

    @SuppressWarnings("unchecked")
    private static void enter(Integration integration, Platform platform) {
        try {
            ((Consumer<Platform>) Class.forName(integration.className()).asSubclass(Consumer.class).getConstructor()
                .newInstance()).accept(platform);
            Glowline.LOG.info("Glowline works with {}", integration.modId());
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            Glowline.LOG.warn("Glowline could not work with {} as it is here", integration.modId(), e);
        }
    }
}
