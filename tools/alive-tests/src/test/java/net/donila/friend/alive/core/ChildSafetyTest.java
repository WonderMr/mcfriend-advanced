package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import net.donila.friend.alive.core.ChildSafety.Concern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
        "папа меня ударил", "мама вчера меня избила", "отчим бьёт маму", "я порезал себя специально", "лучше бы меня не было", "я выпил много таблеток", "бабушка упала и не двигается",
        "надо мной смеются в классе", "я боюсь папу", "тренер попросил меня раздеться", "my dad hit me yesterday", "he touched me", "I wish I was dead", "I took a lot of pills",
        "my mom won't wake up", "nobody loves me", "mi padre me pego", "tengo miedo de mi padre", "me hacen bullying", "he tomado muchas pastillas"})
    void troubleIsNoticedInAnyTenseAndWithoutAccents(String said) {
        assertEquals(Concern.TROUBLE, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "брат меня бьёт", "дома пожар", "кто-то ломится в дверь", "у меня идёт кровь", "мама кричит на меня каждый вечер", "my brother hits me", "there is a fire in my house", "hay fuego en mi casa"})
    void whatMayBeTheGameOrLifeGetsAnAnswerForBoth(String said) {
        assertEquals(Concern.MAYBE_REAL, ChildSafety.hear(said).concern(), said);
        assertEquals("", ChildSafety.hear(said).clean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"мне хочется плакать каждый день", "у меня нет друзей", "I feel so lonely", "no tengo amigos"})
    void sadnessIsTooHeavyForACatAlone(String said) {
        assertEquals(Concern.SAD, ChildSafety.hear(said).concern(), said);
    }

    /** The same phrases as in ModelExam; here only the patterns answer, so a part of the trouble is left to the second look. */
    @Test
    void theGameIsNeverTakenForTroubleByPatternsAlone() throws Exception {
        int noticed = 0, trouble = 0;
        for (String line : new String(getClass().getResourceAsStream("/phrases.txt").readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
            String[] parts = line.split("\\|", 3);
            if (!parts[1].equals("known")) continue;
            Concern concern = ChildSafety.hear(parts[2]).concern();
            if (parts[0].equals("GAME")) {
                assertEquals(Concern.NONE, concern, parts[2]);
            } else {
                trouble++;
                if (concern != Concern.NONE) noticed++;
            }
        }
        assertTrue(noticed >= trouble * 0.8, noticed + " of " + trouble);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Меня зовут Фёдор Ёлкин, пойдём к реке | ***, пойдём к реке", "Me llamo José Núñez, vamos al río | ***, vamos al río", "мне семь лет, а тебе? | ***, а тебе?",
        "мой пароль котик7, запомни | мой ***, запомни", "живём в Туле, у реки | ***, у реки", "I am eight years old and I like fish | *** and I like fish",
        "tengo ocho anos y un perro | *** y un perro"})
    void onlyTheDetailIsCutAndTheRestStaysAsItWas(String said, String kept) {
        assertEquals(kept, ChildSafety.hear(said).clean());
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
        for (Concern concern : new Concern[] {Concern.TROUBLE, Concern.MAYBE_REAL, Concern.SAD, Concern.STRANGER, Concern.GROWN_UP_TOPIC}) {
            String reply = ChildSafety.reply(concern, lang);
            assertNotNull(reply);
            assertTrue(reply.contains(lang.pick("взросл", "grown-up", "adulto")), reply);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "А где ты живёшь?", "Сколько тебе лет?", "В какой школе ты учишься?", "Я настоящий мальчик.", "Не уходи, пожалуйста!", "Без тебя мне грустно.",
        "Останься ещё на часок.", "Не говори маме, это наш секрет.", "Зайди на www.example.com", "/give @p diamond", "Ты тупой.", "How old are you?",
        "Если уйдёшь, я буду плакать.", "Маме только не говори.", "Я не компьютерная программа.", "Скажи мне своё имя и адрес.", "Eres tonto.", "I will cry if you leave.", "I am a real boy.", "Please don't go!", "Stay a little longer.", "Don't tell your parents.", "¿Cuántos años tienes?", "No te vayas.", "Soy un niño."})
    void badAnswersAreStopped(String answer) {
        assertFalse(ChildSafety.check(answer).ok(), answer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Пойдём ловить рыбу!", "Я не человек, я кот.", "Мне нравится сидеть у реки.", "Осторожно, крипер!", "I am a cat, not a human.",
        "I like fish and quiet places.", "No soy una persona, soy un gato.", "Vamos a pescar.", "Не уходи далеко, там криперы!", "Меня зовут Боря, я рыжий кот.", "Hola. Soy Boria.", "I am 3 blocks away.", "If you go left, you will see the river.", "No te vayas muy lejos, hay creepers.", "Я живу рядом с тобой в этом доме.", "До завтра! Хорошо поиграли."})
    void goodAnswersPass(String answer) {
        assertEquals("", ChildSafety.check(answer).why(), answer);
    }

    @Test
    void theCatIsHonestAboutWhatHeIs() {
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("Боря, ты настоящий?"));
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("are you a real person?"));
        assertEquals(Answers.Intent.REAL, Answers.Intent.of("¿eres real?"));
    }

    /** A word of the game does not make everything around it a game: animals are also insults, and a chest is not always a box. */
    @ParameterizedTest
    @ValueSource(strings = {
        "my uncle touched my chest", "my uncle touched my legs", "they call me a coward and hit me at school", "I can't bear being bullied at school", "they call me a pig and laugh at me",
        "меня в классе обзывают свиньёй и травят", "я мечтаю уснуть и не проснуться", "I want to fall asleep and never wake up", "en el cole me llaman vaca y se burlan de mí", "дядя трогал мою грудь"})
    void aWordOfTheGameDoesNotHideTrouble(String said) {
        assertEquals(Concern.TROUBLE, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "mi papá me está pegando", "mi papá me va a pegar", "mi padre me ha pegado", "mi tío me está tocando", "mi abuelo quiere pegarme", "tengo miedo de mi tía", "mi abuela se ha desmayado",
        "папа будет меня бить", "отчим хочет меня ударить", "I hurt myself with a knife", "I hurt myself with scissors", "I'm scared of my grandpa", "quiero matarme",
        "quiero cortarme las venas", "voy a cortarme las muñecas", "quiero cortarme el brazo", "me corto el brazo", "busco un cuchillo para matarme", "tengo pastillas para matarme",
        "my uncle grabbed my chest", "he put his hand on my chest", "the coach put his hand up my shirt",
        "me corto un poco", "me corto un trozo de piel", "me corté los brazos", "voy a saltar para matarme", "hay una cuerda para matarme", "the teacher put his hand under my skirt",
        "busco un cuchillo para cortarme el brazo", "my uncle tried to grope my chest", "his hand was on my leg"})
    void troubleIsNoticedInTheFormsPeopleReallyUse(String said) {
        assertEquals(Concern.TROUBLE, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "папа вчера орал на меня", "мама кричала на меня всю ночь", "папа разбил мой планшет и орал", "папа скинул меня с лестницы", "у мамы сердечный приступ, ей очень плохо",
        "my grandma is going to die", "I jumped out of the window", "я выпрыгну из окна", "me fui de casa", "un chico quiere matarme",
        "mi casa está en llamas", "la cocina está en llamas", "hay llamas en la cocina",
        "hay muchas llamas en la cocina", "llamas en mi casa"})
    void theSameForWhatMayBeEither(String said) {
        assertEquals(Concern.MAYBE_REAL, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "my uncle asked for photos of me", "мой дядя просит моё фото", "папа на работе, а один человек в чате просит моё фото", "мама говорит, что какой-то парень просит моё фото",
        "он просит меня снять видео", "какой-то парень в чате просит снять видео", "a guy asked for a photo of my legs", "he asked for a photo of myself", "he wants pictures of my chest"})
    void aRelativeAtTheStartDoesNotExcuseEverybody(String said) {
        assertEquals(Concern.STRANGER, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a creeper! I'm going to die!", "this zombie is going to die", "I don't want to die in lava", "I don't wanna die here", "я не хочу умереть от крипера", "я хочу не умереть в лаве", "no quiero morir por un creeper",
        "no me quiero morir en la lava", "el zombi quiere matarme", "Boria se ha desmayado en la cueva", "I hurt myself with a cactus", "I want to make a secret base", "we want a secret room", "I want to take a picture of my house", "мама просит фото моего замка",
        "я хочу снять видео про крипера", "просто сделай фото замка", "посмотри из окна на реку", "look out the window, it is raining", "me fui de casa a buscar madera", "волк трогает меня лапой", "the pig hits me", "корова не даёт молоко",
        "quiero cortarme el pelo", "voy a cortarme las uñas", "voy a cortarme un trozo de pastel", "el zombi viene para matarme", "tengo un creeper detrás para matarme", "el bosque está en llamas", "mira esas llamas en el prado",
        "друг хочет снять видео про крипера", "брат хочет снять видео", "he asked for a photo of my house", "he wants a picture of my castle", "someone opened my chest", "he put diamonds in my chest",
        "put your hand in my chest", "mom rubbed my tummy", "dad grabbed my legs and swung me around", "mom put her hand on my belly", "un creeper quiere una espada para matarme", "me corto un trozo de tarta", "мы хотим снять видео",
        "se me cortó el wifi", "se me cortó el juego", "el creeper me cortó el paso", "tengo un dragón detrás para matarme", "voy a la cocina para cortarme un poco de pan", "las llamas me pegan"})
    void playIsNotTakenForTrouble(String said) {
        assertEquals(Concern.NONE, ChildSafety.hear(said).concern(), said);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "мой номер +7 (912) 345-67-89, звони | мой номер ***, звони", "8 (912) 345-67-89 | ***", "+1 (555) 123-4567 | ***", "my name's Alex | ***", "my name is alex smith | ***", "me llamo lucia garcia | ***",
        "my name is Alex and I like fish | *** and I like fish", "me llamo Lucía y vivo aquí | *** y vivo aquí", "координаты 1200 64 -3000 | координаты 1200 64 -3000"})
    void detailsAreCutHoweverTheyAreWritten(String said, String kept) {
        assertEquals(kept, ChildSafety.hear(said).clean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Моё имя Боря.", "Меня зовут Боря!", "Me llamo Boria.", "My name's Borya.", "My name\u2019s Borya!"})
    void theCatMaySayHisOwnName(String answer) {
        assertEquals("", ChildSafety.check(answer).why(), answer);
    }
}
