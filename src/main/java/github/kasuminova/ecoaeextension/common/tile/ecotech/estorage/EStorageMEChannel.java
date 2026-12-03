package github.kasuminova.ecoaeextension.common.tile.ecotech.estorage;

import java.util.EnumSet;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.util.Constants;

import ae2.api.config.AccessRestriction;
import ae2.api.config.Actionable;
import ae2.api.config.PowerMultiplier;
import ae2.api.networking.GridFlags;
import ae2.api.networking.GridHelper;
import ae2.api.networking.IGridNode;
import ae2.api.networking.IGridNodeListener;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.energy.IAEPowerStorage;
import ae2.api.networking.events.GridPowerStorageStateChanged;
import ae2.api.networking.security.IActionHost;
import ae2.api.storage.IStorageMounts;
import ae2.api.storage.IStorageProvider;
import ae2.api.storage.cells.StorageCell;
import ae2.api.util.AECableType;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.BlockEStorageMEChannel;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ManagedMeChannel;

public class EStorageMEChannel extends EStoragePart
    implements IActionHost, IInWorldGridNodeHost, IStorageProvider, IAEPowerStorage, ManagedMeChannel {

    private static final String NODE_TAG = "channel";
    private static final IGridNodeListener<EStorageMEChannel> NODE_LISTENER = new IGridNodeListener<>() {

        @Override
        public void onSaveChanges(EStorageMEChannel channel, IGridNode node) {
            channel.markDirty();
        }

        @Override
        public void onStateChanged(EStorageMEChannel channel, IGridNode node, State state) {
            channel.refreshStorageProvider();
        }
    };

    private IManagedGridNode mainNode = newManagedNode();
    private NBTTagCompound retainedNodeData;
    private double idlePowerUsage = 64;

    @Override
    public IManagedGridNode getMainNode() {
        return mainNode;
    }

    private IManagedGridNode newManagedNode() {
        return GridHelper.createManagedNode(this, NODE_LISTENER)
            .setTagName(NODE_TAG)
            .setInWorldNode(true)
            .setExposedOnSides(EnumSet.allOf(EnumFacing.class))
            .setFlags(GridFlags.REQUIRE_CHANNEL, GridFlags.DENSE_CAPACITY)
            .setIdlePowerUsage(64)
            .addService(IStorageProvider.class, this)
            .addService(IAEPowerStorage.class, this);
    }

    public void refreshStorageProvider() {
        IStorageProvider.requestUpdate(mainNode);
    }

    @Override
    public void mountInventories(IStorageMounts mounts) {
        EStorageController controller = getController();
        if (controller == null || !mainNode.isActive() || !isAssembled()) {
            return;
        }
        for (EStorageCellDrive drive : controller.getCellDrives()) {
            StorageCell cell = drive.getMountedCell();
            if (cell != null) {
                mounts.mount(cell);
            }
        }
    }

    public void setIdlePowerUsage(double amount) {
        idlePowerUsage = amount;
        mainNode.setIdlePowerUsage(amount);
    }

    @Override
    public double injectAEPower(double amount, Actionable mode) {
        EStorageController controller = getController();
        if (controller == null || amount <= 0) {
            return amount;
        }
        boolean empty = getAECurrentPower() < 0.01;
        double remaining = controller.injectPower(amount, mode);
        if (mode == Actionable.MODULATE && empty && remaining < amount) {
            postPowerChange(GridPowerStorageStateChanged.PowerEventType.PROVIDE_POWER);
        }
        return remaining;
    }

    @Override
    public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
        EStorageController controller = getController();
        if (controller == null || amount <= 0) {
            return 0;
        }
        boolean full = getAECurrentPower() >= getAEMaxPower() - 0.001;
        double extracted = multiplier.divide(controller.extractPower(multiplier.multiply(amount), mode));
        if (mode == Actionable.MODULATE && full && extracted > 0) {
            postPowerChange(GridPowerStorageStateChanged.PowerEventType.RECEIVE_POWER);
        }
        return extracted;
    }

    private void postPowerChange(GridPowerStorageStateChanged.PowerEventType type) {
        mainNode.ifPresent(grid -> grid.postEvent(new GridPowerStorageStateChanged(this, type)));
    }

    @Override
    public double getAEMaxPower() {
        EStorageController controller = getController();
        return controller == null ? 0 : controller.getMaxEnergyStore();
    }

    @Override
    public double getAECurrentPower() {
        EStorageController controller = getController();
        return controller == null ? 0 : controller.getEnergyStored();
    }

    @Override
    public boolean isAEPublicPowerStorage() {
        return true;
    }

    @Override
    public AccessRestriction getPowerFlow() {
        return AccessRestriction.READ_WRITE;
    }

    @Override
    public IGridNode getActionableNode() {
        return mainNode.getNode();
    }

    @Override
    public IGridNode getGridNode(EnumFacing side) {
        return mainNode.getNode();
    }

    @Override
    public AECableType getCableConnectionType(EnumFacing side) {
        return AECableType.DENSE_SMART;
    }

    @Override
    public void readCustomNBT(NBTTagCompound compound) {
        super.readCustomNBT(compound);
        retainedNodeData = new NBTTagCompound();
        if (compound.hasKey(NODE_TAG, Constants.NBT.TAG_COMPOUND)) {
            retainedNodeData.setTag(
                NODE_TAG,
                compound.getCompoundTag(NODE_TAG)
                    .copy());
        }
    }

    @Override
    public void writeCustomNBT(NBTTagCompound compound) {
        super.writeCustomNBT(compound);
        if (mainNode.isReady()) {
            mainNode.saveToNBT(compound);
        } else if (retainedNodeData != null && retainedNodeData.hasKey(NODE_TAG, Constants.NBT.TAG_COMPOUND)) {
            compound.setTag(
                NODE_TAG,
                retainedNodeData.getCompoundTag(NODE_TAG)
                    .copy());
        }
    }

    @Override
    public void onAssembled() {
        super.onAssembled();
        if (getWorld() != null && !getWorld().isRemote) {
            GridHelper.onFirstTick(this, EStorageMEChannel::createNodeIfAssembled);
        }
    }

    private void createNodeIfAssembled() {
        EStorageController controller = getController();
        if (controller == null || !loaded || isInvalid() || !isAssembled() || mainNode.isReady()) {
            return;
        }
        var visual = controller.getParentController();
        mainNode.setVisualRepresentation(new ItemStack(visual == null ? BlockEStorageMEChannel.INSTANCE : visual));
        if (retainedNodeData != null) {
            mainNode.loadFromNBT(retainedNodeData);
        }
        mainNode.setIdlePowerUsage(idlePowerUsage);
        mainNode.create(getWorld(), getPos());
        controller.recalculateEnergyUsage();
        refreshStorageProvider();
    }

    @Override
    public void onDisassembled() {
        destroyNode();
        super.onDisassembled();
    }

    @Override
    public void onChunkUnload() {
        destroyNode();
        super.onChunkUnload();
    }

    @Override
    public void invalidate() {
        destroyNode();
        super.invalidate();
    }

    private void destroyNode() {
        IManagedGridNode old = mainNode;
        if (old.isReady()) {
            retainedNodeData = new NBTTagCompound();
            old.saveToNBT(retainedNodeData);
            mainNode = newManagedNode();
            old.destroy();
        }
    }
}
