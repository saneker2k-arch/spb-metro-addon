package ru.spbmetro.addon.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.Hand;
import net.minecraft.block.Block;
import net.minecraft.util.registry.Registry;
import io.netty.buffer.Unpooled;
import ru.spbmetro.addon.SpBMetroAddon;

public class SpBMetroAddonClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient) return ActionResult.PASS;
            Block block = world.getBlockState(hit.getBlockPos()).getBlock();
            if (block == SpBMetroAddon.TICKET_MACHINE || block == SpBMetroAddon.TOP_UP_TERMINAL) {
                MinecraftClient.getInstance().setScreen(new TicketMachineScreen(hit.getBlockPos()));
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        });
    }

    private static class TicketMachineScreen extends Screen {
        private final BlockPos machinePos;
        protected TicketMachineScreen(BlockPos pos) {
            super(Text.literal("Билетный автомат — Петербургский метрополитен"));
            this.machinePos = pos;
        }
        @Override protected void init() {
            int center = width / 2;
            int top = height / 2 - 70;
            addDrawableChild(ButtonWidget.builder(Text.literal("1 изумруд — 10 поездок"), b -> buy(1))
                    .dimensions(center - 105, top + 8, 210, 24).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("5 изумрудов — 50 поездок"), b -> buy(5))
                    .dimensions(center - 105, top + 38, 210, 24).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("10 изумрудов — 100 поездок"), b -> buy(10))
                    .dimensions(center - 105, top + 68, 210, 24).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close())
                    .dimensions(center - 50, top + 105, 100, 20).build());
        }
        private void buy(int emeralds) {
            PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
            buf.writeVarInt(emeralds);
            buf.writeBlockPos(machinePos);
            ClientPlayNetworking.send(SpBMetroAddon.BUY_TICKETS, buf);
            close();
        }
        @Override public void render(net.minecraft.client.util.math.MatrixStack matrices, int mouseX, int mouseY, float delta) {
            renderBackground(matrices);
            drawCenteredText(matrices, textRenderer, "ПЕТЕРБУРГСКИЙ МЕТРОПОЛИТЕН", width / 2, height / 2 - 92, 0xFFFFFF);
            drawCenteredText(matrices, textRenderer, "ПОПОЛНЕНИЕ ПРОЕЗДНОГО", width / 2, height / 2 - 78, 0xB8DFFF);
            drawCenteredText(matrices, textRenderer, "Выберите сумму оплаты изумрудами:", width / 2, height / 2 - 50, 0xFFFFFF);
            super.render(matrices, mouseX, mouseY, delta);
        }
        @Override public boolean shouldPause() { return false; }
    }
}
