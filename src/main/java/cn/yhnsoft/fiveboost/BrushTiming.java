package cn.yhnsoft.fiveboost;

import cn.yhnsoft.fiveboost.BrushRounds.Grade;
import cn.yhnsoft.fiveboost.mixin.ArchaeologyLootAccess;
import cn.yhnsoft.fiveboost.mixin.BrushableBlockEntityAccessor;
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
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

@Mod.EventBusSubscriber(modid = FiveBoost.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BrushTiming {
    private static final int DEFAULT_BRUSH_TICKS = 100;
    private static final int MAX_BRUSH_TICKS = 72_000;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Set<UUID> SHERD_TESTS = new HashSet<>();
    private static final ResourceLocation TRAIL_RARE = new ResourceLocation("archaeology/trail_ruins_rare");
    private static final ResourceLocation TRAIL_COMMON = new ResourceLocation("archaeology/trail_ruins_common");

    private BrushTiming() {}

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fiveboost")
                .then(Commands.literal("test")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("sherd").executes(context -> {
                            var source = context.getSource();
                            var player = source.getPlayerOrException();
                            SHERD_TESTS.add(player.getUUID());
                            source.sendSuccess(() -> Component.translatable("command.fiveboost.test.sherd"), false);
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
    public static void adjustVanillaDuration(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && event.getItem().is(Items.BRUSH)
                && event.getDuration() == 200 && target(player) != null) {
            event.setDuration(DEFAULT_BRUSH_TICKS);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void allowOneFullRound(LivingEntityUseItemEvent.Start event) {
        if (event.getDuration() > 0 && event.getDuration() < BrushRounds.ROUND_TICKS
                && event.getEntity() instanceof Player player && event.getItem().is(Items.BRUSH)
                && target(player) != null) {
            event.setDuration(BrushRounds.ROUND_TICKS);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;

        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            if (player.isUsingItem() && player.getUseItem().is(Items.BRUSH)) start(player);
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
        int dust = Math.min(3, (elapsed + 1) * 4 / session.duration);
        var state = session.block.getBlockState();
        if (state.getValue(BlockStateProperties.DUSTED) != dust) {
            player.serverLevel().setBlock(session.block.getBlockPos(), state.setValue(BlockStateProperties.DUSTED, dust),
                    Block.UPDATE_CLIENTS);
        }
    }

    private static void start(ServerPlayer player) {
        BlockHitResult hit = target(player);
        if (hit == null || !player.serverLevel().mayInteract(player, hit.getBlockPos())
                || !(player.serverLevel().getBlockEntity(hit.getBlockPos()) instanceof BrushableBlockEntity block)
                || SESSIONS.values().stream().anyMatch(session -> session.block == block)) {
            return;
        }
        // Use the actual remaining timer, which includes Forge's item-use duration modifiers.
        int duration = Math.min(MAX_BRUSH_TICKS, player.getUseItemRemainingTicks() + 1);
        if (duration < BrushRounds.ROUND_TICKS) return;
        var access = (BrushableBlockEntityAccessor) block;
        boolean hasLoot = access.fiveboost$getLootTable() != null || !block.getItem().isEmpty();
        boolean forceSherdZone = SHERD_TESTS.remove(player.getUUID());
        long seed = player.getRandom().nextLong();
        long id = player.getRandom().nextLong();
        Session session = new Session(id, player.serverLevel().getGameTime(), duration,
                BrushRounds.create(duration, seed, hasLoot, forceSherdZone), block, hit.getDirection(),
                player.getUsedItemHand(), player.getUseItem(), hasLoot);
        SESSIONS.put(player.getUUID(), session);
        boolean gravel = block.getBlockState().is(Blocks.SUSPICIOUS_GRAVEL);
        BrushNetwork.send(player, new BrushNetwork.Start(id, duration, seed, hasLoot, gravel, forceSherdZone));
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
        if (grade == Grade.MISS || grade == Grade.SHERD) {
            finish(player, session, grade);
            return;
        }

        session.nextRound++;
        session.scoreTotal += switch (grade) {
            case POOR -> 1;
            case NORMAL -> 2;
            case PERFECT -> 3;
            case MISS, SHERD -> throw new IllegalStateException("This grade ends the attempt");
        };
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
        SHERD_TESTS.remove(event.getEntity().getUUID());
        Session session = SESSIONS.remove(event.getEntity().getUUID());
        if (session != null && event.getEntity() instanceof ServerPlayer player && isTargetPresent(player, session)) {
            crumble(player.serverLevel(), session.block);
        }
    }

    private static int elapsed(ServerPlayer player, Session session) {
        return (int) (player.serverLevel().getGameTime() - session.startTick);
    }

    private static int packetGrace(ServerPlayer player) {
        return Math.min(12, 4 + Math.max(0, player.latency) / 50);
    }

    private static BlockHitResult target(Player player) {
        if (!(player.pick(5, 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var state = player.level().getBlockState(hit.getBlockPos());
        return state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL) ? hit : null;
    }

    private static boolean aimsAt(Player player, Session session) {
        BlockHitResult hit = target(player);
        return hit != null && hit.getBlockPos().equals(session.block.getBlockPos());
    }

    private static boolean isTargetPresent(ServerPlayer player, Session session) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = session.block.getBlockPos();
        return session.block.getLevel() == level && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) == session.block;
    }

    private static void finish(ServerPlayer player, Session session, Grade grade) {
        SESSIONS.remove(player.getUUID());
        if (isTargetPresent(player, session)) {
            if (grade == Grade.MISS) {
                crumble(player.serverLevel(), session.block);
            } else {
                extract(player, session, grade);
            }
        }
        if (player.getUseItem() == session.brush) player.stopUsingItem();
        BrushNetwork.send(player, new BrushNetwork.Feedback(session.id, session.nextRound, grade, true));
    }

    private static void crumble(ServerLevel level, BrushableBlockEntity block) {
        var state = block.getBlockState();
        if (state.getBlock() instanceof BrushableBlock brushable) {
            level.levelEvent(2001, block.getBlockPos(), Block.getId(state));
            level.setBlockAndUpdate(block.getBlockPos(), brushable.getTurnsInto().defaultBlockState());
        }
    }

    private static void extract(ServerPlayer player, Session session, Grade grade) {
        var block = session.block;
        var access = (BrushableBlockEntityAccessor) block;
        var table = access.fiveboost$getLootTable();
        block.unpackLootTable(player);
        if (grade == Grade.SHERD) {
            ItemStack sherd = roll(player, block, table, BrushTiming::isSherd, 8);
            if (sherd.isEmpty()) sherd = randomSherd(player);
            access.fiveboost$setItem(sherd);
        } else if (session.hasLoot && grade != Grade.NORMAL) {
            Set<Item> lowWeight = lowWeightItems(player, table);
            boolean originalRare = isRare(block.getItem(), table, lowWeight);
            if (grade == Grade.PERFECT && !originalRare) {
                ItemStack rare = roll(player, block, table, stack -> isRare(stack, table, lowWeight), 1);
                if (!rare.isEmpty()) access.fiveboost$setItem(rare);
            } else if (grade == Grade.POOR && originalRare) {
                var commonTable = TRAIL_RARE.equals(table) ? TRAIL_COMMON : table;
                var commonWeights = table == commonTable ? lowWeight : lowWeightItems(player, commonTable);
                ItemStack common = roll(player, block, commonTable, stack -> !isRare(stack, commonTable, commonWeights), 8);
                access.fiveboost$setItem(common.isEmpty() ? new ItemStack(Items.BONE) : common);
            }
        }
        access.fiveboost$setHitDirection(session.face);
        access.fiveboost$complete(player);
        if (player.getItemInHand(session.hand) == session.brush) {
            session.brush.hurtAndBreak(1, player, entity -> entity.broadcastBreakEvent(session.hand));
        }
    }

    private static ItemStack roll(ServerPlayer player, BrushableBlockEntity block, ResourceLocation table,
                                  Predicate<ItemStack> filter, int rolls) {
        if (table == null) return ItemStack.EMPTY;
        var level = player.serverLevel();
        var loot = level.getServer().getLootData().getLootTable(table);
        var params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(block.getBlockPos()))
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck()).create(LootContextParamSets.CHEST);
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : loot.getRandomItems(params, level.getRandom().nextLong())) {
                if (!stack.isEmpty() && filter.test(stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack randomSherd(ServerPlayer player) {
        var tag = BuiltInRegistries.ITEM.getTag(ItemTags.DECORATED_POT_SHERDS);
        if (tag.isPresent()) {
            var sherds = tag.get().stream().map(holder -> new ItemStack(holder.value())).filter(BrushTiming::isSherd).toList();
            if (!sherds.isEmpty()) return sherds.get(player.getRandom().nextInt(sherds.size()));
        }
        return new ItemStack(Items.ARCHER_POTTERY_SHERD);
    }

    private static boolean isSherd(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_pottery_sherd");
    }

    private static Set<Item> lowWeightItems(ServerPlayer player, ResourceLocation tableId) {
        if (tableId == null) return Set.of();
        var table = player.serverLevel().getServer().getLootData().getLootTable(tableId);
        Set<Item> lower = new HashSet<>();
        Set<Item> common = new HashSet<>();
        for (var pool : ((ArchaeologyLootAccess.Table) table).fiveboost$getPools()) {
            var entries = ((ArchaeologyLootAccess.Pool) pool).fiveboost$getEntries();
            int maxWeight = 0;
            for (var entry : entries) {
                if (entry instanceof ArchaeologyLootAccess.WeightedEntry weighted) {
                    maxWeight = Math.max(maxWeight, weighted.fiveboost$getWeight());
                }
            }
            for (var entry : entries) {
                if (entry instanceof ArchaeologyLootAccess.ItemEntry item
                        && entry instanceof ArchaeologyLootAccess.WeightedEntry weighted) {
                    (weighted.fiveboost$getWeight() < maxWeight ? lower : common).add(item.fiveboost$getItem());
                }
            }
        }
        lower.removeAll(common);
        return lower;
    }

    private static boolean isRare(ItemStack stack, ResourceLocation table, Set<Item> lowWeight) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return TRAIL_RARE.equals(table) || lowWeight.contains(item) || isSherd(stack)
                || item == Items.DIAMOND || item == Items.EMERALD || item == Items.SNIFFER_EGG
                || item == Items.SUSPICIOUS_STEW || item == Items.MUSIC_DISC_RELIC
                || path.endsWith("_armor_trim_smithing_template")
                || (item == Items.IRON_AXE && table != null && table.getPath().startsWith("archaeology/ocean_ruin_"));
    }

    private static final class Session {
        final long id;
        final long startTick;
        final int duration;
        final BrushRounds.Round[] rounds;
        final BrushableBlockEntity block;
        final Direction face;
        final InteractionHand hand;
        final ItemStack brush;
        final boolean hasLoot;
        int nextRound;
        int scoreTotal;

        Session(long id, long startTick, int duration, BrushRounds.Round[] rounds, BrushableBlockEntity block,
                Direction face, InteractionHand hand, ItemStack brush, boolean hasLoot) {
            this.id = id;
            this.startTick = startTick;
            this.duration = duration;
            this.rounds = rounds;
            this.block = block;
            this.face = face;
            this.hand = hand;
            this.brush = brush;
            this.hasLoot = hasLoot;
        }
    }
}
