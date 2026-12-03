package github.kasuminova.ecoaeextension.common.container.data;

import java.util.Objects;

import ae2.api.stacks.AEKeyType;
import ae2.api.storage.cells.StorageCellStatistics;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageCellDrive;
import io.netty.buffer.ByteBuf;

public record EStorageCellData(AEKeyType type, DriveStorageLevel level, int usedTypes, long usedBytes, int maxTypes,
    long maxBytes) {

    public static EStorageCellData from(EStorageCellDrive drive) {
        if (
            !(drive.getDriveInv()
                .peekStackInSlot(0)
                .getItem() instanceof EStorageCell cell)
                || !(drive.getStorageCell() instanceof StorageCellStatistics stats)
        ) {
            return null;
        }
        return new EStorageCellData(
            cell.getKeyType(),
            cell.getLevel(),
            Math.toIntExact(stats.getStoredTypes()),
            stats.getUsedBytes(),
            Math.toIntExact(stats.getTotalTypes()),
            stats.getTotalBytes());
    }

    public void write(ByteBuf buf) {
        buf.writeByte(type.getRawId())
            .writeByte(level.ordinal())
            .writeInt(usedTypes)
            .writeLong(usedBytes)
            .writeInt(maxTypes)
            .writeLong(maxBytes);
    }

    public static EStorageCellData read(ByteBuf buf) {
        var type = Objects.requireNonNull(AEKeyType.fromRawId(buf.readUnsignedByte()), "Unknown storage resource type");
        return new EStorageCellData(
            type,
            DriveStorageLevel.values()[buf.readUnsignedByte()],
            buf.readInt(),
            buf.readLong(),
            buf.readInt(),
            buf.readLong());
    }
}
