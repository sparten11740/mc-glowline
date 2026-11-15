package dev.glowline.controller;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.sounds.SoundEvents;

/**
 * Whether a controller lights a run, and if not, why not, which its lamp shows as a picture and a touch answers with a
 * low note (docs/plan.md 4.3): it lights a run; it touches no strip; every strip it touches is lit by a controller
 * placed before it; or it lights a run but cannot pay for its light, where its server has controllers take energy
 * (docs/plan.md 8, Energy), so the run is dark. Sent to clients by name; a name not known reads as lighting a run.
 */
public enum PanelStatus {
    LIT,
    NO_RUN,
    TAKEN,
    UNPOWERED;

    /** How high the low note a dark panel answers a touch with is, as a pitch. */
    private static final float DUD_PITCH = 0.5F;

    /** The status of a panel touching strips or not, and lighting any of them or not. */
    static PanelStatus of(boolean touching, boolean lighting) {
        if (lighting) {
            return LIT;
        }
        return touching ? TAKEN : NO_RUN;
    }

    /** It as power has it: a panel lighting a run is unpowered while it cannot pay for its light; the rest as it is. */
    PanelStatus powered(boolean powered) {
        if (this != LIT && this != UNPOWERED) {
            return this;
        }
        return powered ? LIT : UNPOWERED;
    }

    /** A status by the name it is saved and sent under. */
    static PanelStatus named(String name) {
        return Arrays.stream(values()).filter(status -> status.name().toLowerCase(Locale.ROOT).equals(name))
            .findFirst().orElse(LIT);
    }

    /**
     * The low note a touch is answered with as well as its control's, while the panel lights nothing; none while lit.
     */
    Optional<PanelControls.Note> dud() {
        return this == LIT ? Optional.empty()
            : Optional.of(new PanelControls.Note(SoundEvents.NOTE_BLOCK_BASS.value(), DUD_PITCH));
    }
}
