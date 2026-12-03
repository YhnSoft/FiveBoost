package cn.yhnsoft.fiveboost;

import java.util.Random;

final class BrushRounds {
    static final int SUBTICKS = 256;
    static final int ROUND_TICKS = 20;
    private static final int BAR = 10_000;
    private static final int EDGE = BAR * 15 / 100;
    private static final int SHERD_GAP = 100;

    private BrushRounds() {}

    static Round[] create(int duration, long seed, boolean hasLoot, boolean forceSherdZone) {
        Random random = new Random(seed);
        Round[] rounds = new Round[duration / ROUND_TICKS];
        int guaranteedRound = forceSherdZone && rounds.length > 0 ? random.nextInt(rounds.length) : -1;
        for (int i = 0; i < rounds.length; i++) {
            int normalWidth = random.nextInt(400, 701);
            int perfectWidth = random.nextInt(250, 451);
            int poorWidth = random.nextInt(400, 701);
            int groupWidth = normalWidth + perfectWidth + poorWidth;
            int normalStart = random.nextInt(EDGE, BAR - EDGE - groupWidth + 1);
            int perfectStart = normalStart + normalWidth;
            int poorStart = perfectStart + perfectWidth;
            int poorEnd = poorStart + poorWidth;
            int sherdStart = -1;
            int sherdEnd = -1;
            if (forceSherdZone ? i == guaranteedRound : hasLoot && random.nextInt(100) == 0) {
                // Keep room for an 8-pixel icon on the standard 240–256 pixel bar.
                int sherdWidth = random.nextInt(350, 451);
                int lastLeftStart = normalStart - SHERD_GAP - sherdWidth;
                int firstRightStart = poorEnd + SHERD_GAP;
                int lastRightStart = BAR - EDGE - sherdWidth;
                boolean leftFits = lastLeftStart >= EDGE;
                boolean rightFits = firstRightStart <= lastRightStart;
                if (leftFits && (!rightFits || random.nextBoolean())) {
                    sherdStart = random.nextInt(EDGE, lastLeftStart + 1);
                } else if (rightFits) {
                    sherdStart = random.nextInt(firstRightStart, lastRightStart + 1);
                }
                if (sherdStart >= 0) sherdEnd = sherdStart + sherdWidth;
            }
            rounds[i] = new Round(i * ROUND_TICKS, normalStart, perfectStart, poorStart, poorEnd, sherdStart, sherdEnd);
        }
        return rounds;
    }

    enum Grade {
        MISS, NORMAL, PERFECT, POOR, SHERD
    }

    record Round(int start, int normalStart, int perfectStart, int poorStart,
                 int poorEnd, int sherdStart, int sherdEnd) {
        int end() { return start + ROUND_TICKS; }

        static double fraction(int point) { return (double) point / BAR; }

        double progress(int elapsed) {
            return (double) (elapsed - start * SUBTICKS) / (ROUND_TICKS * SUBTICKS);
        }

        Grade grade(int elapsed) {
            int offset = elapsed - start * SUBTICKS;
            int length = ROUND_TICKS * SUBTICKS;
            if (offset < 0 || offset >= length) return Grade.MISS;
            int point = offset * BAR / length;
            if (sherdStart >= 0 && point >= sherdStart && point < sherdEnd()) return Grade.SHERD;
            if (point < normalStart || point >= poorEnd) return Grade.MISS;
            if (point < perfectStart) return Grade.NORMAL;
            if (point < poorStart) return Grade.PERFECT;
            return Grade.POOR;
        }
    }
}
