package dev.glowline.client;

import dev.glowline.Glowline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
//? if <1.20.5
/*import net.minecraft.client.gui.GuiGraphics;*/

/**
 * A player's own Glowline settings on a screen of the game's own kind, opened from the mod list (docs/plan.md 4.6):
 * how far a run's coloured light reaches ({@link LightReach}), on a slider from 1 to 12 blocks as the render distance
 * is set, each step kept as it is taken; and a button back to the screen it was opened from.
 */
public final class GlowlineSettingsScreen extends Screen {
    /** The title, as a lang key. */
    private static final String TITLE = Glowline.MOD_ID + ".settings";
    /** How wide the slider and the button are, how high each row, and how far down the title and the first row lie. */
    private static final int WIDTH = 310;
    private static final int ROW = 20;
    private static final int TITLE_TOP = 15;
    private static final int FIRST_ROW = 40;
    private static final int DONE_FROM_BOTTOM = 27;
    private static final int BUTTON_WIDTH = 200;

    private final Screen parent;

    public GlowlineSettingsScreen(Screen parent) {
        super(Component.translatable(TITLE));
        this.parent = parent;
    }

    /** Hands the game the screen, to open from the mod list, as a client half's feature does what it draws by. */
    public static void register(ClientPlatform platform) {
        platform.settingsScreen(GlowlineSettingsScreen::new);
    }

    @Override
    protected void init() {
        int titleWidth = font.width(title);
        addRenderableWidget(new StringWidget((width - titleWidth) / 2, TITLE_TOP, titleWidth, font.lineHeight, title,
            font));
        addRenderableWidget(new ReachSlider((width - WIDTH) / 2, FIRST_ROW, WIDTH));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds((width - BUTTON_WIDTH) / 2, height - DONE_FROM_BOTTOM, BUTTON_WIDTH, ROW).build());
    }

    //? if <1.20.5 {
    /*/^* Its background first, which the game draws of itself on every screen only from 1.20.5. ^/
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
    *///?}

    /** Back to the screen it was opened from: from 26.2, which keeps screens in layers, by closing it as any is. */
    @Override
    public void onClose() {
        //? if >=26.2 {
        /*super.onClose();
        *///?} else
        Minecraft.getInstance().setScreen(parent);
    }

    /** The slider of how far a strip glowing full has its coloured light reach, a step a block. */
    private static final class ReachSlider extends AbstractSliderButton {
        ReachSlider(int x, int y, int width) {
            super(x, y, width, ROW, Component.empty(), share(LightReach.atFull()));
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(LightReach.said(blocks()));
        }

        @Override
        protected void applyValue() {
            LightReach.set(blocks());
        }

        /** The blocks the slider stands at, its nearest step. */
        private int blocks() {
            return LightReach.NEAREST + (int) Math.round(value * (LightReach.FARTHEST - LightReach.NEAREST));
        }

        /** How far along the slider a reach stands, from 0 at the nearest to 1 at the farthest. */
        private static double share(int blocks) {
            return (blocks - LightReach.NEAREST) / (double) (LightReach.FARTHEST - LightReach.NEAREST);
        }
    }
}
