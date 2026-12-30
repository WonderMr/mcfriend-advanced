package net.donila.friend.alive.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds in the chat what is said to the cat. Children write without commas and put the name anywhere. */
public final class Address {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final String BORYA = "боря|борь|borya|boria";
    /** After these a name is a call even without a comma. "Si" without its accent is not here: it also means "if". */
    private static final String GREETING = "привет|приветик|здравствуй|эй|ей|ой|ну|слушай|смотри|пожалуйста|помоги|спасибо|да|нет|ладно|hey|hi|hello|ok|okay|please|help|thanks|yes|no|look|listen"
        + "|hola|oye|mira|gracias|ayuda|sí|vale|por favor|buenos d[ií]as|buenas(?: tardes| noches)?";

    private Address() {
    }

    /**
     * @param ownName the name a player gave him, or null
     * @return the words without the name, the name itself when he is only called, or null when it is not for him
     */
    public static String question(String message, String ownName) {
        String said = Plain.composed(message).strip();
        String name = "@?(?:" + BORYA + (ownName == null || ownName.isBlank() ? "" : "|" + Pattern.quote(Plain.composed(ownName).strip())) + ")";
        if (find("^[¡¿]*" + name + "[\\s,.!?…)]*$", said) != null) return "Боря";
        Matcher first = find("^[¡¿]*" + name + "(?:\\s*[,.!?:—-]+\\s*|\\s+)(\\S.*)$", said);
        if (first != null) return first.group(1);
        Matcher inside = find("^(.*[,.!?…])\\s*[¡¿]*" + name + "(?:\\s*[,!:]\\s*|\\s+)(\\S.*)$", said);
        if (inside != null) return inside.group(1) + " " + inside.group(2);
        Matcher greeted = find("^([¡¿]*(?:" + GREETING + "))[\\s,]+" + name + "(?:\\s*[,.!?:]+\\s*|\\s+)(\\S.*)$", said);
        if (greeted != null) return greeted.group(1) + " " + greeted.group(2);
        // "This is Borya" and "my name is Borya" are said about him.
        Matcher last = find("^(.*[^\\s,])(?<!\\bзовут|\\bэто|\\bis|\\bllama|\\bes)[\\s,]+" + name + "\\s*([.!?…)]*)$", said);
        return last == null ? null : last.group(1) + last.group(2);
    }

    private static Matcher find(String pattern, String said) {
        Matcher found = Pattern.compile(pattern, FLAGS).matcher(said);
        return found.find() ? found : null;
    }
}
