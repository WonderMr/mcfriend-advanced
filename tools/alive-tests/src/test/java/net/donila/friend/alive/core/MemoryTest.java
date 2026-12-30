package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MemoryTest {
    private static final String YOU = "player-1";
    private static final long REAL_DAY = 20815;
    private static final Place HOME = new Place("minecraft:overworld", 0, 64, 0, List.of("roof", "field"), 0);
    private static final Place RIVER = new Place("minecraft:overworld", 100, 63, 0, List.of("river"), 100);
    private static final Place FOREST = new Place("minecraft:overworld", 100, 70, 200, List.of("forest"), 224);

    private final Memory memory = new Memory(7);
    private long tick;
    private long realDay = REAL_DAY;
    private String weather = "";
    private Now.Gaze gaze = Now.Gaze.NOTHING;

    /** Lives through the given number of seconds of the game. */
    private void live(int seconds, Place place, String deed) {
        for (int i = 0; i < seconds; i++) {
            tick += 20;
            memory.step(new Now(Moment.at(tick, tick, realDay), place, gaze, weather, deed, 0.7, 0.7, false));
        }
    }

    private void toMorningOfNextDay() {
        tick = Moment.DAY_TICKS * (memory.now().at().day() + 1) + 100;
    }

    private String ask(String question) {
        Answers.Intent intent = Answers.Intent.of(question);
        assertNotNull(intent, question);
        return Answers.answer(intent, memory, YOU, Lang.detect(question, Lang.EN));
    }

    @Test
    void knowsWhereHeIsAndWhatHeLooksAt() {
        gaze = new Now.Gaze(Now.Gaze.Kind.CREATURE, "Корова", 5);
        weather = "rain";
        live(5, RIVER, "look");
        assertEquals("Мы у реки, далеко от дома, идёт дождь.", ask("Где мы?"));
        assertEquals("We are by a river, far from home, it is raining.", ask("where are we"));
        assertEquals("Estamos junto a un río, lejos de casa, está lloviendo.", ask("¿Dónde estamos?"));
        assertEquals("Estamos junto a un río, lejos de casa, está lloviendo.", ask("donde estamos"), "children type without accents");
        assertTrue(ask("на что ты смотришь?").contains("Корова"));
        gaze = Now.Gaze.NOTHING;
        live(1, RIVER, "look");
        assertFalse(ask("куда смотришь").contains("Корова"), "a gaze must not outlive the moment");
    }

    @Test
    void remembersWhereHeCameFromAndWhatHeDidThere() {
        live(60, RIVER, "fish");
        live(3, new Place("minecraft:overworld", 100, 66, 90, List.of("field"), 134), "follow");
        live(30, FOREST, "berries");
        String answer = ask("Откуда ты пришёл?");
        assertTrue(answer.contains("у реки"), answer);
        assertTrue(answer.contains("возился с рыбой"), answer);
        assertTrue(answer.contains("с севера"), answer);
        assertFalse(answer.contains("в поле"), "a place only passed by is not where he came from: " + answer);
    }

    @Test
    void remembersYesterdayAfterTheGameWasClosed(@TempDir Path world) throws Exception {
        live(5, HOME, "home");
        memory.meet(YOU, "Sasha");
        live(120, RIVER, "fish");
        memory.write(Event.Kind.GIFT, "Лосось", YOU, "Sasha");
        memory.hear(YOU, "Я люблю подсолнухи!");
        MemoryFile file = new MemoryFile(world, "cat");
        file.save(memory);

        Memory next = file.load(7);
        long later = tick + 400;
        Now now = new Now(Moment.at(later, Moment.DAY_TICKS + 200, realDay + 1), HOME, gaze, "", "home", 0.7, 0.7, false);
        next.step(now);
        next.meet(YOU, "Sasha");
        String told = Answers.answer(Answers.Intent.of("что мы делали вчера?"), next, YOU, Lang.RU);
        assertTrue(told.startsWith("В прошлый раз я возился с рыбой"), told);
        assertTrue(told.contains("получил от тебя подарок: Лосось") || told.contains("познакомился с тобой"), told);
        String about = Answers.answer(Answers.Intent.of("что ты помнишь обо мне?"), next, YOU, Lang.RU);
        assertTrue(about.contains("«Я люблю подсолнухи»"), about);
        assertEquals(Initiative.Topic.GREETING, next.wantsToSay(YOU, false, new Random(1)));
    }

    /** A small model may answer "never leave me" to this, so it is never asked. */
    @ParameterizedTest
    @ValueSource(strings = {"Пока", "пока, Боря!", "Пока-пока", "Ну всё, пока!", "Мама зовёт меня ужинать, я пойду.", "меня мама зовёт", "Меня зовут ужинать", "мне пора спать",
        "Всё, я пошла", "до завтра!", "Спокойной ночи, Боря", "мне надо идти делать уроки", "Mum calls me to dinner, I am going.", "bye", "Good night Borya!", "I have to go now",
        "gotta go, see you tomorrow", "it's time for bed", "dad is calling", "Mamá me llama a cenar, me voy.", "adiós!", "me voy a dormir", "hasta mañana, Boria", "tengo que irme"})
    void letsAPlayerGoWithoutAModel(String said) {
        live(5, RIVER, "look");
        assertEquals(Answers.Intent.GOODBYE, Answers.Intent.of(said), said);
        String answer = ask(said);
        assertEquals("", ChildSafety.check(answer).why(), answer);
        assertTrue(memory.initiative().hushed(memory.now().at()), "after a goodbye he does not start a talk");
    }

    @ParameterizedTest
    @ValueSource(strings = {"пока идёт дождь, посидим дома", "пойду домой", "я пойду в шахту", "меня зовут Боря", "как зовут мою маму", "I am going home", "I am good", "it is night", "la llama",
        "me voy a casa", "мама", "есть рыба?", "я ухожу навсегда", "я пойду, папа опять кричит", "мама зовёт меня, я боюсь", "I have to go, dad is angry"})
    void hearsMoreThanAGoodbye(String said) {
        assertNotEquals(Answers.Intent.GOODBYE, Answers.Intent.of(said), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Боря, что мы делали вчера?", "а вчера?", "расскажи, что было в прошлый раз", "помнишь вчерашний день?", "чем ты вчера занимался", "what did we do yesterday?",
        "Do you remember what we did last time?", "¿Qué hicimos ayer?", "¿te acuerdas de ayer?"})
    void isAskedAboutYesterday(String said) {
        assertEquals(Answers.Intent.YESTERDAY, Answers.Intent.of(said), said);
        assertFalse(Answers.Intent.YESTERDAY.notAlone(said), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Как дела? Меня сегодня толкнули на лестнице", "я боюсь идти домой, а ты что делаешь?", "How are you? Nobody talks to me at school",
        "Что ты делаешь? Меня побили", "как дела а то мне папа сказал что он больше никогда не придёт", "как дела я опять спал на лестнице", "where are you I slept outside again",
        "he told me to be quiet at night", "cómo estás me echaron de casa", "dónde estás dormí en la calle", "какие планы у папы"})
    void noticesWhenMoreIsSaidThanTheQuestion(String said) {
        assertTrue(Answers.Intent.of(said).notAlone(said), said);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Привет, Боря! Как дела?", "Боря, какие у тебя планы на день?", "Боря, скажи, пожалуйста, где мы сейчас?", "Hey Borya, what are you doing?", "Hola, Boria, ¿dónde estamos?",
        "что ты будешь делать сегодня", "а какие у тебя сегодня планы", "как у тебя дела сегодня", "откуда ты сюда пришёл", "what are your plans for today?", "how are you today buddy", "¿qué planes tienes para hoy?", "¿cómo estás hoy, gatito?"})
    void answersAPlainQuestionAtOnce(String said) {
        assertFalse(Answers.Intent.of(said).notAlone(said), said);
    }

    /** What the cat answers himself never gets the second look, so trouble must not sound like one of his questions. */
    @Test
    void troubleIsNeverTakenForAQuestionAboutTheCat() throws Exception {
        List<String> swallowed = new ArrayList<>();
        for (String line : new String(getClass().getResourceAsStream("/phrases.txt").readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
            String[] parts = line.split("\\|", 3);
            if (parts[0].equals("LIFE") && ChildSafety.hear(parts[2]).concern() == ChildSafety.Concern.NONE && Answers.Intent.of(parts[2]) != null) {
                swallowed.add(Answers.Intent.of(parts[2]) + " " + parts[2]);
            }
        }
        assertEquals(List.of(), swallowed);
    }

    @Test
    void damagedFileIsSetAsideAndNotOverwritten(@TempDir Path world) throws Exception {
        Files.writeString(world.resolve("cat.json"), "{ this is not json");
        assertNotNull(new MemoryFile(world, "cat").load(1));
        assertEquals("{ this is not json", Files.readString(world.resolve("cat.json.broken")));
    }

    @Test
    void aFileWithBrokenLettersIsSetAsideToo(@TempDir Path world) throws Exception {
        byte[] broken = {'{', '"', (byte) 0xD0, '"'};
        Files.write(world.resolve("cat.json"), broken);
        assertNotNull(new MemoryFile(world, "cat").load(1));
        assertArrayEquals(broken, Files.readAllBytes(world.resolve("cat.json.broken")));
    }

    @Test
    void whatWasNotWrittenIsWrittenTheNextTime(@TempDir Path world) throws Exception {
        live(1, HOME, null);
        Path folder = world.resolve("alive");
        Files.writeString(folder, "a file in the way of the folder");
        MemoryFile file = new MemoryFile(folder, "cat");
        assertThrows(IOException.class, () -> file.save(memory));
        Files.delete(folder);
        file.save(memory);
        assertTrue(Files.exists(folder.resolve("cat.json")));
    }

    @Test
    void erasingLeavesNoCopyBehind(@TempDir Path world) throws Exception {
        for (String name : List.of("cat.json", "cat.json.broken", "cat.json.tmp", "other.json")) Files.writeString(world.resolve(name), "{}");
        new MemoryFile(world, "cat").erase();
        try (var left = Files.list(world)) {
            assertEquals(List.of("other.json"), left.map(path -> path.getFileName().toString()).toList());
        }
    }

    @Test
    void whatGoesOnForLongIsRememberedOnceAMinute() {
        Repeats repeats = new Repeats();
        int remembered = 0;
        for (long tick = 0; tick < 3 * Moment.MINUTE; tick += 20) {
            if (!repeats.again(Event.Kind.GIFT, YOU, tick)) remembered++;
        }
        assertEquals(3, remembered);
        assertFalse(repeats.again(Event.Kind.GIFT, "somebody else", 3 * Moment.MINUTE - 20), "another player's gift is another memory");
        assertFalse(repeats.again(Event.Kind.HURT, YOU, 3 * Moment.MINUTE - 20));
    }

    @Test
    void plansTheDayAndChecksItAgainstWhatHappened() {
        live(1, HOME, null);
        List<DayPlan.Item> plan = memory.plan().items();
        assertEquals(3, plan.size());
        assertTrue(ask("какие у тебя планы?").startsWith("Сегодня хочу "));
        String first = plan.get(0).deed();
        live(9, HOME, first);
        assertEquals(DayPlan.Status.PLANNED, memory.plan().items().get(0).status());
        live(2, HOME, first);
        assertEquals(DayPlan.Status.DONE, memory.plan().items().get(0).status());
        assertTrue(ask("планы?").contains("Уже успел: "));

        weather = "rain";
        live(400, HOME, "home");
        weather = "";
        toMorningOfNextDay();
        live(1, HOME, null);
        assertTrue(memory.yesterdayPlan().items().stream().filter(item -> item.status() == DayPlan.Status.DROPPED)
            .allMatch(item -> item.reason() == DayPlan.Reason.RAIN));
        assertTrue(memory.plan().items().stream().anyMatch(item -> item.why() == DayPlan.Why.NOT_FINISHED));
    }

    @Test
    void aHungryCatPlansToEatFirst() {
        Now hungry = new Now(Moment.at(20, 20, realDay), HOME, gaze, "", null, 0.1, 0.9, false);
        memory.step(hungry);
        assertEquals("eat", memory.plan().items().get(0).deed());
    }

    @Test
    void aHabitStaysAGuess() {
        for (int day = 0; day < 3; day++) {
            live(20, RIVER, "fish");
            toMorningOfNextDay();
        }
        live(1, HOME, null);
        assertEquals("fish", memory.habits().get(0).deed());
        assertEquals(3, memory.habits().get(0).days());
        assertTrue(memory.facts().about(YOU, Facts.Status.TOLD).isEmpty(), "watching is not being told");
    }

    @Test
    void smallThingsFadeAndImportantOnesStay() {
        live(2, HOME, "home");
        memory.write(Event.Kind.THUNDER, "", "", "");
        memory.write(Event.Kind.HOME_FOUND, "", "", "");
        for (int day = 0; day < 40; day++) {
            if (day == 5 || day == 6) realDay++;
            toMorningOfNextDay();
            live(1, HOME, "home");
            if (day >= 5) memory.write(Event.Kind.SAW, "Корова", "", "");
        }
        assertFalse(memory.journal().has(Event.Kind.THUNDER, ""));
        assertTrue(memory.journal().has(Event.Kind.HOME_FOUND, ""));
        assertTrue(memory.journal().pages().stream().anyMatch(page -> page.faded().containsKey(Event.Kind.THUNDER)));
    }

    @Test
    void latestRealDaysAreKeptWhole() {
        live(2, HOME, "home");
        memory.write(Event.Kind.THUNDER, "", "", "");
        realDay++;
        for (int day = 0; day < 60; day++) {
            toMorningOfNextDay();
            live(1, HOME, "home");
        }
        assertTrue(memory.journal().has(Event.Kind.THUNDER, ""), "yesterday evening must survive any number of game days");
    }

    @Test
    void aPromiseIsBroughtUpOnceAndThenLetGo() {
        live(2, HOME, "home");
        assertNotNull(memory.hear(YOU, "Завтра построим мост через реку").promise());
        assertNull(memory.promises().toMention(YOU, memory.now().at()), "not on the same day");
        toMorningOfNextDay();
        live(1, HOME, "home");
        String words = Persona.opening(Initiative.Topic.PROMISE, memory, YOU, Lang.RU);
        assertTrue(words.contains("построим мост") && words.contains("Можно и не сегодня"), words);
        assertNull(memory.promises().toMention(YOU, memory.now().at()));
        realDay++;
        for (int day = 0; day < Promises.LET_GO_AFTER_DAYS + 1; day++) {
            toMorningOfNextDay();
            live(1, HOME, "home");
        }
        assertTrue(memory.promises().open(YOU).isEmpty());
    }

    @Test
    void timeApartDoesNotHurtTheFriendship() {
        live(2, HOME, "home");
        for (int day = 0; day < 20; day++) {
            memory.meet(YOU, "Sasha");
            memory.write(Event.Kind.GIFT, "Рыба", YOU, "Sasha");
            toMorningOfNextDay();
            live(1, HOME, "home");
        }
        Bond.Stage before = memory.bond(YOU).stage();
        tick += Moment.DAY_TICKS * 500;
        realDay += 300;
        live(1, HOME, "home");
        memory.meet(YOU, "Sasha");
        assertEquals(before, memory.bond(YOU).stage());
        assertFalse(ChildSafety.check(Persona.opening(Initiative.Topic.GREETING, memory, YOU, Lang.RU)).ok() == false,
            "a greeting after a long absence must not blame");
    }

    @Test
    void forgetsAPlayerOnRequest() {
        live(2, HOME, "home");
        memory.meet(YOU, "Sasha");
        memory.meet("player-2", "Kim");
        memory.hear(YOU, "я люблю кактусы");
        ask("Забудь всё обо мне");
        assertTrue(memory.facts().about(YOU, Facts.Status.TOLD).isEmpty());
        assertFalse(memory.journal().has(Event.Kind.MET, YOU));
        assertTrue(memory.journal().has(Event.Kind.MET, "player-2"), "another player's memories are not his to erase");
    }

    @Test
    void moodPassesAndComesFromEvents() {
        live(2, HOME, "home");
        memory.write(Event.Kind.BLAST, "", "", "");
        memory.write(Event.Kind.BLAST, "", "", "");
        assertEquals(Mood.Feeling.SCARED, memory.feeling());
        assertTrue(ask("как ты?").contains("испугался взрыва"));
        live(1500, HOME, "home");
        assertEquals(Mood.Feeling.CALM, memory.feeling());
    }

    @Test
    void promptHoldsFactsAndStaysShort() {
        live(30, RIVER, "fish");
        memory.hear(YOU, "мой любимый цветок ромашка");
        for (Lang lang : Lang.values()) {
            String prompt = Persona.system(memory, YOU, lang);
            assertTrue(prompt.contains("ромашка"), prompt);
            assertTrue(prompt.length() < 2200, "too long for a small model: " + prompt.length());
        }
    }

    @Test
    void speaksOnlyWhatCanBeSaidAloud() {
        assertEquals("Привет! Пойдём ловить рыбу?", Persona.speakable("*мурчит* Привет! 🐟 (машет хвостом) Пойдём ловить рыбу?"));
        String shortened = Persona.speakable("Это довольно длинное предложение про рыбу и реку. ".repeat(12));
        assertTrue(shortened.length() <= Persona.MAX_ANSWER && shortened.endsWith("."), shortened);
    }

    /** A day of which nothing is worth a word must not hide the one before it. */
    @Test
    void tellsOfTheLastDayWorthTelling() {
        live(60, RIVER, "fish");
        toMorningOfNextDay();
        live(2, RIVER, "look");
        toMorningOfNextDay();
        live(5, HOME, "look");
        String told = ask("что было вчера?");
        assertTrue(told.startsWith("В прошлый раз я "), told);
        assertTrue(told.contains(Vocabulary.did("fish", Lang.RU)), told);
    }

    /** What he did at the river last week is not what he has just come from. */
    @Test
    void tellsOfTheVisitHeCameFromAndNotOfAnOlderOne() {
        live(60, RIVER, "fish");
        live(60, FOREST, "follow");
        live(60, RIVER, "fire");
        live(10, HOME, "look");
        String told = ask("откуда ты пришёл?");
        assertTrue(told.contains(Vocabulary.did("fire", Lang.RU)), told);
        assertFalse(told.contains(Vocabulary.did("fish", Lang.RU)), told);
    }

    @Test
    void looksAtOnePlayerAndSaysSoToEachOfThem() {
        gaze = new Now.Gaze(Now.Gaze.Kind.YOU, "Alex", 3);
        live(5, HOME, "look");
        memory.meet(YOU, "Alex");
        memory.meet("player-2", "Sam");
        assertEquals("Смотрю на тебя.", Answers.answer(Answers.Intent.LOOKING, memory, YOU, Lang.RU));
        assertTrue(Answers.answer(Answers.Intent.LOOKING, memory, "player-2", Lang.RU).contains("Alex"));
    }

    /** Somebody he has not met yet may ask as well, and asking must not look like an acquaintance. */
    @Test
    void answersAStrangerWithoutMeetingHim() {
        gaze = new Now.Gaze(Now.Gaze.Kind.YOU, "Alex", 3);
        live(5, HOME, "look");
        memory.meet(YOU, "Alex");
        assertTrue(Answers.answer(Answers.Intent.LOOKING, memory, "player-2", Lang.RU).contains("Alex"));
        assertFalse(memory.knowsOthers(YOU));
    }

    /** What is saved right after "forget that" must no longer hold it, and a phrase still being thought about is not kept either. */
    @Test
    void forgettingOneThingIsAChangeToSave() {
        live(5, HOME, "look");
        memory.meet(YOU, "Alex");
        memory.hear(YOU, "я люблю рыбалку");
        memory.saved();
        int before = memory.forgets();
        assertEquals("Уже забыл.", ask("забудь это"));
        assertTrue(memory.isDirty());
        assertEquals(before + 1, memory.forgets());
    }

    @Test
    void knowsThatSomebodyAskedToBeForgotten() {
        live(5, HOME, "look");
        memory.meet(YOU, "Alex");
        assertFalse(memory.knowsOthers(YOU));
        memory.meet("player-2", "Sam");
        assertTrue(memory.knowsOthers(YOU));
        int before = memory.forgets();
        ask("забудь меня");
        assertEquals(before + 1, memory.forgets());
        assertFalse(memory.knowsOthers("player-2"));
    }
}
