package github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop;

import net.minecraft.block.properties.PropertyEnum;
import ae2.api.stacks.AEKeyType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.IStringSerializable;

import javax.annotation.Nonnull;

public enum DriveStorageType implements IStringSerializable {
    EMPTY("empty"),
    ITEM("item"),
    FLUID("fluid"),
    GAS("gas");

    public static final PropertyEnum<DriveStorageType> STORAGE_TYPE = PropertyEnum.create("storage_type", DriveStorageType.class);
    private final String name;
    private static final ResourceLocation GAS_ID = new ResourceLocation("mekeng", "gas");

    /** Only selects artwork. New key types do not need a blockstate variant. */
    public static DriveStorageType artworkFor(AEKeyType keyType) {
        if (keyType == AEKeyType.items()) return ITEM;
        if (keyType == AEKeyType.fluids()) return FLUID;
        return GAS_ID.equals(keyType.getId()) ? GAS : EMPTY;
    }

    DriveStorageType(String name) {
        this.name = name;
    }

    @Nonnull
    @Override
    public String getName() {
        return name;
    }
}
