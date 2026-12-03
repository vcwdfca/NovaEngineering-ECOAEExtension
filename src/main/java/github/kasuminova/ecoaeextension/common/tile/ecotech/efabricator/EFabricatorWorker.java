package github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator;

import java.util.*;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.block.ecotech.efabricator.prop.WorkerStatus;
import github.kasuminova.ecoaeextension.common.network.PktEFabricatorWorkerStatusUpdate;

public class EFabricatorWorker extends EFabricatorPart {

    public static final int MAX_ENERGY_CACHE = 500_000;
    public static final int MAX_QUEUE_DEPTH = 32;

    public static final int ENERGY_USAGE = 100;
    public static final int COOLANT_USAGE = 5;

    protected final CraftingQueue queue = new CraftingQueue();

    protected WorkerStatus status = WorkerStatus.OFF;
    protected int queueDepth = MAX_QUEUE_DEPTH;
    protected int energyCache = 0;

    protected long lastUpdateTick = 0L;

    public EFabricatorWorker() {}

    public synchronized int getRemainingSpace() {
        return this.getQueueDepth() - this.queue.size();
    }

    public synchronized int doWork() {
        EFabricatorController controller = partController;
        int coolantCache = controller.getCoolantCache();
        int energyUsage;
        if (controller.isOverclocked() && !controller.isActiveCooling()) {
            energyUsage = controller.getLevel()
                .applyOverclockEnergyUsage(ENERGY_USAGE);
        } else {
            energyUsage = ENERGY_USAGE;
        }
        int parallelism = Math.min(Math.max(controller.getAvailableParallelism(), 1), energyCache / energyUsage);
        if (controller.isActiveCooling()) {
            parallelism = Math.min(parallelism, coolantCache / COOLANT_USAGE);
        }

        int completed = 0;
        CraftWork craftWork;
        while (parallelism > completed && (craftWork = queue.poll(parallelism - completed)) != null) {
            controller.bufferOutputs(craftWork);
            completed += craftWork.getSize();
        }

        if (completed > 0) {
            markNoUpdateSync();
            energyCache -= energyUsage * completed;
            if (controller.isActiveCooling()) {
                controller.consumeCoolant(COOLANT_USAGE * completed);
            }
        }
        return completed;
    }

    public void supplyEnergy(int energy) {
        energyCache += energy;
    }

    public int getEnergyCache() {
        return energyCache;
    }

    public int getMaxEnergyCache() {
        return MAX_ENERGY_CACHE;
    }

    public int getQueueDepth() {
        EFabricatorController controller = getController();
        if (controller != null && controller.isOverclocked()) {
            return controller.getLevel()
                .applyOverclockQueueDepth(queueDepth);
        }
        return queueDepth;
    }

    public synchronized void offerWork(final CraftWork craftWork) {
        queue.add(craftWork);
        markNoUpdateSync();
    }

    public boolean hasWork() {
        return !queue.isEmpty();
    }

    public boolean isFull() {
        return queue.size() >= getQueueDepth();
    }

    public CraftingQueue getQueue() {
        return queue;
    }

    @Override
    public void onAssembled() {
        updateStatus(true);
        super.onAssembled();
    }

    @Override
    public void onDisassembled() {
        updateStatus(true);
        super.onDisassembled();
    }

    public void updateStatus(final boolean force) {
        long prevUpdateTick = lastUpdateTick;
        long updateTick = getWorld().getTotalWorldTime();

        if (!force && status == WorkerStatus.RUN && prevUpdateTick + 20 >= updateTick) {
            if (hasWork()) {
                lastUpdateTick = updateTick;
            }
            return;
        }

        if (getController() == null) {
            if (status != WorkerStatus.OFF) {
                setStatus(WorkerStatus.OFF);
            }
        } else if (hasWork()) {
            if (status != WorkerStatus.RUN) {
                setStatus(WorkerStatus.RUN);
            }
        } else {
            if (status != WorkerStatus.ON) {
                setStatus(WorkerStatus.ON);
            }
        }
        lastUpdateTick = updateTick;
    }

    public WorkerStatus getStatus() {
        return status;
    }

    public void setStatus(final WorkerStatus status) {
        this.status = status;
        if (
            FMLCommonHandler.instance()
                .getEffectiveSide()
                .isServer()
        ) {
            markNoUpdateSync();
        }
    }

    @Override
    public void markNoUpdate() {
        if (
            FMLCommonHandler.instance()
                .getEffectiveSide()
                .isServer()
        ) {
            ECOAEExtension.NET_CHANNEL.sendToAllTracking(
                new PktEFabricatorWorkerStatusUpdate(getPos(), status),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), -1));
        }
        super.markNoUpdate();
    }

    @Override
    public void readCustomNBT(final NBTTagCompound compound) {
        queue.readFromNBT(compound);
        energyCache = compound.getInteger("energyCache");
        status = WorkerStatus.values()[compound.getByte("status")];
        super.readCustomNBT(compound);
    }

    @Override
    public void writeCustomNBT(final NBTTagCompound compound) {
        queue.writeToNBT(compound);
        compound.setInteger("energyCache", energyCache);
        compound.setByte("status", (byte) status.ordinal());
        super.writeCustomNBT(compound);
    }

    public static class CraftingQueue {

        private final Deque<CraftWork> queue = new ArrayDeque<>();
        private int size;

        public int size() {
            return size;
        }

        public boolean isEmpty() {
            return queue.isEmpty();
        }

        public void add(CraftWork work) {
            size = Math.addExact(size, work.getSize());
            queue.addLast(work);
        }

        public CraftWork poll(int maximum) {
            if (maximum <= 0 || queue.isEmpty()) {
                return null;
            }
            CraftWork first = queue.removeFirst();
            if (first.getSize() > maximum) {
                queue.addFirst(first.withSize(first.getSize() - maximum));
                first = first.withSize(maximum);
            }
            size -= first.getSize();
            return first;
        }

        public CraftWork peek() {
            return queue.peekFirst();
        }

        public Deque<CraftWork> getQueue() {
            return queue;
        }

        public void writeToNBT(NBTTagCompound nbt) {
            NBTTagList entries = new NBTTagList();
            for (CraftWork work : queue) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setInteger("crafts", work.getSize());
                entry.setTag("products", GenericStack.writeList(work.products()));
                entries.appendTag(entry);
            }
            nbt.setTag("workQueue", entries);
        }

        public void readFromNBT(NBTTagCompound nbt) {
            queue.clear();
            size = 0;
            var entries = nbt.getTagList("workQueue", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < entries.tagCount(); i++) {
                var entry = entries.getCompoundTagAt(i);
                int crafts = entry.getInteger("crafts");
                var products = GenericStack.readList(entry.getTagList("products", Constants.NBT.TAG_COMPOUND));
                if (crafts > 0 && crafts <= Integer.MAX_VALUE - size && CraftWork.validProducts(products, crafts)) {
                    add(new CraftWork(products, crafts));
                }
            }
        }
    }

    /** Products of one recipe, primary output first. Splitting changes only the craft count. */
    public record CraftWork(List<GenericStack> products, int size) {

        public CraftWork {
            if (size <= 0 || !validProducts(products, size)) {
                throw new IllegalArgumentException("Invalid fabricator batch");
            }
            products = List.copyOf(products);
        }

        static boolean validProducts(List<GenericStack> products, int size) {
            if (products.isEmpty()) return false;
            for (var stack : products) {
                if (stack == null || stack.amount() <= 0 || stack.amount() > Long.MAX_VALUE / size) return false;
            }
            return true;
        }

        CraftWork withSize(int size) {
            return new CraftWork(products, size);
        }

        public int getSize() {
            return size;
        }

        public ItemStack getOutput() {
            var main = products.getFirst();
            long amount = main.amount() * size;
            return main.what() instanceof AEItemKey item ? item.toStack((int) Math.min(Integer.MAX_VALUE, amount))
                : GenericStack.wrapInItemStack(main.what(), amount);
        }
    }
}
