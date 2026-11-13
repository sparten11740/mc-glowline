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
    // `//? if` blocks or a version tree (docs/plan.md 2.2). Each rule names the earliest release with the new name.
    fun rename(since: String, from: String, to: String) =
        replacements.string(current.parsed >= since) { replace(from, to) }

    rename("1.21.11", "resources.ResourceLocation;", "resources.Identifier;")
    rename("1.21.11", "ResourceLocation ", "Identifier ")
    rename("1.21.11", "ResourceLocation.", "Identifier.")
    // Fabric API names its creative menu events after Mojang's names from 26.1.
    rename("26.1", "fabric.api.itemgroup.v1.ItemGroupEvents", "fabric.api.creativetab.v1.CreativeModeTabEvents")
    rename("26.1", "ItemGroupEvents.modifyEntriesEvent", "CreativeModeTabEvents.modifyOutputEvent")
    rename("26.3", "PushReaction.DESTROY", "PushReaction.POPPED")
    // Mojang mended the spelling of noCollission by 1.21.11.
    rename("1.21.11", ".noCollission()", ".noCollision()")
}
