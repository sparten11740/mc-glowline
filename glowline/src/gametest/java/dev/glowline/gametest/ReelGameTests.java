package dev.glowline.gametest;

import dev.glowline.reel.Reeling;
import dev.glowline.reel.Reels;
import dev.glowline.reel.rules.ReelTrail;
import dev.glowline.strip.CornerStates;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.CornerPath;
import dev.glowline.strip.rules.StripPath;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The light reel's GameTests: a player walking with it lays strips behind them on the floor, joined and running the way
 * they walk, and walking back picks them up into their inventory, as their bare hand would.
 */
final class ReelGameTests {
    /** How many blocks long the floor walked is, south from the site's corner, and how many strips are carried. */
    private static final int FLOOR = 6;
    private static final int CARRIED = 3;
    /** The way a strip runs along the floor walked, north to south, and the end of it back along the trail. */
    private static final String ALONG = "down:north down:south";
    private static final String BACK = "down:north";
    /** How many blocks long the floor walked with a reel that never runs out is: past its eighth strip. */
    private static final int MARKED_FLOOR = ReelTrail.CHEVRON_EVERY + 2;
    /** The way a player faces looking east, in Minecraft's degrees. */
    private static final float FACING_EAST = -90;
    /** How many corner strips lie along the foot of the wall, from the floor's start, before the reel walks past. */
    private static final int CORNER_RUN = 2;

    private ReelGameTests() {
    }

    /**
     * A survival player carrying three strips walks south along a floor with a laying reel: a strip goes down behind
     * each step, joined to the one before, until they have none left; walking back, the strips come up again into
     * their inventory, the newest first, but for the first, which nothing lies before; used again, the reel stops.
     */
    static void laysAndPicksUp(GameTestHelper helper) {
        IntStream.range(0, FLOOR).forEach(z -> helper.setBlock(new BlockPos(1, 0, z), Blocks.STONE));
        ServerPlayer player = GameTestKit.serverPlayer(helper);
        ItemStack reel = new ItemStack(Reels.item());
        player.setItemInHand(InteractionHand.MAIN_HAND, reel);
        player.getInventory().setItem(1, new ItemStack(Strips.item(), CARRIED));
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        walk(helper, player, reel, 0, 1, 2, 3, 4);
        expectStrips(helper, List.of(0, 1, 2), "walking south with three strips");
        expectCarried(player, 0, "having laid them all");
        walk(helper, player, reel, 3, 2, 1, 0);
        expectStrips(helper, List.of(0), "walking back");
        expectCarried(player, 2, "having picked two up");
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        if (Reeling.laying(reel)) {
            throw new IllegalStateException("a laying reel used again still lays");
        }
    }

    /**
     * A creative player walks south with a laying reel, never running out: the eighth strip laid carries a chevron
     * pointing back along the trail, to the north, and the strips beside it none.
     */
    static void marksEveryEighthStrip(GameTestHelper helper) {
        IntStream.range(0, MARKED_FLOOR).forEach(z -> helper.setBlock(new BlockPos(1, 0, z), Blocks.STONE));
        ServerPlayer player = GameTestKit.serverPlayer(helper);
        player.setGameMode(GameType.CREATIVE);
        ItemStack reel = new ItemStack(Reels.item());
        player.setItemInHand(InteractionHand.MAIN_HAND, reel);
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        walk(helper, player, reel, IntStream.range(0, MARKED_FLOOR).toArray());
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        int eighth = ReelTrail.CHEVRON_EVERY - 1;
        for (int z = eighth - 1; z <= eighth + 1; z++) {
            BlockPos at = helper.absolutePos(new BlockPos(1, 1, z));
            StripPath.End chevron = helper.getLevel().getBlockEntity(at) instanceof StripBlockEntity strip
                ? strip.chevron() : null;
            String wanted = z == eighth ? BACK : "none";
            String found = chevron == null ? "none" : chevron.toString();
            if (!wanted.equals(found)) {
                throw new IllegalStateException("the strip laid " + (z + 1) + "th carries the chevron " + found
                    + ", not " + wanted);
            }
        }
    }

    /**
     * A survival player with a laying reel in their off hand and a sword in their main hand walks south and back: the
     * strips come up again as their bare hand would break them, and the sword is not worn.
     */
    static void wearsNoTool(GameTestHelper helper) {
        IntStream.range(0, FLOOR).forEach(z -> helper.setBlock(new BlockPos(1, 0, z), Blocks.STONE));
        ServerPlayer player = GameTestKit.serverPlayer(helper);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemStack reel = new ItemStack(Reels.item());
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        player.setItemInHand(InteractionHand.OFF_HAND, reel);
        player.getInventory().setItem(1, new ItemStack(Strips.item(), CARRIED));
        Reeling.used(helper.getLevel(), player, InteractionHand.OFF_HAND);
        walk(helper, player, reel, 0, 1, 2, 3);
        walk(helper, player, reel, 2, 1, 0);
        expectCarried(player, CARRIED - 1, "having picked two up with a sword in hand");
        if (player.getMainHandItem() != sword || sword.getDamageValue() != 0) {
            throw new IllegalStateException("picking strips up with a reel left the sword in hand worn by "
                + sword.getDamageValue() + ", now holding " + player.getMainHandItem());
        }
    }

    /**
     * A player looking east walks south with a laying reel: the first strip, with nothing to join, runs north to south,
     * the way they walk, not the way they look; and those after it run on along the floor.
     */
    static void laysTheWayWalked(GameTestHelper helper) {
        IntStream.range(0, FLOOR).forEach(z -> helper.setBlock(new BlockPos(1, 0, z), Blocks.STONE));
        ServerPlayer player = GameTestKit.serverPlayer(helper);
        player.setGameMode(GameType.CREATIVE);
        player.setYRot(FACING_EAST);
        ItemStack reel = new ItemStack(Reels.item());
        player.setItemInHand(InteractionHand.MAIN_HAND, reel);
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        walk(helper, player, reel, 0, 1);
        expectStrips(helper, List.of(0), "looking east, having walked a block south");
        walk(helper, player, reel, 2, 3);
        expectStrips(helper, List.of(0, 1, 2), "looking east, walking on south");
    }

    /**
     * A player walks south along the foot of a wall with a laying reel, on past the end of a run of corner strips
     * tucked into the edge there, whose free end runs on into the blocks they leave: the reel lays strips on the
     * floor, as it always does, not corner strips running the corner run on.
     */
    static void laysFloorStripsPastACornerRun(GameTestHelper helper) {
        IntStream.range(0, FLOOR).forEach(z -> helper.setBlock(new BlockPos(1, 0, z), Blocks.STONE));
        IntStream.range(0, FLOOR).forEach(z -> helper.setBlock(new BlockPos(0, 1, z), Blocks.STONE));
        CornerPath skirting = CornerPath.along(CornerPath.Edge.of(Direction.DOWN, Direction.WEST));
        BlockState corner = Strips.cornerBlock().defaultBlockState().setValue(CornerStates.PATH, skirting.number());
        IntStream.range(0, CORNER_RUN).forEach(z -> helper.setBlock(new BlockPos(1, 1, z), corner));
        ServerPlayer player = GameTestKit.serverPlayer(helper);
        player.setGameMode(GameType.CREATIVE);
        ItemStack reel = new ItemStack(Reels.item());
        player.setItemInHand(InteractionHand.MAIN_HAND, reel);
        Reeling.used(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        walk(helper, player, reel, IntStream.range(CORNER_RUN, FLOOR).toArray());
        for (int z = CORNER_RUN; z < FLOOR - 1; z++) {
            String laid = laidAt(helper, z);
            if (!ALONG.equals(laid)) {
                throw new IllegalStateException("walking past the end of a corner run along a wall, the strip laid "
                    + z + " blocks along is " + laid + ", not " + ALONG);
            }
        }
    }

    /** Has a player stand on the floor in each block along it in turn, so many south of its start, the reel ticking. */
    private static void walk(GameTestHelper helper, ServerPlayer player, ItemStack reel, int... blocksSouth) {
        for (int z : blocksSouth) {
            BlockPos at = helper.absolutePos(new BlockPos(1, 1, z));
            player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            player.setOnGround(true);
            Reeling.ticked(helper.getLevel(), player, reel);
        }
    }

    /** Fails unless strips lie along the floor in just the blocks so many south of its start, running along it. */
    private static void expectStrips(GameTestHelper helper, List<Integer> blocksSouth, String when) {
        for (int z = 0; z < FLOOR; z++) {
            String laid = laidAt(helper, z);
            String wanted = blocksSouth.contains(z) ? ALONG : "none";
            if (!wanted.equals(laid)) {
                throw new IllegalStateException(when + ", the strip " + z + " blocks along is " + laid + ", not "
                    + wanted);
            }
        }
    }

    /**
     * What lies on the floor walked so many blocks south of its start: a strip, by its path; a corner strip, by its
     * path after "corner"; or "none".
     */
    private static String laidAt(GameTestHelper helper, int blocksSouth) {
        BlockState state = helper.getBlockState(new BlockPos(1, 1, blocksSouth));
        if (state.is(Strips.cornerBlock())) {
            return "corner " + CornerStates.path(state);
        }
        return state.is(Strips.block()) ? StripStates.path(state).toString() : "none";
    }

    /** Fails unless a player carries so many strips. */
    private static void expectCarried(ServerPlayer player, int strips, String when) {
        int carried = IntStream.range(0, player.getInventory().getContainerSize())
            .mapToObj(player.getInventory()::getItem).filter(stack -> Strips.lays(stack.getItem()))
            .mapToInt(ItemStack::getCount).sum();
        if (carried != strips) {
            throw new IllegalStateException(when + ", the player carries " + carried + " strips, not " + strips);
        }
    }
}
