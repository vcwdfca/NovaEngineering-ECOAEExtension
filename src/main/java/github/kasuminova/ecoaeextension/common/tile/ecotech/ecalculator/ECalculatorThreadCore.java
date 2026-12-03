package github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator;

import java.util.List;

import javax.annotation.Nonnull;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraftforge.common.util.Constants;

import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import github.kasuminova.mmce.common.util.Sides;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public class ECalculatorThreadCore extends ECalculatorPart {

    private static final ThreadLocal<Boolean> WRITE_CPU_NBT = ThreadLocal.withInitial(() -> true);

    private static final String NATIVE_CPU_DATA = "ae2sCpu";
    protected final ObjectArrayList<CalculatorCraftingCpu> cpus = new ObjectArrayList<>();

    protected int threads = 0;
    protected int maxThreads = 0;
    protected int maxHyperThreads = 0;

    public ECalculatorThreadCore() {}

    public ECalculatorThreadCore(final int maxThreads, final int maxHyperThreads) {
        this.maxThreads = maxThreads;
        this.maxHyperThreads = maxHyperThreads;
    }

    public List<CalculatorCraftingCpu> getCpus() {
        return cpus;
    }

    public boolean hasStoredCpuData() {
        return !cpus.isEmpty();
    }

    public boolean addCPU(final CalculatorCraftingCpu cluster, final boolean hyperThread) {
        if (!canAddCPU(hyperThread)) {
            return false;
        }

        final boolean prevEmpty = cpus.isEmpty();

        cluster.setThreadCore(this);
        cpus.add(cluster);
        markDirty();

        if (prevEmpty) {
            markForUpdateSync();
        }
        return true;
    }

    public boolean canAddCPU(boolean hyperThread) {
        return cpus.size() < maxThreads + (hyperThread ? maxHyperThreads : 0);
    }

    /**
     * Client side only.
     */
    public int getThreads() {
        return threads;
    }

    public int getMaxThreads() {
        return maxThreads;
    }

    public int getMaxHyperThreads() {
        return maxHyperThreads;
    }

    public void recycleCompletedCpus() {
        for (int i = cpus.size() - 1; i >= 0; i--) {
            cpus.get(i)
                .recycleIfFinished();
        }
    }

    public void onBlockDestroyed() {
        // The drop owns the serialized jobs now. Do not also refund their ingredients to the grid.
        ObjectArrayList<CalculatorCraftingCpu> detached = cpus.clone();
        cpus.clear();
        for (CalculatorCraftingCpu cluster : detached) {
            cluster.destroy();
        }
        ECalculatorController controller = getController();
        if (controller != null && controller.getChannel() != null) {
            controller.onClusterChanged();
        }
    }

    public void onCPUDestroyed(final CalculatorCraftingCpu cluster) {
        if (!cpus.remove(cluster)) {
            return;
        }
        markDirty();
        ECalculatorController controller = getController();
        if (controller != null) {
            controller.createVirtualCPU();
            controller.onClusterChanged();
        }
        if (cpus.isEmpty()) {
            markForUpdateSync();
        }
    }

    public long getUsedStorage() {
        long used = 0;
        for (CalculatorCraftingCpu cpu : cpus) {
            used += cpu.getAvailableStorage();
        }
        return used;
    }

    @Nonnull
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        try {
            WRITE_CPU_NBT.set(false);
            return super.getUpdatePacket();
        } finally {
            WRITE_CPU_NBT.set(true);
        }
    }

    @Nonnull
    @Override
    public NBTTagCompound getUpdateTag() {
        try {
            WRITE_CPU_NBT.set(false);
            return super.getUpdateTag();
        } finally {
            WRITE_CPU_NBT.set(true);
        }
    }

    @Override
    public void readCustomNBT(final NBTTagCompound compound) {
        super.readCustomNBT(compound);

        if (compound.hasKey("maxClusterCount")) {
            this.maxThreads = compound.getByte("maxClusterCount");
        }
        if (compound.hasKey("maxClusterCountHyperThread")) {
            this.maxHyperThreads = compound.getByte("maxClusterCountHyperThread");
        }
        this.threads = compound.getByte("threads");

        if (compound.hasKey("clusters", Constants.NBT.TAG_LIST)) {
            readCPUNBT(compound);
        }
        updateContainingBlockInfo();
    }

    public void readCPUNBT(final NBTTagCompound compound) {
        cpus.clear();

        final NBTTagList clustersTag = compound.getTagList("clusters", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < clustersTag.tagCount(); i++) {
            NBTTagCompound clusterTag = clustersTag.getCompoundTagAt(i);

            if (!clusterTag.hasKey(NATIVE_CPU_DATA, Constants.NBT.TAG_COMPOUND)) {
                continue;
            }
            CalculatorCraftingCpu cluster = new CalculatorCraftingCpu(getPos());
            cluster.setThreadCore(this);
            cluster.setCapacity(clusterTag.getLong("availableStorage"), clusterTag.getLong("usedExtraStorage"));
            cluster.readFromNBT(clusterTag.getCompoundTag(NATIVE_CPU_DATA));
            cpus.add(cluster);
        }
    }

    @Override
    public void writeCustomNBT(final NBTTagCompound compound) {
        super.writeCustomNBT(compound);

        compound.setByte("maxClusterCount", (byte) maxThreads);
        compound.setByte("maxClusterCountHyperThread", (byte) maxHyperThreads);
        compound.setByte("threads", (byte) cpus.size());

        if (Sides.isRunningOnClient() || (Sides.isRunningOnServer() && WRITE_CPU_NBT.get())) {
            writeCPUNBT(compound);
        }
    }

    public void writeCPUNBT(final NBTTagCompound compound) {
        final NBTTagList clustersTag = new NBTTagList();
        for (CalculatorCraftingCpu cluster : cpus) {
            NBTTagCompound clusterTag = new NBTTagCompound();
            NBTTagCompound nativeTag = new NBTTagCompound();
            cluster.writeToNBT(nativeTag);
            clusterTag.setTag(NATIVE_CPU_DATA, nativeTag);
            clusterTag.setLong("availableStorage", cluster.getAvailableStorage());
            clusterTag.setLong("usedExtraStorage", cluster.getExtraStorage());
            clustersTag.appendTag(clusterTag);
        }
        compound.setTag("clusters", clustersTag);
    }

    @Override
    public void onDisassembled() {
        super.onDisassembled();
        markForUpdateSync();
    }

    @Override
    public void onAssembled() {
        super.onAssembled();
        markForUpdateSync();
    }

}
