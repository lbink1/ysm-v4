package com.example.ysmbody.item;

import com.example.ysmbody.YsmBodyMod;
import com.example.ysmbody.entity.BodyEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class SoulSalvageItem extends Item {
    public SoulSalvageItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            int recovered = 0;
            Vec3 dest = serverPlayer.position();
            for (ServerLevel srvLevel : serverPlayer.server.getAllLevels()) {
                for (Entity entity : srvLevel.getAllEntities()) {
                    if (entity instanceof BodyEntity bodyEntity && serverPlayer.getUUID().equals(bodyEntity.getOwnerUUID())) {
                        if (srvLevel == serverPlayer.serverLevel()) {
                            bodyEntity.moveTo(dest.x, dest.y, dest.z, serverPlayer.getYRot(), 0.0F);
                        } else {
                            ItemStack copy = bodyEntity.getBodyStack().copy();
                            bodyEntity.discard();
                            BodyEntity newEnt = new BodyEntity(YsmBodyMod.BODY_ENTITY.get(), serverPlayer.serverLevel());
                            newEnt.moveTo(dest.x, dest.y, dest.z, serverPlayer.getYRot(), 0.0F);
                            newEnt.setBodyStack(copy);
                            newEnt.setOwnerUUID(serverPlayer.getUUID());
                            serverPlayer.serverLevel().addFreshEntity(newEnt);
                        }
                        recovered++;
                    }
                }
            }
            if (recovered > 0) {
                if (!serverPlayer.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                level.playSound(null, serverPlayer.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.2F);
                serverPlayer.displayClientMessage(Component.translatable("message.ysmbody.salvage_success", recovered).withStyle(ChatFormatting.GREEN), true);
            } else {
                serverPlayer.displayClientMessage(Component.translatable("message.ysmbody.salvage_none").withStyle(ChatFormatting.GRAY), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.ysmbody.salvage_hint").withStyle(ChatFormatting.GRAY));
    }
}
