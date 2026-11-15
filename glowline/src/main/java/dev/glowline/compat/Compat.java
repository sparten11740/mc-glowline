package dev.glowline.compat;

import dev.glowline.Glowline;
import dev.glowline.Platform;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The other mods Glowline works with (docs/plan.md 8), each optional: an integration, in {@code dev.glowline.compat}
 * under the mod's own package, is entered only when its mod is loaded, and is named here by its class's name, so a node
 * built without the mod (its integration's sources left out, see integrations.gradle.kts) and a game without it never
 * load a class that names the mod's. An integration that the mod present does not fit, as an older version with other
 * classes would not, is skipped with a warning rather than stopping the game. Those of the client half are entered by
 * it, on a client only, with the client's platform; those of an energy API, by a loader with none of its own, with
 * each energy store offered.
 */
public final class Compat {
    /** Team Reborn Energy's mod id: the energy API mods use on Fabric, which has none of its own. */
    public static final String REBORN_ENERGY = "team_reborn_energy";

    /**
     * An integration: the mod's id, and the class that enters it, which has a constructor taking nothing and takes the
     * platform, to register what it adds.
     */
    private record Integration(String modId, String className) {
    }

    /** Every integration of the shared half, entered on clients and servers alike with the platform. */
    private static final List<Integration> INTEGRATIONS = List.of(
        new Integration("create", "dev.glowline.compat.create.CreateCompat"),
        new Integration("computercraft", "dev.glowline.compat.computercraft.PanelPeripheral"));
    /** Every integration of the client half, entered on a client only with the client's platform. */
    private static final List<Integration> CLIENT_INTEGRATIONS = List.of(
        new Integration("luminel", "dev.glowline.compat.luminel.client.LuminelSink"));
    /**
     * Every integration of an energy API, entered with each energy store offered, by a loader with no energy API of
     * its own (Fabric).
     */
    private static final List<Integration> ENERGY_INTEGRATIONS = List.of(
        new Integration(REBORN_ENERGY, "dev.glowline.compat.rebornenergy.RebornEnergy"));

    private Compat() {
    }

    /** Enters every integration of the shared half whose mod is loaded, as the {@link Consumer} of the platform. */
    public static void init(Platform platform) {
        enterLoaded(INTEGRATIONS, platform::isModLoaded, platform);
    }

    /**
     * Enters every integration of the client half whose mod is loaded, as the {@link Consumer} of the client's
     * platform, which says what is loaded; called on a client only, so a server never loads one.
     */
    public static <P> void initClient(P clientPlatform, Predicate<String> loaded) {
        enterLoaded(CLIENT_INTEGRATIONS, loaded, clientPlatform);
    }

    /**
     * Enters every energy API's integration whose mod is loaded, as the {@link Consumer} of an energy store offered,
     * for a loader with no energy API of its own, which says what is loaded.
     */
    public static void offerEnergy(Platform.EnergyOffer<?> offer, Predicate<String> loaded) {
        enterLoaded(ENERGY_INTEGRATIONS, loaded, offer);
    }

    private static <P> void enterLoaded(List<Integration> integrations, Predicate<String> loaded, P platform) {
        integrations.stream().filter(integration -> loaded.test(integration.modId()))
            .forEach(integration -> enter(integration, platform));
    }

    /**
     * Enters an integration; where this jar was built without it, as a node with nothing of the mod's to compile
     * against is, says so and goes on.
     */
    @SuppressWarnings("unchecked")
    private static <P> void enter(Integration integration, P platform) {
        try {
            ((Consumer<P>) Class.forName(integration.className()).asSubclass(Consumer.class).getConstructor()
                .newInstance()).accept(platform);
            Glowline.LOG.info("Glowline works with {}", integration.modId());
        } catch (ClassNotFoundException e) {
            Glowline.LOG.info("Glowline was built without its {} integration, so it leaves {} be", integration.modId(),
                integration.modId());
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            Glowline.LOG.warn("Glowline could not work with {} as it is here", integration.modId(), e);
        }
    }
}
