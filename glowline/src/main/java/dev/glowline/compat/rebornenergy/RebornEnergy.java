package dev.glowline.compat.rebornenergy;

import dev.glowline.Platform;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.level.block.entity.BlockEntity;
import team.reborn.energy.api.EnergyStorage;

/**
 * Glowline with Team Reborn Energy, the energy API mods use on Fabric (docs/plan.md 8, Energy): each energy store
 * offered is its block entity's {@code EnergyStorage} on every side, so other mods' cables and generators fill it,
 * within transactions, called off by putting back what the store held. A block entity with no store, as a controller
 * where its server takes no energy, has none. The mod is made for Fabric alone, so this names Fabric API's transfer
 * transactions, as the mod's own API does; entered by {@link dev.glowline.compat.Compat}, on Fabric, only where the mod
 * is loaded.
 */
public final class RebornEnergy implements Consumer<Platform.EnergyOffer<?>> {
    @Override
    public void accept(Platform.EnergyOffer<?> offer) {
        register(offer);
    }

    private static <T extends BlockEntity> void register(Platform.EnergyOffer<T> offer) {
        EnergyStorage.SIDED.registerForBlockEntity((entity, side) -> storage(offer.store().apply(entity)),
            offer.type().get());
    }

    /** A store as Team Reborn Energy's storage, or none. */
    @Nullable
    private static EnergyStorage storage(@Nullable Platform.EnergyStore store) {
        return store == null ? null : new Storage(store);
    }

    /**
     * A store as Team Reborn Energy sees it: taking energy in within a transaction, which puts back what the store held
     * where it is called off, and giving none out.
     */
    private static final class Storage extends SnapshotParticipant<Long> implements EnergyStorage {
        private final Platform.EnergyStore store;

        private Storage(Platform.EnergyStore store) {
            this.store = store;
        }

        @Override
        public long insert(long maxAmount, TransactionContext transaction) {
            long taken = store.receive(maxAmount, true);
            if (taken > 0) {
                updateSnapshots(transaction);
                store.receive(taken, false);
            }
            return taken;
        }

        @Override
        public boolean supportsExtraction() {
            return false;
        }

        @Override
        public long extract(long maxAmount, TransactionContext transaction) {
            return 0;
        }

        @Override
        public long getAmount() {
            return store.stored();
        }

        @Override
        public long getCapacity() {
            return store.capacity();
        }

        @Override
        protected Long createSnapshot() {
            return store.stored();
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            store.restore(snapshot);
        }
    }
}
