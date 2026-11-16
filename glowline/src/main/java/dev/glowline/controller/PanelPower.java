package dev.glowline.controller;

import dev.glowline.Platform;
import dev.glowline.controller.rules.PowerStore;
import dev.glowline.strip.rules.Glow;
import java.util.Map;
import java.util.function.Function;

/**
 * A controller's power side (docs/plan.md 8, Energy), while its server has controllers take energy
 * ({@link PowerSwitch}): its energy store, which other mods' cables and generators fill through the loader's energy
 * API, and once a second the cost of the strips it lights paid from it, by the rules of {@link PowerStore}, so it
 * knows whether it is powered. It tells its controller to save it at most once a second, however often a cable fills
 * it. Saved under its key only while power is taken, so a server without power saves controllers as before; a
 * controller saved without it starts empty.
 */
final class PanelPower implements Platform.EnergyStore {
    /** The key its energy is saved under; saved worlds hold it. */
    static final String ENERGY = "energy";
    /** How often it pays for its light, in its controller's ticks: once a second. */
    private static final int PAY_TICKS = 20;

    /** Marks its controller changed, to be saved. */
    private final Runnable unsaved;
    private PowerStore store = PowerStore.EMPTY;
    /** Its controller's ticks until it next pays: none at first, so it pays as soon as it has walked its runs. */
    private int ticksToPay;
    /** Whether energy came or went since its controller was last marked changed. */
    private boolean filled;

    PanelPower(Runnable unsaved) {
        this.unsaved = unsaved;
    }

    /** Whether its controller's runs may light: always, where its server takes no energy. */
    boolean powered() {
        return !PowerSwitch.required() || store.powered();
    }

    /**
     * Its tick on the server, while its server takes energy: whether a second has passed since it last paid, so its
     * light is to be paid for now.
     */
    boolean due() {
        ticksToPay--;
        if (ticksToPay > 0) {
            return false;
        }
        ticksToPay = PAY_TICKS;
        return true;
    }

    /**
     * Pays a second's cost of so many strips, glowing so, where it can, or nothing while they glow dark, then checking
     * it could light them again. Whether it was powered and is not now, or the other way round.
     */
    boolean pay(int strips, Glow glow) {
        PowerStore paid = store.paid(PowerStore.cost(strips, PowerSwitch.perStrip()), glow);
        boolean flipped = paid.powered() != store.powered();
        if (filled || paid.stored() != store.stored()) {
            unsaved.run();
        }
        filled = false;
        store = paid;
        return flipped;
    }

    @Override
    public long stored() {
        return store.stored();
    }

    @Override
    public long capacity() {
        return PowerStore.capacity(PowerSwitch.perStrip());
    }

    @Override
    public long receive(long offered, boolean simulate) {
        long taken = store.fits(offered, capacity());
        if (!simulate && taken > 0) {
            store = store.holding(store.stored() + taken);
            filled = true;
        }
        return taken;
    }

    @Override
    public void restore(long stored) {
        store = store.holding(Math.min(stored, capacity()));
        filled = true;
    }

    /** Its energy as saved and sent, under its key, while its server takes energy. */
    void saveTo(Map<String, String> saved) {
        if (PowerSwitch.required()) {
            saved.put(ENERGY, Long.toString(store.stored()));
        }
    }

    /**
     * Its energy from its saved string, none where missing or not understood, no more than it holds; powered or not as
     * its controller's status was saved.
     */
    void loadFrom(Function<String, String> saved, boolean powered) {
        store = new PowerStore(Math.min(energy(saved.apply(ENERGY)), capacity()), powered);
    }

    private static long energy(String saved) {
        try {
            return saved.isEmpty() ? 0 : Math.max(0, Long.parseLong(saved));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
