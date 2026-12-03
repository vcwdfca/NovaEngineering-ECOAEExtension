package github.kasuminova.ecoaeextension.smoke;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;

import org.apache.logging.log4j.LogManager;

import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.api.storage.StorageCells;
import ae2.api.storage.cells.StorageCell;
import ae2.api.storage.cells.StorageCellStatistics;
import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import github.kasuminova.ecoaeextension.common.item.ecalculator.ECalculatorCell;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCell;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCellFluid;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCellGas;
import github.kasuminova.ecoaeextension.common.item.estorage.EStorageCellItem;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorCellDrive;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorThreadCore;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorWorker.CraftWork;
import github.kasuminova.ecoaeextension.common.tile.ecotech.efabricator.EFabricatorWorker.CraftingQueue;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageCellDrive;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.EStorageEnergyCell;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.bus.EStorageBus;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.bus.EStorageInputBus;
import github.kasuminova.ecoaeextension.common.tile.ecotech.estorage.bus.EStorageOutputBus;
import me.ramidzkh.mekae2.ae2.AEGasKey;
import mekanism.api.gas.GasRegistry;

@Mod(
    modid = "ecoaeextension_migration_smoke",
    name = "ECOAE Migration Smoke Test",
    version = "1",
    dependencies = "required-after:ecoaeextension;required-after:ae2",
    clientSideOnly = true)
public final class MigrationSmoke {

    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent ignored) throws IOException {
        var sticks = AEItemKey.of(Items.STICK);
        var water = AEFluidKey.of(FluidRegistry.WATER);
        var gas = GasRegistry.getRegisteredGasses()
            .getFirst();
        var gasKey = AEGasKey.of(gas);
        checkCapacity(EStorageCellItem.LEVEL_A, sticks, water);
        checkCapacity(EStorageCellFluid.LEVEL_A, water, sticks);
        checkCapacity(EStorageCellGas.LEVEL_A, gasKey, water);
        checkNativeRoundTrip(EStorageCellItem.LEVEL_C, sticks);
        checkNativeRoundTrip(EStorageCellFluid.LEVEL_C, water);
        checkNativeRoundTrip(EStorageCellGas.LEVEL_C, gasKey);
        checkDrives(water);
        ExtraResourceSmoke.check();
        checkQueue(sticks, water);
        checkPowerAndParts();
        checkCalculator(sticks);
        Minecraft client = Minecraft.getMinecraft();
        Files.writeString(
            client.gameDir.toPath()
                .resolve("migration-smoke.ok"),
            "native and extension cells, drives, fabricator batches, energy and CPU state passed\n");
        LogManager.getLogger("ECOAE-MigrationSmoke")
            .info(
                "ECOAE_MIGRATION_SMOKE_PASS native and extension cells, drives, fabricator batches, energy and CPU state");
        client.shutdown();
    }

    private static void checkCapacity(EStorageCell item, AEKey key, AEKey wrongKey) {
        ItemStack stack = new ItemStack(item);
        StorageCell cell = inventory(stack);
        require(cell instanceof StorageCellStatistics, "Missing native cell statistics");
        StorageCellStatistics stats = (StorageCellStatistics) cell;
        require(stats.getTotalTypes() == item.getTotalTypes(stack), "Unexpected native type limit");
        long expected = (long) (item.getBytes(stack) - item.getBytesPerType(stack)) * key.getType()
            .getAmountPerByte();
        var source = IActionSource.empty();
        require(cell.insert(wrongKey, 1, Actionable.MODULATE, source) == 0, "Wrong key type was accepted");
        require(
            cell.insert(key, Long.MAX_VALUE, Actionable.SIMULATE, source) == expected,
            "Incorrect resource density");
        require(
            cell.getAvailableStacks()
                .isEmpty(),
            "Simulated insert mutated the inventory");
        item.setCellRestriction(stack, expected - 1, 1);
        require(
            item.getCellRestrictionOrNull(stack)
                .amount() == expected - 1,
            "Native restriction rejected capacity");
        require(
            inventory(stack).insert(key, Long.MAX_VALUE, Actionable.SIMULATE, source) == expected - 1,
            "The restricted cell did not enforce the configured amount");
    }

    private static void checkNativeRoundTrip(EStorageCell item, AEKey key) {
        ItemStack stack = new ItemStack(item);
        long amount = Math.min(
            (long) Integer.MAX_VALUE + 31,
            (long) (item.getBytes(stack) - item.getBytesPerType(stack)) * key.getAmountPerByte());
        StorageCell cell = inventory(stack);
        var source = IActionSource.empty();
        require(cell.insert(key, amount, Actionable.MODULATE, source) == amount, "Native insert failed");
        require(
            cell.getAvailableStacks()
                .get(key) == amount,
            "Incorrect stored amount");
        require(cell.extract(key, 7, Actionable.MODULATE, source) == 7, "Native extract failed");
        cell.persist();
        ItemStack saved = new ItemStack(stack.writeToNBT(new NBTTagCompound()));
        require(
            inventory(saved).getAvailableStacks()
                .get(key) == amount - 7,
            "Post-save amount is incorrect");
    }

    private static void checkDrives(AEFluidKey water) {
        var drive = new EStorageCellDrive();
        drive.getDriveInv()
            .setItemDirect(0, new ItemStack(EStorageCellFluid.LEVEL_C));
        long amount = (long) Integer.MAX_VALUE + 1;
        require(
            drive.getStorageCell()
                .insert(water, amount, Actionable.MODULATE, IActionSource.empty()) == amount,
            "Drive did not accept the full amount");
        var tag = new NBTTagCompound();
        drive.writeCustomNBT(tag);
        var restored = new EStorageCellDrive();
        restored.readCustomNBT(tag);
        require(
            restored.getStorageCell()
                .getAvailableStacks()
                .get(water) == amount,
            "Drive lost mounted cell contents");
        restored.readCustomNBT(new NBTTagCompound());
        require(
            restored.getStorageCell() == null && restored.getDriveInv()
                .isEmpty(),
            "Drive kept stale contents");

        var calculator = new ECalculatorCellDrive();
        calculator.getDriveInv()
            .setItemDirect(0, new ItemStack(ECalculatorCell.L9));
        tag = new NBTTagCompound();
        calculator.writeCustomNBT(tag);
        var copy = new ECalculatorCellDrive();
        copy.readCustomNBT(tag);
        require(
            copy.getDriveInv()
                .getStackInSlot(0)
                .getItem() == ECalculatorCell.L9,
            "Lost calculator memory cell");
        copy.readCustomNBT(new NBTTagCompound());
        require(
            copy.getDriveInv()
                .isEmpty(),
            "Calculator kept a stale memory cell");
    }

    private static void checkQueue(AEItemKey item, AEFluidKey fluid) {
        var products = List.of(new GenericStack(item, 4), new GenericStack(fluid, 2_000_000_000L));
        var queue = new CraftingQueue();
        queue.add(new CraftWork(products, 9));
        queue.add(new CraftWork(List.of(new GenericStack(item, 1)), 1));
        var first = queue.poll(2);
        require(
            first.size() == 2 && first.getOutput()
                .getCount() == 8
                && first.products()
                    .equals(products),
            "Bad split");
        var tag = new NBTTagCompound();
        queue.writeToNBT(tag);
        queue.readFromNBT(tag);
        require(queue.size() == 8 && queue.poll(0) == null, "Incorrect restored queue depth");
        var rest = queue.poll(99);
        require(
            rest.size() == 7 && rest.products()
                .equals(products)
                && rest.getOutput()
                    .getCount() == 28,
            "Batch lost products or remainders on reload");
        require(
            queue.poll(1)
                .getOutput()
                .getCount() == 1 && queue.isEmpty(),
            "Incorrect FIFO order");
        queue.writeToNBT(tag);
        queue.readFromNBT(tag);
        require(queue.size() == 0, "Empty queue retained work");
    }

    private static void checkPowerAndParts() {
        class Controller extends EStorageController {

            void battery(double stored) {
                var cell = new EStorageEnergyCell(10);
                cell.setEnergyStored(stored);
                onAddPart(cell);
            }
        }
        var storage = new Controller();
        storage.battery(0);
        storage.battery(10);
        storage.battery(0);
        require(storage.getEnergyStored() == 10 && storage.getMaxEnergyStore() == 30, "Incomplete battery total");
        require(
            storage.extractPower(12, Actionable.SIMULATE) == 10 && storage.getEnergyStored() == 10,
            "Bad simulated drain");
        require(
            storage.extractPower(12, Actionable.MODULATE) == 10 && storage.getEnergyStored() == 0,
            "Bad actual drain");
        require(
            storage.injectPower(35, Actionable.SIMULATE) == 5 && storage.getEnergyStored() == 0,
            "Bad simulated charge");
        require(
            storage.injectPower(35, Actionable.MODULATE) == 5 && storage.getEnergyStored() == 30,
            "Bad actual charge");
        var parts = storage.getParts();
        parts.addPart(new EStorageInputBus());
        parts.addPart(new EStorageOutputBus());
        require(
            parts.getParts(EStorageBus.class)
                .size() == 2,
            "Storage bus subclasses were not indexed");
        int[] visited = { 0 };
        parts.forEachPart(part -> visited[0]++);
        require(visited[0] == 2, "A physical part received multiple lifecycle callbacks");
    }

    private static void checkCalculator(AEItemKey item) {
        var core = new ECalculatorThreadCore(1, 0);
        var cpu = new CalculatorCraftingCpu(core.getPos());
        cpu.setCapacity(512, 12);
        require(core.addCPU(cpu, false), "Calculator thread did not accept a native CPU");
        cpu.craftingLogic.getInventory()
            .insert(item, 123, Actionable.MODULATE);
        var tag = new NBTTagCompound();
        core.writeCPUNBT(tag);
        var restored = new ECalculatorThreadCore(1, 0);
        restored.readCPUNBT(tag);
        var loaded = restored.getCpus()
            .getFirst();
        require(
            loaded.getAvailableStorage() == 512 && loaded.getExtraStorage() == 12
                && loaded.craftingLogic.getInventory().list.get(item) == 123,
            "Lost native CPU inventory or allocation");
        restored.recycleCompletedCpus();
        require(restored.hasStoredCpuData(), "Recycled a CPU before returning its inventory");
    }

    private static StorageCell inventory(ItemStack stack) {
        StorageCell cell = StorageCells.getCellInventory(stack, null);
        require(cell != null, "AE2S did not recognize " + stack);
        return cell;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("ECOAE migration smoke: " + message);
        }
    }
}
