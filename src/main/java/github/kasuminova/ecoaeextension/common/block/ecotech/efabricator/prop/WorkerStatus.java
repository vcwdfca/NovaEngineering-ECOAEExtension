package github.kasuminova.ecoaeextension.common.block.ecotech.efabricator.prop;

import javax.annotation.Nonnull;

import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.util.IStringSerializable;

public enum WorkerStatus implements IStringSerializable {

    OFF("off"),
    ON("on"),
    RUN("run");

    public static final PropertyEnum<WorkerStatus> STATUS = PropertyEnum.create("status", WorkerStatus.class);
    private final String name;

    WorkerStatus(String name) {
        this.name = name;
    }

    @Nonnull
    @Override
    public String getName() {
        return name;
    }
}
