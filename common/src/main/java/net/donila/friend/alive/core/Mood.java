package net.donila.friend.alive.core;

/** How the cat feels. Events push it, time brings it back to his usual self, and what is usual depends on his {@link Temper}. */
public final class Mood {
    private static final double HALF_LIFE_MINUTES = 4.0;

    private double joy = Temper.CURIOUS.usualJoy;
    private double fear;
    private double anger;
    private long felt;

    public void feel(Event event, Temper temper) {
        calm(event.at().tick(), temper);
        double force = Math.abs(event.feeling()) * (0.5 + event.weight() / 2);
        switch (event.kind()) {
            case BLAST, THUNDER, FEAR_FOR_YOU, FELL_IN_WATER, HURT, FAINT -> fear = up(fear, force);
            case HIT_BY_PLAYER, BED_BROKEN -> anger = up(anger, force);
            default -> joy = event.feeling() >= 0 ? up(joy, force) : Math.max(-1, joy - force);
        }
    }

    private static double up(double value, double force) {
        return Math.min(1.0, value + force * (1.0 - Math.max(0, value)));
    }

    public void calm(long tick, Temper temper) {
        double minutes = Math.max(0, tick - felt) / (double) Moment.MINUTE;
        double left = Math.pow(0.5, minutes / HALF_LIFE_MINUTES);
        joy = temper.usualJoy + (joy - temper.usualJoy) * left;
        fear *= left;
        anger *= left;
        felt = Math.max(felt, tick);
    }

    public Feeling now(double satiety, double energy, Temper temper) {
        if (fear > 0.35 && fear >= anger) return Feeling.SCARED;
        if (anger > 0.35) return anger > 0.65 ? Feeling.ANGRY : Feeling.GRUMPY;
        if (joy > 0.45) return Feeling.HAPPY;
        if (satiety < temper.patience || energy < 0.15) return Feeling.GRUMPY;
        return satiety > 0.8 && energy > 0.5 && joy > 0.2 ? Feeling.PURRING : Feeling.CALM;
    }

    /** Feelings the cat can show; {@code modWord} is the mood the mod's bubble and sounds understand. */
    public enum Feeling {
        CALM("спокойно", "спокойно", "calm", "tranquilo"),
        HAPPY("радость", "радуюсь", "happy", "contento"),
        SCARED("испуг", "мне тревожно", "uneasy", "inquieto"),
        GRUMPY("ворчит", "ворчу", "grumpy", "gruñón"),
        ANGRY("злой", "сержусь", "cross", "enfadado"),
        PURRING("мурчит", "мурчу, мне хорошо", "purring, all is well", "ronroneando, estoy a gusto");

        public final String modWord;
        private final String ru;
        private final String en;
        private final String es;

        Feeling(String modWord, String ru, String en, String es) {
            this.modWord = modWord;
            this.ru = ru;
            this.en = en;
            this.es = es;
        }

        public String say(Lang lang) {
            return lang.pick(ru, en, es);
        }
    }
}
