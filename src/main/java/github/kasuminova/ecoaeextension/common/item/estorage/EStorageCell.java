package github.kasuminova.ecoaeextension.common.item.estorage;

import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import ae2.api.config.FuzzyMode;
import ae2.api.stacks.AEKeyType;
import ae2.api.storage.cells.IBasicCellItem;
import ae2.api.upgrades.IUpgradeInventory;
import ae2.api.upgrades.UpgradeInventories;
import ae2.items.AEBaseItem;
import ae2.items.contents.CellConfig;
import ae2.util.ConfigInventory;
import github.kasuminova.ecoaeextension.common.block.ecotech.estorage.prop.DriveStorageLevel;
import github.kasuminova.ecoaeextension.common.core.CreativeTabNovaEng;
import lombok.Getter;

public abstract class EStorageCell extends AEBaseItem implements IBasicCellItem {

    @Getter
    protected final DriveStorageLevel level;
    protected final int totalBytes;
    private final int bytesPerType;
    private final int totalTypes;

    /** Capacity is in bytes; the registered key type supplies the number of resource units per byte. */
    protected EStorageCell(ResourceLocation id, DriveStorageLevel level, int totalBytes, int bytesPerType,
        int totalTypes) {
        if (totalBytes <= 0 || bytesPerType < 0 || bytesPerType >= totalBytes || totalTypes <= 0) {
            throw new IllegalArgumentException("Invalid storage cell capacity for " + id);
        }
        setRegistryName(id);
        setTranslationKey(id.getNamespace() + '.' + id.getPath());
        this.level = level;
        this.totalBytes = totalBytes;
        this.bytesPerType = bytesPerType;
        this.totalTypes = totalTypes;
        this.setMaxStackSize(1);
        this.setCreativeTab(CreativeTabNovaEng.INSTANCE);
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected void addCheckedInformation(final ItemStack stack, final World world, final List<String> lines,
        final ITooltipFlag advancedTooltips) {
        super.addCheckedInformation(stack, world, lines, advancedTooltips);
        addCellInformationToTooltip(stack, lines);
        lines.add(I18n.format("novaeng.estorage_cell.insert.tip"));
        lines.add(I18n.format("novaeng.estorage_cell.extract.tip"));
        if (level == DriveStorageLevel.B) {
            lines.add(I18n.format("novaeng.estorage_cell.l6.tip"));
        }
        if (level == DriveStorageLevel.C) {
            lines.add(I18n.format("novaeng.estorage_cell.l9.tip"));
        }
    }

    @Override
    public double getIdleDrain() {
        return (double) totalBytes / 1024 / 1024;
    }

    @Override
    public int getBytes(@Nonnull final ItemStack cellItem) {
        return totalBytes;
    }

    @Override
    public boolean storableInStorageCell() {
        return false;
    }

    @Override
    public boolean isStorageCell(@Nonnull final ItemStack i) {
        return true;
    }

    @Override
    public boolean isEditable(final ItemStack is) {
        return true;
    }

    @Override
    public IUpgradeInventory getUpgrades(final ItemStack is) {
        return UpgradeInventories.forItem(is, 2);
    }

    @Override
    public ConfigInventory getConfigInventory(final ItemStack is) {
        return CellConfig.create(Set.of(getKeyType()), is);
    }

    @Override
    public abstract AEKeyType getKeyType();

    @Override
    public int getBytesPerType(@Nonnull ItemStack stack) {
        return bytesPerType;
    }

    @Override
    public int getTotalTypes(@Nonnull ItemStack stack) {
        return totalTypes;
    }

    @Override
    public FuzzyMode getFuzzyMode(final ItemStack is) {
        if (!is.hasTagCompound()) {
            return FuzzyMode.IGNORE_ALL;
        }
        final String fz = is.getTagCompound()
            .getString("FuzzyMode");
        try {
            return FuzzyMode.valueOf(fz);
        } catch (IllegalArgumentException ignored) {
            return FuzzyMode.IGNORE_ALL;
        }
    }

    @Override
    public void setFuzzyMode(final ItemStack is, final FuzzyMode fzMode) {
        if (fzMode == FuzzyMode.IGNORE_ALL && !is.hasTagCompound()) {
            return;
        }
        if (is.getTagCompound() == null) {
            is.setTagCompound(new NBTTagCompound());
        }
        is.getTagCompound()
            .setString("FuzzyMode", fzMode.name());
    }
}
