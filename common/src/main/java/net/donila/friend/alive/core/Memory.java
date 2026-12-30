package net.donila.friend.alive.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Everything one cat remembers, and the only door to it. One instance belongs to one cat and is used from the server thread.
 */
public final class Memory {
    static final int FORMAT = 1;
    private static final long STEP = 20L;

    private int format = FORMAT;
    private long seed;
    private final Journal journal = new Journal();
    private final Trail trail = new Trail();
    private final Facts facts = new Facts();
    private final Promises promises = new Promises();
    private final Habits habits = new Habits();
    private final Mood mood = new Mood();
    private final Map<String, Bond> bonds = new HashMap<>();
    private DayPlan plan;
    private DayPlan yesterday;
    /** Chosen for this very cat in the game; null while he has the usual one. */
    private Temper temper;
    private transient Temper usualTemper = Temper.CURIOUS;
    private transient Initiative initiative = new Initiative();
    private transient Now now;
    private transient boolean dirty;
    private transient int forgets;

    Memory() {
    }

    public Memory(long seed) {
        this.seed = seed;
    }

    /** The same cat with nothing in his memory. The character stays: it is who he is, not what he remembers. */
    public Memory emptied() {
        Memory empty = new Memory(seed);
        empty.temper = temper;
        empty.usualTemper = usualTemper;
        return empty;
    }

    /** Called once a second with the truth from the game. */
    public void step(Now truth) {
        boolean firstVisit = !trail.knows(truth.place()) && !truth.place().traits().isEmpty();
        now = truth;
        dirty = true;
        trail.step(truth.at(), truth.place(), truth.deed());
        if (truth.deed() != null) habits.did(truth.deed(), truth.at());
        if (firstVisit && trail.deeds().size() > 1) {
            write(Event.Kind.FIRST_PLACE, "", "", "");
            initiative.sawNewPlace();
        }
        if (plan == null || plan.day() != truth.at().day()) newDay(truth);
        String done = plan.step(truth, STEP);
        if (done != null) write(Event.Kind.PLAN_DONE, done, "", "");
        mood.calm(truth.at().tick(), temper());
    }

    private void newDay(Now truth) {
        if (plan != null) plan.close();
        yesterday = plan;
        plan = DayPlan.make(truth, yesterday, habits.formed(truth.at()), temper().loves, seed);
        promises.letGo(truth.at());
        journal.fade(truth.at());
    }

    /** Writes down something the game has just reported. Ignored until the cat knows where he is. */
    public Event write(Event.Kind kind, String thing, String who, String whoName) {
        if (now == null) return null;
        Event event = journal.write(now.at(), kind, thing, who, whoName, now.place());
        mood.feel(event, temper());
        if (!who.isEmpty()) bond(who).feel(event);
        dirty = true;
        return event;
    }

    /** The player came near. Greets only after a real absence. */
    public void meet(String who, String name) {
        if (now == null) return;
        Bond bond = bond(who);
        Moment before = bond.seen(name, now.at());
        if (before == null) {
            write(Event.Kind.MET, "", who, name);
            initiative.sessionStarted(now.at(), true);
        } else if (now.at().tick() - before.tick() > 10 * Moment.MINUTE || before.realDay() != now.at().realDay()) {
            write(Event.Kind.REUNION, "", who, name);
            initiative.sessionStarted(now.at(), true);
        }
    }

    /** Takes in what the player said, already cleaned by {@link ChildSafety}. */
    public Heard hear(String who, String clean) {
        if (now == null) return Heard.NOTHING;
        bond(who).talked();
        initiative.answered();
        dirty = true;
        Facts.Fact fact = facts.hear(who, clean, now.at());
        return new Heard(fact, fact == null ? promises.hear(who, clean, now.at()) : null);
    }

    public record Heard(Facts.Fact fact, Promises.Promise promise) {
        static final Heard NOTHING = new Heard(null, null);
    }

    public Initiative.Topic wantsToSay(String who, boolean busy, Random random) {
        return now == null ? null : initiative.choose(now, busy, promises.toMention(who, now.at()) != null, plan != null, temper().gap, random);
    }

    public void spoke(Initiative.Topic topic) {
        initiative.spoke(topic, now.at());
    }

    /** Erases what concerns one player, and keeps the cat's own life. */
    public void forgetAbout(String who) {
        journal.forgetAbout(who);
        facts.forgetAbout(who);
        promises.forgetAbout(who);
        bonds.remove(who);
        forgets++;
        dirty = true;
    }

    /** Drops what this player told last. False when there was nothing. */
    public boolean forgetLast(String who) {
        forgets++;
        dirty = true;
        return facts.forgetLast(who);
    }

    /** Grows with every "forget me" and "forget that", so that a phrase said before it is not kept after it. */
    public int forgets() {
        return forgets;
    }

    /** Whether he also remembers somebody else. */
    public boolean knowsOthers(String than) {
        return bonds.keySet().stream().anyMatch(who -> !who.equals(than));
    }

    /** The name of somebody he has met, or an empty string. Asking does not make an acquaintance. */
    String nameOf(String who) {
        Bond bond = bonds.get(who);
        return bond == null ? "" : bond.name();
    }

    public Bond bond(String who) {
        return bonds.computeIfAbsent(who, id -> new Bond());
    }

    public Now now() {
        return now;
    }

    public Mood.Feeling feeling() {
        return now == null ? Mood.Feeling.CALM : mood.now(now.satiety(), now.energy(), temper());
    }

    public Temper temper() {
        return temper == null ? usualTemper : temper;
    }

    /** Gives this cat a character of his own. */
    public void become(Temper chosen) {
        temper = chosen;
        dirty = true;
    }

    /** The character from the settings, for a cat that got none of his own. */
    public void usually(Temper fromSettings) {
        usualTemper = fromSettings;
    }

    public Journal journal() {
        return journal;
    }

    public Trail trail() {
        return trail;
    }

    public Facts facts() {
        return facts;
    }

    public Promises promises() {
        return promises;
    }

    public Initiative initiative() {
        return initiative;
    }

    public DayPlan plan() {
        return plan;
    }

    public DayPlan yesterdayPlan() {
        return yesterday;
    }

    public List<Habits.Habit> habits() {
        return now == null ? List.of() : habits.formed(now.at());
    }

    boolean isDirty() {
        return dirty;
    }

    void saved() {
        dirty = false;
    }

    int format() {
        return format;
    }

    /** Gson leaves transient fields null. */
    Memory awake() {
        if (initiative == null) initiative = new Initiative();
        return this;
    }
}
