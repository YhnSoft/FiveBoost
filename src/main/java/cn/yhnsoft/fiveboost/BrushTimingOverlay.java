package cn.yhnsoft.fiveboost;

import cn.yhnsoft.fiveboost.BrushRounds.Grade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

@Mod.EventBusSubscriber(modid = FiveBoost.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BrushTimingOverlay {
    private static final ResourceLocation SAND = new ResourceLocation("textures/block/sand.png");
    private static final ResourceLocation GRAVEL = new ResourceLocation("textures/block/gravel.png");
    private static final int INLAY_ICON_SIZE = 8;
    private static final ItemStack NORMAL = new ItemStack(Items.COPPER_INGOT);
    private static final ItemStack PERFECT = new ItemStack(Items.DIAMOND);
    private static final ItemStack POOR = new ItemStack(Items.BONE);
    private static final ItemStack SHERD = new ItemStack(Items.ARCHER_POTTERY_SHERD);

    private BrushTimingOverlay() {}

    @SubscribeEvent
    public static void render(RenderGuiOverlayEvent.Post event) {
        ClientBrushTiming game = ClientBrushTiming.active();
        if (game == null || event.getOverlay() != VanillaGuiOverlay.CROSSHAIR.type()) return;

        var graphics = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        int center = event.getWindow().getGuiScaledWidth() / 2;
        int y = event.getWindow().getGuiScaledHeight() / 2 + 29;
        Grade finished = game.finalResult();
        if (finished != null) {
            graphics.drawCenteredString(font, gradeText(finished), center, y + 8, color(finished));
            return;
        }

        var frame = game.renderFrame(event.getPartialTick());
        if (frame == null) return;
        var round = frame.round();
        int width = Math.min(256, event.getWindow().getGuiScaledWidth() - 30) / 16 * 16;
        if (width <= 0) return;
        int x = center - width / 2;

        frameBorder(graphics, x, y, width);
        var background = game.isGravel() ? GRAVEL : SAND;
        for (int offset = 0; offset < width; offset += 16) {
            graphics.blit(background, x + offset, y, 0, 0, 16, 16, 16, 16);
        }
        graphics.fill(x, y, x + width, y + 16, game.isGravel() ? 0x282C2C2C : 0x284C2B13);

        int normal = barX(x, width, round.normalStart());
        int perfect = barX(x, width, round.perfectStart());
        int poor = barX(x, width, round.poorStart());
        int end = barX(x, width, round.poorEnd());
        inlay(graphics, NORMAL, normal, perfect, y, 0xB9A45726, 0xFFF8BD73);
        inlay(graphics, PERFECT, perfect, poor, y, 0xBD167B77, 0xFFACFFF0);
        inlay(graphics, POOR, poor, end, y, 0xB97F463D, 0xFFE8B6A2);
        if (round.sherdStart() >= 0) {
            int sherdLeft = barX(x, width, round.sherdStart());
            int sherdRight = Math.max(sherdLeft + 1, barX(x, width, round.sherdEnd()));
            int iconSize = Math.min(INLAY_ICON_SIZE, sherdRight - sherdLeft);
            inlay(graphics, SHERD, sherdLeft, sherdRight, y, 0xDD7230AD, 0xFFFFAAF9, iconSize);
        }

        double position = Math.max(0, Math.min(1, round.progress(frame.elapsed())));
        int marker = x + (int) Math.round((width - 1) * position);
        graphics.fill(marker - 1, y - 3, marker + 2, y + 18, 0xFF31231C);
        graphics.fill(marker, y - 2, marker + 1, y + 17, 0xFFFFFFE0);
        graphics.fill(marker - 2, y - 4, marker + 3, y - 2, 0xFFFFE3A1);

        Grade grade = game.roundResult(frame.index());
        Component caption = grade == null
                ? Component.translatable("hud.fiveboost.brush.round", frame.index() + 1, game.roundCount())
                : gradeText(grade);
        graphics.drawCenteredString(font, caption, center, y - 17, grade == null ? 0xFFFFE6AE : color(grade));
    }

    private static void frameBorder(GuiGraphics g, int x, int y, int width) {
        g.fill(x - 7, y - 5, x + width + 7, y + 22, 0x90301D12);
        g.fill(x - 5, y - 5, x + width + 5, y + 20, 0xFF40291D);
        g.renderOutline(x - 4, y - 4, width + 8, 24, 0xFFDDAD64);
        g.renderOutline(x - 2, y - 2, width + 4, 20, 0xFF895332);
        for (int offset = 7; offset < width; offset += 12) {
            g.fill(x + offset, y - 4, x + offset + 2, y - 2, 0xFFFFD891);
            g.fill(x + offset, y + 17, x + offset + 2, y + 19, 0xFFBA8148);
        }
        for (int corner : new int[]{x - 5, x + width + 4}) {
            for (int height : new int[]{y - 3, y + 18}) {
                g.fill(corner - 3, height - 1, corner + 4, height + 2, 0xFF915633);
                g.fill(corner - 1, height - 3, corner + 2, height + 4, 0xFFE5B86C);
                g.fill(corner - 1, height - 1, corner + 2, height + 2, 0xFFFFE0A0);
            }
        }
    }

    private static void inlay(GuiGraphics g, ItemStack item, int left, int right, int y, int tint, int rim) {
        inlay(g, item, left, right, y, tint, rim, INLAY_ICON_SIZE);
    }

    private static void inlay(GuiGraphics g, ItemStack item, int left, int right, int y, int tint, int rim, int iconSize) {
        right = Math.max(left + 1, right);
        g.fill(left, y, right, y + 16, tint);
        g.fill(left, y + 1, right, y + 3, rim);
        g.fill(left, y + 13, right, y + 15, rim);
        g.pose().pushPose();
        g.pose().translate((left + right - iconSize) * 0.5F, y + (16 - iconSize) * 0.5F, 0);
        g.pose().scale(iconSize / 16.0F, iconSize / 16.0F, 1);
        g.renderItem(item, 0, 0);
        g.pose().popPose();
    }

    private static int barX(int left, int width, int point) {
        return left + (int) Math.round(width * BrushRounds.Round.fraction(point));
    }

    private static Component gradeText(Grade grade) {
        return Component.translatable("hud.fiveboost.brush." + grade.name().toLowerCase(Locale.ROOT));
    }

    private static int color(Grade grade) {
        return switch (grade) {
            case NORMAL -> 0xFFFFC883;
            case PERFECT -> 0xFF9BFFED;
            case POOR -> 0xFFF8CFC0;
            case SHERD -> 0xFFFFAAEA;
            case MISS -> 0xFFFF8972;
        };
    }
}
