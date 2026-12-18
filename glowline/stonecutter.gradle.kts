plugins {
    id("dev.kikugie.stonecutter")
}

// The node the IDE shows and runs; switch with the "Set active project to ..." tasks, and back before committing.
stonecutter active "1.21.1-neoforge"

stonecutter parameters {
    // `//? if fabric`, `//? if neoforge` and `//? if forge` in the sources, from the loader half of the node's name,
    // and `//? if forgelike` for what Forge and NeoForge share (DeferredRegister, Forge Energy, ModelData).
    val loader = current.project.substringAfterLast('-')
    constants.match(loader, "fabric", "neoforge", "forge")
    constants["forgelike"] = loader == "forge" || loader == "neoforge"

    // Plain renames, swapped in for the versions from the checked-in node (1.21.1) up that have them, as Blockpilot's
    // are. What differs below 1.21.1 goes in src/1.20.1 rather than in renames, and anything beyond a rename in
    // `//? if` blocks or a version tree (docs/plan.md 2.2). Each rule names the earliest release with the new name,
    // has a use, and keeps its new text out of the code every node compiles and out of src/1.21.1, as switching the
    // active node runs the rules backwards over them (RenameRulesTest).
    fun rename(since: String, from: String, to: String) =
        replacements.string(current.parsed >= since) { replace(from, to) }

    rename("1.21.11", "resources.ResourceLocation;", "resources.Identifier;")
    rename("1.21.11", "ResourceLocation ", "Identifier ")
    rename("1.21.11", "ResourceLocation.", "Identifier.")
    // Fabric API names its creative menu tab builder after Mojang's names from 26.1.
    rename("26.1", "fabric.api.itemgroup.v1.FabricItemGroup", "fabric.api.creativetab.v1.FabricCreativeModeTab")
    rename("26.1", "FabricItemGroup.builder()", "FabricCreativeModeTab.builder()")
    rename("26.3", "PushReaction.DESTROY", "PushReaction.POPPED")
    // Blocks sound by sets of sounds from 26.4, and some sounds are reached only through their set.
    rename("26.4", "net.minecraft.world.level.block.SoundType;",
        "net.minecraft.world.level.block.sounds.BlockSoundSets;")
    rename("26.4", ".sound(SoundType.", ".sound(BlockSoundSets.")
    rename("26.4", "SoundEvents.WOOD_HIT", "SoundEvents.WOOD.hitSound().orElseThrow().value()")
    rename("26.4", "SoundEvents.AMETHYST_CLUSTER_PLACE",
        "SoundEvents.AMETHYST_CLUSTER.placeSound().orElseThrow().value()")
    rename("26.4", "SoundEvents.BOOK_PAGE_TURN,", "SoundEvents.BOOK_PAGE_TURN.value(),")
    // A source of water takes no falling flag from 26.4.
    rename("26.4", "Fluids.WATER.getSource(false)", "Fluids.WATER.getSource()")
    // A block entity's update tag is made for a holder getter's provider from 26.4.
    rename("26.4", "getUpdateTag(HolderLookup.Provider", "getUpdateTag(net.minecraft.core.HolderGetter.Provider")
    // A block entity renderer's camera state moved among the level's render states in 26.1.
    rename("26.1", "renderer.state.CameraRenderState;", "renderer.state.level.CameraRenderState;")
    // Full brightness, as a light level a vertex carries, moved from the light texture to a util of its own in 26.1.
    rename("26.1", "net.minecraft.client.renderer.LightTexture;", "net.minecraft.util.LightCoordsUtil;")
    rename("26.1", "LightTexture.FULL_BRIGHT", "LightCoordsUtil.FULL_BRIGHT")
    // The game renderer's camera lost its getter's "get" in 26.2.
    rename("26.2", ".getMainCamera()", ".mainCamera()")
    // Mojang mended the spelling of noCollission by 1.21.11.
    rename("1.21.11", ".noCollission()", ".noCollision()")
}
