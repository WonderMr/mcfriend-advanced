package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PersonaTest {
    @Test
    void aLongAnswerIsCutAtTheEndOfASentence() {
        String first = "Я сидел у реки и смотрел на рыбу.";
        assertEquals(first, Persona.speakable(first + " " + "а потом я пошёл ".repeat(60)));
    }

    /** A small model sometimes repeats one syllable without an end. */
    @Test
    void anEndlessWordIsCutToo() {
        String said = Persona.speakable("мя".repeat(Persona.MAX_ANSWER));
        assertTrue(said.length() <= Persona.MAX_ANSWER + 1, said.length() + " letters");
        assertTrue(said.endsWith("…"), said);
    }
}
