package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/** What the cat does at the same time of day often enough to call it a habit. */
public final class Habits {
    static final int DAYS_TO_FORM = 3;
    private static final int WINDOW = 8;

    /** @param days on how many of the recent days it happened */
    public record Habit(String deed, PartOfDay part, int days) {
        public String key() {
            return deed + "@" + part;
        }
    }

    private final TreeMap<String, TreeSet<Long>> seen = new TreeMap<>();

    public void did(String deed, Moment now) {
        if (!Vocabulary.plannable(deed)) return;
        TreeSet<Long> days = seen.computeIfAbsent(deed + "@" + now.part(), key -> new TreeSet<>());
        days.add(now.day());
        days.headSet(now.day() - WINDOW).clear();
    }

    public List<Habit> formed(Moment now) {
        List<Habit> habits = new ArrayList<>();
        seen.forEach((key, days) -> {
            int recent = days.tailSet(now.day() - WINDOW).size();
            String[] parts = key.split("@");
            if (recent >= DAYS_TO_FORM) habits.add(new Habit(parts[0], PartOfDay.valueOf(parts[1]), recent));
        });
        habits.sort((a, b) -> Integer.compare(b.days(), a.days()));
        return habits;
    }
}
