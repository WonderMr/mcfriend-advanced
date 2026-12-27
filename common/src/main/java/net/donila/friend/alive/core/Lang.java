package net.donila.friend.alive.core;

import java.util.Locale;
import java.util.regex.Pattern;

/** Languages the living cat speaks. */
public enum Lang {
    RU, EN, ES;

    private static final Pattern CYRILLIC = Pattern.compile("[а-яё]", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SPANISH = Pattern.compile(
        "[ñ¿¡]|\\b(?:qué|que|dónde|donde|cómo|como|estás|estas|eres|hola|gracias|quiero|hoy|ayer|mañana|recuerdas|haces|vienes|planes|conmigo|gato|por favor)\\b",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    /** Accepts a Minecraft locale such as {@code ru_ru}; anything unknown is English. */
    public static Lang of(String locale) {
        String code = locale == null ? "" : locale.toLowerCase(Locale.ROOT);
        if (code.startsWith("ru") || code.startsWith("uk") || code.startsWith("be")) return RU;
        return code.startsWith("es") ? ES : EN;
    }

    /** The language of what was just said; {@code usual} decides when the text does not. */
    public static Lang detect(String text, Lang usual) {
        if (text == null || text.isBlank()) return usual;
        if (CYRILLIC.matcher(text).find()) return RU;
        if (SPANISH.matcher(text).find()) return ES;
        return usual == ES ? ES : EN;
    }

    public String pick(String ru, String en, String es) {
        return switch (this) {
            case RU -> ru;
            case EN -> en;
            case ES -> es;
        };
    }
}
