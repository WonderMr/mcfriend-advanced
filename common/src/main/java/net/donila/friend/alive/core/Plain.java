package net.donila.friend.alive.core;

import java.text.Normalizer;

/**
 * Makes different ways of typing one word equal: no accents on Latin letters, е for ё, one kind of apostrophe.
 * The length does not change, so a place found in the plain text is the same place in the composed one.
 */
final class Plain {
    private Plain() {
    }

    /** One character per letter, whatever the keyboard sent. */
    static String composed(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC);
    }

    /** Works on patterns too: it touches nothing that means something in a regular expression. */
    static String of(String text) {
        String composed = composed(text);
        StringBuilder plain = new StringBuilder(composed.length());
        for (int i = 0; i < composed.length(); i++) plain.append(plain(composed.charAt(i)));
        return plain.toString();
    }

    /** The same with one space between words, so a pattern need not allow for more. Places in it are no longer those in the text. */
    static String words(String text) {
        return of(text).replaceAll("\\s+", " ");
    }

    private static char plain(char letter) {
        if (letter == 'ё') return 'е';
        if (letter == 'Ё') return 'Е';
        if (letter == '\u2019' || letter == '\u02BC' || letter == '`') return '\'';
        if (letter < '\u00C0' || Character.UnicodeScript.of(letter) != Character.UnicodeScript.LATIN) return letter;
        return Normalizer.normalize(String.valueOf(letter), Normalizer.Form.NFD).charAt(0);
    }
}
