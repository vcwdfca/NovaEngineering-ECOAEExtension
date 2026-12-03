package github.kasuminova.ecoaeextension.common.util;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import github.kasuminova.ecoaeextension.common.tile.ecotech.EPart;
import github.kasuminova.ecoaeextension.common.tile.ecotech.EPartController;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

@SuppressWarnings("unchecked")
public class EPartMap<P extends EPart<?>> {

    protected final Map<Class<?>, List<P>> parts = new Reference2ObjectOpenHashMap<>();
    private final ObjectArrayList<P> members = new ObjectArrayList<>();

    public P addPart(final P part) {
        members.add(part);
        for (Class<?> type = part.getClass(); EPart.class.isAssignableFrom(type); type = type.getSuperclass()) {
            parts.computeIfAbsent(type, k -> new ObjectArrayList<>())
                .add(part);
        }
        return part;
    }

    public <R extends P> List<R> getParts(final Class<R> partClass) {
        return (List<R>) parts.getOrDefault(partClass, Collections.emptyList());
    }

    public void forEachPart(final Consumer<P> consumer) {
        members.forEach(consumer);
    }

    public void assemble(final EPartController<P> controller) {
        forEachPart(part -> {
            part.setController(controller);
            part.onAssembled();
        });
    }

    public void disassemble() {
        forEachPart(part -> {
            part.onDisassembled();
            part.setController(null);
        });
        parts.clear();
        members.clear();
    }

    public void clear() {
        forEachPart(part -> part.setController(null));
        parts.clear();
        members.clear();
    }

}
