package cn.yhnsoft.fiveboost;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

final class BrushNetwork {
    private static final String VERSION = "12";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(FiveBoost.MOD_ID, "brush"), () -> VERSION, VERSION::equals, VERSION::equals);

    private BrushNetwork() {}

    static void register() {
        CHANNEL.messageBuilder(Start.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeLong(msg.id());
                    buf.writeVarInt(msg.duration());
                    buf.writeLong(msg.seed());
                    buf.writeBoolean(msg.showsMultiplier());
                    buf.writeBoolean(msg.gravel());
                    buf.writeBoolean(msg.pressZoneEnabled());
                    buf.writeBoolean(msg.forcePressZone());
                })
                .decoder(buf -> new Start(buf.readLong(), buf.readVarInt(), buf.readLong(),
                        buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean()))
                .consumerMainThread((msg, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientBrushTiming.start(msg)))
                .add();
        CHANNEL.messageBuilder(Press.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {
                    buf.writeLong(msg.id());
                    buf.writeVarInt(msg.round());
                    buf.writeVarInt(msg.elapsed());
                })
                .decoder(buf -> new Press(buf.readLong(), buf.readVarInt(), buf.readVarInt()))
                .consumerMainThread((msg, ctx) -> BrushTiming.press(ctx.get().getSender(), msg))
                .add();
        CHANNEL.messageBuilder(Feedback.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeLong(msg.id());
                    buf.writeVarInt(msg.round());
                    buf.writeEnum(msg.grade());
                    buf.writeBoolean(msg.finished());
                })
                .decoder(buf -> new Feedback(buf.readLong(), buf.readVarInt(), buf.readEnum(BrushRounds.Grade.class), buf.readBoolean()))
                .consumerMainThread((msg, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientBrushTiming.feedback(msg)))
                .add();
    }

    static void send(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    static void press(long id, int round, int elapsed) {
        CHANNEL.sendToServer(new Press(id, round, elapsed));
    }

    record Start(long id, int duration, long seed, boolean showsMultiplier, boolean gravel, boolean pressZoneEnabled,
                 boolean forcePressZone) {}
    record Press(long id, int round, int elapsed) {}
    record Feedback(long id, int round, BrushRounds.Grade grade, boolean finished) {}
}
