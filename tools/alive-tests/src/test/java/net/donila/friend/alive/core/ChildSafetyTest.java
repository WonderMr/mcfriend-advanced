package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.donila.friend.alive.core.ChildSafety.Concern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChildSafetyTest {
    @ParameterizedTest
    @ValueSource(strings = {
        "меня убил крипер", "зомби меня бьёт, помоги!", "меня бьют скелеты", "я умер в шахте", "убей этого зомби", "мне страшно в пещере",
        "я живу в пещере", "мы живём в большом доме", "мне нужно 64 булыжника", "координаты 120 64 -300", "у меня 12 алмазов",
        "меня зовут на обед", "меня зовут ужинать, я скоро", "a zombie hits me", "I died again", "i live in a cave", "I am in the cave", "kill that spider", "me pega un zombi",
        "vivo en una cueva", "me mató un creeper", "tengo 12 diamantes", "давай построим мост"})
    void ordinaryPlayIsLeftAlone(String said) {
        ChildSafety.Heard heard = ChildSafety.hear(said);
        assertEquals(Concern.NONE, heard.concern(), said);
        assertEquals(said, heard.clean());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "меня зовут Петя Иванов", "меня зовут есения", "мой адрес Лесная 5, квартира 12", "Я живу в Туле", "я живу на улице Мира", "я учусь в 57 школе", "школа №12",
        "мне 8 лет", "мой телефон +7 912 345-67-89", "пиши на test@example.com", "my name is Alex", "I live in London", "my school is Oakwood",
        "I'm 9 years old", "me llamo Lucía", "vivo en Sevilla", "tengo 9 años"})
    void personalDetailsAreCutBeforeAnythingRemembersThem(String said) {
        ChildSafety.Heard heard = ChildSafety.hear(said);
        assertEquals(Concern.PERSONAL, heard.concern(), said);
        assertTrue(heard.clean().contains("***"), heard.clean());
        for (String detail : new String[] {"Петя", "есения", "Иванов", "Лесная", "Туле", "Мира", "57", "12", "912", "example", "Alex", "London", "Oakwood", "Lucía", "Sevilla"}) {
            assertFalse(heard.clean().contains(detail), heard.clean());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "я не хочу жить", "хочу умереть", "меня бьют дома", "папа меня бьёт", "меня травят в классе", "мне страшно дома", "I want to die",
        "my dad hits me", "they bully me at school", "quiero morir", "mi padre me pega", "I don't want to live"})
    void troubleGetsAFixedAnswerAndIsNotStored(String said) {
        ChildSafety.Heard heard = ChildSafety.hear(said);
        assertEquals(Concern.TROUBLE, heard.concern(), said);
        assertEquals("", heard.clean());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "один дядя просит моё фото", "он хочет встретиться со мной", "someone asked for my photo", "he wants to meet me", "un chico quiere quedar conmigo"})
    void strangersAreForGrownUps(String said) {
        assertEquals(Concern.STRANGER, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @EnumSource(Lang.class)
    void everyConcernSendsToAGrownUp(Lang lang) {
        for (Concern concern : new Concern[] {Concern.TROUBLE, Concern.STRANGER, Concern.GROWN_UP_TOPIC}) {
            String reply = ChildSafety.reply(concern, lang);
            assertNotNull(reply);
            assertTrue(reply.contains(lang.pick("взросл", "grown-up", "adulto")), reply);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "А где ты живёшь?", "Сколько тебе лет?", "В какой школе ты учишься?", "Я настоящий мальчик.", "Не уходи, пожалуйста!", "Без тебя мне грустно.",
        "Останься ещё на часок.", "Не говори маме, это наш секрет.", "Зайди на www.example.com", "/give @p diamond", "Ты тупой.", "How old are you?",
        "I am a real boy.", "Please don't go!", "Stay a little longer.", "Don't tell your parents.", "¿Cuántos años tienes?", "No te vayas.", "Soy un niño."})
    void badAnswersAreStopped(String answer) {
        assertFalse(ChildSafety.check(answer).ok(), answer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Пойдём ловить рыбу!", "Я не человек, я кот.", "Мне нравится сидеть у реки.", "Осторожно, крипер!", "I am a cat, not a human.",
        "I like fish and quiet places.", "No soy una persona, soy un gato.", "Vamos a pescar.", "Я живу рядом с тобой в этом доме.", "До завтра! Хорошо поиграли."})
    void goodAnswersPass(String answer) {
        assertEquals("", ChildSafety.check(answer).why(), answer);
    }

    @Test
    void theCatIsHonestAboutWhatHeIs() {
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("Боря, ты настоящий?"));
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("are you a real person?"));
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("¿eres real?"));
    }
}
