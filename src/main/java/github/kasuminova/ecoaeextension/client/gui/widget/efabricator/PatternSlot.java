package github.kasuminova.ecoaeextension.client.gui.widget.efabricator;

import java.util.Objects;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import ae2.api.crafting.IPatternDetails;
import ae2.api.crafting.PatternDetailsHelper;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.client.gui.GuiEFabricatorController;
import github.kasuminova.ecoaeextension.common.network.PktEFabricatorPatternSearchGUIAction;
import github.kasuminova.mmce.client.gui.util.MousePos;
import github.kasuminova.mmce.client.gui.util.RenderPos;
import github.kasuminova.mmce.client.gui.util.RenderSize;
import github.kasuminova.mmce.client.gui.util.TextureProperties;
import github.kasuminova.mmce.client.gui.widget.base.WidgetGui;
import github.kasuminova.mmce.client.gui.widget.slot.SlotItemVirtual;

public class PatternSlot extends SlotItemVirtual {

    private final BlockPos slotOwnerPos;
    private final int slotIndex;

    private World decodedWorld;
    private AEItemKey decodedKey;
    private IPatternDetails details;
    private ItemStack preview = ItemStack.EMPTY;

    public PatternSlot(final BlockPos slotOwnerPos, final int slotIndex) {
        this.slotOwnerPos = slotOwnerPos;
        this.slotIndex = slotIndex;
        setSlotTex(TextureProperties.of(GuiEFabricatorController.TEXTURES_INVENTORY, 1, 120, 18, 18));
    }

    @Override
    public void render(final WidgetGui widgetGui, final RenderSize renderSize, final RenderPos renderPos,
        final MousePos mousePos) {
        final ItemStack prevStack = stackInSlot;
        if (!preview.isEmpty()) {
            stackInSlot = preview;
        }
        try {
            super.render(widgetGui, renderSize, renderPos, mousePos);
        } finally {
            stackInSlot = prevStack;
        }
    }

    @Override
    public boolean onMouseClick(final MousePos mousePos, final RenderPos renderPos, final int mouseButton) {
        if (stackInSlot.isEmpty()) {
            return false;
        }
        ECOAEExtension.NET_CHANNEL.sendToServer(
            new PktEFabricatorPatternSearchGUIAction(
                PktEFabricatorPatternSearchGUIAction.Action.PICKUP_PATTERN,
                slotOwnerPos,
                slotIndex));
        return true;
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof final PatternSlot other)) {
            return false;
        }
        return slotOwnerPos.equals(other.slotOwnerPos) && slotIndex == other.slotIndex;
    }

    @Override
    public SlotItemVirtual setStackInSlot(final ItemStack stackInSlot) {
        World world = Minecraft.getMinecraft().world;
        AEItemKey key = AEItemKey.of(stackInSlot);
        if (world != decodedWorld || !Objects.equals(decodedKey, key)) {
            decodedWorld = world;
            decodedKey = key;
            details = key == null || world == null ? null : PatternDetailsHelper.decodePattern(key, world);
            preview = ItemStack.EMPTY;
            if (
                details != null && !details.getOutputs()
                    .isEmpty()
            ) {
                GenericStack output = details.getPrimaryOutput();
                preview = output.what() instanceof AEItemKey item
                    ? item.toStack((int) Math.min(output.amount(), Integer.MAX_VALUE))
                    : GenericStack.wrapInItemStack(output);
            }
        }

        return super.setStackInSlot(stackInSlot);
    }

    @Nullable
    public IPatternDetails getDetails() {
        return details;
    }

    @Override
    public int hashCode() {
        return Objects.hash(slotOwnerPos, slotIndex);
    }

}
