package github.kasuminova.ecoaeextension.common.item.estorage;

import net.minecraft.util.ResourceLocation;

import ae2.api.stacks.AEKeyType;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;

public class EStorageCellFluid extends EStorageCell {

    public static final EStorageCellFluid LEVEL_A = new EStorageCellFluid(DriveStorageLevel.A, 16, 4096);
    public static final EStorageCellFluid LEVEL_B = new EStorageCellFluid(DriveStorageLevel.B, 64, 16384);
    public static final EStorageCellFluid LEVEL_C = new EStorageCellFluid(DriveStorageLevel.C, 256, 65536);

    public EStorageCellFluid(DriveStorageLevel level, int millionBytes, int bytesPerType) {
        super(
            new ResourceLocation(ECOAEExtension.MOD_ID, "estorage_cell_fluid_" + millionBytes + "m"),
            level,
            Math.multiplyExact(millionBytes, 1_024_000),
            bytesPerType,
            25);
    }

    @Override
    public AEKeyType getKeyType() {
        return AEKeyType.fluids();
    }

}
