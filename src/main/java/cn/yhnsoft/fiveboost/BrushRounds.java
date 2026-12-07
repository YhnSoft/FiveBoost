package cn.yhnsoft.fiveboost;

import java.util.Random;

final class BrushRounds {
    static final int SUBTICKS = 256;
    static final int ROUND_TICKS = 20;
    private static final int BAR = 10_000;
    private static final int EDGE = BAR * 15 / 100;
    private static final int PRESS_GAP = 100;

    private BrushRounds() {}

    static Round[] create(int duration, long seed, boolean pressZoneEnabled, boolean forcePressZone) {
        Random random = new Random(seed);
        Round[] rounds = new Round[duration / ROUND_TICKS];
        int guaranteedRound = forcePressZone && rounds.length > 0 ? random.nextInt(rounds.length) : -1;
        for (int i = 0; i < rounds.length; i++) {
            int normalWidth = random.nextInt(400, 701);
            int perfectWidth = random.nextInt(250, 451);
            int poorWidth = random.nextInt(400, 701);
            int groupWidth = normalWidth + perfectWidth + poorWidth;
            int normalStart = random.nextInt(EDGE, BAR - EDGE - groupWidth + 1);
            int perfectStart = normalStart + normalWidth;
            int poorStart = perfectStart + perfectWidth;
            int poorEnd = poorStart + poorWidth;
            int pressStart = -1;
            int pressEnd = -1;
            if (forcePressZone ? i == guaranteedRound : pressZoneEnabled && random.nextInt(100) == 0) {
                int pressWidth = random.nextInt(350, 451);
                int lastLeftStart = normalStart - PRESS_GAP - pressWidth;
                int firstRightStart = poorEnd + PRESS_GAP;
                int lastRightStart = BAR - EDGE - pressWidth;
                boolean leftFits = lastLeftStart >= EDGE;
                boolean rightFits = firstRightStart <= lastRightStart;
                if (leftFits && (!rightFits || random.nextBoolean())) {
                    pressStart = random.nextInt(EDGE, lastLeftStart + 1);
                } else if (rightFits) {
                    pressStart = random.nextInt(firstRightStart, lastRightStart + 1);
                }
                if (pressStart >= 0) pressEnd = pressStart + pressWidth;
            }
            rounds[i] = new Round(i * ROUND_TICKS, normalStart, perfectStart, poorStart, poorEnd, pressStart, pressEnd);
        }
        return rounds;
    }

    enum Grade {
        MISS(0, 0), NORMAL(2, 5), PERFECT(3, 10), POOR(1, 2), PRESS(0, 1);

        private final int score;
        private final int multiplier;

        Grade(int score, int multiplier) {
            this.score = score;
            this.multiplier = multiplier;
        }

        int score() {
            return score;
        }

        int multiplier() {
            return multiplier;
        }
    }

    record Round(int start, int normalStart, int perfectStart, int poorStart,
                 int poorEnd, int pressStart, int pressEnd) {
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
            if (pressStart >= 0 && point >= pressStart && point < pressEnd) return Grade.PRESS;
            if (point < normalStart || point >= poorEnd) return Grade.MISS;
            if (point < perfectStart) return Grade.NORMAL;
            if (point < poorStart) return Grade.PERFECT;
            return Grade.POOR;
        }
    }
}
