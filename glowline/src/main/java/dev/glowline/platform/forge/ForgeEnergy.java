package dev.glowline.platform.forge;

import dev.glowline.Platform;
import dev.glowline.mc.Mc;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;

/**
 * Glowline's energy stores on Forge 1.20.1, as Forge Energy for other mods' cables and generators: attached to each
 * block entity of a type as the game makes it, before the block entity is whole, so its store is asked for only when
 * another mod asks for the capability, on any side; a block entity with no store then, as a controller where its
 * server takes no energy, answers that it has none.
 */
public final class ForgeEnergy implements ICapabilityProvider {
    /** The name the capability is attached under, in Glowline's namespace. */
    private static final String NAME = "energy";

    /** The block entity's store, or null while it takes no energy. */
    private final Supplier<Platform.EnergyStore> store;
    /** The store as Forge Energy, made the first time another mod asks for it. */
    private final LazyOptional<IEnergyStorage> energy;

    private ForgeEnergy(Supplier<Platform.EnergyStore> store) {
        this.store = store;
        this.energy = LazyOptional.of(() -> new Storage(store.get()));
    }

    /** Attaches each block entity's store of a type as its energy capability, as the game makes it. */
    public static void offer(Platform.EnergyOffer<?> offer) {
        MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class,
            (AttachCapabilitiesEvent<BlockEntity> event) -> attach(event, offer));
    }

    /** Attaches its store to a block entity of the type offered, until the block entity's capabilities go. */
    private static <T extends BlockEntity> void attach(AttachCapabilitiesEvent<BlockEntity> event,
        Platform.EnergyOffer<T> offer) {
        if (event.getObject().getType() != offer.type().get()) {
            return;
        }
        @SuppressWarnings("unchecked")
        T entity = (T) event.getObject();
        ForgeEnergy attached = new ForgeEnergy(() -> offer.store().apply(entity));
        event.addCapability(Mc.id(NAME), attached);
        event.addListener(attached.energy::invalidate);
    }

    @Override
    public <C> LazyOptional<C> getCapability(Capability<C> capability, @Nullable Direction side) {
        return capability == ForgeCapabilities.ENERGY && store.get() != null ? energy.cast() : LazyOptional.empty();
    }

    /**
     * A store as Forge Energy sees it: taking energy in, giving none out (NeoForge 1.21.1's {@code NeoForgeEnergy}
     * holds its twin, its interface in NeoForge's package).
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
}
