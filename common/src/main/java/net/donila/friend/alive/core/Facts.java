package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the cat holds to be true, with a hard line between what he was told and what he only supposes.
 * A guess is never spoken as knowledge. The idea is taken from the claims store of Agents-Core (MIT).
 */
public final class Facts {
    static final int MAX_FACTS = 120;
    private static final int MAX_LENGTH = 120;

    public enum Status { TOLD, GUESS }

    /**
     * @param text   the player's own words for {@link Status#TOLD}, a vocabulary key for {@link Status#GUESS}
     * @param basis  how many separate days support a guess; 1 for something told
     */
    public record Fact(String key, String who, String text, Status status, int basis, Moment since) {
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern REMEMBER = Pattern.compile(
        "^\\s*(?:запомни|запомнишь|remember(?: that)?|recuerda(?: que)?)\\s*[,:]?\\s+(.+)$", FLAGS);
    private static final Pattern LIKES = Pattern.compile(
        "(?:^|[.!?,;]\\s*)((?:я (?:очень |больше всего )?(?:люблю|обожаю|не люблю|боюсь)|мо[йяиё]\\S* (?:любим|сам)\\S+"
            + "|i (?:really )?(?:like|love|hate|don't like|do not like)|i am (?:afraid|scared) of|i'm (?:afraid|scared) of|my favou?rite"
            + "|(?:no )?me (?:gusta|gustan|encanta|encantan|da miedo|dan miedo)|mi \\S+ favorit[oa])\\b[^.!?;]+)", FLAGS);

    private final List<Fact> facts = new ArrayList<>();

    /** Keeps what the player said about themself in their own words. Returns what was kept, or null. */
    public Fact hear(String who, String said, Moment now) {
        Matcher asked = REMEMBER.matcher(said);
        String words = null;
        if (asked.matches()) {
            words = asked.group(1);
        } else {
            Matcher likes = LIKES.matcher(said);
            if (likes.find()) words = likes.group(1);
        }
        if (words == null || said.contains("?")) return null;
        words = words.strip().replaceAll("\\s+", " ").replaceAll("[.!,;:]+$", "");
        if (words.isEmpty() || words.length() > MAX_LENGTH) return null;
        Fact fact = new Fact("told:" + words.toLowerCase(Locale.ROOT), who, words, Status.TOLD, 1, now);
        put(fact);
        return fact;
    }

    /** A habit the cat noticed. It stays a guess however often it is seen. */
    public void suppose(String who, String habitKey, int days, Moment now) {
        put(new Fact("habit:" + habitKey, who, habitKey, Status.GUESS, days, now));
    }

    private void put(Fact fact) {
        facts.removeIf(old -> old.key().equals(fact.key()) && old.who().equals(fact.who()));
        facts.add(fact);
        if (facts.size() > MAX_FACTS) {
            Fact weakest = facts.stream().filter(old -> old.status() == Status.GUESS).findFirst().orElse(facts.get(0));
            facts.remove(weakest);
        }
    }

    public List<Fact> about(String who, Status status) {
        return facts.stream().filter(fact -> fact.who().equals(who) && fact.status() == status).toList();
    }

    public List<Fact> all() {
        return List.copyOf(facts);
    }

    /** Drops what was told last; for "forget that". */
    public boolean forgetLast(String who) {
        for (int i = facts.size() - 1; i >= 0; i--) {
            if (facts.get(i).who().equals(who) && facts.get(i).status() == Status.TOLD) {
                facts.remove(i);
                return true;
            }
        }
        return false;
    }

    void forgetAbout(String who) {
        facts.removeIf(fact -> fact.who().equals(who));
    }
}
