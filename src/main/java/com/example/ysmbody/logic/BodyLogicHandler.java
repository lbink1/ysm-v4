package com.example.ysmbody.logic;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.data.BodyContents;
import com.example.ysmbody.data.PlayerBodyAttachment;
import com.example.ysmbody.data.ShopSavedData;
import com.example.ysmbody.entity.BodyEntity;
import com.example.ysmbody.network.SyncBodyStatePayload;
import com.example.ysmbody.network.SyncShopStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = YsmBodyMod.MODID)
public class BodyLogicHandler {
    private static final ResourceLocation SLIME_SCALE_ID = ResourceLocation.fromNamespaceAndPath(YsmBodyMod.MODID, "slime_scale");

    public static boolean hasBindingCurse(Player player) {
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (!att.hasBody()) return false;
        BodyContents contents = att.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
        return contents != null && contents.bindingCursed();
    }

    /**
     * Requirement 7: Distinct slime absorption sounds when entering a body!
     */
    public static void playEnterBodySlimeSound(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_ATTACK, SoundSource.PLAYERS, 1.0F, 1.35F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 0.85F, 1.45F);
    }

    /**
     * Requirement 7: Distinct lower-pitched slime pop-out sounds when detaching from a body!
     */
    public static void playDetachBodySlimeSound(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1F, 0.72F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_BLOCK_BREAK, SoundSource.PLAYERS, 0.9F, 0.85F);
    }

    public static void enterBody(ServerPlayer player, ItemStack bodyStack) {
        if (bodyStack == null || bodyStack.isEmpty()) return;
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (att.hasBody()) return;

        ItemStack bodySingle = bodyStack.copyWithCount(1);
        BodyContents contents = bodySingle.get(YsmBodyMod.BODY_CONTENTS.get());
        if (contents == null) {
            contents = BodyContents.createFresh("default", "-", "默认模型", player.getGameProfile().getName());
            bodySingle.set(YsmBodyMod.BODY_CONTENTS.get(), contents);
        }

        loadBodySlotsIntoPlayer(player, contents);
        att.setEquippedBody(bodySingle);
        applyBodyVisuals(player, contents);
        syncPlayerState(player);
        player.inventoryMenu.broadcastChanges();
        playEnterBodySlimeSound(player);
    }

    public static boolean detachBodyToWorldEntity(ServerPlayer player, Vec3 spawnPos) {
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        ItemStack bodyStack = att.getEquippedBody();
        if (bodyStack.isEmpty()) return false;

        BodyContents contents = bodyStack.get(YsmBodyMod.BODY_CONTENTS.get());
        if (contents != null && contents.bindingCursed()) {
            return false;
        }

        att.setEquippedBody(ItemStack.EMPTY);

        if (contents == null) {
            contents = BodyContents.createFresh("default", "-", "默认模型", player.getGameProfile().getName());
        }

        Inventory inv = player.getInventory();
        List<ItemStack> savedSlots = new ArrayList<>(BodyContents.STORED_SIZE);
        for (int i = 0; i < 27; i++) {
            savedSlots.add(inv.getItem(9 + i).copy());
            inv.setItem(9 + i, ItemStack.EMPTY);
        }
        for (int i = 0; i < 4; i++) {
            savedSlots.add(inv.armor.get(i).copy());
            inv.armor.set(i, ItemStack.EMPTY);
        }
        savedSlots.add(inv.offhand.get(0).copy());
        inv.offhand.set(0, ItemStack.EMPTY);

        ItemStack packedBody = bodyStack.copyWithCount(1);
        packedBody.set(YsmBodyMod.BODY_CONTENTS.get(), contents.withStoredSlots(savedSlots));

        applySlimeVisuals(player);
        syncPlayerState(player);
        player.inventoryMenu.broadcastChanges();
        playDetachBodySlimeSound(player);

        ServerLevel level = player.serverLevel();
        BodyEntity entity = new BodyEntity(YsmBodyMod.BODY_ENTITY.get(), level);
        entity.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, player.getYRot(), 0.0F);
        entity.setBodyStack(packedBody);
        entity.setOwnerUUID(player.getUUID());
        level.addFreshEntity(entity);
        return true;
    }

    private static void loadBodySlotsIntoPlayer(ServerPlayer player, BodyContents contents) {
        Inventory inv = player.getInventory();
        List<ItemStack> stored = contents.storedSlots();
        for (int i = 0; i < 27; i++) {
            inv.setItem(9 + i, i < stored.size() ? stored.get(i).copy() : ItemStack.EMPTY);
        }
        for (int i = 0; i < 4; i++) {
            int idx = 27 + i;
            inv.armor.set(i, idx < stored.size() ? stored.get(idx).copy() : ItemStack.EMPTY);
        }
        inv.offhand.set(0, 31 < stored.size() ? stored.get(31).copy() : ItemStack.EMPTY);
    }

    public static void applyBodyVisuals(ServerPlayer player, BodyContents contents) {
        AttributeInstance scaleAttr = player.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) {
            scaleAttr.removeModifier(SLIME_SCALE_ID);
        }
        player.refreshDisplayName();
        player.refreshTabListName();
        YsmBridge.applyModelToPlayer(player, contents.modelId(), contents.textureId());
    }

    public static void applySlimeVisuals(ServerPlayer player) {
        AttributeInstance scaleAttr = player.getAttribute(Attributes.SCALE);
        if (scaleAttr != null && !scaleAttr.hasModifier(SLIME_SCALE_ID)) {
            scaleAttr.addTransientModifier(new AttributeModifier(SLIME_SCALE_ID, -0.62, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        player.refreshDisplayName();
        player.refreshTabListName();
    }

    public static void syncPlayerState(ServerPlayer player) {
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player,
                new SyncBodyStatePayload(player.getId(), att.getEquippedBody())
        );
    }

    public static void syncShopState(ServerPlayer player) {
        ShopSavedData shop = ShopSavedData.get(player.serverLevel());
        PacketDistributor.sendToPlayer(player, new SyncShopStatePayload(
                shop.getPriceForPlayer(player.getUUID()),
                !shop.hasClaimedFree(player.getUUID()),
                shop.getPurchasedOwners()
        ));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);

        if (player.onGround() && player.getY() > player.level().getMinBuildHeight() + 2) {
            BlockPos below = player.blockPosition().below();
            if (!player.level().getBlockState(below).isAir()) {
                att.updateSafePos(player.blockPosition(), player.level().dimension().location().toString());
            }
        }

        if (!att.hasBody()) {
            applySlimeVisuals(player);
            Inventory inv = player.getInventory();
            boolean ejectedAny = false;
            for (int i = 9; i < 36; i++) {
                ItemStack s = inv.getItem(i);
                if (!s.isEmpty()) {
                    inv.setItem(i, ItemStack.EMPTY);
                    player.drop(s, false);
                    ejectedAny = true;
                }
            }
            for (int i = 0; i < 4; i++) {
                ItemStack s = inv.armor.get(i);
                if (!s.isEmpty()) {
                    inv.armor.set(i, ItemStack.EMPTY);
                    player.drop(s, false);
                    ejectedAny = true;
                }
            }
            ItemStack off = inv.offhand.get(0);
            if (!off.isEmpty()) {
                inv.offhand.set(0, ItemStack.EMPTY);
                player.drop(off, false);
                ejectedAny = true;
            }
            if (ejectedAny) {
                player.displayClientMessage(Component.translatable("message.ysmbody.slime_no_bag").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
            if (att.hasBody()) {
                BodyContents contents = att.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
                if (contents != null) applyBodyVisuals(player, contents);
            } else {
                applySlimeVisuals(player);
            }
            syncPlayerState(player);
            syncShopState(player);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            PlayerBodyAttachment att = target.getData(YsmBodyMod.PLAYER_BODY);
            PacketDistributor.sendToPlayer(
                    viewer,
                    new SyncBodyStatePayload(target.getId(), att.getEquippedBody())
            );
        }
    }

    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        Player player = event.getEntity();
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (att.hasBody()) {
            BodyContents contents = att.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
            if (contents != null) {
                event.setDisplayname(Component.literal(contents.getEffectiveOverheadName()));
                return;
            }
        }
        event.setDisplayname(Component.literal(player.getGameProfile().getName()));
    }

    @SubscribeEvent
    public static void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        Player player = event.getEntity();
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (att.hasBody()) {
            BodyContents contents = att.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
            if (contents != null) {
                event.setDisplayName(Component.literal(contents.getEffectiveOverheadName()));
                return;
            }
        }
        event.setDisplayName(Component.literal(player.getGameProfile().getName()));
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        if (left.is(YsmBodyMod.BODY_SHELL.get()) && event.getRight().isEmpty()) {
            String newName = event.getName();
            BodyContents contents = left.get(YsmBodyMod.BODY_CONTENTS.get());
            if (contents != null && newName != null && !newName.isBlank()) {
                ItemStack out = left.copy();
                BodyContents updated = contents.withCustomName(newName);
                out.set(YsmBodyMod.BODY_CONTENTS.get(), updated);
                out.set(DataComponents.CUSTOM_NAME, Component.literal(newName).withStyle(ChatFormatting.AQUA));
                event.setOutput(out);
                event.setCost(1);
                event.setMaterialCost(0);
            }
        }
    }

    @SubscribeEvent
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof ArmorStand stand)) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);

        if (held.is(YsmBodyMod.BODY_SHELL.get())) {
            if (!player.level().isClientSide) {
                ItemStack existing = stand.getPersistentData().contains("YsmBodyItem")
                        ? ItemStack.parseOptional(player.registryAccess(), stand.getPersistentData().getCompound("YsmBodyItem"))
                        : ItemStack.EMPTY;

                ItemStack toPlace = held.copyWithCount(1);
                stand.getPersistentData().put("YsmBodyItem", toPlace.save(player.registryAccess()));
                BodyContents contents = toPlace.get(YsmBodyMod.BODY_CONTENTS.get());
                if (contents != null) {
                    stand.setCustomName(Component.literal(contents.getEffectiveOverheadName()));
                    stand.setCustomNameVisible(true);
                    stand.setShowArms(true);
                }
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                if (!existing.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(existing);
                }
                syncArmorStandToClients(stand, toPlace);
                player.level().playSound(null, stand.blockPosition(), SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            event.setCanceled(true);
        } else if (stand.getPersistentData().contains("YsmBodyItem")) {
            if (!att.hasBody()) {
                if (!player.level().isClientSide && player instanceof ServerPlayer serverPlayer) {
                    ItemStack body = ItemStack.parseOptional(player.registryAccess(), stand.getPersistentData().getCompound("YsmBodyItem"));
                    stand.getPersistentData().remove("YsmBodyItem");
                    stand.setCustomName(null);
                    stand.setCustomNameVisible(false);
                    syncArmorStandToClients(stand, ItemStack.EMPTY);
                    if (!body.isEmpty()) {
                        enterBody(serverPlayer, body);
                    }
                }
                event.setCanceled(true);
            } else if (held.isEmpty() && player.isShiftKeyDown()) {
                if (!player.level().isClientSide) {
                    ItemStack body = ItemStack.parseOptional(player.registryAccess(), stand.getPersistentData().getCompound("YsmBodyItem"));
                    stand.getPersistentData().remove("YsmBodyItem");
                    stand.setCustomName(null);
                    stand.setCustomNameVisible(false);
                    syncArmorStandToClients(stand, ItemStack.EMPTY);
                    if (!body.isEmpty()) {
                        player.getInventory().placeItemBackInInventory(body);
                    }
                    player.level().playSound(null, stand.blockPosition(), SoundEvents.ARMOR_STAND_HIT, SoundSource.BLOCKS, 1.0F, 1.2F);
                }
                event.setCanceled(true);
            }
        }
    }

    public static void syncArmorStandToClients(ArmorStand stand, ItemStack bodyStack) {
        PacketDistributor.sendToPlayersTrackingEntity(
                stand,
                new SyncBodyStatePayload(stand.getId(), bodyStack)
        );
    }

    @SubscribeEvent
    public static void onTrackArmorStand(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ArmorStand stand && event.getEntity() instanceof ServerPlayer viewer) {
            if (stand.getPersistentData().contains("YsmBodyItem")) {
                ItemStack body = ItemStack.parseOptional(stand.registryAccess(), stand.getPersistentData().getCompound("YsmBodyItem"));
                PacketDistributor.sendToPlayer(viewer, new SyncBodyStatePayload(stand.getId(), body));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerBodyAttachment att = player.getData(YsmBodyMod.PLAYER_BODY);
        if (!att.hasBody()) return;

        if (hasBindingCurse(player)) {
            return;
        }

        ServerLevel level = player.serverLevel();
        Vec3 spawnPos = player.position();
        boolean inVoid = event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || player.getY() < level.getMinBuildHeight();

        if (inVoid) {
            BlockPos safe = att.getLastSafePos();
            if (safe.equals(BlockPos.ZERO)) {
                safe = level.getSharedSpawnPos();
            }
            spawnPos = Vec3.atBottomCenterOf(safe.above());
            player.sendSystemMessage(Component.translatable(
                    "message.ysmbody.void_recovered",
                    safe.getX(), safe.getY() + 1, safe.getZ()
            ).withStyle(ChatFormatting.GOLD));
        } else {
            player.sendSystemMessage(Component.translatable(
                    "message.ysmbody.death_dropped",
                    (int) spawnPos.x, (int) spawnPos.y, (int) spawnPos.z
            ).withStyle(ChatFormatting.YELLOW));
        }

        detachBodyToWorldEntity(player, spawnPos);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer newPlayer)) return;
        if (!(event.getOriginal() instanceof ServerPlayer oldPlayer)) return;

        PlayerBodyAttachment oldAtt = oldPlayer.getData(YsmBodyMod.PLAYER_BODY);
        PlayerBodyAttachment newAtt = newPlayer.getData(YsmBodyMod.PLAYER_BODY);
        newAtt.updateSafePos(oldAtt.getLastSafePos(), oldAtt.getLastSafeDim());

        if (event.isWasDeath() && oldAtt.hasBody() && hasBindingCurse(oldPlayer)) {
            newAtt.setEquippedBody(oldAtt.getEquippedBody().copy());
            BodyContents contents = newAtt.getEquippedBody().get(YsmBodyMod.BODY_CONTENTS.get());
            if (contents != null) {
                loadBodySlotsIntoPlayer(newPlayer, contents);
                applyBodyVisuals(newPlayer, contents);
            }
        } else {
            newAtt.setEquippedBody(ItemStack.EMPTY);
            applySlimeVisuals(newPlayer);
        }
        syncPlayerState(newPlayer);
        syncShopState(newPlayer);
    }
}
