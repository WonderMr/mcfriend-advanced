package net.donila.friend.alive.core;

/** Parts of a Minecraft day, by the world clock (0 is sunrise, 24000 ticks a day). */
public enum PartOfDay {
    MORNING("утром", "in the morning", "por la mañana"),
    DAY("днём", "during the day", "durante el día"),
    EVENING("вечером", "in the evening", "por la tarde"),
    NIGHT("ночью", "at night", "por la noche");

    private final String ru;
    private final String en;
    private final String es;

    PartOfDay(String ru, String en, String es) {
        this.ru = ru;
        this.en = en;
        this.es = es;
    }

    public static PartOfDay of(long dayTime) {
        long clock = Math.floorMod(dayTime, Moment.DAY_TICKS);
        if (clock < 5000L || clock >= 23000L) return MORNING;
        if (clock < 10500L) return DAY;
        return clock < 13000L ? EVENING : NIGHT;
    }

    public String say(Lang lang) {
        return lang.pick(ru, en, es);
    }
}
