package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** What the cat wants from the day. Made in the morning, checked against what really happened. */
public final class DayPlan {
    private static final int SIZE = 3;
    /** Ten seconds of the real deed are enough to call it done. */
    private static final long ENOUGH = 200L;
    /** Things the cat can really set out to do by himself, whatever the player is busy with. */
    public static final List<String> OWN = List.of("water", "flowers", "sun", "fire", "critters", "stars");
    private static final List<String> WISHES = List.of("water", "flowers", "sun", "fire", "critters", "stars", "follow");

    /** Both are about getting warm: one of them a day is enough to dream of. */
    private static final Map<String, String> TWINS = Map.of("sun", "fire", "fire", "sun");

    public enum Status { PLANNED, DONE, DROPPED }

    public enum Why { HUNGRY, TIRED, NOT_FINISHED, HABIT, WISH }

    public enum Reason { NONE, RAIN, WITH_YOU, NO_TIME }

    public record Item(String deed, Why why, Status status, Reason reason, long spent) {
    }

    private long day;
    private final List<Item> items = new ArrayList<>();
    private long rainTicks;
    private long togetherTicks;

    private DayPlan() {
    }

    public static DayPlan make(Now now, DayPlan yesterday, List<Habits.Habit> habits, List<String> loves, long seed) {
        Set<String> chosen = new LinkedHashSet<>();
        List<Item> items = new ArrayList<>();
        if (now.satiety() < 0.4) add(items, chosen, "eat", Why.HUNGRY);
        if (now.energy() < 0.3) add(items, chosen, "sleep", Why.TIRED);
        if (yesterday != null) {
            yesterday.items.stream().filter(item -> item.status() != Status.DONE && item.why() != Why.NOT_FINISHED)
                .limit(1).forEach(item -> add(items, chosen, item.deed(), Why.NOT_FINISHED));
        }
        habits.stream().filter(habit -> !habit.deed().equals("sleep")).limit(1)
            .forEach(habit -> add(items, chosen, habit.deed(), Why.HABIT));
        // What he loves is drawn three times as often as the rest.
        List<String> wishes = new ArrayList<>(WISHES);
        wishes.addAll(loves);
        wishes.addAll(loves);
        Random random = new Random(seed * 31 + now.at().day());
        for (int tries = 0; items.size() < SIZE && tries < 50; tries++) {
            String wish = wishes.get(random.nextInt(wishes.size()));
            if (!chosen.contains(TWINS.getOrDefault(wish, ""))) add(items, chosen, wish, Why.WISH);
        }
        DayPlan plan = new DayPlan();
        plan.day = now.at().day();
        plan.items.addAll(items);
        return plan;
    }

    private static void add(List<Item> items, Set<String> chosen, String deed, Why why) {
        if (items.size() < SIZE && Vocabulary.plannable(deed) && chosen.add(deed)) {
            items.add(new Item(deed, why, Status.PLANNED, Reason.NONE, 0));
        }
    }

    /** Counts real time spent. Returns the deed that has just been fulfilled, or null. */
    public String step(Now now, long ticks) {
        if (now.weather().equals("rain") || now.weather().equals("storm")) rainTicks += ticks;
        if ("follow".equals(now.deed())) togetherTicks += ticks;
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            if (item.status() != Status.PLANNED || !item.deed().equals(now.deed())) continue;
            long spent = item.spent() + ticks;
            boolean done = spent >= ENOUGH;
            items.set(i, new Item(item.deed(), item.why(), done ? Status.DONE : Status.PLANNED, Reason.NONE, spent));
            return done ? item.deed() : null;
        }
        return null;
    }

    /** The day is over: names an honest reason for what was not done. */
    public void close() {
        Reason reason = rainTicks > 6000 ? Reason.RAIN : togetherTicks > 6000 ? Reason.WITH_YOU : Reason.NO_TIME;
        items.replaceAll(item -> item.status() == Status.PLANNED
            ? new Item(item.deed(), item.why(), Status.DROPPED, reason, item.spent()) : item);
    }

    public long day() {
        return day;
    }

    public List<Item> items() {
        return List.copyOf(items);
    }

    /** Wishes still open that he can go and carry out himself. */
    public List<String> open() {
        return items.stream().filter(item -> item.status() == Status.PLANNED).map(Item::deed).filter(OWN::contains).toList();
    }

    public String say(Lang lang) {
        List<String> open = say(Status.PLANNED, lang);
        List<String> done = say(Status.DONE, lang);
        List<String> dropped = say(Status.DROPPED, lang);
        StringBuilder text = new StringBuilder();
        if (!open.isEmpty()) text.append(lang.pick("Сегодня хочу ", "Today I want ", "Hoy quiero ")).append(join(open, lang)).append(". ");
        if (!done.isEmpty()) {
            text.append(lang.pick(open.isEmpty() ? "Всё, что хотел, успел: " : "Уже успел: ",
                open.isEmpty() ? "I did everything I wanted: " : "Already done: ",
                open.isEmpty() ? "Hice todo lo que quería: " : "Ya hecho: ")).append(join(done, lang)).append(". ");
        }
        if (!dropped.isEmpty()) {
            Reason reason = items.stream().filter(item -> item.status() == Status.DROPPED).findFirst().orElseThrow().reason();
            text.append(lang.pick("Не вышло ", "Did not manage ", "No pude ")).append(join(dropped, lang)).append(switch (reason) {
                case RAIN -> lang.pick(", дождь помешал. ", ", the rain got in the way. ", ", la lluvia no me dejó. ");
                case WITH_YOU -> lang.pick(", зато был с тобой. ", ", but I was with you. ", ", pero estuve contigo. ");
                default -> lang.pick(", времени не хватило. ", ", there was no time. ", ", no hubo tiempo. ");
            });
        }
        return text.toString().strip();
    }

    private List<String> say(Status status, Lang lang) {
        return items.stream().filter(item -> item.status() == status).map(item -> Vocabulary.will(item.deed(), lang)).toList();
    }

    static String join(List<String> parts, Lang lang) {
        if (parts.size() < 2) return String.join("", parts);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + lang.pick(" и ", " and ", " y ") + parts.get(parts.size() - 1);
    }
}
