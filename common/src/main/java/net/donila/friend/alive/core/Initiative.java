package net.donila.friend.alive.core;

import java.util.Random;

/**
 * When the cat speaks first, and when he keeps quiet. Quiet is the usual answer.
 * He never asks anyone to stay longer, and after a long time in the game he suggests a break.
 */
public final class Initiative {
    private static final long BREAK_AFTER = 75 * Moment.MINUTE;
    private static final long HUSH = 15 * Moment.MINUTE;

    public enum Topic { GREETING, BREAK, PROMISE, MORNING_PLAN, NEW_PLACE, EVENING }

    private long quietUntil;
    private long lastOwnWords = -HUSH;
    private int unanswered;
    private long sessionStart = -1;
    private boolean breakOffered;
    private long planTold = -1;
    private long eveningTold = -1;
    private boolean greetingDue;
    private boolean newPlaceDue;

    public void sessionStarted(Moment now, boolean greet) {
        sessionStart = now.tick();
        breakOffered = false;
        unanswered = 0;
        quietUntil = 0; // the clock of the world stands while nobody plays: a goodbye would swallow the next greeting
        greetingDue = greet;
    }

    /** "Be quiet": the cat stays quiet for a while and does not take offence. */
    public void hush(Moment now) {
        quietUntil = now.tick() + HUSH;
    }

    public void mayTalk() {
        quietUntil = 0;
    }

    public void answered() {
        unanswered = 0;
    }

    public void sawNewPlace() {
        newPlaceDue = true;
    }

    public boolean hushed(Moment now) {
        return now.tick() < quietUntil;
    }

    /**
     * Picks what to speak of, or null to stay silent.
     *
     * @param busy the player is fighting, in a menu, or just spoke to someone
     * @param gap the shortest pause between two remarks of a cat with this character
     */
    public Topic choose(Now now, boolean busy, boolean promiseDue, boolean planReady, long gap, Random random) {
        Moment at = now.at();
        if (hushed(at) || busy || now.danger() || "sleep".equals(now.deed()) || "faint".equals(now.deed())) return null;
        if (greetingDue) return Topic.GREETING;
        if (!breakOffered && sessionStart >= 0 && at.tick() - sessionStart >= BREAK_AFTER) return Topic.BREAK;
        // Each unanswered remark doubles the pause: a cat that is being ignored goes about his own business.
        if (at.tick() - lastOwnWords < gap << Math.min(unanswered, 4)) return null;
        if (promiseDue) return Topic.PROMISE;
        if (planReady && at.part() == PartOfDay.MORNING && planTold != at.day()) return Topic.MORNING_PLAN;
        if (newPlaceDue && random.nextInt(3) == 0) return Topic.NEW_PLACE;
        if (at.part() == PartOfDay.EVENING && eveningTold != at.day() && random.nextInt(3) == 0) return Topic.EVENING;
        return null;
    }

    public void spoke(Topic topic, Moment now) {
        lastOwnWords = now.tick();
        unanswered++;
        switch (topic) {
            case GREETING -> greetingDue = false;
            case BREAK -> breakOffered = true;
            case MORNING_PLAN -> planTold = now.day();
            case EVENING -> eveningTold = now.day();
            case NEW_PLACE -> newPlaceDue = false;
            case PROMISE -> { }
        }
    }
}
