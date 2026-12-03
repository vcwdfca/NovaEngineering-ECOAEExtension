package github.kasuminova.ecoaeextension.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import ae2.client.gui.me.patternencode.GuiPatternEncodingTerm;
import ae2.parts.encoding.EncodingMode;
import github.kasuminova.ecoaeextension.ECOAEExtension;
import github.kasuminova.ecoaeextension.common.network.PktPatternTermUploadPattern;

@Mod.EventBusSubscriber(value = Side.CLIENT, modid = ECOAEExtension.MOD_ID)
public final class EFabricatorTerminalButton extends GuiButton {

    private final GuiPatternEncodingTerm terminal;

    private EFabricatorTerminalButton(GuiPatternEncodingTerm terminal, String label, int width) {
        super(
            -1,
            terminal.getGuiLeft() + terminal.getXSize() - width,
            Math.max(0, terminal.getGuiTop() - 20),
            width,
            20,
            label);
        this.terminal = terminal;
        this.visible = isCrafting();
    }

    private boolean isCrafting() {
        return terminal.getContainer()
            .getMode() == EncodingMode.CRAFTING;
    }

    @Override
    public void drawButton(Minecraft minecraft, int mouseX, int mouseY, float partialTicks) {
        visible = isCrafting();
        super.drawButton(minecraft, mouseX, mouseY, partialTicks);
    }

    @SubscribeEvent
    public static void onGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.getGui() instanceof GuiPatternEncodingTerm terminal) {
            String label = I18n.format("gui.efabricator.button.upload_pattern");
            int width = Math.min(terminal.getXSize(), Minecraft.getMinecraft().fontRenderer.getStringWidth(label) + 16);
            event.getButtonList()
                .add(new EFabricatorTerminalButton(terminal, label, width));
        }
    }

    @SubscribeEvent
    public static void onClick(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.getButton() instanceof EFabricatorTerminalButton button) {
            if (button.isCrafting()) {
                ECOAEExtension.NET_CHANNEL.sendToServer(new PktPatternTermUploadPattern());
            }
            event.setCanceled(true);
        }
    }
}
