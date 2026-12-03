package github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop;

import javax.annotation.Nonnull;

import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.util.IStringSerializable;

public enum DriveStatus implements IStringSerializable {

    IDLE("idle"),
    RUN("run");

    public static final PropertyEnum<DriveStatus> STATUS = PropertyEnum.create("status", DriveStatus.class);
    private final String name;

    DriveStatus(String name) {
        this.name = name;
    }

    @Nonnull
    @Override
    public String getName() {
        return name;
    }
}
