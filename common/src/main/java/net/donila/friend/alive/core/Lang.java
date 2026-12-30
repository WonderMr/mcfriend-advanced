package net.donila.friend.alive.core;

import java.util.Locale;
import java.util.regex.Pattern;

/** Languages the living cat speaks. */
public enum Lang {
    RU, EN, ES;

    private static final Pattern CYRILLIC = Pattern.compile("[а-яё]", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SPANISH = Pattern.compile(
        "[ñ¿¡]|\\b(?:qué|que|dónde|donde|cómo|como|estás|estas|eres|hola|gracias|quiero|hoy|ayer|mañana|recuerdas|haces|vienes|planes|conmigo|gato|por favor"
            + "|mi|mis|una|del|está|esta|están|estan|estoy|soy|tengo|tiene|muy|pero|porque|nos|nadie|alguien|siempre|casa|escuela|cole|colegio|papá|mamá|padre|madre|hermano|hermana|abuelo|abuela|tío|tía|niños"
            + "|pega|pegan|corto|duele|toca|miedo|triste|ayuda|ayúdame|ayudame|vamos|aquí|aqui|quién|quien|cuando|también|tambien"
            + ")\\b"
            // They are English as well: a hay bale, "yo, what is that".
            + "|(?<!\\b(?:the|this|that|some|of|more|my|your|with|for|need|get|got|eats?|make|and) )\\bhay (?!(?:bales?|blocks?|and|is|for|to|from|in|on|here|there|now|please)\\b)\\p{L}"
            + "|\\byo (?!(?:bor[yi]a|what|where|who|how|why|when|dude|bro|man|guys|cat|buddy|check|look|come|the|this|that|i|you|we|let|is|can|do|are|my)\\b)\\p{L}",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    /** Accepts a Minecraft locale such as {@code ru_ru}; anything unknown is English. */
    public static Lang of(String locale) {
        String code = locale == null ? "" : locale.toLowerCase(Locale.ROOT);
        if (code.startsWith("ru") || code.startsWith("uk") || code.startsWith("be")) return RU;
        return code.startsWith("es") ? ES : EN;
    }

    private static final Pattern LATIN = Pattern.compile("\\p{IsLatin}{3}");

    /** The language of what was just said; {@code usual} decides when the text does not. */
    public static Lang detect(String text, Lang usual) {
        if (text == null || text.isBlank()) return usual;
        if (CYRILLIC.matcher(text).find()) return RU;
        if (SPANISH.matcher(text).find()) return ES;
        return usual == ES || !LATIN.matcher(text).find() ? usual : EN;
    }

    public String pick(String ru, String en, String es) {
        return switch (this) {
            case RU -> ru;
            case EN -> en;
            case ES -> es;
        };
    }
}
