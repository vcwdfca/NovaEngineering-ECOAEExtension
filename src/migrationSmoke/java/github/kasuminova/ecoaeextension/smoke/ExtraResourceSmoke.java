package github.kasuminova.ecoaeextension.smoke;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;
import github.kasuminova.ecoaeextension.common.container.data.EStorageCellData;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageCellDrive;
import io.netty.buffer.Unpooled;

@Mod.EventBusSubscriber(modid = "ecoaeextension_migration_smoke")
public final class ExtraResourceSmoke {

    private static final ResourceLocation ID = new ResourceLocation("ecoaeextension_migration_smoke", "sample");
    private static final AEKeyType TYPE = new AEKeyType(ID, SampleKey.class, new TextComponentString("Samples")) {

        public int getAmountPerByte() {
            return 13;
        }

        public AEKey readFromPacket(PacketBuffer input) {
            return KEY;
        }

        public AEKey loadKeyFromTag(NBTTagCompound tag) {
            return KEY;
        }
    };
    private static final SampleKey KEY = new SampleKey();
    private static final EStorageCell CELL = new EStorageCell(ID, DriveStorageLevel.A, 1024, 16, 5) {

        public AEKeyType getKeyType() {
            return TYPE;
        }
    };

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> event) {
        AEKeyTypes.register(TYPE);
        event.getRegistry()
            .register(CELL);
    }

    static void check() {
        var drive = new EStorageCellDrive();
        var stack = new ItemStack(CELL);
        CELL.setCellRestriction(stack, 13 * 100, 2);
        drive.getDriveInv()
            .setItemDirect(0, stack);
        if (
            drive.getStorageCell()
                .insert(KEY, Long.MAX_VALUE, Actionable.MODULATE, IActionSource.empty()) != 1300
        ) {
            throw new AssertionError("Extension cell did not use its key type's density and native restriction");
        }
        var tag = new NBTTagCompound();
        drive.writeCustomNBT(tag);
        var restored = new EStorageCellDrive();
        restored.readCustomNBT(tag);
        var data = EStorageCellData.from(restored);
        if (
            restored.getStorageCell()
                .getAvailableStacks()
                .get(KEY) != 1300 || data == null
                || data.type() != TYPE
                || data.maxTypes() != 2
                || data.maxBytes() != 132
                || data.usedTypes() != 1
                || data.usedBytes() != 116
        ) {
            throw new AssertionError("Extension cell lost its resource identity, contents or restricted limits");
        }
        var buffer = Unpooled.buffer();
        try {
            data.write(buffer);
            if (!data.equals(EStorageCellData.read(buffer)) || buffer.isReadable())
                throw new AssertionError("Cell GUI packet mismatch");
        } finally {
            buffer.release();
        }
    }

    private static final class SampleKey extends AEKey {

        public AEKeyType getType() {
            return TYPE;
        }

        public AEKey dropSecondary() {
            return this;
        }

        public NBTTagCompound toTag() {
            return new NBTTagCompound();
        }

        public Object getPrimaryKey() {
            return ID;
        }

        public ResourceLocation getId() {
            return ID;
        }

        public void writeToPacket(PacketBuffer buffer) {}

        public Object getReadOnlyStack() {
            return this;
        }

        protected ITextComponent computeDisplayName() {
            return TYPE.getDescription();
        }

        public NBTBase get(String id) {
            return null;
        }
    }
}
