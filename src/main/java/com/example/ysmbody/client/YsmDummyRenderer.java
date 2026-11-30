package com.example.ysmbody.client;

import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.logic.YsmBridge;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class YsmDummyRenderer {
    private static final Map<String, RemotePlayer> DUMMY_PLAYERS = new HashMap<>();
    private static Method getYsmRendererMethod;
    private static Method renderYsmPlayerMethod;
    private static boolean initDone = false;

    private static void init() {
        if (initDone) return;
        initDone = true;
        try {
            Class<?> mgrClass = Class.forName("com.elfmcys.yesstevemodel.oooO0Ooo0oOOOOooOoo00Oo0");
            getYsmRendererMethod = mgrClass.getMethod("oOo0OO0O0o000OO0O000oo0o");
            Class<?> rendererClass = Class.forName("com.elfmcys.yesstevemodel.Oo00o00OOooooO0OooooOooO");
            renderYsmPlayerMethod = rendererClass.getMethod(
                    "oOo0OO0O0o000OO0O000oo0o",
                    Player.class, float.class, float.class, PoseStack.class, MultiBufferSource.class, int.class
            );
        } catch (Throwable ignored) {
        }
    }

    public static boolean renderYsmModel(BodyContents contents, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        init();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || getYsmRendererMethod == null || renderYsmPlayerMethod == null) {
            return false;
        }
        try {
            String key = contents.modelId() + "|" + contents.textureId();
            RemotePlayer dummy = DUMMY_PLAYERS.get(key);
            if (dummy == null || dummy.level() != mc.level) {
                GameProfile gp = new GameProfile(UUID.nameUUIDFromBytes(key.getBytes()), "YsmDummy");
                dummy = new RemotePlayer((ClientLevel) mc.level, gp);
                DUMMY_PLAYERS.put(key, dummy);
            }

            dummy.tickCount = mc.player != null ? mc.player.tickCount : 0;
            dummy.setInvisible(false);
            dummy.setYRot(yaw);
            dummy.yRotO = yaw;
            dummy.yBodyRot = yaw;
            dummy.yBodyRotO = yaw;
            dummy.yHeadRot = yaw;
            dummy.yHeadRotO = yaw;
            dummy.setXRot(0.0F);
            dummy.xRotO = 0.0F;

            // Set model on YSM's CLIENT player attachment (OoooO0OO0000O00oo0Oo00OO)
            YsmBridge.setClientPlayerYsmModel(dummy, contents.modelId(), contents.textureId());

            Object renderer = getYsmRendererMethod.invoke(null);
            if (renderer != null) {
                renderYsmPlayerMethod.invoke(renderer, dummy, yaw, partialTick, poseStack, buffer, packedLight);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
