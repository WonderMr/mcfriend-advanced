package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What happened, in order. Small things fade, important ones stay, and a faded day leaves a one-line page behind.
 * The split between a journal of events and facts drawn from it follows Agents-Core (https://github.com/IEZhu/Agents, MIT).
 */
public final class Journal {
    static final int MAX_EVENTS = 600;
    static final int MAX_PAGES = 90;
    private static final double GONE = 0.06;

    /** What is left of a day once its small events are gone. */
    public record Page(long day, Map<Event.Kind, Integer> faded, double feeling) {
    }

    private final List<Event> events = new ArrayList<>();
    private final TreeMap<Long, Page> pages = new TreeMap<>();
    private long nextId = 1;

    public Event write(Moment at, Event.Kind kind, String thing, String who, String whoName, Place place) {
        Event event = new Event(nextId++, at, kind, text(thing), text(who), text(whoName), place, kind.weight, kind.feeling, 0);
        events.add(event);
        return event;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    /** How alive a memory is: 1 is vivid, below {@link #GONE} it is forgotten. */
    static double strength(Event event, Moment now) {
        double halfLife = 4.0 + 60.0 * event.weight() * event.weight() + 6.0 * event.recalls();
        return event.weight() * Math.pow(0.5, now.daysSince(event.at()) / halfLife);
    }

    /**
     * Forgets what has faded. Two latest real days of play are kept whole, so that "yesterday" survives
     * even when twenty Minecraft days went by in one evening.
     */
    public void fade(Moment now) {
        long keepFrom = previousRealDay(now);
        List<Event> gone = new ArrayList<>(events.stream()
            .filter(event -> event.at().realDay() < keepFrom && event.weight() < 1.0 && strength(event, now) < GONE).toList());
        int extra = events.size() - gone.size() - MAX_EVENTS;
        if (extra > 0) {
            events.stream().filter(event -> !gone.contains(event))
                .sorted(Comparator.comparingDouble(event -> strength(event, now))).limit(extra).forEach(gone::add);
        }
        for (Event event : gone) {
            Page old = pages.getOrDefault(event.at().day(), new Page(event.at().day(), Map.of(), 0));
            Map<Event.Kind, Integer> faded = new EnumMap<>(Event.Kind.class);
            faded.putAll(old.faded());
            faded.merge(event.kind(), 1, Integer::sum);
            pages.put(old.day(), new Page(old.day(), Map.copyOf(faded), old.feeling() + event.feeling()));
        }
        events.removeAll(gone);
        while (pages.size() > MAX_PAGES) pages.pollFirstEntry();
    }

    /** The latest real day before today on which anything happened, or today. */
    private long previousRealDay(Moment now) {
        return events.stream().mapToLong(event -> event.at().realDay()).filter(day -> day < now.realDay()).max().orElse(now.realDay());
    }

    public List<Event> ofDay(long day) {
        return events.stream().filter(event -> event.at().day() == day).toList();
    }

    public List<Event> all() {
        return List.copyOf(events);
    }

    public List<Page> pages() {
        return List.copyOf(pages.values());
    }

    public boolean has(Event.Kind kind, String who) {
        return events.stream().anyMatch(event -> event.kind() == kind && event.who().equals(who));
    }

    /** Coming back to a memory makes it last longer. */
    public void recall(Event event) {
        int at = events.indexOf(event);
        if (at >= 0) events.set(at, event.recalled());
    }

    void forgetAbout(String who) {
        events.removeIf(event -> event.who().equals(who));
    }
}
