package com.example.ysmbody.client;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.data.PlayerBodyAttachment;
import com.example.ysmbody.logic.YsmBridge;
import com.example.ysmbody.network.PurchaseBodyPayload;
import com.example.ysmbody.network.RequestShopStatePayload;
import com.example.ysmbody.network.RestoreEquippedBodyPayload;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;

@EventBusSubscriber(modid = YsmBodyMod.MODID, value = Dist.CLIENT)
public class ClientEvents {
    private static final ResourceLocation SLIME_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/slime/slime.png");
    private static SlimeModel<Slime> slimeOuterModel;
    private static SlimeModel<Slime> slimeInnerModel;

    private static Button ysmShopActionButton;
    private static Button invBodyButton;
    private static Button invShopButton;

    private static String selectedModelId = "";
    private static String selectedTextureId = "-";
    private static String selectedDisplayName = "";

    public static final KeyMapping KEY_BODY_MENU = new KeyMapping(
            "key.ysmbody.open_body_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "key.categories.ysmbody"
    );

    @EventBusSubscriber(modid = YsmBodyMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(YsmBodyMod.BODY_ENTITY.get(), BodyEntityRenderer::new);
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY_BODY_MENU);
        }
    }

    private static boolean isYsmScreen(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return name.equals("com.elfmcys.yesstevemodel.O0o0Oo0Oo0Ooo0oO000o0OOO")
                || name.equals("com.elfmcys.yesstevemodel.OoO0O0O00OO00oooO0OOOoOO")
                || (name.startsWith("com.elfmcys.yesstevemodel.") && !name.contains("ysmbody"));
    }

    private static void openNativeYsmScreen() {
        try {
            Class<?> cls = Class.forName("com.elfmcys.yesstevemodel.O0o0Oo0Oo0Ooo0oO000o0OOO");
            Screen ysmScreen = (Screen) cls.getDeclaredConstructor().newInstance();
            Minecraft.getInstance().setScreen(ysmScreen);
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        while (KEY_BODY_MENU.consumeClick()) {
            Minecraft.getInstance().setScreen(new BodyStatusScreen());
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && isYsmScreen(mc.screen)) {
            YsmBridge.SelectedModelInfo subInfo = YsmBridge.extractFromPreviewSubScreen(mc.screen);
            if (subInfo != null) {
                selectedModelId = subInfo.modelId();
                selectedTextureId = subInfo.textureId();
                if (selectedDisplayName.isEmpty() || selectedDisplayName.equals(selectedModelId)) {
                    selectedDisplayName = formatModelName(subInfo.modelId());
                }
            }
            updateYsmOverlayButton();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.player.getData(YsmBodyMod.PLAYER_BODY).hasBody()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.player.getData(YsmBodyMod.PLAYER_BODY).hasBody()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (!att.hasBody()) {
            event.setCanceled(true);
            Minecraft mc = Minecraft.getInstance();
            if (slimeOuterModel == null) {
                slimeOuterModel = new SlimeModel<>(mc.getEntityModels().bakeLayer(ModelLayers.SLIME_OUTER));
                slimeInnerModel = new SlimeModel<>(mc.getEntityModels().bakeLayer(ModelLayers.SLIME));
            }

            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            float yaw = player.yBodyRot;
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            poseStack.scale(-0.45F, -0.45F, 0.45F);
            poseStack.translate(0.0, -1.501, 0.0);

            VertexConsumer innerVc = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(SLIME_TEXTURE));
            slimeInnerModel.renderToBuffer(poseStack, innerVc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);

            VertexConsumer outerVc = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(SLIME_TEXTURE));
            slimeOuterModel.renderToBuffer(poseStack, outerVc, event.getPackedLight(), OverlayTexture.NO_OVERLAY);

            poseStack.popPose();
        }
    }

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getEntity() instanceof ArmorStand stand) {
            ItemStack bodyStack = ClientPacketHandler.armorStandBodies.get(stand.getId());
            if (bodyStack != null && !bodyStack.isEmpty()) {
                BodyContents contents = bodyStack.get(YsmBodyMod.BODY_CONTENTS.get());
                if (contents != null) {
                    event.setCanceled(true);
                    YsmDummyRenderer.renderYsmModel(
                            contents,
                            stand.getYRot(),
                            event.getPartialTick(),
                            event.getPoseStack(),
                            event.getMultiBufferSource(),
                            event.getPackedLight()
                    );
                }
            }
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        invBodyButton = null;
        invShopButton = null;
        ysmShopActionButton = null;

        if (screen instanceof InventoryScreen invScreen) {
            int left = invScreen.getGuiLeft();
            int top = invScreen.getGuiTop();
            invBodyButton = Button.builder(Component.literal("躯壳"), b ->
                    Minecraft.getInstance().setScreen(new BodyStatusScreen())
            ).bounds(left + 76, top + 61, 28, 16).build();

            invShopButton = Button.builder(Component.literal("商店"), b ->
                    openNativeYsmScreen()
            ).bounds(left + 106, top + 61, 28, 16).build();

            event.addListener(invBodyButton);
            event.addListener(invShopButton);
        } else if (isYsmScreen(screen)) {
            PacketDistributor.sendToServer(new RequestShopStatePayload());

            if (selectedModelId.isEmpty()) {
                for (GuiEventListener child : screen.children()) {
                    YsmBridge.SelectedModelInfo info = YsmBridge.extractFromModelCardWidget(child);
                    if (info != null) {
                        selectedModelId = info.modelId();
                        selectedTextureId = info.textureId();
                        selectedDisplayName = info.displayName();
                        break;
                    }
                }
            }

            int btnW = 152;
            int btnX = screen.width - btnW - 8;
            int btnY = 6;
            ysmShopActionButton = Button.builder(Component.literal("§b§l★ 免费领取此身体"), b -> {
                if (!selectedModelId.isEmpty() && !ClientPacketHandler.clientPurchasedOwners.containsKey(selectedModelId)) {
                    String nameToUse = selectedDisplayName.isEmpty() ? formatModelName(selectedModelId) : selectedDisplayName;
                    PacketDistributor.sendToServer(new PurchaseBodyPayload(selectedModelId, selectedTextureId, nameToUse));
                }
            }).bounds(btnX, btnY, btnW, 20).build();
            event.addListener(ysmShopActionButton);
            updateYsmOverlayButton();
        }
    }

    @SubscribeEvent
    public static void onScreenClose(ScreenEvent.Closing event) {
        if (isYsmScreen(event.getScreen())) {
            ysmShopActionButton = null;
            PacketDistributor.sendToServer(new RestoreEquippedBodyPayload());
        }
    }

    private static String formatModelName(String rawId) {
        if (rawId == null || rawId.isEmpty()) return "未选择模型";
        int idx = rawId.lastIndexOf('/');
        if (idx < 0) idx = rawId.lastIndexOf(':');
        return idx >= 0 ? rawId.substring(idx + 1) : rawId;
    }

    private static void updateYsmOverlayButton() {
        if (ysmShopActionButton == null) return;
        if (selectedModelId == null || selectedModelId.isEmpty()) {
            ysmShopActionButton.setMessage(Component.literal("§7请点击左侧模型卡片"));
            ysmShopActionButton.active = false;
            return;
        }
        String owner = ClientPacketHandler.clientPurchasedOwners.get(selectedModelId);
        if (owner != null && !owner.isEmpty()) {
            ysmShopActionButton.setMessage(Component.literal("§c" + owner + " 已购买此身体"));
            ysmShopActionButton.active = false;
        } else if (ClientPacketHandler.clientHasFreeQuota) {
            ysmShopActionButton.setMessage(Component.literal("§b§l★ 免费领取此身体 (首具免费)"));
            ysmShopActionButton.active = true;
        } else {
            ysmShopActionButton.setMessage(Component.literal("§a§l购买此身体 (" + ClientPacketHandler.clientCurrentPrice + " 绿宝石)"));
            ysmShopActionButton.active = true;
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiGraphics graphics = event.getGuiGraphics();

        if (isYsmScreen(screen)) {
            int barW = 240;
            int barX = screen.width - barW - 166;
            if (barX < 4) barX = 4;
            graphics.fill(barX, 6, barX + barW, 26, 0xDD121622);
            graphics.renderOutline(barX, 6, barW, 20, 0xFF55AAFF);

            String modelLabel = selectedDisplayName.isEmpty() ? formatModelName(selectedModelId) : selectedDisplayName;
            String priceText = ClientPacketHandler.clientHasFreeQuota
                    ? "§b首具免费"
                    : ("§a" + ClientPacketHandler.clientCurrentPrice + "绿宝石");
            graphics.drawString(mc.font, "§f选中: §e" + modelLabel + " §7| " + priceText, barX + 6, 12, 0xFFFFFF);

            if (ysmShopActionButton != null) {
                ysmShopActionButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
        } else if (screen instanceof InventoryScreen invScreen) {
            if (invBodyButton != null) {
                invBodyButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
            if (invShopButton != null) {
                invShopButton.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }

            PlayerBodyAttachment att = mc.player.getData(YsmBodyMod.PLAYER_BODY);
            if (!att.hasBody()) {
                int left = invScreen.getGuiLeft();
                int top = invScreen.getGuiTop();

                for (Slot slot : invScreen.getMenu().slots) {
                    if (slot.container == mc.player.getInventory()) {
                        int slotIdx = slot.getContainerSlot();
                        if (slotIdx >= 9) {
                            int sx = left + slot.x;
                            int sy = top + slot.y;
                            graphics.fill(sx, sy, sx + 16, sy + 16, 0xCC3A1010);
                            graphics.drawCenteredString(mc.font, "§c×", sx + 8, sy + 4, 0xFF5555);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen screen = event.getScreen();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (isYsmScreen(screen)) {
            Optional<GuiEventListener> clickedChild = screen.getChildAt(event.getMouseX(), event.getMouseY());
            if (clickedChild.isPresent()) {
                YsmBridge.SelectedModelInfo info = YsmBridge.extractFromModelCardWidget(clickedChild.get());
                if (info != null) {
                    selectedModelId = info.modelId();
                    selectedTextureId = info.textureId();
                    selectedDisplayName = info.displayName();
                    updateYsmOverlayButton();
                }
            }
        } else if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            PlayerBodyAttachment att = mc.player.getData(YsmBodyMod.PLAYER_BODY);
            if (!att.hasBody()) {
                Slot hovered = containerScreen.getSlotUnderMouse();
                if (hovered != null && hovered.container == mc.player.getInventory() && hovered.getContainerSlot() >= 9) {
                    event.setCanceled(true);
                }
            }
        }
    }
}
