package github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.util.Constants;

import ae2.api.crafting.IAssemblerPattern;
import ae2.api.crafting.IPatternDetails;
import ae2.api.networking.GridFlags;
import ae2.api.networking.GridHelper;
import ae2.api.networking.IGridNode;
import ae2.api.networking.IGridNodeListener;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.crafting.ICraftingProvider;
import ae2.api.networking.security.IActionHost;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.GenericStack;
import ae2.api.stacks.KeyCounter;
import ae2.api.util.AECableType;
import github.kasuminova.ecoaeextension.common.block.ecotech.efabricator.BlockEFabricatorMEChannel;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ManagedMeChannel;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public class EFabricatorMEChannel extends EFabricatorPart
    implements ICraftingProvider, IActionHost, IInWorldGridNodeHost, ManagedMeChannel {

    private static final String NODE_TAG = "channel";
    private static final IGridNodeListener<EFabricatorMEChannel> NODE_LISTENER = new IGridNodeListener<>() {

        @Override
        public void onSaveChanges(EFabricatorMEChannel channel, IGridNode node) {
            channel.markDirty();
        }

        @Override
        public void onStateChanged(EFabricatorMEChannel channel, IGridNode node, State state) {
            channel.refreshCraftingProvider();
        }
    };
    private IManagedGridNode mainNode = newManagedNode();
    private NBTTagCompound retainedNodeData;
    private double idlePowerUsage = 64;
    private final IActionSource source = IActionSource.ofMachine(this);

    private IManagedGridNode newManagedNode() {
        return GridHelper.createManagedNode(this, NODE_LISTENER)
            .setTagName(NODE_TAG)
            .setInWorldNode(true)
            .setExposedOnSides(EnumSet.allOf(EnumFacing.class))
            .setFlags(GridFlags.REQUIRE_CHANNEL, GridFlags.DENSE_CAPACITY)
            .addService(ICraftingProvider.class, this);
    }

    @Override
    public IManagedGridNode getMainNode() {
        return mainNode;
    }

    public void setIdlePowerUsage(double idlePowerUsage) {
        this.idlePowerUsage = idlePowerUsage;
        mainNode.setIdlePowerUsage(idlePowerUsage);
    }

    public IActionSource getSource() {
        return source;
    }

    public ItemStack getVisualItemStack() {
        EFabricatorController controller = getController();
        return new ItemStack(
            Item.getItemFromBlock(
                controller == null ? BlockEFabricatorMEChannel.INSTANCE : controller.getParentController()));
    }

    public void refreshCraftingProvider() {
        ICraftingProvider.requestUpdate(mainNode);
    }

    @Override
    public List<IAssemblerPattern> getAvailablePatterns() {
        EFabricatorController controller = getController();
        if (controller == null) {
            return List.of();
        }
        ObjectArrayList<IAssemblerPattern> patterns = new ObjectArrayList<>();
        for (EFabricatorPatternBus bus : controller.getPatternBuses()) {
            bus.collectPatterns(patterns);
        }
        return patterns;
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, int multiplier) {
        EFabricatorController controller = getController();
        if (
            controller == null || !mainNode.isActive()
                || multiplier < 1
                || multiplier > controller.getAvailableQueueSpace()
                || !(pattern instanceof IAssemblerPattern assembler)
                || !offersPattern(controller, pattern)
        ) {
            return false;
        }

        InventoryCrafting grid = new InventoryCrafting(new Container() {

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return false;
            }
        }, 3, 3);
        // AE2S merges identical recipe grids. Decode one grid without consuming the CPU's batch on rejection.
        KeyCounter[] recipeInputs = new KeyCounter[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            recipeInputs[i] = new KeyCounter();
            for (var entry : inputs[i]) {
                long amount = entry.getLongValue();
                if (amount % multiplier != 0) return false;
                recipeInputs[i].add(entry.getKey(), amount / multiplier);
            }
        }
        assembler.fillCraftingGrid(recipeInputs, grid::setInventorySlotContents);
        GenericStack output = GenericStack.fromItemStack(assembler.assemble(grid, getWorld()));
        if (output == null) {
            return false;
        }

        var products = new ObjectArrayList<GenericStack>();
        products.add(output);
        for (ItemStack stack : assembler.getRemainingItems(grid)) {
            GenericStack remainder = GenericStack.fromItemStack(stack);
            if (remainder != null) products.add(remainder);
        }
        if (
            controller != getController() || !mainNode.isActive()
                || !offersPattern(controller, pattern)
                || !EFabricatorWorker.CraftWork.validProducts(products, multiplier)
                || !controller.offerWork(new EFabricatorWorker.CraftWork(products, multiplier))
        ) return false;
        for (var counter : inputs) counter.clear();
        return true;
    }

    private static boolean offersPattern(EFabricatorController controller, IPatternDetails pattern) {
        for (var bus : controller.getPatternBuses()) {
            if (bus.details.contains(pattern)) return true;
        }
        return false;
    }

    @Override
    public boolean canMergePatternPush(IPatternDetails pattern) {
        return pattern instanceof IAssemblerPattern;
    }

    @Override
    public int getMaxPatternPushMultiplier(IPatternDetails pattern, int limit) {
        EFabricatorController controller = getController();
        return controller != null && mainNode.isActive() && canMergePatternPush(pattern)
            ? Math.min(limit, controller.getAvailableQueueSpace())
            : 0;
    }

    public boolean insertPattern(ItemStack patternStack) {
        EFabricatorController controller = getController();
        return controller != null && controller.insertPattern(patternStack);
    }

    @Override
    public boolean isBusy() {
        EFabricatorController controller = getController();
        return !mainNode.isActive() || controller == null || controller.isQueueFull();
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
        } else if (retainedNodeData != null && retainedNodeData.hasKey(NODE_TAG)) {
            compound.setTag(
                NODE_TAG,
                retainedNodeData.getCompoundTag(NODE_TAG)
                    .copy());
        }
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

    @Override
    public void onAssembled() {
        super.onAssembled();
        if (getWorld() != null && !getWorld().isRemote) {
            GridHelper.onFirstTick(this, channel -> {
                EFabricatorController controller = channel.getController();
                if (controller != null && channel.loaded && !channel.isInvalid() && !channel.mainNode.isReady()) {
                    IManagedGridNode node = channel.mainNode;
                    node.setVisualRepresentation(channel.getVisualItemStack());
                    node.setIdlePowerUsage(channel.idlePowerUsage);
                    if (channel.retainedNodeData != null) {
                        node.loadFromNBT(channel.retainedNodeData);
                    }
                    node.create(channel.getWorld(), channel.getPos());
                    controller.recalculateEnergyUsage();
                    channel.refreshCraftingProvider();
                }
            });
        }
    }

    @Override
    public void onDisassembled() {
        destroyNode();
        super.onDisassembled();
    }

    private void destroyNode() {
        IManagedGridNode oldNode = mainNode;
        if (oldNode.isReady()) {
            retainedNodeData = new NBTTagCompound();
            oldNode.saveToNBT(retainedNodeData);
            mainNode = newManagedNode();
            oldNode.destroy();
        }
    }
}
