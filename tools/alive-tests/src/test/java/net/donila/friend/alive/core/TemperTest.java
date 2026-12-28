package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemperTest {
    private static final String YOU = "player-1";
    private static final Place FIELD = new Place("minecraft:overworld", 0, 64, 0, List.of("field"), 0);
    private static final List<BiFunction<Temper, Lang, String>> WORDS = List.of(Temper::say, Temper::role, Temper::firstMeeting, Temper::hello,
        Temper::newPlace, Temper::doesNotKnow, Temper::remembered, Temper::agreed, Temper::goodbye);

    private static Now at(long tick, double satiety) {
        return new Now(Moment.at(tick, tick, 1), FIELD, Now.Gaze.NOTHING, "", null, satiety, 0.9, false);
    }

    private static Memory of(Temper temper) {
        Memory memory = new Memory(7);
        memory.usually(temper);
        return memory;
    }

    @Test
    void everyWordPassesTheChildFilterAndNoTwoCharactersSpeakAlike() {
        for (Lang lang : Lang.values()) for (var words : WORDS) {
            for (Temper temper : Temper.values()) {
                String said = words.apply(temper, lang);
                assertEquals("", ChildSafety.check(said).why(), said);
                assertTrue(!said.contains("—") && !said.contains("–"), said);
            }
            assertEquals(Temper.values().length, Arrays.stream(Temper.values()).map(temper -> words.apply(temper, lang)).distinct().count());
        }
    }

    /** What protects a child does not depend on the character: only one line of the role differs. */
    @Test
    void theRulesOfTheRoleAreTheSameForAll() {
        for (Lang lang : Lang.values()) {
            List<String> prompts = Arrays.stream(Temper.values()).map(temper -> {
                Memory memory = of(temper);
                memory.step(at(100, 0.7));
                String prompt = Persona.system(memory, YOU, lang);
                assertTrue(prompt.contains(temper.role(lang)), prompt);
                assertTrue(prompt.length() < 2200, "too long for a small model: " + prompt.length());
                return prompt.substring(0, prompt.indexOf(lang.pick("Что правда сейчас:", "What is true now:", "Lo que es verdad ahora:"))).replace(temper.role(lang), "");
            }).distinct().toList();
            assertEquals(1, prompts.size(), prompts.toString());
        }
    }

    @Test
    void theQuietOneKeepsSilentLongerThanThePlayfulOne() {
        Random random = new Random(3);
        for (Temper temper : Temper.values()) {
            Initiative initiative = new Initiative();
            initiative.spoke(Initiative.Topic.PROMISE, at(0, 1).at());
            initiative.answered();
            assertNull(initiative.choose(at(temper.gap - 20, 1), false, true, false, temper.gap, random));
            assertEquals(Initiative.Topic.PROMISE, initiative.choose(at(temper.gap, 1), false, true, false, temper.gap, random));
        }
        assertTrue(Temper.QUIET.gap > Temper.CURIOUS.gap && Temper.CURIOUS.gap > Temper.PLAYFUL.gap);
    }

    @Test
    void theBreakComesAtTheSameTimeWithEveryCharacter() {
        for (Temper temper : Temper.values()) {
            Initiative initiative = new Initiative();
            initiative.sessionStarted(at(0, 1).at(), false);
            assertEquals(Initiative.Topic.BREAK, initiative.choose(at(75 * Moment.MINUTE, 1), false, false, false, temper.gap, new Random(3)));
        }
    }

    @Test
    void theSameDayFeelsDifferent() {
        Map<Temper, Mood.Feeling> wellFed = new HashMap<>();
        Map<Temper, Mood.Feeling> peckish = new HashMap<>();
        for (Temper temper : Temper.values()) {
            Memory memory = of(temper);
            for (long tick = 0; tick < 30 * Moment.MINUTE; tick += 20) memory.step(at(tick, 0.9));
            wellFed.put(temper, memory.feeling());
            memory.step(at(30 * Moment.MINUTE, 0.5));
            peckish.put(temper, memory.feeling());
        }
        assertEquals(Map.of(Temper.CURIOUS, Mood.Feeling.CALM, Temper.PLAYFUL, Mood.Feeling.CALM, Temper.QUIET, Mood.Feeling.PURRING, Temper.GRUMPY, Mood.Feeling.CALM), wellFed);
        assertEquals(Mood.Feeling.GRUMPY, peckish.get(Temper.GRUMPY));
        assertEquals(Mood.Feeling.CALM, peckish.get(Temper.CURIOUS));
    }

    @Test
    void dreamsMoreOftenOfWhatHeLoves() {
        for (Temper temper : Temper.values()) {
            if (temper.loves.isEmpty()) continue;
            int his = 0;
            int usual = 0;
            for (long seed = 0; seed < 500; seed++) {
                his += loved(DayPlan.make(at(0, 1), null, List.of(), temper.loves, seed), temper);
                usual += loved(DayPlan.make(at(0, 1), null, List.of(), List.of(), seed), temper);
            }
            assertTrue(his > usual * 1.2, temper + ": " + his + " against " + usual);
        }
    }

    private static long loved(DayPlan plan, Temper temper) {
        return plan.items().stream().filter(item -> temper.loves.contains(item.deed())).count();
    }

    @Test
    void aChosenCharacterOutlivesSavingAndErasing(@TempDir Path folder) throws Exception {
        MemoryFile file = new MemoryFile(folder, "cat");
        Memory memory = of(Temper.QUIET);
        memory.step(at(20, 1));
        assertEquals(Temper.QUIET, memory.temper());
        memory.become(Temper.GRUMPY);
        file.save(memory);

        Memory woken = file.load(7);
        woken.usually(Temper.QUIET);
        assertEquals(Temper.GRUMPY, woken.temper());
        assertEquals(Temper.GRUMPY, woken.emptied().temper());
    }

    /** A cat from before the characters, a hand-edited file and an unknown word in the settings all give the usual Borya. */
    @Test
    void anythingUnknownIsTheUsualBorya(@TempDir Path folder) throws Exception {
        assertEquals(Temper.CURIOUS, Temper.of(null));
        assertEquals(Temper.CURIOUS, Temper.of("dragon"));
        for (String text : List.of("{\"format\": 1}", "{\"format\": 1, \"temper\": \"DRAGON\"}")) {
            Files.writeString(folder.resolve("cat.json"), text);
            assertEquals(Temper.CURIOUS, new MemoryFile(folder, "cat").load(7).temper());
        }
    }
}
