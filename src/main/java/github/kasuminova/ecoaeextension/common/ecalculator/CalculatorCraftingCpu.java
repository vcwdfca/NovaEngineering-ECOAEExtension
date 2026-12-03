package github.kasuminova.ecoaeextension.common.ecalculator;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import ae2.api.networking.IGrid;
import ae2.api.networking.IGridNode;
import ae2.api.networking.crafting.CraftingCpuGroup;
import ae2.api.networking.crafting.CraftingJobOptions;
import ae2.api.networking.crafting.ICraftingPlan;
import ae2.api.networking.crafting.ICraftingRequester;
import ae2.api.networking.crafting.ICraftingSubmitResult;
import ae2.api.networking.security.IActionSource;
import ae2.crafting.execution.CraftingSubmitResult;
import ae2.me.cluster.implementations.CraftingCPUCluster;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorMEChannel;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorThreadCore;
import github.kasuminova.mmce.common.util.TimeRecorder;

/** CPU backed by an ECalculator thread instead of a native crafting-unit multiblock. */
public final class CalculatorCraftingCpu extends CraftingCPUCluster {

    private final IActionSource source = IActionSource.ofMachine(this::getNode);
    private final TimeRecorder time = new TimeRecorder();
    private final TimeRecorder dispatched = new TimeRecorder();
    private ECalculatorController virtualOwner;
    private ECalculatorThreadCore threadCore;
    private long extraStorage;
    private String customName = "";

    public CalculatorCraftingCpu(BlockPos pos) {
        super(pos, pos);
    }

    public void setVirtualOwner(@Nullable ECalculatorController owner) {
        virtualOwner = owner;
    }

    public void setThreadCore(ECalculatorThreadCore core) {
        threadCore = core;
    }

    public ECalculatorThreadCore getThreadCore() {
        return threadCore;
    }

    public void setCapacity(long capacity, long extra) {
        storage = capacity;
        extraStorage = extra;
    }

    public long getExtraStorage() {
        return extraStorage;
    }

    public void setAccelerators(int count) {
        accelerator = count;
    }

    public TimeRecorder timeRecorder() {
        return time;
    }

    public TimeRecorder dispatchRecorder() {
        return dispatched;
    }

    private ECalculatorController getController() {
        return threadCore == null ? virtualOwner : threadCore.getController();
    }

    private ECalculatorMEChannel getChannel() {
        ECalculatorController controller = getController();
        return controller == null ? null : controller.getChannel();
    }

    @Override
    public IGridNode getNode() {
        ECalculatorMEChannel channel = getChannel();
        return channel == null ? null : channel.getActionableNode();
    }

    @Override
    public boolean isActive() {
        IGridNode node = getNode();
        return !isDestroyed() && node != null && node.isActive();
    }

    @Override
    public World getLevel() {
        return threadCore == null ? (virtualOwner == null ? null : virtualOwner.getWorld()) : threadCore.getWorld();
    }

    @Override
    public IActionSource getSrc() {
        return source;
    }

    @Override
    public BlockPos getCorePos() {
        return threadCore == null ? getBoundsMin() : threadCore.getPos();
    }

    @Override
    public ITextComponent getName() {
        ECalculatorController owner = getController();
        if (owner == null) {
            return customName.isEmpty() ? new TextComponentString("ECalculator") : new TextComponentString(customName);
        }
        var level = owner.getLevel();
        TextFormatting color = switch (level) {
            case L4 -> TextFormatting.AQUA;
            case L6 -> TextFormatting.GOLD;
            case L9 -> TextFormatting.DARK_PURPLE;
            case L11 -> TextFormatting.RED;
        };
        TextComponentString name = new TextComponentString("ECalculator " + level);
        name.getStyle()
            .setColor(color);
        if (!customName.isEmpty()) {
            name.appendSibling(new TextComponentString(" – " + customName));
        }
        return name;
    }

    @Override
    public boolean rename(@Nullable String name) {
        String replacement = name == null ? "" : name;
        if (replacement.equals(customName)) {
            return false;
        }
        customName = replacement;
        markDirty();
        return true;
    }

    @Override
    public CraftingCpuGroup getCpuListGroup() {
        ECalculatorController controller = getController();
        World world = getLevel();
        if (controller == null || world == null) {
            return null;
        }
        int ordinal = controller.getCpuOrdinal(this);
        if (ordinal < 0) {
            return null;
        }
        String id = "ecalculator/" + world.provider.getDimension()
            + "/"
            + Long.toUnsignedString(
                controller.getPos()
                    .toLong());
        return new CraftingCpuGroup(new ResourceLocation(ECOAEExtension.MOD_ID, id), ordinal);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (!customName.isEmpty()) {
            tag.setString("calculatorName", customName);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        customName = tag.getString("calculatorName");
    }

    @Override
    public void markDirty() {
        if (threadCore != null) {
            threadCore.markNoUpdateSync();
        } else if (virtualOwner != null) {
            virtualOwner.markNoUpdateSync();
        }
    }

    @Override
    public ICraftingSubmitResult submitJob(IGrid grid, ICraftingPlan plan, IActionSource requesterSource,
        ICraftingRequester requester) {
        return submitJob(grid, plan, requesterSource, requester, CraftingJobOptions.DEFAULT);
    }

    @Override
    public ICraftingSubmitResult submitJob(IGrid grid, ICraftingPlan plan, IActionSource requesterSource,
        ICraftingRequester requester, CraftingJobOptions options) {
        ECalculatorController owner = virtualOwner;
        if (owner != null && !owner.canAllocateCpu(this, plan.bytes())) {
            return plan.bytes() > owner.getAvailableBytes() ? CraftingSubmitResult.CPU_TOO_SMALL
                : CraftingSubmitResult.CPU_BUSY;
        }
        ICraftingSubmitResult result = super.submitJob(grid, plan, requesterSource, requester, options);
        if (owner != null && result.successful()) {
            owner.onVirtualCPUSubmitJob(this, plan.bytes());
        }
        return result;
    }

    /** A thread can be recycled once AE2S has confirmed all returned ingredients. */
    public void recycleIfFinished() {
        if (threadCore != null && !isBusy() && craftingLogic.getInventory().list.isEmpty()) {
            destroy();
        }
    }

    @Override
    public void destroy() {
        if (isDestroyed()) {
            return;
        }
        super.destroy();
        if (threadCore != null) {
            threadCore.onCPUDestroyed(this);
        }
    }
}
