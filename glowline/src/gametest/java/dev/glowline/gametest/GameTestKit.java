package dev.glowline.gametest;

import com.mojang.datafixers.DataFixer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
//? if >=1.21.11
/*import java.util.List;*/
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
//? if >=1.20.2
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21.5
/*import net.minecraft.network.chat.Component;*/
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;

/** The GameTest helper's calls that differ between Minecraft versions, so the tests themselves never branch on one. */
final class GameTestKit {
    /** The data version the game takes a structure saved with none to be at, as its own loader does. */
    private static final int UNVERSIONED = 500;
    /** The author a structure has when none is named, as the game's own template starts with; it is never saved. */
    private static final String UNKNOWN_AUTHOR = "?";

    /**
     * The loader's make-believe server players, as its glue hands them to {@link GlowlineTests#all}: players the game
     * takes for real ones on the server, though none logs in, so no mod sends one what a client would be sent.
     */
    static Function<ServerLevel, ServerPlayer> serverPlayers;

    private GameTestKit() {
    }

    /**
     * The loader's make-believe player on the test's level, as a test plays as a player on the server with: in
     * survival, carrying nothing, on the ground, facing south and looking level, whatever a test before left it doing.
     */
    static ServerPlayer serverPlayer(GameTestHelper helper) {
        ServerPlayer player = serverPlayers.apply(helper.getLevel());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setOnGround(true);
        player.setYRot(0);
        player.setXRot(0);
        return player;
    }

    /** A make-believe player in creative mode, on the test's level, as a test lays strips with. */
    static Player creativePlayer(GameTestHelper helper) {
        //? if >=1.21.1 {
        return helper.makeMockPlayer(GameType.CREATIVE);
        //?} else
        /*return helper.makeMockPlayer();*/
    }

    /** A player with nothing in hand using the block a hit lands on, as a click does. */
    static void use(GameTestHelper helper, Player player, BlockHitResult hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockState state = helper.getLevel().getBlockState(hit.getBlockPos());
        //? if >=1.20.5 {
        state.useWithoutItem(helper.getLevel(), player, hit);
        //?} else
        /*state.use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);*/
    }

    /** Uses an item on a block as a player clicking it does: the block's own use of the item, as shears on a strip. */
    static void useOn(GameTestHelper helper, Player player, ItemStack stack, BlockHitResult hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockState state = helper.getLevel().getBlockState(hit.getBlockPos());
        //? if >=1.20.5 {
        state.useItemOn(stack, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        //?} else
        /*state.use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);*/
    }

    /**
     * Uses an item on a block as a player clicking it does when the block does not take it: the item's own use, as
     * placing it or a panel's item sneaking.
     */
    static void itemUseOn(Player player, ItemStack stack, BlockHitResult hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    /** Ticks the water or lava at a block of the site once, as the level does when its tick comes: it flows on. */
    static void tickFluid(GameTestHelper helper, BlockPos at) {
        BlockPos pos = helper.absolutePos(at);
        ServerLevel level = helper.getLevel();
        //? if >=1.21.2 {
        /*level.getFluidState(pos).tick(level, pos, level.getBlockState(pos));
        *///?} else
        level.getFluidState(pos).tick(level, pos);
    }

    /** What picking a block of the site gives, as middle-clicking it in creative mode does. */
    static ItemStack picked(GameTestHelper helper, BlockPos at) {
        BlockPos pos = helper.absolutePos(at);
        BlockState state = helper.getLevel().getBlockState(pos);
        //? if >=1.21.4 {
        /*return state.getCloneItemStack(helper.getLevel(), pos, true);
        *///?} else
        return state.getBlock().getCloneItemStack(helper.getLevel(), pos, state);
    }

    /** The data version this Minecraft saves at, by which the game upgrades what an older one saved. */
    static int dataVersion() {
        //? if >=1.21.6 {
        /*return SharedConstants.getCurrentVersion().dataVersion().version();
        *///?} else
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    /**
     * A box of the site saved as a structure, its blocks and their block entities, as this version saves one, leaving
     * no block out (1.21.11 names those it leaves out in a list; the versions between it and 1.21.1 were not looked
     * at).
     */
    static CompoundTag saveStructure(GameTestHelper helper, BlockPos from, BlockPos size) {
        //? if >=26.4 {
        /*StructureTemplate template = StructureTemplate.createFromWorld(helper.getLevel(), helper.absolutePos(from),
            size, UNKNOWN_AUTHOR, false, List.of());
        *///?} else if >=1.21.11 {
        /*StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(helper.getLevel(), helper.absolutePos(from), size, false, List.of());
        *///?} else {
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(helper.getLevel(), helper.absolutePos(from), size, false, null);
        //?}
        return template.save(new CompoundTag());
    }

    /**
     * Places a saved structure on the site, first upgraded from the version that saved it to this one, as the game
     * upgrades a structure file it loads.
     */
    static void placeStructure(GameTestHelper helper, CompoundTag saved, BlockPos at) {
        placeStructure(helper, saved, at, new StructurePlaceSettings());
    }

    /**
     * Places a saved structure on the site as {@link #placeStructure(GameTestHelper, CompoundTag, BlockPos)} does,
     * turned or mirrored as the settings say.
     */
    static void placeStructure(GameTestHelper helper, CompoundTag saved, BlockPos at, StructurePlaceSettings settings) {
        int savedAt = NbtUtils.getDataVersion(saved, UNVERSIONED);
        DataFixer upgrade = helper.getLevel().getServer().getFixerUpper();
        //? if >=26.4 {
        /*StructureTemplate template = StructureTemplate.load(helper.getLevel().holderLookup(Registries.BLOCK),
            DataFixTypes.STRUCTURE.updateToCurrentVersion(upgrade, saved, savedAt));
        *///?} else {
        StructureTemplate template = new StructureTemplate();
        template.load(helper.getLevel().holderLookup(Registries.BLOCK),
            DataFixTypes.STRUCTURE.updateToCurrentVersion(upgrade, saved, savedAt));
        //?}
        BlockPos origin = helper.absolutePos(at);
        template.placeInWorld(helper.getLevel(), origin, origin, settings, helper.getLevel().getRandom(),
            Block.UPDATE_CLIENTS);
    }

    /** Writes a tag to a file, compressed as the game writes its saves. */
    static void writeNbt(CompoundTag tag, Path file) throws IOException {
        try (OutputStream out = Files.newOutputStream(file)) {
            NbtIo.writeCompressed(tag, out);
        }
    }

    /** Reads a tag from a file written as the game writes its saves. */
    static CompoundTag readNbt(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            //? if >=1.20.2 {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            //?} else
            /*return NbtIo.readCompressed(in);*/
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + file, e);
        }
    }

    /** Fails the test, saying why. */
    static void fail(GameTestHelper helper, String why) {
        //? if >=1.21.5 {
        /*helper.fail(Component.literal(why));
        *///?} else
        helper.fail(why);
    }
}
