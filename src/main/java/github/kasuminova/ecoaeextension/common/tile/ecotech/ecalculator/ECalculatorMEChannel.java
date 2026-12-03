package github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.util.Constants;

import ae2.api.networking.GridFlags;
import ae2.api.networking.GridHelper;
import ae2.api.networking.IGridNode;
import ae2.api.networking.IGridNodeListener;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.crafting.ICraftingCpuProvider;
import ae2.api.networking.events.GridCraftingCpuChange;
import ae2.api.networking.security.IActionHost;
import ae2.api.util.AECableType;
import github.kasuminova.ecoaeextension.common.block.ecotech.ecalculator.BlockECalculatorMEChannel;
import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ManagedMeChannel;

public class ECalculatorMEChannel extends ECalculatorPart
    implements IActionHost, IInWorldGridNodeHost, ICraftingCpuProvider, ManagedMeChannel {

    private static final String NODE_TAG = "channel";
    private static final IGridNodeListener<ECalculatorMEChannel> NODE_LISTENER = new IGridNodeListener<>() {

        @Override
        public void onSaveChanges(ECalculatorMEChannel channel, IGridNode node) {
            channel.markDirty();
        }

        @Override
        public void onStateChanged(ECalculatorMEChannel channel, IGridNode node, State state) {
            channel.postCPUClusterChangeEvent();
        }
    };

    private IManagedGridNode mainNode = newManagedNode();
    private NBTTagCompound retainedNodeData;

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
            .setIdlePowerUsage(1.0);
    }

    protected void postCPUClusterChangeEvent() {
        IGridNode node = mainNode.getNode();
        if (node != null) {
            node.grid()
                .postEvent(new GridCraftingCpuChange(node));
        }
    }

    @Override
    public List<CalculatorCraftingCpu> getProvidedCraftingCpus() {
        ECalculatorController controller = getController();
        return controller == null || !mainNode.isActive() || !isAssembled() ? List.of() : controller.getClusterList();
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
            GridHelper.onFirstTick(this, ECalculatorMEChannel::createNodeIfAssembled);
        }
    }

    private void createNodeIfAssembled() {
        ECalculatorController controller = getController();
        if (controller == null || !loaded || isInvalid() || !isAssembled() || mainNode.isReady()) {
            return;
        }
        var visual = controller.getParentController();
        mainNode.setVisualRepresentation(new ItemStack(visual == null ? BlockECalculatorMEChannel.INSTANCE : visual));
        if (retainedNodeData != null) {
            mainNode.loadFromNBT(retainedNodeData);
        }
        mainNode.create(getWorld(), getPos());
        controller.createVirtualCPU();
        postCPUClusterChangeEvent();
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
