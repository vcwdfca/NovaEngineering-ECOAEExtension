package github.kasuminova.ecoaeextension.common.core;

import javax.annotation.Nonnull;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.BlockEStorageController;

public class CreativeTabNovaEng extends CreativeTabs {

    public static final CreativeTabNovaEng INSTANCE = new CreativeTabNovaEng();

    private CreativeTabNovaEng() {
        super("ecoaeextension");
    }

    @Nonnull
    @Override
    public ItemStack createIcon() {
        return new ItemStack(BlockEStorageController.L9);
    }

}
