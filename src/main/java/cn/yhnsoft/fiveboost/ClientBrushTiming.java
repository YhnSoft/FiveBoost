package cn.yhnsoft.fiveboost;

import cn.yhnsoft.fiveboost.BrushRounds.Grade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = FiveBoost.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientBrushTiming {
    private static ClientBrushTiming active;

    private final BrushNetwork.Start attempt;
    private final ClientLevel level;
    private final LocalPlayer player;
    private final int startTick;
    private final BrushRounds.Round[] rounds;
    private int currentRound;
    private int lastSentRound = -1;
    private int lastCueRound = -1;
    private Frame frame;
    private Grade result;
    private int resultRound = -1;
    private int finishTick = -1;

    private ClientBrushTiming(BrushNetwork.Start attempt, Minecraft game) {
        this.attempt = attempt;
        this.level = game.level;
        this.player = game.player;
        this.startTick = player.tickCount;
        this.rounds = BrushRounds.create(attempt.duration(), attempt.seed(), attempt.hasLoot(), attempt.forceSherdZone());
    }

    static void start(BrushNetwork.Start attempt) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        active = new ClientBrushTiming(attempt, game);
        play(SoundEvents.SAND_PLACE, 1.2F, 0.35F);
    }

    static void feedback(BrushNetwork.Feedback feedback) {
        if (active == null || active.attempt.id() != feedback.id()) return;
        active.result = feedback.grade();
        active.resultRound = feedback.round();
        if (feedback.finished()) {
            active.finishTick = active.player.tickCount;
            active.frame = null;
        }
        switch (feedback.grade()) {
            case MISS -> play(SoundEvents.SAND_BREAK, 0.70F, 0.75F);
            case NORMAL -> play(SoundEvents.NOTE_BLOCK_HARP.value(), feedback.finished() ? 1.4F : 1.12F, 0.48F);
            case POOR -> play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.78F, 0.58F);
            case PERFECT -> play(SoundEvents.NOTE_BLOCK_CHIME.value(), feedback.finished() ? 1.65F : 1.35F, 0.64F);
            case SHERD -> play(SoundEvents.PLAYER_LEVELUP, 1.35F, 0.7F);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active == null) return;
        Minecraft game = Minecraft.getInstance();
        if (game.level != active.level || game.player != active.player
                || (active.finishTick >= 0 && active.player.tickCount - active.finishTick > 20)
                || active.player.tickCount - active.startTick > active.attempt.duration() + 40) {
            active = null;
            return;
        }
        if (active.finishTick >= 0 || game.isPaused()) return;

        Frame now = active.sample(0);
        if (now != null && now.index() != active.lastCueRound) {
            active.lastCueRound = now.index();
            play(SoundEvents.NOTE_BLOCK_HAT.value(), 0.88F + 0.55F * now.index() / active.rounds.length, 0.29F);
        }
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT || event.getAction() != GLFW.GLFW_PRESS
                || Minecraft.getInstance().screen != null || active == null || active.finishTick >= 0) return;

        event.setCanceled(true);
        Frame frame = active.frame != null ? active.frame : active.sample(0);
        if (frame != null && frame.index() > active.lastSentRound) {
            active.lastSentRound = frame.index();
            BrushNetwork.press(active.attempt.id(), frame.index(), frame.elapsed());
        }
    }

    static ClientBrushTiming active() { return active; }

    Frame renderFrame(float partialTick) {
        frame = finishTick < 0 ? sample(partialTick) : null;
        return frame;
    }

    Grade finalResult() { return finishTick >= 0 ? result : null; }

    Grade roundResult(int index) { return resultRound == index ? result : null; }

    int roundCount() { return rounds.length; }

    boolean isGravel() { return attempt.gravel(); }

    private Frame sample(float partialTick) {
        int elapsed = (int) ((player.tickCount - startTick + partialTick) * BrushRounds.SUBTICKS);
        while (currentRound < rounds.length && elapsed >= rounds[currentRound].end() * BrushRounds.SUBTICKS) {
            currentRound++;
        }
        if (currentRound >= rounds.length || currentRound > lastSentRound + 1) return null;
        return new Frame(rounds[currentRound], currentRound, elapsed);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    record Frame(BrushRounds.Round round, int index, int elapsed) {}
}
