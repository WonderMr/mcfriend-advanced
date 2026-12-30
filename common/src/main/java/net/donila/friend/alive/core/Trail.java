package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.List;

/** Where the cat has been and what he was busy with there. */
public final class Trail {
    static final int MAX_VISITS = 160;
    static final int MAX_DEEDS = 400;
    /** Shorter than this a place was only passed by, and a deed was only a glance. */
    private static final long WORTH_A_WORD = 100L;

    public record Visit(Place place, Moment from, Moment to) {
        boolean lasted() {
            return to.tick() - from.tick() >= WORTH_A_WORD;
        }

        boolean during(Deed deed) {
            return deed.to().tick() >= from.tick() && deed.from().tick() <= to.tick();
        }
    }

    public record Deed(String key, Place place, Moment from, Moment to) {
        long ticks() {
            return to.tick() - from.tick();
        }
    }

    private final List<Visit> visits = new ArrayList<>();
    private final List<Deed> deeds = new ArrayList<>();

    /** Called about once a second with what is really going on. A null deed means the cat has no words for it. */
    public void step(Moment now, Place place, String deed) {
        Visit last = visits.isEmpty() ? null : visits.get(visits.size() - 1);
        if (last != null && last.place().sameAs(place)) {
            visits.set(visits.size() - 1, new Visit(last.place(), last.from(), now));
        } else {
            if (last != null && !last.lasted() && visits.size() > 1) visits.remove(visits.size() - 1);
            visits.add(new Visit(place, now, now));
        }
        if (visits.size() > MAX_VISITS) visits.remove(0);

        if (deed == null) return;
        Deed doing = deeds.isEmpty() ? null : deeds.get(deeds.size() - 1);
        boolean goesOn = doing != null && doing.key().equals(deed) && doing.to().day() == now.day()
            && now.tick() - doing.to().tick() <= Moment.MINUTE;
        if (goesOn) {
            deeds.set(deeds.size() - 1, new Deed(deed, doing.place(), doing.from(), now));
        } else {
            deeds.add(new Deed(deed, place, now, now));
        }
        if (deeds.size() > MAX_DEEDS) deeds.remove(0);
    }

    public Visit here() {
        return visits.isEmpty() ? null : visits.get(visits.size() - 1);
    }

    /** The place the cat came from: the last one he really stayed at before this one. */
    public Visit cameFrom() {
        for (int i = visits.size() - 2; i >= 0; i--) {
            if (visits.get(i).lasted()) return visits.get(i);
        }
        return null;
    }

    public List<Visit> visitsOf(long day) {
        return visits.stream().filter(visit -> visit.lasted() && visit.from().day() <= day && visit.to().day() >= day).toList();
    }

    /** What filled the day, longest first, each deed once. */
    public List<Deed> deedsOf(long day) {
        List<Deed> merged = new ArrayList<>();
        for (Deed deed : deeds) {
            if (deed.from().day() != day || deed.ticks() < WORTH_A_WORD) continue;
            Deed same = merged.stream().filter(other -> other.key().equals(deed.key())).findFirst().orElse(null);
            if (same == null) {
                merged.add(deed);
            } else {
                Deed longer = deed.ticks() > same.ticks() ? deed : same;
                Moment to = new Moment(longer.from().tick() + same.ticks() + deed.ticks(), day, longer.to().realDay(), longer.to().part());
                merged.set(merged.indexOf(same), new Deed(deed.key(), longer.place(), longer.from(), to));
            }
        }
        merged.sort((a, b) -> Long.compare(b.ticks(), a.ticks()));
        return merged;
    }

    public List<Deed> deeds() {
        return List.copyOf(deeds);
    }

    public boolean knows(Place place) {
        return visits.stream().anyMatch(visit -> visit.place().sameAs(place) || !place.traits().isEmpty() && visit.place().traits().equals(place.traits()));
    }

    /** The latest day before {@code day} that left any trace, or -1. */
    public long dayBefore(long day) {
        return deeds.stream().mapToLong(deed -> deed.from().day()).filter(other -> other < day).max().orElse(-1);
    }
}
