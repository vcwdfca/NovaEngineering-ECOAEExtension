package github.kasuminova.ecoaeextension.common.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import ae2.api.networking.IGridNode;
import ae2.container.SlotSemantics;
import ae2.container.me.patternencode.ContainerPatternEncodingTerm;
import ae2.parts.encoding.EncodingMode;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorMEChannel;
import hellfirepvp.modularmachinery.ModularMachinery;
import io.netty.buffer.ByteBuf;

public class PktPatternTermUploadPattern implements IMessage, IMessageHandler<PktPatternTermUploadPattern, IMessage> {

    @Override
    public void fromBytes(final ByteBuf buf) {}

    @Override
    public void toBytes(final ByteBuf buf) {}

    @Override
    public IMessage onMessage(final PktPatternTermUploadPattern message, final MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().player;
        ModularMachinery.EXECUTE_MANAGER.addSyncTask(() -> {
            Container container = player.openContainer;
            if (
                !(container instanceof ContainerPatternEncodingTerm encoder) || !encoder.canInteractWith(player)
                    || encoder.getMode() != EncodingMode.CRAFTING
            ) {
                return;
            }

            IGridNode node = encoder.getGridNode();
            var encodedSlots = encoder.getSlots(SlotSemantics.ENCODED_PATTERN);
            if (node == null || encodedSlots.isEmpty()) {
                return;
            }
            Slot output = encodedSlots.getFirst();
            ItemStack pattern = output.getStack();
            if (pattern.isEmpty() || !output.canTakeStack(player)) {
                return;
            }
            for (EFabricatorMEChannel channel : node.grid()
                .getActiveMachines(EFabricatorMEChannel.class)) {
                if (channel.insertPattern(pattern)) {
                    output.decrStackSize(1);
                    return;
                }
            }
        });
        return null;
    }

}
