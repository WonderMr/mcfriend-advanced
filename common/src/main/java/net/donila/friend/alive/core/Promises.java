package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Things to do together that the player spoke of. The cat may bring one up once.
 * Nothing is ever "broken": an old one is quietly let go, so a child is not made to feel guilty.
 */
public final class Promises {
    static final int LET_GO_AFTER_DAYS = 6;
    private static final int MAX = 40;
    private static final int MAX_LENGTH = 120;

    public enum Status { OPEN, DONE, LET_GO }

    public record Promise(String who, String words, Moment made, Status status, boolean mentioned) {
        Promise with(Status next, boolean said) {
            return new Promise(who, words, made, next, said);
        }
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern MADE = Pattern.compile(
        "\\b(?:обещаю|завтра|в следующий раз|давай потом|promise|tomorrow|next time|prometo|la próxima vez|mañana (?!por))\\b", FLAGS);
    private static final Pattern KEPT = Pattern.compile(
        "\\b(?:я (?:сделал|сделала|выполнил|выполнила)|мы (?:сделали|построили|успели)|готово|как обещал|как обещала"
            + "|i did it|we did it|as promised|it's done|lo hice|lo hicimos|como prometí|ya está)\\b", FLAGS);

    private final List<Promise> promises = new ArrayList<>();

    public Promise hear(String who, String said, Moment now) {
        if (KEPT.matcher(said).find()) {
            for (int i = promises.size() - 1; i >= 0; i--) {
                Promise promise = promises.get(i);
                if (promise.who().equals(who) && promise.status() == Status.OPEN) {
                    promises.set(i, promise.with(Status.DONE, true));
                    return promises.get(i);
                }
            }
            return null;
        }
        if (said.contains("?") || said.length() > MAX_LENGTH || !MADE.matcher(said).find()) return null;
        Promise promise = new Promise(who, said.strip(), now, Status.OPEN, false);
        promises.add(promise);
        if (promises.size() > MAX) promises.remove(0);
        return promise;
    }

    /** One that is due and was not brought up yet, or null. */
    public Promise toMention(String who, Moment now) {
        return promises.stream().filter(promise -> promise.who().equals(who) && promise.status() == Status.OPEN && !promise.mentioned()
            && (promise.made().day() < now.day() || promise.made().realDay() < now.realDay())).findFirst().orElse(null);
    }

    public void mentioned(Promise promise) {
        int at = promises.indexOf(promise);
        if (at >= 0) promises.set(at, promise.with(Status.OPEN, true));
    }

    public void letGo(Moment now) {
        promises.replaceAll(promise -> promise.status() == Status.OPEN && now.daysSince(promise.made()) > LET_GO_AFTER_DAYS
            && promise.made().realDay() < now.realDay() ? promise.with(Status.LET_GO, true) : promise);
    }

    public List<Promise> open(String who) {
        return promises.stream().filter(promise -> promise.who().equals(who) && promise.status() == Status.OPEN).toList();
    }

    void forgetAbout(String who) {
        promises.removeIf(promise -> promise.who().equals(who));
    }
}
