package com.laurashop.shop;

import com.laurashop.item.ModItems;
import com.laurashop.item.ShopEggItem;
import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.structure.StructureKeys;
import org.joml.Vector3f;

import java.util.*;

public class ShopManager {
    private static final ServerBossBar MONEY_BAR = new ServerBossBar(
            Text.literal("💰 Quỹ Chuỗi Quán: 0 Xu").formatted(Formatting.GOLD, Formatting.BOLD),
            BossBar.Color.YELLOW,
            BossBar.Style.PROGRESS
    );

    private static final String[] VILLAGER_NAMES = {
            "Anh Tuấn", "Chị Lan", "Bác Ba", "Cô Tư", "Anh Minh", "Chú Hùng",
            "Bé Na", "Anh Khoa", "Chị Ngọc", "Bác Năm", "Chú Tám", "Cô Hương"
    };
    private static final String[] STAFF_NAMES = {"Bé Vy", "Anh Huy", "Chị Linh", "Bạn Nam"};
    private static final String[] GUARD_NAMES = {"Chú Sáu", "Anh Long", "Bác Bảo", "Anh Dũng"};

    private static final DustParticleEffect PREVIEW_PARTICLE = new DustParticleEffect(new Vector3f(0.1f, 0.95f, 0.3f), 1.4f);
    private static final Map<UUID, PendingPreview> PREVIEWS = new HashMap<>();
    private static final Map<UUID, CustomerOrder> CUSTOMERS = new HashMap<>();
    private static final Map<UUID, SignFlipAnim> SIGN_FLIPS = new HashMap<>();
    private static final Random RANDOM = new Random();
    private static int tickCounter = 0;

    public static void onPlayerJoin(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ShopState state = ShopState.get(server);
        updateHud(state);
        MONEY_BAR.addPlayer(player);

        if (!state.starterGiven) {
            state.starterGiven = true;
            state.markDirty();
            ServerWorld world = player.getServerWorld();
            Vec3d look = player.getRotationVector();
            BlockPos chestPos = BlockPos.ofFloored(player.getX() + look.x * 2.0, player.getY(), player.getZ() + look.z * 2.0);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, player.getHorizontalFacing().getOpposite()), 2);

            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setStack(11, new ItemStack(ModItems.SHOP_OAK_EGG));
                chest.setStack(13, new ItemStack(ModItems.SHOP_MODERN_EGG));
                chest.setStack(15, new ItemStack(ModItems.SHOP_BAMBOO_EGG));
                chest.setStack(22, new ItemStack(ModItems.DEBT_STICK));
            }
            player.sendMessage(Text.literal("🎁 Có 1 chiếc Rương trước mặt! Chọn DUY NHẤT 1 trong 3 kiểu quán rồi gõ 'da san sang' lên chat!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        }
    }

    public static void onChatMessage(ServerPlayerEntity player, String rawMsg) {
        String normalized = rawMsg.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("da san sang") || normalized.equals("đã sẵn sàng")) {
            MinecraftServer server = player.getServer();
            if (server != null) server.execute(() -> teleportToPlainsVillage(player));
        }
    }

    private static void teleportToPlainsVillage(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos villagePos = null;
        var reg = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        var plainsOpt = reg.getEntry(StructureKeys.VILLAGE_PLAINS);
        if (plainsOpt.isPresent()) {
            var pair = world.getChunkManager().getChunkGenerator().locateStructure(
                    world, RegistryEntryList.of(plainsOpt.get()), player.getBlockPos(), 100, false);
            if (pair != null) villagePos = pair.getFirst();
        }
        if (villagePos == null) {
            villagePos = world.locateStructure(StructureTags.VILLAGE, player.getBlockPos(), 100, false);
        }
        if (villagePos == null) {
            player.sendMessage(Text.literal("✖ Không tìm thấy làng ở gần!").formatted(Formatting.RED), false);
            return;
        }

        // Ép nạp Chunk hoàn toàn và tìm đúng mặt đất ngoài trời để KHÔNG BAO GIỜ kẹt trong đá!
        int vx = villagePos.getX();
        int vz = villagePos.getZ();
        world.getChunk(vx >> 4, vz >> 4, ChunkStatus.FULL, true);

        int safeY = 100;
        for (int y = 200; y >= 50; y--) {
            BlockPos check = new BlockPos(vx, y, vz);
            if (!world.getBlockState(check).isAir() && world.isAir(check.up()) && world.isAir(check.up(2))) {
                safeY = y + 1;
                break;
            }
        }

        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 120, 4, false, false));
        player.teleport(world, vx + 0.5, safeY + 0.2, vz + 0.5, player.getYaw(), player.getPitch());
        player.sendMessage(Text.literal("🏘 Đã tới làng đồng bằng an toàn! Tìm chỗ trống đẹp rồi bấm chuột phải Trứng Quán để căn vị trí!").formatted(Formatting.GREEN, Formatting.BOLD), false);
    }

    public static void requestPreview(ServerPlayerEntity player, BlockPos pos, ShopStyle style, boolean isBranchEgg) {
        PREVIEWS.put(player.getUuid(), new PendingPreview(player.getServerWorld(), pos, style, isBranchEgg, 300));
        int obstacles = ShopBuilder.countObstacles(player.getServerWorld(), pos);
        String status = obstacles <= 15 ? "§aThoáng đẹp, rất hợp để xây!" : "§eCó " + obstacles + " block vướng địa hình (sẽ tự dọn nếu Đồng ý)";

        player.sendMessage(Text.literal("📍 Đã căn vị trí " + style.getDisplayName() + " — " + status), false);
        MutableText buttons = Text.literal("👉 Chọn: ")
                .append(Text.literal("[ ✔ ĐỒNG Ý XÂY ]").formatted(Formatting.GREEN, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop confirm"))))
                .append(Text.literal("   "))
                .append(Text.literal("[ ✖ HỦY BỎ ]").formatted(Formatting.RED, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop cancel"))));
        player.sendMessage(buttons, false);
    }

    public static void confirmBuild(ServerPlayerEntity player) {
        PendingPreview p = PREVIEWS.remove(player.getUuid());
        if (p == null) {
            player.sendMessage(Text.literal("✖ Bạn chưa căn vị trí nào!").formatted(Formatting.RED), false);
            return;
        }
        ShopState state = ShopState.get(player.getServer());
        BranchData branch = new BranchData();
        branch.id = state.branches.size() + 1;
        branch.origin = p.origin;
        branch.style = p.style.name();
        branch.level = 1;
        branch.isOpen = false;
        state.branches.add(branch);
        state.selectedStyle = p.style.name();
        state.markDirty();

        ShopBuilder.buildShop(p.world, p.origin, p.style, 1, branch.id);
        if (!player.getAbilities().creativeMode) {
            if (p.isBranchEgg) {
                for (int i = 0; i < player.getInventory().size(); i++) {
                    if (player.getInventory().getStack(i).isOf(ModItems.BRANCH_EGG)) {
                        player.getInventory().getStack(i).decrement(1);
                        break;
                    }
                }
            } else {
                removeAllStarterEggs(player, null);
            }
        }
        p.world.playSound(null, p.origin, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 1.5f, 1.0f);
        if (!player.getInventory().contains(new ItemStack(ModItems.DEBT_STICK))) {
            player.getInventory().insertStack(new ItemStack(ModItems.DEBT_STICK));
        }
        player.sendMessage(Text.literal("☕ Đã xây xong Chi Nhánh #" + branch.id + " (" + p.style.getDisplayName() + ")! Quán đang ĐÓNG CỬA — bấm chuột phải vào bảng trước cửa để MỞ bán!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        updateHud(state);
    }

    public static void cancelBuild(ServerPlayerEntity player) {
        if (PREVIEWS.remove(player.getUuid()) != null) {
            player.sendMessage(Text.literal("✖ Đã hủy vị trí căn quán!").formatted(Formatting.YELLOW), false);
        }
    }

    public static void tickServer(MinecraftServer server) {
        tickCounter++;
        ShopState state = ShopState.get(server);
        ServerWorld world = server.getOverworld();

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            MONEY_BAR.addPlayer(p);
            if (tickCounter % 10 == 0) {
                int bagUsd = countInventoryUsd(p);
                int totalToday = state.branches.stream().mapToInt(b -> b.customersToday).sum();
                MONEY_BAR.setName(Text.literal("💵 Túi đồ: $" + bagUsd + " USD  |  🏪 Chi nhánh: " + state.branches.size() + "  |  👥 Khách hôm nay: " + totalToday)
                        .formatted(Formatting.GOLD, Formatting.BOLD));
            }
            if (!state.styleLocked && tickCounter % 5 == 0) {
                checkExclusiveEggPick(p, state);
            }
        }

        // Animation lật xoay 180 độ cho Bảng 3D MỞ/ĐÓNG
        Iterator<Map.Entry<UUID, SignFlipAnim>> sit = SIGN_FLIPS.entrySet().iterator();
        while (sit.hasNext()) {
            SignFlipAnim anim = sit.next().getValue();
            Entity ent = world.getEntity(anim.entityId);
            if (!(ent instanceof ArmorStandEntity stand) || !stand.isAlive()) {
                sit.remove();
                continue;
            }
            anim.tick++;
            float yaw = stand.getYaw() + 18.0f;
            stand.setYaw(yaw);
            stand.setHeadYaw(yaw);
            if (anim.tick == 5) {
                stand.equipStack(EquipmentSlot.HEAD, new ItemStack(anim.targetOpen ? ModItems.SIGN_OPEN : ModItems.SIGN_CLOSED));
            }
            if (anim.tick >= 10) {
                float finalYaw = anim.targetOpen ? 180.0f : 0.0f;
                stand.setYaw(finalYaw);
                stand.setHeadYaw(finalYaw);
                sit.remove();
            }
        }

        // Vẽ khung preview
        if (tickCounter % 4 == 0) {
            Iterator<Map.Entry<UUID, PendingPreview>> it = PREVIEWS.entrySet().iterator();
            while (it.hasNext()) {
                PendingPreview pv = it.next().getValue();
                pv.ttl -= 4;
                if (pv.ttl <= 0) { it.remove(); continue; }
                for (int x = -5; x <= 5; x += 2) {
                    for (int z = -7; z <= 8; z += 3) {
                        if (Math.abs(x) >= 4 || z <= -6 || z >= 7) {
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 0.3, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 3.8, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                        }
                    }
                }
            }
        }

        if (state.branches.isEmpty()) return;

        long day = world.getTimeOfDay() / 24000L;
        if (day != state.lastDay) {
            state.lastDay = day;
            for (BranchData b : state.branches) b.customersToday = 0;
            state.markDirty();
            updateHud(state);
        }

        // Quản lý khách ngồi ghế, gọi chuông, ra lấy ly, về bàn uống (tiếng hút) & trả tiền / ăn quỵt
        if (tickCounter % 15 == 0) {
            Iterator<Map.Entry<UUID, CustomerOrder>> cit = CUSTOMERS.entrySet().iterator();
            while (cit.hasNext()) {
                Map.Entry<UUID, CustomerOrder> entry = cit.next();
                Entity ent = world.getEntity(entry.getKey());
                if (!(ent instanceof VillagerEntity villager) || !villager.isAlive()) {
                    cleanupOrderEntities(world, entry.getValue());
                    cit.remove();
                    continue;
                }
                CustomerOrder order = entry.getValue();
                BranchData custBranch = state.branches.stream().filter(br -> br.id == order.branchId).findFirst().orElse(null);

                if (order.stage == CustomerStage.APPROACHING_CHAIR && custBranch != null && !custBranch.isOpen) {
                    villager.getNavigation().stop();
                    villager.setCustomName(null);
                    villager.setCustomNameVisible(false);
                    cit.remove();
                    continue;
                }

                switch (order.stage) {
                    case APPROACHING_CHAIR -> {
                        double distSq = villager.squaredDistanceTo(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5);
                        if (distSq <= 3.2) {
                            villager.getNavigation().stop();
                            seatVillager(world, villager, order);
                            order.stage = CustomerStage.WAITING_FOR_COFFEE;
                            villager.setCustomName(order.vip
                                    ? Text.literal("⭐ " + order.npcName + " (Bàn #" + order.tableId + "): \"Cho 1 Laura Coffee VIP!\"").formatted(Formatting.GOLD, Formatting.BOLD)
                                    : Text.literal("🪑 " + order.npcName + " (Bàn #" + order.tableId + "): \"Cho 1 ly Laura Coffee!\"").formatted(Formatting.AQUA));
                            villager.playSound(SoundEvents.ENTITY_VILLAGER_AMBIENT, 1.0f, 1.1f);
                            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                                p.sendMessage(Text.literal("🪑 Bàn #" + order.tableId + " (" + order.npcName + ") đã ngồi & gọi Laura Coffee! Đặt ly lên quầy (Shift+Chuột phải) rồi bấm Chuông!").formatted(Formatting.YELLOW), true);
                            }
                        } else {
                            villager.getNavigation().startMovingTo(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5, 0.75);
                        }
                    }
                    case WAITING_FOR_COFFEE -> {
                        
                    }
                    case GOING_TO_PICKUP -> {
                        Entity cupEnt = order.targetCupId != null ? world.getEntity(order.targetCupId) : null;
                        if (!(cupEnt instanceof ArmorStandEntity cupStand) || !cupStand.isAlive()) {
                            order.stage = CustomerStage.APPROACHING_CHAIR;
                            break;
                        }
                        double distSq = villager.squaredDistanceTo(cupStand.getX(), order.branchOrigin.getY(), cupStand.getZ());
                        if (distSq <= 4.0) {
                            cupStand.discard();
                            order.targetCupId = null;
                            villager.equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.LAURA_COFFEE_CUP));
                            order.stage = CustomerStage.RETURNING_TO_CHAIR;
                            villager.setCustomName(Text.literal("☕ " + order.npcName + " (Mang ly về Bàn #" + order.tableId + ")").formatted(Formatting.GREEN));
                            villager.getNavigation().startMovingTo(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5, 0.8);
                        } else {
                            villager.getNavigation().startMovingTo(cupStand.getX(), order.branchOrigin.getY(), cupStand.getZ(), 0.85);
                        }
                    }
                    case RETURNING_TO_CHAIR -> {
                        double distSq = villager.squaredDistanceTo(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5);
                        if (distSq <= 3.2) {
                            villager.getNavigation().stop();
                            villager.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                            seatVillager(world, villager, order);
                            spawnTableCup(world, order);
                            order.stage = CustomerStage.DRINKING;
                            order.drinkTicks = 105;
                            villager.setCustomName(Text.literal("😋 " + order.npcName + " (Bàn #" + order.tableId + "): *Đang uống...*").formatted(Formatting.GREEN));
                        } else {
                            villager.getNavigation().startMovingTo(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5, 0.8);
                        }
                    }
                    case DRINKING -> {
                        
                        order.drinkTicks -= 15;
                        world.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.NEUTRAL, 0.9f, 0.9f + RANDOM.nextFloat() * 0.25f);
                        world.spawnParticles(ParticleTypes.SPLASH, order.tablePos.getX() + 0.5, order.tablePos.getY() + 1.25, order.tablePos.getZ() + 0.5, 4, 0.15, 0.15, 0.15, 0.05);
                        if (order.drinkTicks <= 0) {
                            if (order.tableCupId != null) {
                                Entity tc = world.getEntity(order.tableCupId);
                                if (tc != null) tc.discard();
                                order.tableCupId = null;
                            }
                            unseatVillager(world, villager, order);
                            if (RANDOM.nextInt(4) == 0) {
                                order.stage = CustomerStage.DINE_AND_DASH;
                                order.dineAndDash = true;
                                order.dashTicks = 0;
                                villager.setCustomName(Text.literal("💨 " + order.npcName + " - ĂN QUỴT! (Đánh bằng Gậy Đòi Nợ!)").formatted(Formatting.RED, Formatting.BOLD));
                                villager.playSound(SoundEvents.ENTITY_VILLAGER_NO, 1.2f, 1.0f);
                                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                                    p.sendMessage(Text.literal("🚨 " + order.npcName + " (Bàn #" + order.tableId + ") uống hết rồi định ĂN QUỴT! Cầm Gậy Đòi Nợ 3D đánh nó ngay!").formatted(Formatting.RED, Formatting.BOLD), false);
                                }
                            } else {
                                order.stage = CustomerStage.GOING_TO_PAY;
                                villager.setCustomName(Text.literal("💵 " + order.npcName + " (Đang lại quầy trả tiền)").formatted(Formatting.YELLOW));
                                BlockPos paySpot = order.branchOrigin.add(0, 0, -1);
                                villager.getNavigation().startMovingTo(paySpot.getX() + 0.5, paySpot.getY(), paySpot.getZ() + 0.5, 0.85);
                            }
                        }
                    }
                    case GOING_TO_PAY -> {
                        BlockPos paySpot = order.branchOrigin.add(0, 0, -1);
                        double distSq = villager.squaredDistanceTo(paySpot.getX() + 0.5, paySpot.getY(), paySpot.getZ() + 0.5);
                        if (distSq <= 4.5) {
                            villager.getNavigation().stop();
                            payAndFinish(server, world, villager, order, null, 0);
                            cit.remove();
                        } else {
                            villager.getNavigation().startMovingTo(paySpot.getX() + 0.5, paySpot.getY(), paySpot.getZ() + 0.5, 0.85);
                        }
                    }
                    case DINE_AND_DASH -> {
                        order.dashTicks += 15;
                        Vec3d away = villager.getPos().subtract(order.branchOrigin.getX() + 0.5, order.branchOrigin.getY(), order.branchOrigin.getZ() + 0.5).normalize();
                        if (away.lengthSquared() < 0.01) away = new Vec3d(0, 0, -1);
                        BlockPos fleePos = villager.getBlockPos().add((int) (away.x * 10), 0, (int) (away.z * 10));
                        villager.getNavigation().startMovingTo(fleePos.getX(), fleePos.getY(), fleePos.getZ(), 1.15);

                        if (custBranch != null && custBranch.hasGuard && order.dashTicks >= 30) {
                            world.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.NEUTRAL, 1.2f, 1.0f);
                            world.spawnParticles(ParticleTypes.CRIT, villager.getX(), villager.getY() + 1.2, villager.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
                            payAndFinish(server, world, villager, order, null, 2);
                            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                                p.sendMessage(Text.literal("🛡 Bảo vệ đã tóm gọn kẻ ăn quỵt " + order.npcName + " và thu hồi tiền (+$2 USD thưởng)!").formatted(Formatting.GREEN), false);
                            }
                            cit.remove();
                        } else if (order.dashTicks >= 360) {
                            villager.setCustomName(Text.literal(order.npcName).formatted(Formatting.GRAY));
                            cit.remove();
                        }
                    }
                }
            }
        }

        // Chỉ mời khách khi Chi nhánh đang MỞ CỬA (b.isOpen == true) và còn bàn trống
        for (BranchData b : state.branches) {
            if (!b.isOpen) continue;
            int maxTables = getMaxTables(b.level);
            int maxCustomers = (b.level == 1 ? 4 : (b.level == 2 ? 8 : 14)) + (state.hasMarketing ? 3 : 0);

            if (tickCounter % 160 == 0 && b.customersToday < maxCustomers) {
                int freeTable = findFreeTable(b.id, maxTables);
                if (freeTable > 0) {
                    Box search = new Box(b.origin).expand(52);
                    List<VillagerEntity> villagers = world.getEntitiesByClass(VillagerEntity.class, search,
                            v -> !v.isAiDisabled() && !CUSTOMERS.containsKey(v.getUuid()) && !(v.hasCustomName() && v.getCustomName().getString().contains("Quản Lý")));
                    if (!villagers.isEmpty()) {
                        VillagerEntity buyer = villagers.get(0);
                        boolean vip = RANDOM.nextInt(state.hasMarketing ? 4 : 8) == 0;
                        String npcName = VILLAGER_NAMES[RANDOM.nextInt(VILLAGER_NAMES.length)];
                        BlockPos[] tc = getTableAndChairPos(b.origin, freeTable);
                        CustomerOrder order = new CustomerOrder(b.id, b.origin, npcName, vip, freeTable, tc[0], tc[1]);
                        CUSTOMERS.put(buyer.getUuid(), order);
                        buyer.setCustomName(Text.literal((vip ? "⭐ " : "🚶 ") + npcName + " -> Bàn #" + freeTable).formatted(vip ? Formatting.GOLD : Formatting.WHITE));
                        buyer.setCustomNameVisible(true);
                        buyer.getNavigation().startMovingTo(tc[1].getX() + 0.5, tc[1].getY(), tc[1].getZ() + 0.5, 0.75);
                        b.customersToday++;
                        state.markDirty();
                        updateHud(state);
                    }
                }
            }

            if (b.hasStaff && tickCounter % 60 == 0) {
                for (Map.Entry<UUID, CustomerOrder> e : CUSTOMERS.entrySet()) {
                    CustomerOrder o = e.getValue();
                    if (o.branchId == b.id && o.stage == CustomerStage.WAITING_FOR_COFFEE) {
                        Entity ent = world.getEntity(e.getKey());
                        if (ent instanceof VillagerEntity v) {
                            o.stage = CustomerStage.DRINKING;
                            o.drinkTicks = 90;
                            spawnTableCup(world, o);
                            v.setCustomName(Text.literal("😋 " + o.npcName + " (Nhân viên đã phục vụ Bàn #" + o.tableId + ")").formatted(Formatting.GREEN));
                            break;
                        }
                    }
                }
            }

            if (b.hasFactory && tickCounter % 600 == 0) {
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                    p.getInventory().insertStack(new ItemStack(ModItems.LAURA_COFFEE_PACKET, 1));
                    p.sendMessage(Text.literal("🏭 Chi nhánh #" + b.id + " vừa sản xuất +1 Gói Laura Coffee!").formatted(Formatting.GOLD), true);
                }
            }
        }
    }

    private static int getMaxTables(int level) {
        return level == 1 ? 2 : (level == 2 ? 4 : 6);
    }

    private static int findFreeTable(int branchId, int maxTables) {
        for (int t = 1; t <= maxTables; t++) {
            int finalT = t;
            boolean occupied = CUSTOMERS.values().stream().anyMatch(o -> o.branchId == branchId && o.tableId == finalT);
            if (!occupied) return t;
        }
        return -1;
    }

    private static BlockPos[] getTableAndChairPos(BlockPos origin, int tableId) {
        return switch (tableId) {
            case 1 -> new BlockPos[]{origin.add(-3, 0, -6), origin.add(-2, 0, -6)};
            case 2 -> new BlockPos[]{origin.add(3, 0, -6), origin.add(2, 0, -6)};
            case 3 -> new BlockPos[]{origin.add(-4, 0, -2), origin.add(-3, 0, -2)};
            case 4 -> new BlockPos[]{origin.add(4, 0, -2), origin.add(3, 0, -2)};
            case 5 -> new BlockPos[]{origin.add(-5, 0, -6), origin.add(-6, 0, -6)};
            default -> new BlockPos[]{origin.add(5, 0, -6), origin.add(6, 0, -6)};
        };
    }

    private static void seatVillager(ServerWorld world, VillagerEntity villager, CustomerOrder order) {
        villager.setAiDisabled(true);
        villager.refreshPositionAndAngles(order.chairPos.getX() + 0.5, order.chairPos.getY(), order.chairPos.getZ() + 0.5,
                (order.tablePos.getX() < order.chairPos.getX()) ? 90.0f : -90.0f, 0.0f);
    }

    private static void unseatVillager(ServerWorld world, VillagerEntity villager, CustomerOrder order) {
        villager.setAiDisabled(false);
    }

    private static void spawnTableCup(ServerWorld world, CustomerOrder order) {
        if (order.tableCupId != null && world.getEntity(order.tableCupId) != null) return;
        ArmorStandEntity cup = new ArmorStandEntity(world, order.tablePos.getX() + 0.5, order.tablePos.getY() + 0.28, order.tablePos.getZ() + 0.5);
        cup.setInvisible(true);
        cup.setNoGravity(true);
        cup.setInvulnerable(true);
        cup.setSilent(true);
        cup.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.LAURA_COFFEE_CUP));
        cup.setMarker(true);
        cup.addCommandTag("laura_table_cup");
        world.spawnEntity(cup);
        order.tableCupId = cup.getUuid();
    }

    private static void cleanupOrderEntities(ServerWorld world, CustomerOrder order) {
        if (order.seatEntityId != null) {
            Entity e = world.getEntity(order.seatEntityId);
            if (e != null) e.discard();
        }
        if (order.tableCupId != null) {
            Entity e = world.getEntity(order.tableCupId);
            if (e != null) e.discard();
        }
    }

    public static int countInventoryUsd(ServerPlayerEntity player) {
        int total = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.isOf(ModItems.CASH_BILL)) {
                total += st.getCount();
            }
        }
        return total;
    }

    public static boolean spendInventoryUsd(ServerPlayerEntity player, int cost) {
        if (player.getAbilities().creativeMode) return true;
        if (countInventoryUsd(player) < cost) return false;
        int remaining = cost;
        for (int i = 0; i < player.getInventory().size() && remaining > 0; i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.isOf(ModItems.CASH_BILL)) {
                int take = Math.min(remaining, st.getCount());
                st.decrement(take);
                remaining -= take;
            }
        }
        return true;
    }

    public static void placePastry(ServerWorld world, ServerPlayerEntity player, BlockPos blockPos, ItemStack stack) {
        ArmorStandEntity pastry = new ArmorStandEntity(world, blockPos.getX() + 0.5, blockPos.getY() + 0.22, blockPos.getZ() + 0.5);
        pastry.setInvisible(true);
        pastry.setNoGravity(true);
        pastry.setInvulnerable(true);
        pastry.setSilent(true);
        pastry.equipStack(EquipmentSlot.HEAD, new ItemStack(stack.getItem()));
        pastry.setMarker(true);
        pastry.addCommandTag("laura_placed_pastry");
        world.spawnEntity(pastry);
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        world.playSound(null, blockPos, SoundEvents.BLOCK_CAKE_ADD_CANDLE, SoundCategory.BLOCKS, 1.0f, 1.2f);
        player.sendMessage(Text.literal("🍰 Đã bày bánh ngọt 3D lên bàn!").formatted(Formatting.LIGHT_PURPLE), true);
    }

    public static void placeCoffeeCup(ServerWorld world, ServerPlayerEntity player, BlockPos blockPos, ItemStack stack) {
        ArmorStandEntity cup = new ArmorStandEntity(world, blockPos.getX() + 0.5, blockPos.getY() + 0.22, blockPos.getZ() + 0.5);
        cup.setInvisible(true);
        cup.setNoGravity(true);
        cup.setInvulnerable(true);
        cup.setSilent(true);
        cup.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.LAURA_COFFEE_CUP));
        cup.setMarker(true);
        cup.addCommandTag("laura_placed_cup");
        cup.setCustomName(Text.literal("☕ Ly Laura Coffee").formatted(Formatting.GOLD));
        cup.setCustomNameVisible(false);
        world.spawnEntity(cup);
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        world.playSound(null, blockPos, SoundEvents.BLOCK_GLASS_PLACE, SoundCategory.BLOCKS, 1.0f, 1.15f);
        player.sendMessage(Text.literal("☕ Đã đặt ly cà phê lên bàn! Bấm Chuông 3D để gọi khách ra lấy!").formatted(Formatting.GREEN), true);
    }

    private static void checkExclusiveEggPick(ServerPlayerEntity player, ShopState state) {
        Item chosen = null;
        for (int i = 0; i < player.getInventory().size(); i++) {
            Item item = player.getInventory().getStack(i).getItem();
            if (item instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                chosen = item;
                break;
            }
        }
        if (chosen != null) {
            state.styleLocked = true;
            state.selectedStyle = ((ShopEggItem) chosen).getStyle().name();
            state.markDirty();
            removeAllStarterEggs(player, chosen);
            player.sendMessage(Text.literal("✔ Đã chọn " + ((ShopEggItem) chosen).getStyle().getDisplayName() + "! 2 kiểu kia đã biến mất. Gõ 'da san sang' lên chat để tới làng!").formatted(Formatting.YELLOW), false);
        }
    }

    private static void removeAllStarterEggs(ServerPlayerEntity player, Item keep) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.getItem() instanceof ShopEggItem egg && !egg.isBranchEgg() && st.getItem() != keep) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }
        ServerWorld world = player.getServerWorld();
        BlockPos pPos = player.getBlockPos();
        for (int x = -6; x <= 6; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -6; z <= 6; z++) {
                    if (world.getBlockEntity(pPos.add(x, y, z)) instanceof ChestBlockEntity chest) {
                        for (int s = 0; s < chest.size(); s++) {
                            if (chest.getStack(s).getItem() instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                                chest.setStack(s, ItemStack.EMPTY);
                            }
                        }
                    }
                }
            }
        }
    }

    public static ActionResult onUseBlock(PlayerEntity player, World world, Hand hand, net.minecraft.util.hit.BlockHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) {
            return ActionResult.PASS;
        }
        BlockPos pos = hitResult.getBlockPos();
        if (world.getBlockState(pos).isOf(Blocks.BELL) && !sp.isSneaking()) {
            BranchData b = findNearestBranch(sp.getServer(), pos);
            if (b != null && b.origin.getSquaredDistance(pos) <= 64) {
                openBellMenu(sp, b);
                return ActionResult.SUCCESS;
            }
        }
        return ActionResult.PASS;
    }

    public static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) {
            return ActionResult.PASS;
        }

        // 1. Bấm chuột phải vào Bảng 3D MỞ/ĐÓNG trước cửa quán -> Chạy animation lật 180 độ!
        if (entity instanceof ArmorStandEntity stand && (stand.getCommandTags().contains("laura_sign")
                || (stand.hasCustomName() && (stand.getCustomName().getString().contains("Bảng MỞ / ĐÓNG")
                || stand.getCustomName().getString().contains("ĐANG MỞ CỬA")
                || stand.getCustomName().getString().contains("ĐÃ ĐÓNG CỬA"))))) {
            if (SIGN_FLIPS.containsKey(stand.getUuid())) {
                return ActionResult.SUCCESS;
            }
            BranchData b = findNearestBranch(sp.getServer(), stand.getBlockPos());
            if (b != null) {
                b.isOpen = !b.isOpen;
                ShopState.get(sp.getServer()).markDirty();
                SIGN_FLIPS.put(stand.getUuid(), new SignFlipAnim(stand.getUuid(), b.isOpen));
                stand.setCustomName(Text.literal((b.isOpen ? "🪧 ĐANG MỞ CỬA CN #" : "🪧 ĐÃ ĐÓNG CỬA CN #") + b.id + " (Chuột Phải)")
                        .formatted(b.isOpen ? Formatting.GREEN : Formatting.RED, Formatting.BOLD));
                world.playSound(null, stand.getBlockPos(), SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 1.0f, 1.1f);
                sp.sendMessage(Text.literal((b.isOpen ? "🟢 Đã MỞ CỬA Chi Nhánh #" : "🔴 Đã ĐÓNG CỬA Chi Nhánh #") + b.id + "!").formatted(b.isOpen ? Formatting.GREEN : Formatting.RED), true);
            }
            return ActionResult.SUCCESS;
        }

        // 1b. Bấm chuột phải vào Chuông Gọi Món 3D trên quầy -> Mở Menu chọn Bàn!
        if (entity instanceof ArmorStandEntity stand && (stand.getCommandTags().contains("laura_bell")
                || (stand.hasCustomName() && stand.getCustomName().getString().contains("Chuông Gọi Món")))) {
            BranchData b = findNearestBranch(sp.getServer(), stand.getBlockPos());
            if (b != null) {
                openBellMenu(sp, b);
            }
            return ActionResult.SUCCESS;
        }

        if (!(entity instanceof VillagerEntity villager)) return ActionResult.PASS;

        // 2a. Bấm vào Cô Tư Tạp Hóa Nguyên Liệu
        if (villager.hasCustomName() && villager.getCustomName().getString().contains("Cô Tư")) {
            openIngredientShopMenu(sp);
            return ActionResult.SUCCESS;
        }

        // 2b. Bấm vào Quản Lý sau quán
        if (villager.hasCustomName() && villager.getCustomName().getString().contains("Quản Lý")) {
            BranchData nearest = findNearestBranch(sp.getServer(), villager.getBlockPos());
            if (nearest != null) openUpgradeMenu(sp, nearest);
            return ActionResult.SUCCESS;
        }

        // 3. Giao trực tiếp ly cà phê nếu khách đang ngồi đợi
        CustomerOrder order = CUSTOMERS.get(villager.getUuid());
        if (order != null && order.stage == CustomerStage.WAITING_FOR_COFFEE && sp.getMainHandStack().isOf(ModItems.LAURA_COFFEE_CUP)) {
            if (!sp.getAbilities().creativeMode) sp.getMainHandStack().decrement(1);
            order.stage = CustomerStage.DRINKING;
            order.drinkTicks = 105;
            spawnTableCup((ServerWorld) world, order);
            villager.setCustomName(Text.literal("😋 " + order.npcName + " (Bàn #" + order.tableId + "): *Đang uống...*").formatted(Formatting.GREEN));
            sp.sendMessage(Text.literal("☕ Đã đưa ly cho " + order.npcName + " ở Bàn #" + order.tableId + "!").formatted(Formatting.GREEN), true);
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    public static ActionResult onAttackEntity(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        if (entity instanceof VillagerEntity villager && sp.getMainHandStack().isOf(ModItems.DEBT_STICK)) {
            CustomerOrder order = CUSTOMERS.get(villager.getUuid());
            if (order != null && order.dineAndDash) {
                ServerWorld sw = (ServerWorld) world;
                Vec3d kb = villager.getPos().subtract(sp.getPos()).normalize();
                villager.takeKnockback(0.65f, -kb.x, -kb.z);
                sw.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS, 1.0f, 1.0f);
                sw.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_VILLAGER_HURT, SoundCategory.NEUTRAL, 1.0f, 1.1f);
                sw.spawnParticles(ParticleTypes.CRIT, villager.getX(), villager.getY() + 1.2, villager.getZ(), 10, 0.3, 0.3, 0.3, 0.2);
                payAndFinish(sp.getServer(), sw, villager, order, sp, 3);
                CUSTOMERS.remove(villager.getUuid());
                sp.sendMessage(Text.literal("💥 Đòi nợ thành công " + order.npcName + " (+$3 USD tiền phạt)!").formatted(Formatting.GOLD, Formatting.BOLD), true);
                return ActionResult.SUCCESS;
            }
        }
        return ActionResult.PASS;
    }

    private static void openBellMenu(ServerPlayerEntity player, BranchData b) {
        SimpleInventory menuInv = new SimpleInventory(27);
        int maxTables = getMaxTables(b.level);
        for (int i = 0; i < 27; i++) {
            menuInv.setStack(i, new ItemStack(Items.BLACK_STAINED_GLASS_PANE).setCustomName(Text.literal(" ")));
        }
        for (int t = 1; t <= maxTables; t++) {
            int finalT = t;
            CustomerOrder waiting = CUSTOMERS.values().stream()
                    .filter(o -> o.branchId == b.id && o.tableId == finalT && o.stage == CustomerStage.WAITING_FOR_COFFEE)
                    .findFirst().orElse(null);
            int slot = 9 + t;
            if (waiting != null) {
                ItemStack icon = new ItemStack(ModItems.LAURA_COFFEE_CUP);
                icon.setCustomName(Text.literal("🔔 Gọi Bàn #" + t + " - " + waiting.npcName + (waiting.vip ? " [VIP]" : "")).formatted(Formatting.GREEN, Formatting.BOLD));
                menuInv.setStack(slot, icon);
            } else {
                ItemStack empty = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
                empty.setCustomName(Text.literal("Bàn #" + t + " (Trống / Đang uống)").formatted(Formatting.GRAY));
                menuInv.setStack(slot, empty);
            }
        }
        player.openHandledScreen(new SimpleNamedScreenHandlerFactory((syncId, inv, p) ->
                new GenericContainerScreenHandler(ScreenHandlerType.GENERIC_9X3, syncId, inv, menuInv, 3) {
                    @Override
                    public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity clicker) {
                        if (!clicker.getWorld().isClient && clicker instanceof ServerPlayerEntity sp && slotIndex >= 10 && slotIndex <= 15) {
                            int tableId = slotIndex - 9;
                            if (tableId <= getMaxTables(b.level)) {
                                ringBellForTable(sp, b, tableId);
                            }
                            sp.closeHandledScreen();
                        }
                    }

                    @Override
                    public ItemStack quickMove(PlayerEntity p2, int slot) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean canUse(PlayerEntity p2) {
                        return true;
                    }
                },
                Text.literal("🔔 Chuông Gọi Món - CN #" + b.id)
        ));
    }

    public static void ringBellForTable(ServerPlayerEntity player, BranchData b, int tableId) {
        ServerWorld world = player.getServerWorld();
        world.playSound(null, b.origin, SoundEvents.BLOCK_BELL_USE, SoundCategory.BLOCKS, 1.5f, 1.2f);
        CustomerOrder target = CUSTOMERS.values().stream()
                .filter(o -> o.branchId == b.id && o.tableId == tableId && o.stage == CustomerStage.WAITING_FOR_COFFEE)
                .findFirst().orElse(null);
        if (target == null) {
            player.sendMessage(Text.literal("🔔 Bàn #" + tableId + " hiện chưa có khách đang đợi nước!").formatted(Formatting.GRAY), true);
            return;
        }
        List<ArmorStandEntity> cups = world.getEntitiesByClass(ArmorStandEntity.class, new Box(b.origin).expand(8),
                a -> a.getCommandTags().contains("laura_placed_cup"));
        if (cups.isEmpty()) {
            player.sendMessage(Text.literal("⚠ Chưa có ly cà phê đặt trên quầy! Giữ Shift + Chuột Phải ly cà phê lên bàn/quầy trước!").formatted(Formatting.YELLOW), false);
            return;
        }
        ArmorStandEntity cup = cups.get(0);
        target.targetCupId = cup.getUuid();
        target.stage = CustomerStage.GOING_TO_PICKUP;
        for (Map.Entry<UUID, CustomerOrder> e : CUSTOMERS.entrySet()) {
            if (e.getValue() == target) {
                Entity ent = world.getEntity(e.getKey());
                if (ent instanceof VillagerEntity v) {
                    unseatVillager(world, v, target);
                    v.setCustomName(Text.literal("🚶 " + target.npcName + " (Ra quầy lấy ly)").formatted(Formatting.AQUA));
                    v.getNavigation().startMovingTo(cup.getX(), b.origin.getY(), cup.getZ(), 0.85);
                }
                break;
            }
        }
        player.sendMessage(Text.literal("🔔 Đã bấm chuông gọi Bàn #" + tableId + " (" + target.npcName + ") ra lấy cà phê!").formatted(Formatting.GREEN), true);
    }

    private static BranchData findNearestBranch(MinecraftServer server, BlockPos pos) {
        if (server == null) return null;
        ShopState state = ShopState.get(server);
        return state.branches.stream()
                .min(Comparator.comparingDouble(b -> b.origin.getSquaredDistance(pos)))
                .orElse(null);
    }

    private static void payAndFinish(MinecraftServer server, ServerWorld world, VillagerEntity villager, CustomerOrder order, ServerPlayerEntity seller, int bonusUsd) {
        // Nếu trên bàn có bánh ngọt 3D, khách ăn kèm bánh và trả thêm +$4 USD!
        List<ArmorStandEntity> pastries = world.getEntitiesByClass(ArmorStandEntity.class, new Box(order.tablePos).expand(1.5),
                a -> a.getCommandTags().contains("laura_placed_pastry"));
        int pastryTip = 0;
        if (!pastries.isEmpty()) {
            pastries.get(0).discard();
            pastryTip = 4;
        }
        int reward = (order.vip ? 15 : 5) + pastryTip + bonusUsd;
        ItemStack bill = new ItemStack(ModItems.CASH_BILL, reward);
        if (seller != null) {
            if (!seller.getInventory().insertStack(bill)) seller.dropItem(bill, false);
        } else {
            ServerPlayerEntity nearest = server.getPlayerManager().getPlayerList().stream()
                    .min(Comparator.comparingDouble(p -> p.squaredDistanceTo(villager))).orElse(null);
            if (nearest != null && nearest.squaredDistanceTo(villager) <= 400) {
                if (!nearest.getInventory().insertStack(bill)) villager.dropStack(bill);
            } else {
                villager.dropStack(bill);
            }
        }
        villager.setCustomName(Text.literal(order.npcName).formatted(Formatting.GRAY));
        world.spawnParticles(ParticleTypes.HEART, villager.getX(), villager.getY() + 1.8, villager.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        world.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.NEUTRAL, 1.0f, 1.2f);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.sendMessage(Text.literal("💵 " + order.npcName + " (Bàn #" + order.tableId + ") đã trả +$" + reward + " USD" + (pastryTip > 0 ? " (gồm bánh ngọt!)" : "!")).formatted(Formatting.GREEN), true);
        }
    }

    private static void openIngredientShopMenu(ServerPlayerEntity player) {
        SimpleInventory inv = new SimpleInventory(27);
        for (int i = 0; i < 27; i++) inv.setStack(i, new ItemStack(Items.BLACK_STAINED_GLASS_PANE).setCustomName(Text.literal(" ")));

        // Hàng 2: Đồ pha chế cà phê & xô nước / xô trống
        inv.setStack(10, new ItemStack(Items.GLASS, 7).setCustomName(Text.literal("🪟 7x Kính (Chế Cốc Rẻ) - $1 USD").formatted(Formatting.AQUA, Formatting.BOLD)));
        inv.setStack(11, new ItemStack(ModItems.GLASS_CUP, 1).setCustomName(Text.literal("🥛 1x Cốc Thủy Tinh (Mua Sẵn) - $3 USD").formatted(Formatting.WHITE, Formatting.BOLD)));
        inv.setStack(12, new ItemStack(Items.COCOA_BEANS, 4).setCustomName(Text.literal("🫘 4x Hạt Ca Cao - $2 USD").formatted(Formatting.GOLD, Formatting.BOLD)));
        inv.setStack(13, new ItemStack(Items.GOLD_INGOT, 1).setCustomName(Text.literal("🥇 1x Thỏi Vàng (Chế Hộp Cà Phê) - $2 USD").formatted(Formatting.YELLOW, Formatting.BOLD)));
        inv.setStack(14, new ItemStack(Items.STICK, 1).setCustomName(Text.literal("🥢 1x Que Khuấy (Dùng Vĩnh Viễn) - $1 USD").formatted(Formatting.GREEN, Formatting.BOLD)));
        inv.setStack(15, new ItemStack(Items.BUCKET, 1).setCustomName(Text.literal("🪣 1x Xô Trống (Rẻ, Tự Đi Múc Nước) - $2 USD").formatted(Formatting.GRAY, Formatting.BOLD)));
        inv.setStack(16, new ItemStack(Items.WATER_BUCKET, 1).setCustomName(Text.literal("💧 1x Xô Nước (Có Sẵn Nước) - $4 USD").formatted(Formatting.BLUE, Formatting.BOLD)));

        // Hàng 3: Nguyên liệu làm bánh & Bánh ngọt 3D
        inv.setStack(19, new ItemStack(Items.SUGAR, 4).setCustomName(Text.literal("🧂 4x Đường (Làm Bánh) - $1 USD").formatted(Formatting.WHITE, Formatting.BOLD)));
        inv.setStack(20, new ItemStack(Items.WHEAT, 4).setCustomName(Text.literal("🌾 4x Lúa Mì (Làm Bánh) - $1 USD").formatted(Formatting.YELLOW, Formatting.BOLD)));
        inv.setStack(21, new ItemStack(Items.SWEET_BERRIES, 4).setCustomName(Text.literal("🍓 4x Quả Mọng (Làm Macaron) - $1 USD").formatted(Formatting.RED, Formatting.BOLD)));
        inv.setStack(22, new ItemStack(Items.MILK_BUCKET, 1).setCustomName(Text.literal("🥛 1x Xô Sữa (Làm Mochi) - $2 USD").formatted(Formatting.WHITE, Formatting.BOLD)));
        inv.setStack(23, new ItemStack(ModItems.MACARON, 1).setCustomName(Text.literal("🩷 Bánh Macaron 3D (Sẵn) - $4 USD").formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD)));
        inv.setStack(24, new ItemStack(ModItems.MOCHI, 1).setCustomName(Text.literal("🍡 Bánh Mochi 3D (Sẵn) - $4 USD").formatted(Formatting.GREEN, Formatting.BOLD)));
        inv.setStack(25, new ItemStack(ModItems.TIRAMISU, 1).setCustomName(Text.literal("🍰 Bánh Tiramisu 3D (Sẵn) - $5 USD").formatted(Formatting.GOLD, Formatting.BOLD)));

        player.openHandledScreen(new SimpleNamedScreenHandlerFactory((syncId, pInv, p) ->
                new GenericContainerScreenHandler(ScreenHandlerType.GENERIC_9X3, syncId, pInv, inv, 3) {
                    @Override
                    public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity clicker) {
                        if (!clicker.getWorld().isClient && clicker instanceof ServerPlayerEntity sp) {
                            int cost = switch (slotIndex) {
                                case 10, 14, 19, 20, 21 -> 1;
                                case 12, 13, 15, 22 -> 2;
                                case 11 -> 3;
                                case 16, 23, 24 -> 4;
                                case 25 -> 5;
                                default -> 0;
                            };
                            ItemStack reward = switch (slotIndex) {
                                case 10 -> new ItemStack(Items.GLASS, 7);
                                case 11 -> new ItemStack(ModItems.GLASS_CUP, 1);
                                case 12 -> new ItemStack(Items.COCOA_BEANS, 4);
                                case 13 -> new ItemStack(Items.GOLD_INGOT, 1);
                                case 14 -> new ItemStack(Items.STICK, 1);
                                case 15 -> new ItemStack(Items.BUCKET, 1);
                                case 16 -> new ItemStack(Items.WATER_BUCKET, 1);
                                case 19 -> new ItemStack(Items.SUGAR, 4);
                                case 20 -> new ItemStack(Items.WHEAT, 4);
                                case 21 -> new ItemStack(Items.SWEET_BERRIES, 4);
                                case 22 -> new ItemStack(Items.MILK_BUCKET, 1);
                                case 23 -> new ItemStack(ModItems.MACARON, 1);
                                case 24 -> new ItemStack(ModItems.MOCHI, 1);
                                case 25 -> new ItemStack(ModItems.TIRAMISU, 1);
                                default -> ItemStack.EMPTY;
                            };
                            if (cost > 0 && !reward.isEmpty()) {
                                if (spendInventoryUsd(sp, cost)) {
                                    if (!sp.getInventory().insertStack(reward)) sp.dropItem(reward, false);
                                    sp.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
                                    sp.sendMessage(Text.literal("🛒 Đã mua " + reward.getName().getString() + " (-$" + cost + " USD)!").formatted(Formatting.GREEN), true);
                                } else {
                                    sp.sendMessage(Text.literal("✖ Không đủ tiền trong túi đồ (cần $" + cost + " USD)!").formatted(Formatting.RED), true);
                                }
                            }
                        }
                    }
                    @Override public ItemStack quickMove(PlayerEntity p2, int s) { return ItemStack.EMPTY; }
                    @Override public boolean canUse(PlayerEntity p2) { return true; }
                },
                Text.literal("🛒 Tạp Hóa Nguyên Liệu Cô Tư ($" + countInventoryUsd(player) + " USD)")
        ));
    }

    private static void openUpgradeMenu(ServerPlayerEntity player, BranchData b) {
        int bagUsd = countInventoryUsd(player);
        int upgCost = b.level == 1 ? 60 : 150;
        player.sendMessage(Text.literal("════ ⚙ NHÀ BẾP & QUẢN LÝ CN #" + b.id + " (Trong túi: $" + bagUsd + " USD) ════").formatted(Formatting.GOLD, Formatting.BOLD), false);

        player.sendMessage(Text.literal("1. Nâng Cấp Quán -> Cấp " + (b.level + 1) + " ($" + upgCost + " USD) ")
                .append(btn(b.level >= 3 ? "[ TỐI ĐA ]" : "[ MUA ]", "/laurashop branch " + b.id + " upgrade")), false);
        player.sendMessage(Text.literal("2. Mua Máy Pha Siêu Tốc 5 Ly ($45 USD) ")
                .append(btn("[ MUA ]", "/laurashop branch " + b.id + " brewer")), false);
        player.sendMessage(Text.literal("3. Lắp Máy Sản Xuất Cà Phê ($110 USD) ")
                .append(btn(b.hasFactory ? "[ ĐÃ CÓ ]" : "[ MUA ]", "/laurashop branch " + b.id + " factory")), false);
        player.sendMessage(Text.literal("4. Thuê Nhân Viên Bán Hàng CN #" + b.id + " ($80 USD) ")
                .append(btn(b.hasStaff ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " staff")), false);
        player.sendMessage(Text.literal("5. Thuê Bảo Vệ Bắt Ăn Quỵt CN #" + b.id + " ($75 USD) ")
                .append(btn(b.hasGuard ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " guard")), false);
        player.sendMessage(Text.literal("6. Quảng Cáo Thu Hút Khách VIP ($120 USD) ")
                .append(btn(ShopState.get(player.getServer()).hasMarketing ? "[ ĐÃ BẬT ]" : "[ MUA ]", "/laurashop branch " + b.id + " marketing")), false);
        player.sendMessage(Text.literal("7. Mở Chi Nhánh Mới quanh làng ($200 USD) ")
                .append(btn("[ MUA TRỨNG CN ]", "/laurashop branch " + b.id + " newbranch")), false);
    }

    private static MutableText btn(String label, String cmd) {
        return Text.literal(label).formatted(Formatting.GREEN, Formatting.BOLD)
                .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
    }

    public static void handleBranchAction(ServerPlayerEntity player, int branchId, String action) {
        ShopState state = ShopState.get(player.getServer());
        BranchData b = state.branches.stream().filter(x -> x.id == branchId).findFirst().orElse(null);
        if (b == null) return;
        ServerWorld world = player.getServerWorld();

        switch (action) {
            case "upgrade" -> {
                if (b.level >= 3) { player.sendMessage(Text.literal("✔ Chi nhánh đã đạt cấp tối đa!").formatted(Formatting.YELLOW), false); return; }
                int cost = b.level == 1 ? 60 : 150;
                if (!spendInventoryUsd(player, cost)) { player.sendMessage(Text.literal("✖ Cần $" + cost + " USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                b.level++;
                ShopBuilder.buildShop(world, b.origin, ShopStyle.valueOf(b.style), b.level, b.id);
                player.sendMessage(Text.literal("★ Đã nâng cấp Chi Nhánh #" + b.id + " lên Cấp " + b.level + "!").formatted(Formatting.GOLD, Formatting.BOLD), false);
            }
            case "brewer" -> {
                if (!spendInventoryUsd(player, 45)) { player.sendMessage(Text.literal("✖ Cần $45 USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                player.getInventory().insertStack(new ItemStack(ModItems.COFFEE_BREWER_ITEM));
                player.sendMessage(Text.literal("☕ Đã mua Máy Pha Siêu Tốc 5 Ly!").formatted(Formatting.GREEN), false);
            }
            case "factory" -> {
                if (b.hasFactory) { player.sendMessage(Text.literal("✔ Đã có Máy Sản Xuất!").formatted(Formatting.YELLOW), false); return; }
                if (!spendInventoryUsd(player, 110)) { player.sendMessage(Text.literal("✖ Cần $110 USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                b.hasFactory = true;
                player.getInventory().insertStack(new ItemStack(ModItems.COFFEE_FACTORY_ITEM));
                player.sendMessage(Text.literal("🏭 Đã lắp Máy Sản Xuất cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "staff" -> {
                if (b.hasStaff) { player.sendMessage(Text.literal("✔ Chi nhánh đã có Nhân Viên!").formatted(Formatting.YELLOW), false); return; }
                if (!spendInventoryUsd(player, 80)) { player.sendMessage(Text.literal("✖ Cần $80 USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                b.hasStaff = true;
                VillagerEntity staff = EntityType.VILLAGER.create(world);
                if (staff != null) {
                    staff.refreshPositionAndAngles(b.origin.getX() - 1.5, b.origin.getY(), b.origin.getZ() + 1.5, 0, 0);
                    staff.setAiDisabled(true);
                    staff.setInvulnerable(true);
                    staff.setVillagerData(staff.getVillagerData().withProfession(VillagerProfession.CLERIC));
                    staff.setCustomName(Text.literal("☕ Nhân Viên CN #" + b.id).formatted(Formatting.AQUA));
                    staff.setCustomNameVisible(true);
                    world.spawnEntity(staff);
                }
                player.sendMessage(Text.literal("👤 Đã thuê Nhân Viên cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "guard" -> {
                if (b.hasGuard) { player.sendMessage(Text.literal("✔ Chi nhánh đã có Bảo Vệ!").formatted(Formatting.YELLOW), false); return; }
                if (!spendInventoryUsd(player, 75)) { player.sendMessage(Text.literal("✖ Cần $75 USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                b.hasGuard = true;
                IronGolemEntity golem = EntityType.IRON_GOLEM.create(world);
                if (golem != null) {
                    golem.refreshPositionAndAngles(b.origin.getX() + 3.5, b.origin.getY(), b.origin.getZ() - 5.5, 0, 0);
                    golem.setPlayerCreated(true);
                    golem.setCustomName(Text.literal("🛡 Bảo Vệ Laura CN #" + b.id).formatted(Formatting.BLUE, Formatting.BOLD));
                    golem.setCustomNameVisible(true);
                    world.spawnEntity(golem);
                }
                player.sendMessage(Text.literal("🛡 Đã thuê Bảo Vệ cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "marketing" -> {
                if (state.hasMarketing) { player.sendMessage(Text.literal("✔ Đã bật Marketing!").formatted(Formatting.YELLOW), false); return; }
                if (!spendInventoryUsd(player, 120)) { player.sendMessage(Text.literal("✖ Cần $120 USD trong túi đồ!").formatted(Formatting.RED), false); return; }
                state.hasMarketing = true;
                player.sendMessage(Text.literal("📢 Đã chạy Marketing toàn chuỗi quán!").formatted(Formatting.GOLD), false);
            }
            case "newbranch" -> {
                if (!spendInventoryUsd(player, 200)) { player.sendMessage(Text.literal("✖ Cần $200 USD trong túi đồ để mở Chi Nhánh Mới!").formatted(Formatting.RED), false); return; }
                player.getInventory().insertStack(new ItemStack(ModItems.BRANCH_EGG));
                player.sendMessage(Text.literal("🏬 Đã mua Trứng Chi Nhánh Mới! Đi quanh làng đặt chi nhánh thứ " + (state.branches.size() + 1) + "!").formatted(Formatting.GOLD, Formatting.BOLD), false);
            }
        }
        state.markDirty();
        updateHud(state);
    }

    public static void addMoney(MinecraftServer server, int delta) {
        if (server == null) return;
        ShopState state = ShopState.get(server);
        state.money += delta;
        state.markDirty();
        updateHud(state);
    }

    private static void updateHud(ShopState state) {
        int totalToday = state.branches.stream().mapToInt(b -> b.customersToday).sum();
        MONEY_BAR.setName(Text.literal("💰 Quỹ: " + state.money + " Xu  |  🏪 Chi nhánh: " + state.branches.size() + "  |  👥 Khách hôm nay: " + totalToday)
                .formatted(Formatting.GOLD, Formatting.BOLD));
    }

    private static class PendingPreview {
        final ServerWorld world;
        final BlockPos origin;
        final ShopStyle style;
        final boolean isBranchEgg;
        int ttl;

        PendingPreview(ServerWorld world, BlockPos origin, ShopStyle style, boolean isBranchEgg, int ttl) {
            this.world = world;
            this.origin = origin;
            this.style = style;
            this.isBranchEgg = isBranchEgg;
            this.ttl = ttl;
        }
    }

    private enum CustomerStage {
        APPROACHING_CHAIR, WAITING_FOR_COFFEE, GOING_TO_PICKUP, RETURNING_TO_CHAIR, DRINKING, GOING_TO_PAY, DINE_AND_DASH
    }

    private static class CustomerOrder {
        final int branchId;
        final BlockPos branchOrigin;
        final String npcName;
        final boolean vip;
        final int tableId;
        final BlockPos tablePos;
        final BlockPos chairPos;
        CustomerStage stage = CustomerStage.APPROACHING_CHAIR;
        UUID seatEntityId = null;
        UUID targetCupId = null;
        UUID tableCupId = null;
        int drinkTicks = 0;
        boolean dineAndDash = false;
        int dashTicks = 0;

        CustomerOrder(int branchId, BlockPos branchOrigin, String npcName, boolean vip, int tableId, BlockPos tablePos, BlockPos chairPos) {
            this.branchId = branchId;
            this.branchOrigin = branchOrigin;
            this.npcName = npcName;
            this.vip = vip;
            this.tableId = tableId;
            this.tablePos = tablePos;
            this.chairPos = chairPos;
        }
    }

    private static class SignFlipAnim {
        final UUID entityId;
        final boolean targetOpen;
        int tick = 0;

        SignFlipAnim(UUID entityId, boolean targetOpen) {
            this.entityId = entityId;
            this.targetOpen = targetOpen;
        }
    }
}
