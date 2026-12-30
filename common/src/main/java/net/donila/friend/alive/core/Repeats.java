package net.donila.friend.alive.core;

import java.util.HashMap;
import java.util.Map;

/** The same thing from the same player within a minute is one memory. A thing that goes on for longer is remembered again. */
public final class Repeats {
    private record What(Event.Kind kind, String who) {
    }

    private final Map<What, Long> remembered = new HashMap<>();

    /** Whether this has just been remembered. If not, it counts as remembered from now on. */
    public boolean again(Event.Kind kind, String who, long tick) {
        What what = new What(kind, who);
        Long last = remembered.get(what);
        if (last != null && tick - last < Moment.MINUTE) return true;
        remembered.put(what, tick);
        return false;
    }
}
