package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LangTest {
    /** The answer to trouble must be in the child's language, whatever the game is set to. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "mi papa me pega|EN|ES", "me corto|EN|ES", "nadie me quiere|EN|ES", "tengo miedo|EN|ES", "papá está borracho|RU|ES", "hola|EN|ES",
        "my dad hits me|EN|EN", "my dad hits me|RU|EN", "nobody loves me|EN|EN", "I live in Los Angeles|EN|EN", "no, let me go|EN|EN", "меня бьют|EN|RU",
        "look at this hay bale|EN|EN", "yo Borya, where are we?|EN|EN", "hay un hombre fuera|EN|ES", "hay humo|EN|ES", "yo tengo hambre|EN|ES", "hay llamas en la cocina|EN|ES", "hay mas fuego|EN|ES", "yo no puedo respirar|EN|ES", "yo vivo solo|RU|ES",
        "the horse eats hay every day|EN|EN", "I need more hay please|EN|EN", "yo what is that|EN|EN",
        "123|RU|RU", "?|RU|RU", "...|ES|ES", "ok|ES|ES"})
    void theLanguageIsTheOneSpoken(String said, Lang usual, Lang spoken) {
        assertEquals(spoken, Lang.detect(said, usual), said);
    }
}
