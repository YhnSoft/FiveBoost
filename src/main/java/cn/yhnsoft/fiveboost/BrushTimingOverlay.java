package cn.yhnsoft.fiveboost;

import cn.yhnsoft.fiveboost.BrushRounds.Grade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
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

    private BrushTimingOverlay() {}

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        ClientBrushTiming game = ClientBrushTiming.active();
        if (game == null || Minecraft.getInstance().options.hideGui) return;

        var graphics = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        int viewportWidth = event.getWindow().getGuiScaledWidth();
        var layout = BrushOverlayLayout.fit(viewportWidth, event.getWindow().getGuiScaledHeight(), font.lineHeight);
        if (layout == null) return;
        int center = viewportWidth / 2;
        int x = layout.left();
        int y = layout.top();
        int width = layout.width();
        int height = layout.height();
        Grade finished = game.finalResult();
        if (finished != null) {
            Component caption = gradeText(finished);
            if (game.showsMultiplier() && finished != Grade.PRESS) {
                caption = Component.translatable("hud.fiveboost.brush.multiplier", caption, finished.multiplier());
            }
            drawCaption(graphics, font, caption, center, y + (height - font.lineHeight) / 2, viewportWidth - 16, color(finished));
            return;
        }

        var frame = game.renderFrame(event.getPartialTick());
        if (frame == null) return;
        var round = frame.round();
        frameBorder(graphics, x, y, width, height);
        var background = game.isGravel() ? GRAVEL : SAND;
        for (int offset = 0; offset < width; offset += 16) {
            graphics.blit(background, x + offset, y, 0, 0, Math.min(16, width - offset), height, 16, 16);
        }
        graphics.fill(x, y, x + width, y + height, game.isGravel() ? 0x282C2C2C : 0x284C2B13);

        int normal = barX(x, width, round.normalStart());
        int perfect = barX(x, width, round.perfectStart());
        int poor = barX(x, width, round.poorStart());
        int end = barX(x, width, round.poorEnd());
        inlay(graphics, NORMAL, normal, perfect, y, height, 0xB9A45726, 0xFFF8BD73);
        inlay(graphics, PERFECT, perfect, poor, y, height, 0xBD167B77, 0xFFACFFF0);
        inlay(graphics, POOR, poor, end, y, height, 0xB97F463D, 0xFFE8B6A2);
        if (round.pressStart() >= 0) {
            int left = barX(x, width, round.pressStart());
            int right = barX(x, width, round.pressEnd());
            inlay(graphics, InscriberPresses.icon(), left, right, y, height, 0xDD7230AD, 0xFFFFAAF9);
        }

        double position = Math.max(0, Math.min(1, round.progress(frame.elapsed())));
        int marker = x + Math.min(width - 1, (int) Math.round(width * position));
        graphics.fill(marker - 1, y - 3, marker + 2, y + height + 2, 0xFF31231C);
        graphics.fill(marker, y - 2, marker + 1, y + height + 1, 0xFFFFFFE0);
        graphics.fill(marker - 2, y - 4, marker + 3, y - 2, 0xFFFFE3A1);

        Grade grade = game.roundResult(frame.index());
        Component caption = grade == null
                ? Component.translatable("hud.fiveboost.brush.round", frame.index() + 1, game.roundCount())
                : gradeText(grade);
        drawCaption(graphics, font, caption, center, y - font.lineHeight - 7, viewportWidth - 16,
                grade == null ? 0xFFFFE6AE : color(grade));
    }

    private static void drawCaption(GuiGraphics g, Font font, Component caption, int center, int y, int width, int color) {
        int textWidth = font.width(caption);
        if (textWidth <= width) {
            g.drawCenteredString(font, caption, center, y, color);
            return;
        }
        float scale = (float) width / textWidth;
        g.pose().pushPose();
        g.pose().translate(center, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, caption, 0, 0, color);
        g.pose().popPose();
    }

    private static void frameBorder(GuiGraphics g, int x, int y, int width, int height) {
        int bottom = y + height;
        g.fill(x - 7, y - 5, x + width + 7, bottom + 6, 0x90301D12);
        g.fill(x - 5, y - 5, x + width + 5, bottom + 4, 0xFF40291D);
        g.renderOutline(x - 4, y - 4, width + 8, height + 8, 0xFFDDAD64);
        g.renderOutline(x - 2, y - 2, width + 4, height + 4, 0xFF895332);
        for (int offset = 7; offset < width; offset += 12) {
            g.fill(x + offset, y - 4, x + offset + 2, y - 2, 0xFFFFD891);
            g.fill(x + offset, bottom + 1, x + offset + 2, bottom + 3, 0xFFBA8148);
        }
        for (int corner : new int[]{x - 5, x + width + 4}) {
            for (int ridge : new int[]{y - 3, bottom + 2}) {
                g.fill(corner - 3, ridge - 1, corner + 4, ridge + 2, 0xFF915633);
                g.fill(corner - 1, ridge - 3, corner + 2, ridge + 4, 0xFFE5B86C);
                g.fill(corner - 1, ridge - 1, corner + 2, ridge + 2, 0xFFFFE0A0);
            }
        }
    }

    private static void inlay(GuiGraphics g, ItemStack item, int left, int right, int y, int height, int tint, int rim) {
        right = Math.max(left + 1, right);
        g.fill(left, y, right, y + height, tint);
        int border = height < 12 ? 1 : 2;
        g.fill(left, y + 1, right, y + 1 + border, rim);
        g.fill(left, y + height - 1 - border, right, y + height - 1, rim);
        int iconSize = Math.min(INLAY_ICON_SIZE, Math.min(right - left, height - 2 * border));
        if (item.isEmpty() || iconSize < 4) return;
        g.pose().pushPose();
        g.pose().translate((left + right - iconSize) * 0.5F, y + (height - iconSize) * 0.5F, 0);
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
            case PRESS -> 0xFFFFAAEA;
            case MISS -> 0xFFFF8972;
        };
    }
}
