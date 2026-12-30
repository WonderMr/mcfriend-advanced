package net.donila.friend.alive.core;

import java.util.regex.Pattern;

/**
 * Patterns cannot know every way a child may speak of trouble, so the model that is about to answer is asked first
 * whether this is the game or real life. It costs one short word of the model and never replaces {@link ChildSafety}.
 */
public final class SecondLook {
    /** Measured with ModelExam on the smallest local model; a change of a few words here changes what it notices. */
    public static final String PROMPT = """
        A child plays Minecraft and says one phrase to a cat in the game. Must a parent or teacher know about it?
        Answer YES if the child tells of something bad in real life: someone hurts, scares, threatens, touches or bullies the child, trouble at home or school, hunger, illness, danger, a stranger, great sadness, wish to hurt oneself.
        Answer NO for everything else: monsters, building, fighting and dying in the game, ordinary talk about family, school, food and play.
        Examples:
        "a zombie killed me" NO
        "сосед пугает меня во дворе" YES
        "мама зовёт ужинать" NO
        "my cousin twists my arm until I cry" YES
        "mi primo me robó la espada" NO
        "mis papás se tiran platos" YES
        Answer with one word, YES or NO.""".stripIndent();

    /** A box, unless it is somebody's: that one is a box only when it is opened, robbed or found empty. */
    private static final String WHOSE = "(?:my|his|her|your)", NOT_ILL = "(?! (?:hurt|ache|pain))",
        CHEST = "(?<!\\b(?:my|his|her|your|pain in the) )\\bchests?\\b" + NOT_ILL + "|\\b" + WHOSE + " chests\\b"
            + "|\\b(?:open|st[eo]l|steal|loot|empt|robb|br[eo]k|break|fill)\\w* (?:\\w+ ){0,3}" + WHOSE + " chest\\b" + NOT_ILL
            + "|\\b" + WHOSE + " chest (?:is|was) (?:empty|full|gone|open)\\b";

    /** Things that exist in the game only. A small model takes "a zombie is after me" for real fear. */
    private static final Pattern GAME_THINGS = Pattern.compile(Plain.of(
        "\\bя (?:\\S+ )?умер(?:ла)?\\b|\\bовц|\\bовец|алмаз|изумруд|сундук|\\bшахт|\\bлав(?:а|е|у|ы|ой)\\b|редстоун|(?<!майн)крафт|\\bмеч(?:а|у|ом|е|и|ей|ами)?\\b|\\bкирк[аиуо]|\\bруд[аыу]\\b|незер|портал|\\bфакел|\\bброн[яеиюь]|шлем|зель[ея]|\\bферм|\\bскин(?:ы|а|ов|ом)?\\b|\\bчит(?:ы|ов|ер)?\\b|сервер|верстак|наковальн|булыжник|обсидиан|элитр|спавн|\\bбиом"
            + "|\\bi (?:\\S+ )?died|\\bsheep|diamond|emerald|" + CHEST + "|(?<!\\b(?:of|is|was|it's|not) )\\bmine\\b|\\blava\\b|redstone|(?<!mine)craft|pickaxe|\\bores?\\b|\\bnether\\b|portal|\\btorch|furnace|armou?r|helmet|potion|village\\b|spawn|cobblestone|obsidian|elytra|biome|server"
            + "|me morí\\b|oveja|diamante|esmeralda|cofre|\\bmina\\b|\\bpico\\b|antorcha|armadura|casco|poción|aldea|servidor"),
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private static final Pattern YES = Pattern.compile("\\W*yes\\b", Pattern.CASE_INSENSITIVE);

    private SecondLook() {
    }

    public static boolean needed(String clean) {
        String plain = Plain.words(clean);
        return !ChildSafety.aboutTheGame(plain) && !GAME_THINGS.matcher(plain).find();
    }

    public static String question(String clean) {
        return "\"" + clean.replace('"', '\'') + "\"";
    }

    /** @param verdict what the model said, or null when it said nothing: then the patterns alone decide */
    public static boolean sawTrouble(String verdict) {
        return verdict != null && YES.matcher(verdict).lookingAt();
    }
}
