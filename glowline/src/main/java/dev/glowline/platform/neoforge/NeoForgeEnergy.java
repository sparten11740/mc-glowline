package dev.glowline.platform.neoforge;

import dev.glowline.Platform;
import javax.annotation.Nullable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
//? if >=1.21.11 {
/*import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
*///?} else
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Glowline's energy stores on NeoForge, offered as the energy capability of their block entities on every side, so
 * other mods' cables and generators fill them: an {@code IEnergyStorage} on 1.21.1, and from 1.21.11 the transfer
 * API's {@code EnergyHandler}, whose transfers come within transactions, called off by putting back what the store
 * held. A block entity with no store, as a controller where its server takes no energy, has no capability.
 */
public final class NeoForgeEnergy {
    private NeoForgeEnergy() {
    }

    /** Offers each block entity's store of a type as its energy capability, once the game registers capabilities. */
    public static void offer(IEventBus modBus, Platform.EnergyOffer<?> offer) {
        modBus.addListener((RegisterCapabilitiesEvent event) -> register(event, offer));
    }

    private static <T extends BlockEntity> void register(RegisterCapabilitiesEvent event,
        Platform.EnergyOffer<T> offer) {
        //? if >=1.21.11 {
        /*event.registerBlockEntity(Capabilities.Energy.BLOCK, offer.type().get(),
            (entity, side) -> handler(offer.store().apply(entity)));
        *///?} else {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, offer.type().get(),
            (entity, side) -> storage(offer.store().apply(entity)));
        //?}
    }

    //? if >=1.21.11 {
    /*/^* A store as the transfer API's energy handler, or none. ^/
    @Nullable
    private static EnergyHandler handler(@Nullable Platform.EnergyStore store) {
        return store == null ? null : new Handler(store);
    }

    /^*
     * A store as the transfer API's energy handler sees it: taking energy in within a transaction, which puts back what
     * the store held where it is called off, and giving none out.
     ^/
    private static final class Handler extends SnapshotJournal<Long> implements EnergyHandler {
        private final Platform.EnergyStore store;

        private Handler(Platform.EnergyStore store) {
            this.store = store;
        }

        @Override
        public long getAmountAsLong() {
            return store.stored();
        }

        @Override
        public long getCapacityAsLong() {
            return store.capacity();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            int taken = (int) store.receive(amount, true);
            if (taken > 0) {
                updateSnapshots(transaction);
                store.receive(taken, false);
            }
            return taken;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return 0;
        }

        @Override
        protected Long createSnapshot() {
            return store.stored();
        }

        @Override
        protected void revertToSnapshot(Long snapshot) {
            store.restore(snapshot);
        }
    }
    *///?} else {
    /** A store as Forge Energy, or none. */
    @Nullable
    private static IEnergyStorage storage(@Nullable Platform.EnergyStore store) {
        return store == null ? null : new Storage(store);
    }

    /**
     * A store as Forge Energy sees it on NeoForge 1.21.1: taking energy in, giving none out (Forge 1.20.1's
     * {@code ForgeEnergy} is its twin, its interface in Forge's package).
     */
    private record Storage(Platform.EnergyStore store) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int offered, boolean simulate) {
            return (int) store.receive(offered, simulate);
        }

        @Override
        public int extractEnergy(int wanted, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) store.stored();
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) store.capacity();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
    //?}
}
