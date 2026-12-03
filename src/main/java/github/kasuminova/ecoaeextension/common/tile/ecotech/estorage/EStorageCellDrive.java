package github.kasuminova.ecoaeextension.common.tile.ecotech.estorage;

import ae2.api.inventories.InternalInventory;
import ae2.api.stacks.AEKey;
import ae2.api.storage.MEStorageChangeListener;
import ae2.api.storage.StorageCells;
import ae2.api.storage.cells.StorageCell;
import ae2.util.inv.AppEngCellInventory;
import ae2.util.inv.AppEngInternalInventory;
import ae2.util.inv.InternalInventoryHost;
import ae2.util.inv.filter.IAEItemFilter;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.BlockEStorageController;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageCapacity;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;
import github.kasuminova.ecoaeextension.common.network.PktCellDriveStatusUpdate;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class EStorageCellDrive extends EStoragePart implements InternalInventoryHost, MEStorageChangeListener {
    private final AppEngCellInventory driveInv = new AppEngCellInventory(this, 1);
    private final IItemHandler itemHandler = driveInv.toItemHandler();
    private StorageCell cellInventory;
    private boolean cached;
    private boolean readingInventory;
    private long lastWriteTick = Long.MIN_VALUE / 2;
    private boolean writing;

    public EStorageCellDrive() {
        driveInv.setFilter(new IAEItemFilter() {
            @Override
            public boolean allowInsert(InternalInventory inventory, int slot, ItemStack stack) {
                return stack.getItem() instanceof EStorageCell;
            }
        });
    }

    public void updateWriteState() {
        long totalWorldTime = world.getTotalWorldTime();
        boolean changed = false;
        if (totalWorldTime - lastWriteTick >= 40) {
            if (writing) {
                writing = false;
                changed = true;
            }
        } else if (!writing) {
            writing = true;
            changed = true;
        }
        if (cellInventory == null) {
            return;
        }
        // Static update or changed update.
        if (world.getTotalWorldTime() % 200 == 0) {
            BlockPos pos = getPos();
            ECOAEExtension.NET_CHANNEL.sendToAllTracking(
                    new PktCellDriveStatusUpdate(getPos(), writing),
                    new NetworkRegistry.TargetPoint(
                            world.provider.getDimension(),
                            pos.getX(), pos.getY(), pos.getZ(),
                            -1)
            );
        } else if (changed) {
            BlockPos pos = getPos();
            ECOAEExtension.NET_CHANNEL.sendToAllAround(
                    new PktCellDriveStatusUpdate(getPos(), writing),
                    new NetworkRegistry.TargetPoint(
                            world.provider.getDimension(),
                            pos.getX(), pos.getY(), pos.getZ(),
                            16)
            );
        }
    }

    public boolean isCellSupported(final DriveStorageLevel level) {
        if (partController == null) {
            return false;
        }
        if (level == DriveStorageLevel.A) {
            BlockEStorageController parent = partController.getParentController();
            return parent == BlockEStorageController.L4 || parent == BlockEStorageController.L6 || parent == BlockEStorageController.L9;
        }
        if (level == DriveStorageLevel.B) {
            BlockEStorageController parent = partController.getParentController();
            return parent == BlockEStorageController.L6 || parent == BlockEStorageController.L9;
        }
        if (level == DriveStorageLevel.C) {
            BlockEStorageController parent = partController.getParentController();
            return parent == BlockEStorageController.L9;
        }
        return false;
    }

    public void updateDriveBlockState() {
        if (world == null) {
            return;
        }
        markForUpdate();
    }

    @Nullable
    public StorageCell getStorageCell() {
        if (!cached) {
            cached = true;
            ItemStack stack = driveInv.peekStackInSlot(0);
            if (stack.getItem() instanceof EStorageCell) {
                cellInventory = StorageCells.getCellInventory(stack, this::markDirty);
                if (cellInventory != null) {
                    cellInventory.addListener(this, cellInventory);
                }
            }
            driveInv.replaceHandlerWithoutPersisting(0, cellInventory);
        }
        return cellInventory;
    }

    @Nullable
    public StorageCell getMountedCell() {
        ItemStack stack = driveInv.peekStackInSlot(0);
        return stack.getItem() instanceof EStorageCell cell && isCellSupported(cell.getLevel()) ? getStorageCell() : null;
    }

    public static DriveStorageCapacity getCapacity(@Nullable StorageCell cell) {
        if (cell == null) {
            return DriveStorageCapacity.EMPTY;
        }
        return switch (cell.getStatus()) {
            case FULL -> DriveStorageCapacity.FULL;
            case TYPES_FULL -> DriveStorageCapacity.TYPE_MAX;
            default -> DriveStorageCapacity.EMPTY;
        };
    }

    public AppEngCellInventory getDriveInv() {
        return driveInv;
    }

    private void invalidateCellCache() {
        if (cellInventory != null) {
            cellInventory.removeListener(this);
            cellInventory = null;
        }
        driveInv.replaceHandlerWithoutPersisting(0, null);
        cached = false;
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inventory, int slot) {
        invalidateCellCache();
        if (readingInventory || isClientSide()) {
            return;
        }
        markForUpdateSync();
        EStorageController controller = getController();
        if (controller != null) {
            controller.recalculateEnergyUsage();
            EStorageMEChannel channel = controller.getChannel();
            if (channel != null) {
                channel.refreshStorageProvider();
            }
        }
    }

    @Override
    public boolean isValid(Object token) {
        return token == cellInventory;
    }

    @Override
    public void onStackChange(AEKey key, long delta) {
        onListUpdate();
    }

    @Override
    public void onListUpdate() {
        if (!isClientSide()) {
            lastWriteTick = world.getTotalWorldTime();
            updateDriveBlockState();
        }
    }

    public boolean isWriting() {
        return writing;
    }

    public void setWriting(boolean writing) {
        this.writing = writing;
    }

    @Override
    public boolean isClientSide() {
        return world == null || world.isRemote;
    }

    @Override
    public boolean hasCapability(@Nonnull Capability<?> capability, @Nullable EnumFacing facing) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(@Nonnull Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(itemHandler);
        }
        return super.getCapability(capability, facing);
    }

    @Override
    public void readCustomNBT(NBTTagCompound tag) {
        super.readCustomNBT(tag);
        readingInventory = true;
        try {
            invalidateCellCache();
            driveInv.clear();
            driveInv.readFromNBT(tag, "cells");
        } finally {
            readingInventory = false;
        }
        if (isClientSide()) {
            notifyUpdate();
        }
    }

    @Override
    public void writeCustomNBT(NBTTagCompound tag) {
        super.writeCustomNBT(tag);
        driveInv.persist();
        driveInv.writeToNBT(tag, "cells");
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inventory) {
        if (!readingInventory) {
            markDirty();
        }
    }

    @Override
    public void markDirty() {
        markChunkDirty();
    }
}
