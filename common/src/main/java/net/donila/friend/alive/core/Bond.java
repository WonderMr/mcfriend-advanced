package net.donila.friend.alive.core;

/**
 * What one player is to the cat. Time apart never makes it worse: a child must not lose a friend for going to bed.
 */
public final class Bond {
    private String name = "";
    private double trust = 0.3;
    private double warmth = 0.1;
    private int daysTogether;
    private long lastDay = -1;
    private Moment lastSeen;
    private int words;

    public enum Stage { NEW, FAMILIAR, FRIEND, CLOSE }

    /** Marks that the player is here. Returns when they were last seen, or null the first time. */
    public Moment seen(String playerName, Moment now) {
        Moment before = lastSeen;
        name = playerName;
        if (now.day() != lastDay) {
            daysTogether++;
            lastDay = now.day();
            warmth = Math.min(1, warmth + 0.02);
            trust = Math.min(1, trust + 0.02);
        }
        lastSeen = now;
        return before;
    }

    public void talked() {
        words++;
        warmth = Math.min(1, warmth + 0.004);
    }

    public void feel(Event event) {
        switch (event.kind()) {
            case GIFT -> warmth = Math.min(1, warmth + 0.05);
            case SAVED -> trust = Math.min(1, trust + 0.2);
            case HIT_BY_PLAYER -> trust = Math.max(0.1, trust - 0.04);
            default -> { }
        }
    }

    public Stage stage() {
        double closeness = (trust + warmth) / 2;
        if (daysTogether < 2) return Stage.NEW;
        if (closeness < 0.4) return Stage.FAMILIAR;
        return closeness < 0.7 ? Stage.FRIEND : Stage.CLOSE;
    }

    public String name() {
        return name;
    }

    public int daysTogether() {
        return daysTogether;
    }

    public Moment lastSeen() {
        return lastSeen;
    }
}
