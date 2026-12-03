package github.kasuminova.ecoaeextension.common;

import java.io.File;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import ae2.api.upgrades.Upgrades;
import ae2.core.definitions.AEItems;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.container.*;
import github.kasuminova.ecoaeextension.common.data.ModDataHolder;
import github.kasuminova.ecoaeextension.common.handler.ECalculatorEventHandler;
import github.kasuminova.ecoaeextension.common.handler.EFabricatorEventHandler;
import github.kasuminova.ecoaeextension.common.handler.EStorageEventHandler;
import github.kasuminova.ecoaeextension.common.integration.theoneprobe.IntegrationTOP;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;
import github.kasuminova.ecoaeextension.common.registry.RegistryBlocks;
import github.kasuminova.ecoaeextension.common.registry.RegistryItems;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorPatternBus;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageController;
import github.kasuminova.ecoaeextension.common.util.MachineCoolants;
import hellfirepvp.modularmachinery.common.base.Mods;

@SuppressWarnings("MethodMayBeStatic")
public class CommonProxy implements IGuiHandler {

    public static final ModDataHolder dataHolder = new ModDataHolder();

    public CommonProxy() {
        MinecraftForge.EVENT_BUS.register(new RegistryBlocks());
        MinecraftForge.EVENT_BUS.register(new RegistryItems());
    }

    public void construction() {

    }

    public static void loadModData(File configDir) {
        dataHolder.setup(configDir);
        if (dataHolder.requiresDefaultMachinery()) {
            dataHolder.copyDefaultMachinery();
        }
    }

    public void preInit() {
        NetworkRegistry.INSTANCE.registerGuiHandler(ECOAEExtension.MOD_ID, this);

        MinecraftForge.EVENT_BUS.register(EStorageEventHandler.INSTANCE);
        MinecraftForge.EVENT_BUS.register(EFabricatorEventHandler.INSTANCE);
        MinecraftForge.EVENT_BUS.register(ECalculatorEventHandler.INSTANCE);
    }

    public void init() {
        for (Item item : Item.REGISTRY) {
            if (item instanceof EStorageCell) {
                Upgrades.add(AEItems.FUZZY_CARD.item(), item, 1);
                Upgrades.add(AEItems.INVERTER_CARD.item(), item, 1);
                Upgrades.add(AEItems.STICKY_CARD.item(), item, 1);
            }
        }
        if (Mods.TOP.isPresent()) {
            IntegrationTOP.registerProvider();
        }
    }

    public void postInit() {
        MachineCoolants.INSTANCE.init();
    }

    public void loadComplete() {

    }

    @Nullable
    @Override
    public Object getServerGuiElement(final int ID, final EntityPlayer player, final World world, final int x,
        final int y, final int z) {
        if (ID < 0 || ID >= GuiType.values().length) {
            return null;
        }
        BlockPos pos = new BlockPos(x, y, z);
        if (
            !world.isBlockLoaded(pos) || !world.isBlockModifiable(player, pos) || player.getDistanceSqToCenter(pos) > 64
        ) {
            return null;
        }
        GuiType type = GuiType.values()[ID];
        Class<? extends TileEntity> required = type.requiredTileEntity;
        TileEntity present = null;
        if (required != null) {
            TileEntity te = world.getTileEntity(pos);
            if (te != null && required.isAssignableFrom(te.getClass())) {
                present = te;
            } else {
                return null;
            }
        }

        return switch (type) {
            case ESTORAGE_CONTROLLER -> new ContainerEStorageController((EStorageController) present, player);
            case EFABRICATOR_CONTROLLER -> new ContainerEFabricatorController((EFabricatorController) present, player);
            case EFABRICATOR_PATTERN_SEARCH -> new ContainerEFabricatorPatternSearch(
                (EFabricatorController) present,
                player);
            case EFABRICATOR_PATTERN_BUS -> new ContainerEFabricatorPatternBus((EFabricatorPatternBus) present, player);
            case ECALCULATOR_CONTROLLER -> new ContainerECalculatorController((ECalculatorController) present, player);
        };
    }

    @Nullable
    @Override
    public Object getClientGuiElement(final int ID, final EntityPlayer player, final World world, final int x,
        final int y, final int z) {
        return null;
    }

    public enum GuiType {

        ESTORAGE_CONTROLLER(EStorageController.class),
        EFABRICATOR_CONTROLLER(EFabricatorController.class),
        EFABRICATOR_PATTERN_SEARCH(EFabricatorController.class),
        EFABRICATOR_PATTERN_BUS(EFabricatorPatternBus.class),
        ECALCULATOR_CONTROLLER(ECalculatorController.class),;

        public final Class<? extends TileEntity> requiredTileEntity;

        GuiType(@Nullable Class<? extends TileEntity> requiredTileEntity) {
            this.requiredTileEntity = requiredTileEntity;
        }
    }
}
