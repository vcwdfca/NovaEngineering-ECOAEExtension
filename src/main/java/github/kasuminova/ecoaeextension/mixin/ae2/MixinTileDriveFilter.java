package github.kasuminova.ecoaeextension.mixin.ae2;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ae2.api.inventories.InternalInventory;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;

@SuppressWarnings("MethodMayBeStatic")
@Mixin(targets = "ae2.tile.storage.TileDrive$CellValidInventoryFilter", remap = false)
public class MixinTileDriveFilter {

    /**
     * 不是，那么大个驱动器怎么塞得下那么大个硬盘？
     */
    @Inject(method = "allowInsert", at = @At("HEAD"), cancellable = true, remap = false)
    private void injectEStorageCellCheck(final InternalInventory inv, final int slot, final ItemStack stack,
        final CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof EStorageCell) {
            cir.setReturnValue(false);
        }
    }

}
