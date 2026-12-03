package github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator;

import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import ae2.api.crafting.IAssemblerPattern;
import ae2.api.crafting.IPatternDetails;
import ae2.api.crafting.PatternDetailsHelper;
import ae2.api.inventories.InternalInventory;
import ae2.util.inv.AppEngInternalInventory;
import ae2.util.inv.InternalInventoryHost;
import ae2.util.inv.filter.IAEItemFilter;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.container.ContainerEFabricatorPatternSearch;
import github.kasuminova.ecoaeextension.common.container.data.EFabricatorPatternData;
import github.kasuminova.ecoaeextension.common.network.PktEFabricatorPatternSearchGUIUpdate;
import hellfirepvp.modularmachinery.ModularMachinery;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public class EFabricatorPatternBus extends EFabricatorPart implements InternalInventoryHost {

    public static final int PATTERN_SLOTS = 12 * 6;

    protected final AppEngInternalInventory patterns = new AppEngInternalInventory(
        this,
        PATTERN_SLOTS,
        1,
        new IAEItemFilter() {

            @Override
            public boolean allowInsert(InternalInventory inventory, int slot, ItemStack stack) {
                return isAssemblerPattern(stack);
            }
        });
    private final IItemHandler patternItemHandler = patterns.toItemHandler();
    protected final ObjectArrayList<IAssemblerPattern> details = new ObjectArrayList<>(PATTERN_SLOTS);
    private boolean loadingPatterns;

    public EFabricatorPatternBus() {
        details.size(PATTERN_SLOTS);
    }

    protected void refreshPatterns() {
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            refreshPattern(i);
        }
        notifyPatternChanged();
    }

    protected void refreshPattern(final int slot) {
        details.set(slot, decodeAssemblerPattern(patterns.getStackInSlot(slot)));
    }

    private IAssemblerPattern decodeAssemblerPattern(ItemStack stack) {
        if (stack.isEmpty() || getWorld() == null) {
            return null;
        }
        IPatternDetails pattern = PatternDetailsHelper.decodePattern(stack, getWorld());
        return pattern instanceof IAssemblerPattern assembler ? assembler : null;
    }

    public boolean isAssemblerPattern(ItemStack stack) {
        return decodeAssemblerPattern(stack) != null;
    }

    public InternalInventory getPatterns() {
        return patterns;
    }

    public void collectPatterns(ObjectArrayList<IAssemblerPattern> result) {
        for (IAssemblerPattern pattern : details) {
            if (pattern != null) {
                result.add(pattern);
            }
        }
    }

    public int getValidPatterns() {
        int count = 0;
        for (IAssemblerPattern pattern : details) {
            if (pattern != null) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean isClientSide() {
        return world == null || world.isRemote;
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inventory) {
        if (!loadingPatterns) {
            markNoUpdateSync();
        }
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inventory, int slot) {
        if (loadingPatterns || isClientSide()) {
            return;
        }
        refreshPattern(slot);
        notifyPatternChanged();
        sendPatternSearchGUIUpdateToClient(slot);
    }

    private void notifyPatternChanged() {
        if (this.partController == null) {
            return;
        }
        EFabricatorMEChannel channel = this.partController.getChannel();
        if (channel != null) {
            channel.refreshCraftingProvider();
        }
        this.partController.recalculateEnergyUsage();
    }

    private void sendPatternSearchGUIUpdateToClient(final int slot) {
        if (this.partController == null) {
            return;
        }

        List<EntityPlayerMP> players = new ObjectArrayList<>();
        world.playerEntities.stream()
            .filter(EntityPlayerMP.class::isInstance)
            .map(EntityPlayerMP.class::cast)
            .forEach(playerMP -> {
                if (playerMP.openContainer instanceof ContainerEFabricatorPatternSearch efPatternSearch) {
                    if (efPatternSearch.getOwner() == this.partController) {
                        players.add(playerMP);
                    }
                }
            });

        if (!players.isEmpty()) {
            PktEFabricatorPatternSearchGUIUpdate pktUpdate = new PktEFabricatorPatternSearchGUIUpdate(
                PktEFabricatorPatternSearchGUIUpdate.UpdateType.SINGLE,
                EFabricatorPatternData
                    .of(new EFabricatorPatternData.PatternData(getPos(), slot, patterns.getStackInSlot(slot))));
            players.forEach(player -> ECOAEExtension.NET_CHANNEL.sendTo(pktUpdate, player));
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (
            FMLCommonHandler.instance()
                .getEffectiveSide()
                .isServer()
        ) {
            ModularMachinery.EXECUTE_MANAGER.addSyncTask(this::refreshPatterns);
        }
    }

    @Override
    public boolean hasCapability(@Nonnull final Capability<?> capability, @Nullable final EnumFacing facing) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    public <T> T getCapability(@Nonnull final Capability<T> capability, @Nullable final EnumFacing facing) {
        Capability<IItemHandler> cap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (capability == cap) {
            return cap.cast(patternItemHandler);
        }
        return super.getCapability(capability, facing);
    }

    @Override
    public void readCustomNBT(final NBTTagCompound compound) {
        super.readCustomNBT(compound);
        loadingPatterns = true;
        try {
            patterns.clear();
            patterns.readFromNBT(compound, "patterns");
        } finally {
            loadingPatterns = false;
        }
    }

    @Override
    public void writeCustomNBT(final NBTTagCompound compound) {
        super.writeCustomNBT(compound);
        patterns.writeToNBT(compound, "patterns");
    }

}
