package com.example.ysmbody.client;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.entity.BodyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class BodyEntityRenderer extends EntityRenderer<BodyEntity> {
    public BodyEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BodyEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        ItemStack stack = entity.getBodyStack();
        if (stack.isEmpty()) return;

        BodyContents contents = stack.get(YsmBodyMod.BODY_CONTENTS.get());
        poseStack.pushPose();
        // Lie prone / flat on the ground facing entityYaw
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));
        poseStack.translate(0.0, 0.22, -0.75);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        boolean renderedYsm = false;
        if (contents != null) {
            renderedYsm = YsmDummyRenderer.renderYsmModel(contents, 0.0F, partialTick, poseStack, buffer, packedLight);
        }
        if (!renderedYsm) {
            poseStack.scale(1.5F, 1.5F, 1.5F);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    stack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId()
            );
        }
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(BodyEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
