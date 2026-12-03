package github.kasuminova.ecoaeextension.common.tile.ecotech.estorage;

import java.util.*;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.FMLCommonHandler;

import ae2.api.config.Actionable;
import ae2.api.storage.cells.StorageCell;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.client.util.BlockModelHider;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.BlockEStorageController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.EPartController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.bus.EStorageBus;
import hellfirepvp.modularmachinery.ModularMachinery;
import hellfirepvp.modularmachinery.client.ClientProxy;
import hellfirepvp.modularmachinery.common.machine.MachineRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public class EStorageController extends EPartController<EStoragePart> {

    public static final List<BlockPos> HIDE_POS_LIST = Arrays.asList(
        new BlockPos(0, 1, 0),
        new BlockPos(0, -1, 0),

        new BlockPos(1, 1, 0),
        new BlockPos(1, 0, 0),
        new BlockPos(1, -1, 0),

        new BlockPos(0, 1, 1),
        new BlockPos(0, 0, 1),
        new BlockPos(0, -1, 1),

        new BlockPos(1, 1, 1),
        new BlockPos(1, 0, 1),
        new BlockPos(1, -1, 1));

    private final ObjectArrayList<EStorageEnergyCell> energyCells = new ObjectArrayList<>();

    protected BlockEStorageController parentController = null;
    protected double idleDrain = 64;

    protected EStorageMEChannel channel = null;

    public EStorageController(final ResourceLocation machineRegistryName) {
        this.workMode = WorkMode.SYNC;
        this.parentMachine = MachineRegistry.getRegistry()
            .getMachine(machineRegistryName);
        this.parentController = BlockEStorageController.REGISTRY
            .get(new ResourceLocation(ECOAEExtension.MOD_ID, machineRegistryName.getPath()));
    }

    public EStorageController() {
        this.workMode = WorkMode.SYNC;
    }

    protected boolean onSyncTick() {
        if (world.getTotalWorldTime() % 5 == 0) {
            getCellDrives().forEach(EStorageCellDrive::updateWriteState);
            this.energyCells.forEach(cell -> {
                if (cell.shouldRecalculateCap()) {
                    cell.recalculateCapacity();
                }
            });
        }
        return false;
    }

    @Override
    protected void onAddPart(final EStoragePart part) {
        if (part instanceof EStorageEnergyCell energyCell) {
            energyCells.add(energyCell);
        } else if (part instanceof EStorageMEChannel c) {
            this.channel = c;
        }
    }

    protected void clearParts() {
        super.clearParts();
        this.energyCells.clear();
        this.channel = null;
    }

    public double injectPower(final double amt, final Actionable mode) {
        if (mode == Actionable.MODULATE) energyCells.sort(Comparator.reverseOrder());
        double remaining = amt;
        for (var cell : energyCells) {
            if (remaining <= 0) break;
            remaining = cell.injectPower(remaining, mode);
        }
        return remaining;
    }

    public double extractPower(final double amt, final Actionable mode) {
        if (mode == Actionable.MODULATE) energyCells.sort(Comparator.naturalOrder());
        double extracted = 0;
        for (var cell : energyCells) {
            if (extracted >= amt) break;
            extracted += cell.extractPower(amt - extracted, mode);
        }
        return extracted;
    }

    public void recalculateEnergyUsage() {
        double newIdleDrain = 64;
        for (final EStorageCellDrive drive : getCellDrives()) {
            StorageCell cellInv = drive.getMountedCell();
            if (cellInv == null) {
                continue;
            }
            newIdleDrain += cellInv.getIdleDrain();
        }
        this.idleDrain = newIdleDrain;
        if (this.channel != null) {
            this.channel.setIdlePowerUsage(idleDrain);
        }
    }

    @Override
    protected Class<? extends Block> getControllerBlock() {
        return BlockEStorageController.class;
    }

    public double getEnergyStored() {
        double energyStored = 0;
        for (final EStorageEnergyCell cell : energyCells) {
            energyStored += cell.getEnergyStored();
        }
        return energyStored;
    }

    public double getMaxEnergyStore() {
        double maxEnergyStore = 0;
        for (final EStorageEnergyCell energyCell : energyCells) {
            maxEnergyStore += energyCell.getMaxEnergyStore();
        }
        return maxEnergyStore;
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
            BlockModelHider.hideOrShowBlocks(HIDE_POS_LIST, this);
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
            BlockModelHider.hideOrShowBlocks(HIDE_POS_LIST, this);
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
            BlockModelHider.hideOrShowBlocks(HIDE_POS_LIST, this);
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
                BlockModelHider.hideOrShowBlocks(HIDE_POS_LIST, this);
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
                this.parentController = BlockEStorageController.REGISTRY.get(
                    new ResourceLocation(
                        ECOAEExtension.MOD_ID,
                        parentMachine.getRegistryName()
                            .getPath()));
            } else {
                ModularMachinery.log.info("Couldn't find machine named " + rl + " for controller at " + getPos());
            }
        }
    }

    public double getEnergyConsumePerTick() {
        return idleDrain;
    }

    public List<EStorageBus> getStorageBuses() {
        return this.parts.getParts(EStorageBus.class);
    }

    public List<EStorageCellDrive> getCellDrives() {
        return this.parts.getParts(EStorageCellDrive.class);
    }

    @Nullable
    public EStorageMEChannel getChannel() {
        return channel;
    }

    public BlockEStorageController getParentController() {
        return parentController;
    }

}
