package cn.yhnsoft.fiveboost;

import cn.yhnsoft.fiveboost.BrushRounds.Grade;
import cn.yhnsoft.fiveboost.mixin.BrushableBlockEntityAccessor;
import cn.yhnsoft.fiveboost.mixin.SiftLootAccess;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = FiveBoost.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BrushTiming {
    private static final int DEFAULT_BRUSH_TICKS = 100;
    private static final int MAX_BRUSH_TICKS = 72_000;
    private static final int SUGARCANE_BROOM_COOLDOWN_TICKS = 10;
    private static final ResourceLocation SUGARCANE_BROOM = new ResourceLocation("mite_rekindled", "sugarcane_broom");
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Set<UUID> PRESS_TESTS = new HashSet<>();

    private BrushTiming() {}

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fiveboost")
                .then(Commands.literal("test")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("press").executes(context -> {
                            var source = context.getSource();
                            var player = source.getPlayerOrException();
                            if (!InscriberPresses.isAvailable()) {
                                source.sendFailure(Component.translatable("command.fiveboost.test.press.unavailable"));
                                return 0;
                            }
                            PRESS_TESTS.add(player.getUUID());
                            source.sendSuccess(() -> Component.translatable("command.fiveboost.test.press"), false);
                            return 1;
                        }))
                        .then(Commands.literal("sand")
                                .executes(context -> giveTestSand(context.getSource(), BuiltInLootTables.DESERT_PYRAMID_ARCHAEOLOGY))
                                .then(Commands.argument("loot_table", ResourceLocationArgument.id())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                                context.getSource().getServer().getLootData().getKeys(LootDataType.TABLE), builder))
                                        .executes(context -> giveTestSand(context.getSource(),
                                                ResourceLocationArgument.getId(context, "loot_table")))))));
    }

    private static int giveTestSand(CommandSourceStack source, ResourceLocation lootTable) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!source.getServer().getLootData().getKeys(LootDataType.TABLE).contains(lootTable)) {
            source.sendFailure(Component.translatable("command.fiveboost.test.sand.unknown_table", lootTable.toString()));
            return 0;
        }

        ItemStack sand = new ItemStack(Items.SUSPICIOUS_SAND);
        CompoundTag data = new CompoundTag();
        data.putString("LootTable", lootTable.toString());
        BlockItem.setBlockEntityData(sand, BlockEntityType.BRUSHABLE_BLOCK, data);
        if (!player.getInventory().add(sand)) player.drop(sand, false);
        source.sendSuccess(() -> Component.translatable("command.fiveboost.test.sand", lootTable.toString()), false);
        return 1;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void adjustUseDuration(LivingEntityUseItemEvent.Start event) {
        ItemStack item = event.getItem();
        int duration = event.getDuration();
        boolean usesDefaultDuration = (isQteBrush(item) && duration == 200)
                || (isSugarcaneBroom(item) && duration == MAX_BRUSH_TICKS);
        if (usesDefaultDuration && event.getEntity() instanceof Player player && target(player, item) != null) {
            event.setDuration(DEFAULT_BRUSH_TICKS);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void useSugarcaneBroom(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack item = event.getItemStack();
        if (!isSandSiftingClick(event) || player.isSpectator() || player.isUsingItem()
                || event.getUseItem() == Event.Result.DENY || player.getCooldowns().isOnCooldown(item.getItem())
                || !event.getLevel().mayInteract(player, event.getPos())) return;

        var hit = target(player, item);
        if (hit == null || !hit.getBlockPos().equals(event.getPos())) return;

        player.startUsingItem(event.getHand());
        if (player.getUseItem() == item) {
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
            event.setCanceled(true);
        }
    }

    public static boolean isSandSiftingClick(PlayerInteractEvent.RightClickBlock event) {
        return event.getHand() == InteractionHand.MAIN_HAND && isSugarcaneBroom(event.getItemStack())
                && event.getLevel().getBlockState(event.getPos()).is(Blocks.SAND);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void allowOneFullRound(LivingEntityUseItemEvent.Start event) {
        if (event.getDuration() > 0 && event.getDuration() < BrushRounds.ROUND_TICKS
                && event.getEntity() instanceof Player player && isTimingBrush(event.getItem())
                && target(player, event.getItem()) != null) {
            event.setDuration(BrushRounds.ROUND_TICKS);
        }
    }

    public static boolean isShortenedBroomUse(ItemStack item, int remainingTicks) {
        // Ordinary MITE sifting starts at 72,000 ticks and stops long before it reaches this range.
        return remainingTicks > 0 && remainingTicks <= DEFAULT_BRUSH_TICKS && isSugarcaneBroom(item);
    }

    public static boolean isQteBrush(ItemStack item) {
        return !item.isEmpty() && item.getItem() instanceof BrushItem;
    }

    private static boolean isTimingBrush(ItemStack item) {
        return isQteBrush(item) || isSugarcaneBroom(item);
    }

    private static boolean isSugarcaneBroom(ItemStack item) {
        return !item.isEmpty() && SUGARCANE_BROOM.equals(BuiltInRegistries.ITEM.getKey(item.getItem()));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;

        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            ItemStack item = player.getUseItem();
            if (player.isUsingItem()
                    && (isQteBrush(item) || isShortenedBroomUse(item, player.getUseItemRemainingTicks()))) {
                start(player);
            }
            return;
        }
        if (!isTargetPresent(player, session)) {
            finish(player, session, Grade.MISS);
            return;
        }

        int elapsed = elapsed(player, session);
        if (elapsed < session.duration - 1 && (!player.isUsingItem() || player.getUseItem() != session.brush
                || !aimsAt(player, session))) {
            finish(player, session, Grade.MISS);
            return;
        }
        if (session.nextRound < session.rounds.length
                && elapsed >= session.rounds[session.nextRound].end() + packetGrace(player)) {
            finish(player, session, Grade.MISS);
            return;
        }
        if (session.block == null) return;
        int dust = Math.min(3, (elapsed + 1) * 4 / session.duration);
        var state = session.block.getBlockState();
        if (state.getValue(BlockStateProperties.DUSTED) != dust) {
            player.serverLevel().setBlock(session.block.getBlockPos(), state.setValue(BlockStateProperties.DUSTED, dust),
                    Block.UPDATE_CLIENTS);
        }
    }

    private static void start(ServerPlayer player) {
        ItemStack item = player.getUseItem();
        BlockHitResult hit = target(player, item);
        if (hit == null) return;
        ServerLevel level = player.serverLevel();
        BlockPos pos = hit.getBlockPos();
        if (!level.mayInteract(player, pos)
                || SESSIONS.values().stream().anyMatch(session -> session.level == level && session.pos.equals(pos))) {
            return;
        }
        BrushableBlockEntity block = null;
        if (isQteBrush(item)) {
            if (!(level.getBlockEntity(pos) instanceof BrushableBlockEntity brushable)) return;
            block = brushable;
        }
        // Use the actual remaining timer, which includes Forge's item-use duration modifiers.
        int duration = Math.min(MAX_BRUSH_TICKS, player.getUseItemRemainingTicks() + 1);
        if (duration < BrushRounds.ROUND_TICKS) return;
        boolean hasLoot = block != null && (((BrushableBlockEntityAccessor) block).fiveboost$getLootTable() != null
                || !block.getItem().isEmpty());
        boolean pressesAvailable = block != null && InscriberPresses.isAvailable();
        boolean pressZoneEnabled = pressesAvailable && hasLoot;
        boolean forcePressZone = pressesAvailable && PRESS_TESTS.remove(player.getUUID());
        long seed = player.getRandom().nextLong();
        long id = player.getRandom().nextLong();
        Session session = new Session(id, level, pos, duration,
                BrushRounds.create(duration, seed, pressZoneEnabled, forcePressZone), block, hit.getDirection(),
                player.getUsedItemHand(), item);
        SESSIONS.put(player.getUUID(), session);
        boolean gravel = level.getBlockState(pos).is(Blocks.SUSPICIOUS_GRAVEL);
        BrushNetwork.send(player, new BrushNetwork.Start(id, duration, seed, block == null || hasLoot, gravel,
                pressZoneEnabled, forcePressZone));
    }

    static void press(ServerPlayer player, BrushNetwork.Press press) {
        if (player == null) return;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.id != press.id() || press.round() != session.nextRound
                || session.nextRound >= session.rounds.length || !isTargetPresent(player, session)) {
            return;
        }
        int elapsed = elapsed(player, session);
        if (elapsed < session.duration - 1 && (!player.isUsingItem() || player.getUseItem() != session.brush
                || !aimsAt(player, session))) return;

        var round = session.rounds[session.nextRound];
        int sample = press.elapsed();
        if (sample < round.start() * BrushRounds.SUBTICKS || sample >= round.end() * BrushRounds.SUBTICKS) return;
        int lag = elapsed - sample / BrushRounds.SUBTICKS;
        if (lag < -2 || lag > packetGrace(player)) return;

        Grade grade = round.grade(sample);
        if (grade == Grade.MISS || grade == Grade.PRESS) {
            finish(player, session, grade);
            return;
        }

        session.nextRound++;
        session.scoreTotal += grade.score();
        if (session.nextRound == session.rounds.length) {
            Grade result = switch (Math.round((float) session.scoreTotal / session.nextRound)) {
                case 1 -> Grade.POOR;
                case 3 -> Grade.PERFECT;
                default -> Grade.NORMAL;
            };
            finish(player, session, result);
            return;
        }
        BrushNetwork.send(player, new BrushNetwork.Feedback(session.id, press.round(), grade, false));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PRESS_TESTS.remove(event.getEntity().getUUID());
        Session session = SESSIONS.remove(event.getEntity().getUUID());
        if (session != null && session.block != null
                && event.getEntity() instanceof ServerPlayer player && isTargetPresent(player, session)) {
            crumble(player.serverLevel(), session.block);
        }
    }

    private static int elapsed(ServerPlayer player, Session session) {
        return (int) (player.serverLevel().getGameTime() - session.startTick);
    }

    private static int packetGrace(ServerPlayer player) {
        return Math.min(12, 4 + Math.max(0, player.latency) / 50);
    }

    private static BlockHitResult target(Player player, ItemStack item) {
        if (!(player.pick(5, 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockState state = player.level().getBlockState(hit.getBlockPos());
        if (isQteBrush(item)) {
            return state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL) ? hit : null;
        }
        return isSugarcaneBroom(item) && state.is(Blocks.SAND) ? hit : null;
    }

    private static boolean aimsAt(Player player, Session session) {
        BlockHitResult hit = target(player, session.brush);
        return hit != null && hit.getBlockPos().equals(session.pos);
    }

    private static boolean isTargetPresent(ServerPlayer player, Session session) {
        ServerLevel level = player.serverLevel();
        if (session.level != level || !level.hasChunkAt(session.pos)) return false;
        return session.block == null ? level.getBlockState(session.pos).is(Blocks.SAND)
                : level.getBlockEntity(session.pos) == session.block;
    }

    private static void finish(ServerPlayer player, Session session, Grade grade) {
        SESSIONS.remove(player.getUUID());
        if (isTargetPresent(player, session)) {
            if (grade == Grade.MISS) {
                destroyTarget(player, session.pos);
            } else if (session.block == null) {
                if (!siftSand(player, session, grade)) grade = Grade.MISS;
            } else {
                ItemStack lootSnapshot = session.block.getItem().copy();
                grade = extract(player, session.block, session.face, grade);
                rollGleaningsBrushBonus(session, lootSnapshot);
                damageBrush(player, session);
            }
        }
        if (player.getUseItem() == session.brush) player.stopUsingItem();
        if (isSugarcaneBroom(session.brush)) {
            player.getCooldowns().addCooldown(session.brush.getItem(), SUGARCANE_BROOM_COOLDOWN_TICKS);
        }
        BrushNetwork.send(player, new BrushNetwork.Feedback(session.id, session.nextRound, grade, true));
    }

    private static boolean siftSand(ServerPlayer player, Session session, Grade grade) {
        ServerLevel level = session.level;
        BlockPos pos = session.pos;
        if (player.getItemInHand(session.hand) != session.brush || !destroyTarget(player, pos)) return false;
        ItemStack finds = SiftLootAccess.fiveboost$roll(level.getRandom(), false);
        dropSiftedLoot(level, pos, finds, grade);
        damageBrush(player, session);
        return true;
    }

    static boolean destroyTarget(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!level.mayInteract(player, pos)) return false;
        BlockState state = level.getBlockState(pos);
        var blockEntity = level.getBlockEntity(pos);
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))
                && level.getBlockState(pos) == state && level.getBlockEntity(pos) == blockEntity
                && level.destroyBlock(pos, false, player);
    }

    static void dropSiftedLoot(ServerLevel level, BlockPos pos, ItemStack finds, Grade grade) {
        if (finds.isEmpty()) return;
        for (int remaining = finds.getCount() * grade.multiplier(); remaining > 0;) {
            int count = Math.min(remaining, finds.getMaxStackSize());
            Block.popResource(level, pos, finds.copyWithCount(count));
            remaining -= count;
        }
    }

    private static void rollGleaningsBrushBonus(Session session, ItemStack loot) {
        if (loot.isEmpty()) return;
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(session.brush.getItem());
        double baseChance = switch (itemId.toString()) {
            case "gleanings:iron_brush" -> 0.1;
            case "gleanings:gold_brush" -> 0.2;
            case "gleanings:diamond_brush" -> 0.3;
            case "gleanings:netherite_brush" -> 0.4;
            default -> 0.0;
        };
        if (baseChance <= 0.0) return;

        double chance = baseChance
                + 0.1 * EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE, session.brush);
        if (session.level.getRandom().nextDouble() >= chance) return;

        BlockPos dropPos = session.pos.relative(session.face);
        ItemEntity extra = new ItemEntity(session.level, dropPos.getX() + 0.5, dropPos.getY() + 0.5,
                dropPos.getZ() + 0.5, loot.copy());
        extra.setDeltaMovement(session.level.getRandom().nextGaussian() * 0.08, 0.16
                + session.level.getRandom().nextDouble() * 0.08, session.level.getRandom().nextGaussian() * 0.08);
        extra.setPickUpDelay(10);
        session.level.addFreshEntity(extra);
    }

    private static void crumble(ServerLevel level, BrushableBlockEntity block) {
        var state = block.getBlockState();
        if (state.getBlock() instanceof BrushableBlock brushable) {
            level.levelEvent(2001, block.getBlockPos(), Block.getId(state));
            level.setBlockAndUpdate(block.getBlockPos(), brushable.getTurnsInto().defaultBlockState());
        }
    }

    static Grade extract(ServerPlayer player, BrushableBlockEntity block, Direction face, Grade grade) {
        var access = (BrushableBlockEntityAccessor) block;
        if (grade == Grade.PRESS) {
            var press = InscriberPresses.pick(player.getRandom());
            if (press.isEmpty()) {
                grade = Grade.NORMAL;
            } else {
                block.setLootTable(null, 0L);
                access.fiveboost$setItem(press);
            }
        }
        access.fiveboost$setHitDirection(face);
        ((BrushDropMultiplier) block).fiveboost$completeWithMultiplier(player, grade.multiplier());
        return grade;
    }

    private static void damageBrush(ServerPlayer player, Session session) {
        if (player.getItemInHand(session.hand) == session.brush) {
            session.brush.hurtAndBreak(1, player, entity -> entity.broadcastBreakEvent(session.hand));
        }
    }

    private static final class Session {
        final long id;
        final long startTick;
        final ServerLevel level;
        final BlockPos pos;
        final int duration;
        final BrushRounds.Round[] rounds;
        final BrushableBlockEntity block;
        final Direction face;
        final InteractionHand hand;
        final ItemStack brush;
        int nextRound;
        int scoreTotal;

        Session(long id, ServerLevel level, BlockPos pos, int duration, BrushRounds.Round[] rounds, BrushableBlockEntity block,
                Direction face, InteractionHand hand, ItemStack brush) {
            this.id = id;
            this.startTick = level.getGameTime();
            this.level = level;
            this.pos = pos;
            this.duration = duration;
            this.rounds = rounds;
            this.block = block;
            this.face = face;
            this.hand = hand;
            this.brush = brush;
        }
    }
}
