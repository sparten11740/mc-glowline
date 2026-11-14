package dev.glowline.compat.jade;

import dev.glowline.compat.jade.client.LightsTooltip;
import dev.glowline.controller.PanelBlock;
import dev.glowline.strip.StripBlock;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Glowline with Jade (docs/plan.md 8): looking at a strip or an LED Panel, Jade's tooltip says how many strips its run
 * has and, where a panel lights them, the panel's colour and mode, what redstone does to them and whether its alarm is
 * armed, each line beside a picture. Jade finds this plugin itself, by its annotation on Forge and NeoForge and by the
 * {@code jade} entry point in fabric.mod.json on Fabric, so it is not in {@code Compat}'s table, and asks it for its
 * tooltips only on a client.
 */
@WailaPlugin
public final class JadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(LightsTooltip.STRIP, StripBlock.class);
        registration.registerBlockComponent(LightsTooltip.PANEL, PanelBlock.class);
    }
}
