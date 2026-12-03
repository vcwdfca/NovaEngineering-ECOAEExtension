package github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator;

import java.util.Arrays;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.FMLCommonHandler;

import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.client.util.BlockModelHider;
import github.kasuminova.ecoaeextension.common.block.ecotech.ecalculator.BlockECalculatorController;
import github.kasuminova.ecoaeextension.common.block.ecotech.ecalculator.prop.Levels;
import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import github.kasuminova.ecoaeextension.common.network.PktECalculatorGUIData;
import github.kasuminova.ecoaeextension.common.tile.ecotech.EPartController;
import github.kasuminova.mmce.common.helper.IDynamicPatternInfo;
import github.kasuminova.mmce.common.util.DynamicPattern;
import hellfirepvp.modularmachinery.ModularMachinery;
import hellfirepvp.modularmachinery.client.ClientProxy;
import hellfirepvp.modularmachinery.common.machine.MachineRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public class ECalculatorController extends EPartController<ECalculatorPart> {

    public static final List<BlockPos> HIDE_POS_LIST = Arrays.asList(
        // Center
        new BlockPos(0, 1, 0),
        new BlockPos(0, -1, 0),

        new BlockPos(0, 1, 1),
        new BlockPos(0, 0, 1),
        new BlockPos(0, -1, 1),

        // Left
        new BlockPos(1, 1, 0),
        new BlockPos(1, 0, 0),
        new BlockPos(1, -1, 0),

        new BlockPos(1, 1, 1),
        new BlockPos(1, 0, 1),
        new BlockPos(1, -1, 1),

        // Right
        new BlockPos(-1, 1, 0),
        new BlockPos(-1, 0, 0),
        new BlockPos(-1, -1, 0),

        new BlockPos(-1, 1, 1),
        new BlockPos(-1, 0, 1),
        new BlockPos(-1, -1, 1));

    public static final List<BlockPos> TAIL_HIDE_POS_LIST = Arrays.asList(
        new BlockPos(0, -1, 1),
        new BlockPos(0, -1, 0),
        new BlockPos(0, 0, 1),
        new BlockPos(0, 1, 1),
        new BlockPos(0, 1, 0));

    protected BlockECalculatorController parentController = null;

    protected ECalculatorMEChannel channel = null;
    protected CalculatorCraftingCpu virtualCPU = null;

    protected int parallelism = 0;
    protected long totalBytes = 0;

    protected PktECalculatorGUIData guiDataPacket = null;
    protected volatile boolean guiDataDirty = false;

    public ECalculatorController(final ResourceLocation machineRegistryName) {
        this();
        this.parentMachine = MachineRegistry.getRegistry()
            .getMachine(machineRegistryName);
        this.parentController = BlockECalculatorController.REGISTRY
            .get(new ResourceLocation(ECOAEExtension.MOD_ID, machineRegistryName.getPath()));
    }

    public ECalculatorController() {
        this.workMode = WorkMode.SYNC;
    }

    @Override
    protected boolean onSyncTick() {
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            threadCore.recycleCompletedCpus();
        }
        if (this.ticksExisted % 5 == 0) {
            updateGUIDataPacket();
        }
        return false;
    }

    @Override
    protected void updateComponents() {
        super.updateComponents();
        recalculateParallelism();
        recalculateTotalBytes();
        // Create / Update virtual cluster
        createVirtualCPU();
    }

    @Override
    protected void disassemble() {
        super.disassemble();
        this.virtualCPU = null;
        this.parallelism = 0;
        this.totalBytes = 0;
    }

    @Override
    protected void onAddPart(final ECalculatorPart part) {
        if (part instanceof ECalculatorMEChannel) {
            this.channel = (ECalculatorMEChannel) part;
        }
    }

    @Override
    protected void clearParts() {
        super.clearParts();
        this.channel = null;
    }

    @SuppressWarnings("DataFlowIssue")
    protected void recalculateParallelism() {
        this.parallelism = getParallelProcs().stream()
            .mapToInt(ECalculatorParallelProc::getParallelism)
            .sum();

        // Update accelerators
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            for (CalculatorCraftingCpu cpu : threadCore.getCpus()) {
                cpu.setAccelerators(parallelism);
            }
        }
    }

    protected void recalculateTotalBytes() {
        this.totalBytes = getCellDrives().stream()
            .mapToLong(ECalculatorCellDrive::getSuppliedBytes)
            .sum();
    }

    public long getTotalBytes() {
        return totalBytes;
    }

    public long getAvailableBytes() {
        List<ECalculatorThreadCore> threadCores = getThreadCores();
        return Math.max(
            0,
            totalBytes - threadCores.stream()
                .mapToLong(ECalculatorThreadCore::getUsedStorage)
                .sum());
    }

    public long getUsedBytes() {
        return totalBytes - getAvailableBytes();
    }

    private List<ECalculatorCellDrive> getCellDrives() {
        return parts.getParts(ECalculatorCellDrive.class);
    }

    public List<ECalculatorThreadCore> getThreadCores() {
        return parts.getParts(ECalculatorThreadCore.class);
    }

    private List<ECalculatorParallelProc> getParallelProcs() {
        return parts.getParts(ECalculatorParallelProc.class);
    }

    public boolean canAllocateCpu(CalculatorCraftingCpu cpu, long bytes) {
        return cpu == virtualCPU && bytes >= 0 && bytes <= getAvailableBytes() && findAllocation(bytes) != null;
    }

    private CpuAllocation findAllocation(long bytes) {
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            if (threadCore.canAddCPU(false)) {
                return new CpuAllocation(threadCore, 0);
            }
        }
        long extraBytes = Math.max(1, bytes / 10);
        if (extraBytes <= getAvailableBytes() - bytes) {
            for (ECalculatorThreadCore threadCore : getThreadCores()) {
                if (threadCore.canAddCPU(true)) {
                    return new CpuAllocation(threadCore, extraBytes);
                }
            }
        }
        return null;
    }

    public void onVirtualCPUSubmitJob(CalculatorCraftingCpu cpu, long usedBytes) {
        CpuAllocation allocation = findAllocation(usedBytes);
        if (cpu != virtualCPU || allocation == null || !allocation.core.addCPU(cpu, allocation.extraBytes != 0)) {
            // Retain the accepted job on the controller rather than dropping its ingredients.
            ECOAEExtension.log.warn("Failed to attach an accepted ECalculator job to a thread at {}", getPos());
            return;
        }
        cpu.setCapacity(usedBytes + allocation.extraBytes, allocation.extraBytes);
        cpu.setVirtualOwner(null);
        virtualCPU = null;
        createVirtualCPU();
        onClusterChanged();
    }

    public void createVirtualCPU() {
        final long availableBytes = getAvailableBytes();
        boolean hasThread = false;
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            if (threadCore.canAddCPU(true)) {
                hasThread = true;
                break;
            }
        }
        if (availableBytes <= 0 || availableBytes < totalBytes / 10 || !hasThread) {
            if (this.virtualCPU != null) {
                if (!virtualCPU.isBusy()) {
                    virtualCPU.destroy();
                    virtualCPU = null;
                    onClusterChanged();
                }
            }
            return;
        }

        if (this.virtualCPU != null) {
            virtualCPU.setCapacity(availableBytes, 0);
            virtualCPU.setAccelerators(parallelism);
            return;
        }

        virtualCPU = new CalculatorCraftingCpu(getPos());
        virtualCPU.setVirtualOwner(this);
        virtualCPU.setCapacity(availableBytes, 0);
        virtualCPU.setAccelerators(parallelism);
        onClusterChanged();
    }

    public List<CalculatorCraftingCpu> getClusterList() {
        ObjectArrayList<CalculatorCraftingCpu> clusters = new ObjectArrayList<>();
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            clusters.addAll(threadCore.getCpus());
        }
        if (this.virtualCPU != null) {
            clusters.add(this.virtualCPU);
        }
        return clusters;
    }

    public int getCpuOrdinal(CalculatorCraftingCpu cpu) {
        int ordinal = 0;
        for (ECalculatorThreadCore threadCore : getThreadCores()) {
            List<CalculatorCraftingCpu> cpus = threadCore.getCpus();
            int index = cpus.indexOf(cpu);
            if (index >= 0) {
                return ordinal + index;
            }
            ordinal += cpus.size();
        }
        return cpu == virtualCPU ? ordinal : -1;
    }

    private record CpuAllocation(ECalculatorThreadCore core, long extraBytes) {}

    public void onClusterChanged() {
        if (channel != null) {
            channel.postCPUClusterChangeEvent();
        }
    }

    public int getSharedParallelism() {
        return parallelism;
    }

    public Levels getLevel() {
        if (parentController == BlockECalculatorController.L4) {
            return Levels.L4;
        }
        if (parentController == BlockECalculatorController.L6) {
            return Levels.L6;
        }
        if (parentController == BlockECalculatorController.L9) {
            return Levels.L9;
        }
        ECOAEExtension.log.warn("Invalid ECalculator controller level: {}", parentController);
        return Levels.L4;
    }

    public ECalculatorMEChannel getChannel() {
        return channel;
    }

    public synchronized void updateGUIDataPacket() {
        guiDataDirty = true;
    }

    public PktECalculatorGUIData getGuiDataPacket() {
        if (guiDataDirty || guiDataPacket == null) {
            this.guiDataPacket = new PktECalculatorGUIData(this);
            this.guiDataDirty = false;
        }
        return guiDataPacket;
    }

    @Override
    public void validate() {
        super.validate();
        if (
            !FMLCommonHandler.instance()
                .getEffectiveSide()
                .isClient()
        ) {
            return;
        }

        ClientProxy.clientScheduler.addRunnable(() -> {
            List<BlockPos> posList = new ObjectArrayList<>(HIDE_POS_LIST);
            processDynamicPatternHidePos(posList);
            BlockModelHider.hideOrShowBlocks(posList, this);
            notifyStructureFormedState(isStructureFormed());
        }, 0);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (
            FMLCommonHandler.instance()
                .getEffectiveSide()
                .isClient()
        ) {
            List<BlockPos> posList = new ObjectArrayList<>(HIDE_POS_LIST);
            processDynamicPatternHidePos(posList);
            BlockModelHider.hideOrShowBlocks(posList, this);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (
            !FMLCommonHandler.instance()
                .getEffectiveSide()
                .isClient()
        ) {
            return;
        }
        ClientProxy.clientScheduler.addRunnable(() -> {
            List<BlockPos> posList = new ObjectArrayList<>(HIDE_POS_LIST);
            processDynamicPatternHidePos(posList);
            BlockModelHider.hideOrShowBlocks(posList, this);
            notifyStructureFormedState(isStructureFormed());
        }, 0);
    }

    @Override
    public void readCustomNBT(final NBTTagCompound compound) {
        boolean prevLoaded = loaded;
        loaded = false;

        super.readCustomNBT(compound);

        loaded = prevLoaded;
        if (
            FMLCommonHandler.instance()
                .getEffectiveSide()
                .isClient()
        ) {
            ClientProxy.clientScheduler.addRunnable(() -> {
                List<BlockPos> posList = new ObjectArrayList<>(HIDE_POS_LIST);
                processDynamicPatternHidePos(posList);
                BlockModelHider.hideOrShowBlocks(posList, this);
                notifyStructureFormedState(isStructureFormed());
            }, 0);
        }
    }

    @Override
    protected void readMachineNBT(final NBTTagCompound compound) {
        super.readMachineNBT(compound);
        if (compound.hasKey("parentMachine")) {
            ResourceLocation rl = new ResourceLocation(compound.getString("parentMachine"));
            parentMachine = MachineRegistry.getRegistry()
                .getMachine(rl);
            if (parentMachine != null) {
                this.parentController = BlockECalculatorController.REGISTRY.get(
                    new ResourceLocation(
                        ECOAEExtension.MOD_ID,
                        parentMachine.getRegistryName()
                            .getPath()));
            } else {
                ModularMachinery.log.info("Couldn't find machine named " + rl + " for controller at " + getPos());
            }
        }
    }

    private void processDynamicPatternHidePos(final List<BlockPos> posList) {
        IDynamicPatternInfo workers = getDynamicPattern("workers");
        if (workers != null) {
            int size = workers.getSize();
            DynamicPattern pattern = workers.getPattern();
            BlockPos offset = pattern.getStructureSizeOffset();
            offset = new BlockPos(offset.getX() * size, offset.getY() * size, offset.getZ() * size);
            offset = offset.add(pattern.getStructureSizeOffsetStart());

            for (final BlockPos tailHidePos : TAIL_HIDE_POS_LIST) {
                posList.add(offset.add(tailHidePos));
            }
        }
    }

    public BlockECalculatorController getParentController() {
        return parentController;
    }

    @Override
    protected Class<? extends Block> getControllerBlock() {
        return BlockECalculatorController.class;
    }

}
