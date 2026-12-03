package github.kasuminova.ecoaeextension.common.container.data;

import java.util.List;

import net.minecraft.network.PacketBuffer;

import ae2.api.stacks.GenericStack;
import github.kasuminova.ecoaeextension.common.block.ecotech.ecalculator.prop.Levels;
import github.kasuminova.ecoaeextension.common.ecalculator.CalculatorCraftingCpu;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorController;
import github.kasuminova.ecoaeextension.common.tile.ecotech.ecalculator.ECalculatorThreadCore;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

public record ECalculatorData(long totalStorage, long usedExtraStorage, int accelerators,
    List<ThreadCoreData> threadCores, List<ECPUData> ecpuList, int cpuUsagePerSecond) {

    public static ECalculatorData from(ECalculatorController controller) {
        List<ECalculatorThreadCore> cores = controller.getThreadCores();
        ObjectArrayList<ThreadCoreData> coreData = new ObjectArrayList<>(cores.size());
        ObjectArrayList<ECPUData> jobs = new ObjectArrayList<>();
        long extraBytes = 0;
        int usage = 0;
        for (ECalculatorThreadCore core : cores) {
            int hyperThreads = 0;
            for (CalculatorCraftingCpu cpu : core.getCpus()) {
                long extra = cpu.getExtraStorage();
                if (extra > 0) {
                    hyperThreads++;
                    extraBytes += extra;
                }
                var status = cpu.getJobStatus();
                if (status != null) {
                    int time = cpu.timeRecorder()
                        .usedTimeAvg();
                    usage += time;
                    jobs.add(
                        new ECPUData(
                            status.crafting(),
                            cpu.getAvailableStorage(),
                            extra,
                            cpu.dispatchRecorder()
                                .usedTimeAvg(),
                            time));
                }
            }
            coreData.add(
                new ThreadCoreData(
                    core.getControllerLevel(),
                    core.getCpus()
                        .size() - hyperThreads,
                    hyperThreads,
                    core.getMaxThreads(),
                    core.getMaxHyperThreads()));
        }
        return new ECalculatorData(
            controller.getTotalBytes(),
            extraBytes,
            controller.getSharedParallelism(),
            coreData,
            jobs,
            usage);
    }

    public void write(ByteBuf data) {
        PacketBuffer buf = new PacketBuffer(data);
        buf.writeLong(totalStorage);
        buf.writeLong(usedExtraStorage);
        buf.writeInt(accelerators);
        buf.writeVarInt(threadCores.size());
        for (ThreadCoreData core : threadCores) {
            buf.writeEnumValue(core.type);
            buf.writeVarInt(core.threads);
            buf.writeVarInt(core.hyperThreads);
            buf.writeVarInt(core.maxThreads);
            buf.writeVarInt(core.maxHyperThreads);
        }
        buf.writeVarInt(ecpuList.size());
        for (ECPUData cpu : ecpuList) {
            GenericStack.writeBuffer(cpu.crafting, buf);
            buf.writeLong(cpu.usedMemory);
            buf.writeLong(cpu.usedExtraMemory);
            buf.writeInt(cpu.parallelismPreSecond);
            buf.writeInt(cpu.cpuUsagePerSecond);
        }
        buf.writeInt(cpuUsagePerSecond);
    }

    public static ECalculatorData read(ByteBuf data) {
        PacketBuffer buf = new PacketBuffer(data);
        long totalStorage = buf.readLong();
        long usedExtraStorage = buf.readLong();
        int accelerators = buf.readInt();
        int coreCount = buf.readVarInt();
        ObjectArrayList<ThreadCoreData> cores = new ObjectArrayList<>();
        for (int i = 0; i < coreCount; i++) {
            cores.add(
                new ThreadCoreData(
                    buf.readEnumValue(Levels.class),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt()));
        }
        int cpuCount = buf.readVarInt();
        ObjectArrayList<ECPUData> jobs = new ObjectArrayList<>();
        for (int i = 0; i < cpuCount; i++) {
            jobs.add(
                new ECPUData(
                    GenericStack.readBuffer(buf),
                    buf.readLong(),
                    buf.readLong(),
                    buf.readInt(),
                    buf.readInt()));
        }
        return new ECalculatorData(totalStorage, usedExtraStorage, accelerators, cores, jobs, buf.readInt());
    }

    public record ECPUData(GenericStack crafting, long usedMemory, long usedExtraMemory, int parallelismPreSecond,
        int cpuUsagePerSecond) {}

    public record ThreadCoreData(Levels type, int threads, int hyperThreads, int maxThreads, int maxHyperThreads) {}
}
