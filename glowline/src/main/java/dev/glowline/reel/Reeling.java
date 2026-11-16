package dev.glowline.reel;

import dev.glowline.mc.Mc;
import dev.glowline.reel.rules.ReelTrail;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.Strips;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the light reel does in the game, the same on every Minecraft version (docs/plan.md 6); each version's
 * {@link LightReelItem} hands its use and its ticks here. Used, it starts laying, or stops; sneaking stops it too, and
 * so does it leaving its player's hands. While it lays, a strip from its player's inventory goes down behind each step
 * they take on the ground (see {@link ReelTrail}), laid as their own hand lays one, so whatever refuses their strips
 * (a claim, spawn protection, adventure mode) refuses these; and walking back along the trail picks the strips up
 * again, broken as their own bare hand breaks one, wearing no tool they hold, back into their inventory. In creative it
 * never runs out. It glints while it lays; a cast starts it and a click stops it, each strip goes down with a reel's
 * whirr and comes up with the whirr pitched up, and an empty spool clicks dry.
 */
public final class Reeling {
    /** The key a reel keeps under Glowline's name while it lays. */
    private static final String LAYING = "laying";
    /** How loud the reel's sounds are, and how its whirr is pitched laying a strip and picking one up. */
    private static final float VOLUME = 0.6F;
    private static final float LAYING_PITCH = 0.9F;
    private static final float PICKING_UP_PITCH = 1.4F;
    /** The least time between two dry clicks of an empty spool, in ticks: a second. */
    private static final long DRY_CLICK_GAP = 20;
    /** The slots of a player's inventory holding what they carry, the hotbar first: not their armour or off hand. */
    private static final int CARRIED_SLOTS = 36;
    /** The most ticks a reel may go unticked and keep its trail: none missed, so a reel put away starts afresh. */
    private static final long MISSED_TICKS = 1;

    /** Each player's walk while their reel lays, on the server. */
    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    private Reeling() {
    }

    /**
     * A player's walk with a laying reel: the trail it lays, the level that lies in, and when the reel last ticked and
     * last clicked dry, by the game's time.
     */
    private static final class Walk {
        private final ReelTrail trail = new ReelTrail();
        private final ResourceKey<Level> level;
        private long tickedAt;
        private long clickedDryAt = -DRY_CLICK_GAP;

        private Walk(ResourceKey<Level> level, long now) {
            this.level = level;
            this.tickedAt = now;
        }
    }

    /** Whether a reel lays now. */
    public static boolean laying(ItemStack reel) {
        return Boolean.parseBoolean(Mc.notes(reel).get(LAYING));
    }

    /** A reel used, in the air or on a block the block takes nothing from: it starts laying, or stops. */
    public static void used(Level level, Player player, InteractionHand hand) {
        ItemStack reel = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (laying(reel)) {
            stop(server, player, reel);
        } else {
            Mc.note(reel, Map.of(LAYING, "true"));
            WALKS.put(player.getUUID(), new Walk(server.dimension(), server.getGameTime()));
            play(server, player, SoundEvents.FISHING_BOBBER_THROW, 1);
        }
    }

    /**
     * A tick a reel spends in an inventory, on the server: while it lays, in its player's hand and they stand on the
     * ground, a step since the last lays strips or picks one up; out of their hands, or with them sneaking, it stops.
     */
    public static void ticked(ServerLevel level, Entity holder, ItemStack reel) {
        if (!laying(reel) || !(holder instanceof ServerPlayer player)) {
            return;
        }
        if ((player.getMainHandItem() != reel && player.getOffhandItem() != reel) || player.isShiftKeyDown()) {
            stop(level, player, reel);
            return;
        }
        Walk walk = walkOf(level, player);
        if (!player.onGround()) {
            return;
        }
        ReelTrail.Step step = walk.trail.stoodIn(player.blockPosition(), cell -> takes(level, cell));
        step.lays().forEach(lay -> lay(level, player, walk, lay));
        step.pickUp().ifPresent(at -> pickUp(level, player, walk, at));
    }

    /** A reel stops laying, with a click, and its trail is forgotten. */
    private static void stop(ServerLevel level, Player player, ItemStack reel) {
        Mc.note(reel, Map.of());
        WALKS.remove(player.getUUID());
        play(level, player, SoundEvents.WOODEN_BUTTON_CLICK_OFF, 1);
    }

    /**
     * A player's walk, ticked now: a fresh one where their reel was put away since its last tick, or they went to
     * another level, so a strip is never laid for a way it did not see.
     */
    private static Walk walkOf(ServerLevel level, Player player) {
        long now = level.getGameTime();
        Walk walk = WALKS.get(player.getUUID());
        if (walk == null || walk.level != level.dimension() || now - walk.tickedAt > MISSED_TICKS) {
            walk = new Walk(level.dimension(), now);
            WALKS.put(player.getUUID(), walk);
        }
        walk.tickedAt = now;
        return walk;
    }

    /** Whether a strip may lie on the floor of a block: one free to lay it in, whose floor holds a strip. */
    private static boolean takes(ServerLevel level, BlockPos cell) {
        return level.getBlockState(cell).canBeReplaced()
            && StripLights.laying(level, cell, Direction.DOWN, Direction.NORTH, 0, true) != null;
    }

    /**
     * Lays a strip as the trail asks, from its player's inventory, as their hand would lay it on the floor there, and
     * whirrs, every eighth with a chevron pointing back along the trail; refused, nothing is laid; with no strip to
     * lay, the spool clicks dry.
     */
    private static void lay(ServerLevel level, ServerPlayer player, Walk walk, ReelTrail.Lay lay) {
        ItemStack strips = stripsOf(player);
        if (strips.isEmpty()) {
            clickDry(level, player, walk);
            return;
        }
        BlockPos at = lay.at();
        if (StripLights.isStrip(level, at) || !level.mayInteract(player, at)) {
            return;
        }
        BlockHitResult floor = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
        strips.useOn(new Laying(level, player, strips, floor, lay.facing()));
        if (!StripLights.isStrip(level, at)) {
            return;
        }
        if (walk.trail.laid(at)) {
            walk.trail.before(at).ifPresent(back -> StripLights.markBack(level, at, back));
        }
        play(level, player, SoundEvents.FISHING_BOBBER_RETRIEVE, LAYING_PITCH);
    }

    /**
     * The strips a reel lays from: its player's off hand's, else the first they carry, the hotbar first; in creative,
     * an undyed strip where they carry none; else none.
     */
    private static ItemStack stripsOf(Player player) {
        if (Strips.lays(player.getOffhandItem().getItem())) {
            return player.getOffhandItem();
        }
        for (int slot = 0; slot < CARRIED_SLOTS; slot++) {
            ItemStack carried = player.getInventory().getItem(slot);
            if (Strips.lays(carried.getItem())) {
                return carried;
            }
        }
        return player.getAbilities().instabuild ? new ItemStack(Strips.item()) : ItemStack.EMPTY;
    }

    /** An empty spool clicks dry, at most once a second. */
    private static void clickDry(ServerLevel level, Player player, Walk walk) {
        if (level.getGameTime() - walk.clickedDryAt >= DRY_CLICK_GAP) {
            walk.clickedDryAt = level.getGameTime();
            play(level, player, SoundEvents.DISPENSER_FAIL, 1);
        }
    }

    /**
     * Picks up the newest strip of the trail, broken as its player's bare hand would break it, and hands what it drops
     * straight to them, with a whirr pitched up; refused, it stays, forgotten by the trail.
     */
    private static void pickUp(ServerLevel level, ServerPlayer player, Walk walk, BlockPos at) {
        walk.trail.pickedUp(at);
        if (!StripLights.isStrip(level, at) || !breakByHand(level, player, at)) {
            return;
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(at), dropped -> Strips.lays(dropped.getItem().getItem()))
            .forEach(dropped -> handOver(dropped, player));
        play(level, player, SoundEvents.FISHING_BOBBER_RETRIEVE, PICKING_UP_PITCH);
    }

    /**
     * Breaks the block a strip lies in as its player's bare hand would, through their own breaking, so whatever refuses
     * their hand refuses it: what they hold in their main hand is set aside meanwhile, as the game breaks a block with
     * whatever that is, so a reel worked from the off hand wears no tool they hold and brings no tool's enchantments to
     * the strip. Anything put in that hand meanwhile goes into their inventory, or drops at their feet. Whether it
     * broke.
     */
    private static boolean breakByHand(ServerLevel level, ServerPlayer player, BlockPos at) {
        ItemStack held = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        try {
            return player.gameMode.destroyBlock(at);
        } finally {
            ItemStack meanwhile = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            giveBack(level, player, meanwhile);
        }
    }

    /** Something put in a player's hand while a strip was broken goes into their inventory, or drops at their feet. */
    private static void giveBack(ServerLevel level, Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            Block.popResource(level, player.blockPosition(), stack);
        }
    }

    /** A strip dropped where one was picked up goes to the player at once, as one they walk over does. */
    private static void handOver(ItemEntity dropped, Player player) {
        dropped.setNoPickUpDelay();
        dropped.playerTouch(player);
    }

    private static void play(ServerLevel level, Player player, SoundEvent sound, float pitch) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, VOLUME, pitch);
    }

    /**
     * A strip laid by a reel, as its player's hand lays one on the floor clicked, but running the way they walk rather
     * than the way they look.
     */
    private static final class Laying extends BlockPlaceContext {
        private final Direction walking;

        private Laying(Level level, Player player, ItemStack strips, BlockHitResult floor, Direction walking) {
            super(level, player, InteractionHand.MAIN_HAND, strips, floor);
            this.walking = walking;
        }

        @Override
        public Direction getHorizontalDirection() {
            return walking;
        }
    }
}
