package github.kasuminova.ecoaeextension.mixin.ae2;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ae2.container.AEBaseContainer;
import ae2.core.network.serverbound.InventoryActionPacket;
import ae2.helpers.InventoryAction;
import github.kasuminova.ecoaeextension.common.handler.AEPktInvActionSpamHandler;

@Mixin(value = InventoryActionPacket.class, remap = false)
public class MixinPacketInventoryAction {

    @Shadow
    private InventoryAction action;

    // Count accepted container actions, after AE2S has checked the packet and window id.
    @Inject(
        method = "handleServer",
        at = @At(
            value = "INVOKE",
            target = "Lae2/container/AEBaseContainer;doAction(Lnet/minecraft/entity/player/EntityPlayerMP;Lae2/helpers/InventoryAction;IJ)V"),
        cancellable = true)
    private void checkMoveRegion(final EntityPlayerMP sender, final CallbackInfo ci) {
        if (
            sender.openContainer instanceof AEBaseContainer && action == InventoryAction.MOVE_REGION
                && AEPktInvActionSpamHandler.receivePacketAndCheckSpam(sender)
        ) {
            sender.connection.disconnect(
                new TextComponentString("[NovaEng-Core]" + TextFormatting.RED + " Disconnected by AE2 Packet Spam."));
            ci.cancel();
        }
    }

}
