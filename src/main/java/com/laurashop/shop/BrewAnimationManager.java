package com.laurashop.shop;

import com.laurashop.item.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class BrewAnimationManager {
    private static final Map<UUID, BrewSession> SESSIONS = new HashMap<>();
    private static final DustParticleEffect COFFEE_DUST = new DustParticleEffect(new Vector3f(0.45f, 0.24f, 0.08f), 1.3f);

    public static boolean isBrewing(ServerPlayerEntity player) {
        return SESSIONS.containsKey(player.getUuid());
    }

    public static void startHandBrewing(ServerPlayerEntity player) {
        startSession(player, 1, 40, false);
    }

    public static void startBatchBrewing(ServerPlayerEntity player, int batchCount) {
        startSession(player, batchCount, 20, true);
    }

    private static void startSession(ServerPlayerEntity player, int count, int maxTicks, boolean machine) {
        ServerWorld world = player.getServerWorld();
        Vec3d look = player.getRotationVector();
        Vec3d pos = player.getPos().add(look.x * 1.4, 0.2, look.z * 1.4);

        ArmorStandEntity stand = new ArmorStandEntity(world, pos.x, pos.y, pos.z);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.equipStack(EquipmentSlot.HEAD, new ItemStack(machine ? ModItems.COFFEE_BREWER_ITEM : ModItems.GLASS_CUP));
        world.spawnEntity(stand);

        world.playSound(null, player.getBlockPos(),
                machine ? SoundEvents.BLOCK_PISTON_EXTEND : SoundEvents.ITEM_BUCKET_EMPTY,
                SoundCategory.PLAYERS, 1.0f, 1.2f);
        SESSIONS.put(player.getUuid(), new BrewSession(world, stand, player.getUuid(), count, maxTicks, machine));
    }

    public static void tickServer(MinecraftServer server) {
        Iterator<Map.Entry<UUID, BrewSession>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            BrewSession session = it.next().getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerId);
            if (player == null || !session.stand.isAlive()) {
                if (session.stand.isAlive()) session.stand.remove(Entity.RemovalReason.DISCARDED);
                it.remove();
                continue;
            }
            session.tick++;
            ServerWorld world = session.world;
            Vec3d look = player.getRotationVector();
            double tx = player.getX() + look.x * 1.35;
            double ty = player.getY() + 0.15;
            double tz = player.getZ() + look.z * 1.35;
            session.stand.refreshPositionAndAngles(tx, ty, tz, session.tick * 24.0f, 0.0f);
            double cupY = ty + 1.55;

            if (session.machine) {
                world.spawnParticles(ParticleTypes.CLOUD, tx, cupY + 0.2, tz, 3, 0.12, 0.1, 0.12, 0.02);
                world.spawnParticles(COFFEE_DUST, tx, cupY + 0.15, tz, 5, 0.15, 0.1, 0.15, 0.02);
            } else if (session.tick < session.maxTicks / 2) {
                world.spawnParticles(ParticleTypes.DRIPPING_WATER, tx, cupY + 0.35, tz, 3, 0.06, 0.05, 0.06, 0.01);
                world.spawnParticles(COFFEE_DUST, tx, cupY + 0.25, tz, 4, 0.08, 0.08, 0.08, 0.01);
            } else {
                if (session.tick == session.maxTicks / 2) {
                    session.stand.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.LAURA_COFFEE_CUP));
                }
                world.spawnParticles(COFFEE_DUST, tx, cupY + 0.15, tz, 2, 0.1, 0.05, 0.1, 0.0);
            }

            if (session.tick >= session.maxTicks) {
                world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, tx, cupY + 0.3, tz, 8, 0.08, 0.1, 0.08, 0.02);
                world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.3f);

                ItemStack cups = new ItemStack(ModItems.LAURA_COFFEE_CUP, session.count);
                if (!player.getInventory().insertStack(cups)) player.dropItem(cups, false);
                player.sendMessage(Text.literal((session.machine ? "⚙ Máy Pha Siêu Tốc ra lò " : "☕ Pha xong ") + session.count + " Ly Laura Coffee!").formatted(Formatting.GREEN, Formatting.BOLD), true);

                session.stand.remove(Entity.RemovalReason.DISCARDED);
                it.remove();
            }
        }
    }

    private static class BrewSession {
        final ServerWorld world;
        final ArmorStandEntity stand;
        final UUID playerId;
        final int count;
        final int maxTicks;
        final boolean machine;
        int tick = 0;

        BrewSession(ServerWorld world, ArmorStandEntity stand, UUID playerId, int count, int maxTicks, boolean machine) {
            this.world = world;
            this.stand = stand;
            this.playerId = playerId;
            this.count = count;
            this.maxTicks = maxTicks;
            this.machine = machine;
        }
    }
}
