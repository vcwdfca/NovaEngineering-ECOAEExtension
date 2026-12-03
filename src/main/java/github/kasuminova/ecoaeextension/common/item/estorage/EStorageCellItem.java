package github.kasuminova.ecoaeextension.common.item.estorage;

import net.minecraft.util.ResourceLocation;

import ae2.api.stacks.AEKeyType;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;

public class EStorageCellItem extends EStorageCell {

    public static final EStorageCellItem LEVEL_A = new EStorageCellItem(DriveStorageLevel.A, 16, 4096);
    public static final EStorageCellItem LEVEL_B = new EStorageCellItem(DriveStorageLevel.B, 64, 16384);
    public static final EStorageCellItem LEVEL_C = new EStorageCellItem(DriveStorageLevel.C, 256, 65536);

    public EStorageCellItem(DriveStorageLevel level, int millionBytes, int bytesPerType) {
        super(
            new ResourceLocation(ECOAEExtension.MOD_ID, "estorage_cell_item_" + millionBytes + "m"),
            level,
            Math.multiplyExact(millionBytes, 1_024_000),
            bytesPerType,
            315);
    }

    @Override
    public AEKeyType getKeyType() {
        return AEKeyType.items();
    }

}
