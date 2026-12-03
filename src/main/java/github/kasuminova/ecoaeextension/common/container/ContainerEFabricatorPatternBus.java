package github.kasuminova.ecoaeextension.common.container;

import net.minecraft.entity.player.EntityPlayer;

import ae2.api.inventories.InternalInventory;
import ae2.container.AEBaseContainer;
import ae2.container.SlotSemantics;
import ae2.container.slot.AppEngSlot;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorPatternBus;
import lombok.Getter;

public class ContainerEFabricatorPatternBus extends AEBaseContainer {

    public static final int ROWS = 6;
    public static final int COLS = 12;

    @Getter
    private final EFabricatorPatternBus owner;

    public ContainerEFabricatorPatternBus(final EFabricatorPatternBus owner, final EntityPlayer player) {
        super(player.inventory, owner);
        this.owner = owner;

        this.addPlayerInventorySlots(27, 150);

        InternalInventory patterns = owner.getPatterns();
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                this.addSlotToContainer(
                    new AppEngSlot(patterns, (row * COLS) + col, 8 + (col * 18), 28 + (row * 18)),
                    SlotSemantics.ENCODED_PATTERN);
            }
        }
    }

}
