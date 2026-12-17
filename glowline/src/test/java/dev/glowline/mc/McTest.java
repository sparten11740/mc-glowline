package dev.glowline.mc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** What shared code asks of each Minecraft version ({@link Mc}) is answered as that version has it. */
class McTest {
    /** The one Minecraft version Glowline runs on that draws the level in the view: later ones leave it to the game. */
    private static final String DRAWN_IN_THE_VIEW = "1.20.1";

    /**
     * The level's pose is the frame's whole view before 1.20.5, its move as well as its turn, as the game hands the
     * level's renderers their poses there, and holds nothing of the view from then on (docs/plan.md 4.6). A copy, so
     * changing it leaves the light renderer's own view as it was.
     */
    @Test
    void theLevelsPoseIsTheWholeViewOnlyWhereTheGameDrawsTheLevelInIt() {
        Matrix4f view = new Matrix4f().translation(0.05F, -0.1F, 0).rotateX(0.6F).rotateY(2.1F);
        Matrix4f pose = Mc.levelPose(view);
        String minecraft = System.getProperty("glowline.minecraft");
        assertNotNull(minecraft, "the Minecraft version, which Gradle's test task gives");
        boolean drawnInView = DRAWN_IN_THE_VIEW.equals(minecraft);
        assertEquals(drawnInView ? view : new Matrix4f(), pose, "the pose the level is drawn in");
        assertNotSame(view, pose, "a copy of it");
    }
}
