package github.kasuminova.ecoaeextension.client.gui.widget.efabricator;

import java.util.Collections;

import net.minecraft.client.resources.I18n;

import github.kasuminova.ecoaeextension.client.gui.widget.efabricator.event.EFGUIDataUpdateEvent;
import github.kasuminova.ecoaeextension.common.crafttweaker.util.NovaEngUtils;
import github.kasuminova.ecoaeextension.common.handler.EFabricatorEventHandler;
import github.kasuminova.mmce.client.gui.widget.MultiLineLabel;
import github.kasuminova.mmce.client.gui.widget.container.Row;
import github.kasuminova.mmce.client.gui.widget.event.GuiEvent;
import it.unimi.dsi.fastutil.doubles.DoubleArrayFIFOQueue;

public class TotalCraftedLabel extends Row {

    private final MultiLineLabel label;
    private final DoubleArrayFIFOQueue history = new DoubleArrayFIFOQueue(10);
    private double rateSum;
    private boolean initialized;
    private long value = 0;

    public TotalCraftedLabel() {
        this.label = new MultiLineLabel(Collections.singletonList(I18n.format("gui.efabricator.total_crafted", 0)));
        this.label.setScale(.8f);
        this.label.setAutoWrap(false);
        this.addWidget(this.label);
    }

    @Override
    public boolean onGuiEvent(final GuiEvent event) {
        if (event instanceof EFGUIDataUpdateEvent efGUIEvent) {
            onValueUpdate(
                efGUIEvent.getEFGui()
                    .getData()
                    .totalCrafted());
        }
        return super.onGuiEvent(event);
    }

    public void onValueUpdate(final long newValue) {
        if (history.size() >= 10) {
            rateSum -= history.dequeueDouble();
        }

        double rate = initialized && newValue > value
            ? (double) (newValue - value) / EFabricatorEventHandler.UPDATE_INTERVAL
            : 0;
        history.enqueue(rate);
        rateSum += rate;
        if (rateSum > 0) {
            updateLabel(newValue, rateSum / history.size());
        } else {
            this.label.setContents(
                Collections
                    .singletonList(I18n.format("gui.efabricator.total_crafted", NovaEngUtils.formatDecimal(newValue))));
        }
        initialized = true;
        value = newValue;
    }

    private void updateLabel(final long newValue, final double avgCraftPerTick) {
        this.label.setContents(
            Collections.singletonList(
                I18n.format(
                    "gui.efabricator.total_crafted.update",
                    NovaEngUtils.formatDecimal(newValue),
                    avgCraftPerTick <= 0.1 ? "<0.1" : NovaEngUtils.formatDouble(avgCraftPerTick, 1))));
    }

}
