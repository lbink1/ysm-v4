package com.example.ysmbody.logic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

public class YsmBridge {
    private static Class<?> serverCapClass;
    private static Method serverGetOptionalMethod;
    private static Method serverGetTextureIdMethod;
    private static Method serverSetModelAndTexMethod;
    private static Method serverSyncToClientMethod;
    private static boolean serverInit = false;

    private static Class<?> clientCapClass;
    private static Method clientGetOptionalMethod;
    private static Method clientSetModelAndTexMethod;
    private static Method clientRefreshMethod;
    private static boolean clientInit = false;

    public record SelectedModelInfo(String modelId, String textureId, String displayName) {}

    private static void initServer() {
        if (serverInit) return;
        serverInit = true;
        try {
            serverCapClass = Class.forName("com.elfmcys.yesstevemodel.O0o0OoOOooOo0O0OOoo0Oo00");
            serverGetOptionalMethod = serverCapClass.getMethod("oOoo00O0o0oO0o0oO00OO0O0", Player.class);
            serverGetTextureIdMethod = serverCapClass.getMethod("OO000o0ooOooooOOOOO0Ooo0");
            serverSetModelAndTexMethod = serverCapClass.getMethod("oOo0OO0O0o000OO0O000oo0o", String.class, String.class);
            serverSyncToClientMethod = serverCapClass.getMethod("oOoo00O0o0oO0o0oO00OO0O0", boolean.class);
        } catch (Throwable ignored) {
        }
    }

    private static void initClient() {
        if (clientInit) return;
        clientInit = true;
        try {
            // YSM 2.6.5 Client Player Model Attachment class
            clientCapClass = Class.forName("com.elfmcys.yesstevemodel.OoooO0OO0000O00oo0Oo00OO");
            clientGetOptionalMethod = clientCapClass.getMethod("oOoo00O0o0oO0o0oO00OO0O0", Player.class);
            clientSetModelAndTexMethod = clientCapClass.getMethod("oOo0OO0O0o000OO0O000oo0o", String.class, String.class);
            clientRefreshMethod = clientCapClass.getMethod("oo000ooO0O00oo0OO0ooO000");
        } catch (Throwable ignored) {
        }
    }

    public static void setClientPlayerYsmModel(Player player, String modelId, String textureId) {
        initClient();
        if (clientGetOptionalMethod != null && clientSetModelAndTexMethod != null) {
            try {
                Optional<?> opt = (Optional<?>) clientGetOptionalMethod.invoke(null, player);
                if (opt != null && opt.isPresent()) {
                    Object cap = opt.get();
                    String tex = (textureId == null || textureId.isBlank() || "-".equals(textureId)) ? "" : textureId;
                    clientSetModelAndTexMethod.invoke(cap, modelId, tex);
                    if (clientRefreshMethod != null) {
                        clientRefreshMethod.invoke(cap);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static SelectedModelInfo extractFromModelCardWidget(Object widget) {
        if (widget == null) return null;
        try {
            if (!widget.getClass().getName().equals("com.elfmcys.yesstevemodel.ooOoOO0o0OO0oo0O0OOo00O0")) {
                return null;
            }
            Field previewField = widget.getClass().getDeclaredField("OO000o0ooOooooOOOOO0Ooo0");
            previewField.setAccessible(true);
            Object previewObj = previewField.get(widget);
            if (previewObj == null) return null;

            Method mIdMethod = previewObj.getClass().getMethod("O000OOo000oOOo0OO0oo0o0O");
            Method texMethod = previewObj.getClass().getMethod("oO0o0O0OoOOooooOo00O0o0o");
            String modelId = (String) mIdMethod.invoke(previewObj);
            String texId = (String) texMethod.invoke(previewObj);

            String displayName = modelId;
            try {
                Field nameField = widget.getClass().getDeclaredField("OO0Oo0O00OOOo0oOo0oooooO");
                nameField.setAccessible(true);
                Object comp = nameField.get(widget);
                if (comp instanceof Component c) {
                    String s = c.getString();
                    if (s != null && !s.isBlank()) {
                        displayName = s;
                    }
                }
            } catch (Throwable ignored) {
            }

            if (modelId != null && !modelId.isBlank()) {
                return new SelectedModelInfo(modelId, (texId == null || texId.isBlank()) ? "-" : texId, displayName);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static SelectedModelInfo extractFromPreviewSubScreen(Object screen) {
        if (screen == null) return null;
        try {
            if (!screen.getClass().getName().equals("com.elfmcys.yesstevemodel.OoO0O0O00OO00oooO0OOOoOO")) {
                return null;
            }
            Field previewField = screen.getClass().getDeclaredField("oOo0OO0O0o000OO0O000oo0o");
            previewField.setAccessible(true);
            Object previewObj = previewField.get(screen);
            if (previewObj == null) return null;

            Method mIdMethod = previewObj.getClass().getMethod("O000OOo000oOOo0OO0oo0o0O");
            String modelId = (String) mIdMethod.invoke(previewObj);

            String texId = "-";
            try {
                Field texField = screen.getClass().getDeclaredField("O0O0o0Oo0Oo00O0OooO00oOo");
                texField.setAccessible(true);
                Object t = texField.get(screen);
                if (t instanceof String s && !s.isBlank()) {
                    texId = s;
                }
            } catch (Throwable ignored) {
            }

            if (modelId != null && !modelId.isBlank()) {
                return new SelectedModelInfo(modelId, texId, modelId);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void applyModelToPlayer(ServerPlayer player, String modelId, String textureId) {
        if (modelId == null || modelId.isBlank()) return;
        String tex = (textureId == null || textureId.isBlank()) ? "-" : textureId;

        initServer();
        if (serverGetOptionalMethod != null && serverSetModelAndTexMethod != null && serverSyncToClientMethod != null) {
            try {
                Optional<?> opt = (Optional<?>) serverGetOptionalMethod.invoke(null, player);
                if (opt != null && opt.isPresent()) {
                    Object cap = opt.get();
                    String targetTex = tex;
                    if ("-".equals(targetTex)) {
                        String existingTex = (String) serverGetTextureIdMethod.invoke(cap);
                        targetTex = existingTex == null ? "" : existingTex;
                    }
                    serverSetModelAndTexMethod.invoke(cap, modelId, targetTex);
                    serverSyncToClientMethod.invoke(cap, true);
                }
            } catch (Throwable ignored) {
            }
        }

        String safeModel = modelId.contains(" ") ? "\"" + modelId + "\"" : modelId;
        String safeTex = tex.contains(" ") ? "\"" + tex + "\"" : tex;
        String cmd = "ysm model set " + player.getGameProfile().getName() + " " + safeModel + " " + safeTex + " true";
        player.server.getCommands().performPrefixedCommand(
                player.server.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                cmd
        );
    }
}
