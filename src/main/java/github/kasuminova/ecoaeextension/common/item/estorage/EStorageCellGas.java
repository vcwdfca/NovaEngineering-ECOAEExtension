package github.kasuminova.ecoaeextension.common.item.estorage;

import net.minecraft.util.ResourceLocation;

import ae2.api.stacks.AEKeyType;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;
import me.ramidzkh.mekae2.ae2.AEGasKeyType;

public class EStorageCellGas extends EStorageCell {

    public static final EStorageCellGas LEVEL_A = new EStorageCellGas(DriveStorageLevel.A, 16, 4096);
    public static final EStorageCellGas LEVEL_B = new EStorageCellGas(DriveStorageLevel.B, 64, 16384);
    public static final EStorageCellGas LEVEL_C = new EStorageCellGas(DriveStorageLevel.C, 256, 65536);

    public EStorageCellGas(DriveStorageLevel level, int millionBytes, int bytesPerType) {
        super(
            new ResourceLocation(ECOAEExtension.MOD_ID, "estorage_cell_gas_" + millionBytes + "m"),
            level,
            Math.multiplyExact(millionBytes, 1_024_000),
            bytesPerType,
            25);
    }

    @Override
    public AEKeyType getKeyType() {
        return AEGasKeyType.TYPE;
    }

}
