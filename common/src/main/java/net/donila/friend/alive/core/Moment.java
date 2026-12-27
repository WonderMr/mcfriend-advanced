package net.donila.friend.alive.core;

/**
 * A point in time as the cat knows it.
 *
 * @param tick    game time, only ever grows
 * @param day     Minecraft day; sleeping moves it
 * @param realDay real calendar day (epoch day), so that "yesterday" also works for the person playing
 */
public record Moment(long tick, long day, long realDay, PartOfDay part) {
    public static final long DAY_TICKS = 24000L;
    public static final long MINUTE = 1200L;

    public static Moment at(long gameTime, long dayTime, long realDay) {
        // The Minecraft day starts at sunrise, and 23000 is already the next morning's light.
        return new Moment(gameTime, Math.floorDiv(dayTime + 1000L, DAY_TICKS), realDay, PartOfDay.of(dayTime));
    }

    public long daysSince(Moment earlier) {
        return Math.max(0L, day - earlier.day);
    }
}
