package cn.yhnsoft.fiveboost;

import org.jetbrains.annotations.Nullable;

record BrushOverlayLayout(int left, int top, int width, int height) {
    private static final int SIDE_MARGIN = 8;

    @Nullable
    static BrushOverlayLayout fit(int viewportWidth, int viewportHeight, int lineHeight) {
        if (viewportWidth < 36 || viewportHeight < lineHeight + 32) return null;

        int width = Math.min(288, viewportWidth - 2 * SIDE_MARGIN);
        int height = Math.max(8, Math.min(16, viewportHeight / 10));
        int hotbarClearance = Math.min(48, viewportHeight / 6);
        int preferredTop = viewportHeight / 2 + Math.min(29, Math.max(8, viewportHeight / 10));
        int top = Math.max(lineHeight + 10, Math.min(preferredTop, viewportHeight - hotbarClearance - height - 6));
        return new BrushOverlayLayout((viewportWidth - width) / 2, top, width, height);
    }
}
