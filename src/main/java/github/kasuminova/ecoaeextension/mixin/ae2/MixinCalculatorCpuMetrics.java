package github.kasuminova.ecoaeextension.mixin.ae2;

import ae2.api.networking.energy.IEnergyService;
import ae2.crafting.execution.CraftingCpuLogic;
import ae2.me.cluster.implementations.CraftingCPUCluster;
import ae2.me.service.CraftingService;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftingCpuLogic.class, remap = false)
public abstract class MixinCalculatorCpuMetrics {

    @Shadow
    @Final
    CraftingCPUCluster cluster;

    @WrapMethod(method = "tickCraftingLogic")
    private void ecoaeextension$recordTick(IEnergyService eg, CraftingService cc, Operation<Void> original) {
        if (!(cluster instanceof CalculatorCraftingCpu cpu) || cpu.getThreadCore() == null) {
            original.call(eg, cc);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(eg, cc);
        } finally {
            cpu.timeRecorder().addUsedTime((int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - start) / 1_000));
        }
    }

    @Inject(method = "executeCrafting", at = @At("RETURN"))
    private void ecoaeextension$recordDispatch(int maxPatterns, CraftingService craftingService, IEnergyService energyService, World level,
                                               CallbackInfoReturnable<Integer> result) {
        if (cluster instanceof CalculatorCraftingCpu cpu && cpu.getThreadCore() != null) {
            cpu.dispatchRecorder().addUsedTime(result.getReturnValueI());
        }
    }
}
