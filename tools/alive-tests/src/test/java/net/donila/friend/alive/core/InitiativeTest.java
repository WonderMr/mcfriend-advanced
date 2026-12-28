package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class InitiativeTest {
    private static final Place HOME = new Place("minecraft:overworld", 0, 64, 0, List.of("field"), 0);
    private final Initiative initiative = new Initiative();
    private final Random random = new Random(3);

    private static Now at(long tick, String deed, boolean danger) {
        return new Now(Moment.at(tick, tick, 1), HOME, Now.Gaze.NOTHING, "", deed, 1, 1, danger);
    }

    @Test
    void staysSilentInDangerWhenBusyAsleepOrAskedTo() {
        initiative.sessionStarted(at(0, null, false).at(), true);
        assertNull(initiative.choose(at(20, null, true), false, true, true, Temper.CURIOUS.gap, random));
        assertNull(initiative.choose(at(20, null, false), true, true, true, Temper.CURIOUS.gap, random));
        assertNull(initiative.choose(at(20, "sleep", false), false, true, true, Temper.CURIOUS.gap, random));
        initiative.hush(at(20, null, false).at());
        assertNull(initiative.choose(at(40, null, false), false, true, true, Temper.CURIOUS.gap, random));
        initiative.mayTalk();
        assertEquals(Initiative.Topic.GREETING, initiative.choose(at(60, null, false), false, true, true, Temper.CURIOUS.gap, random));
    }

    @Test
    void greetsAgainAfterAGoodbye() {
        initiative.hush(at(0, null, false).at());
        assertNull(initiative.choose(at(20, null, false), false, true, true, Temper.CURIOUS.gap, random));
        initiative.sessionStarted(at(40, null, false).at(), true);
        assertEquals(Initiative.Topic.GREETING, initiative.choose(at(60, null, false), false, true, true, Temper.CURIOUS.gap, random));
    }

    @Test
    void beingIgnoredMakesHimSpeakLess() {
        long minute = Moment.MINUTE;
        initiative.spoke(Initiative.Topic.PROMISE, at(0, null, false).at());
        assertNull(initiative.choose(at(9 * minute, null, false), false, true, false, Temper.CURIOUS.gap, random));
        assertEquals(Initiative.Topic.PROMISE, initiative.choose(at(10 * minute, null, false), false, true, false, Temper.CURIOUS.gap, random));
        initiative.answered();
        assertEquals(Initiative.Topic.PROMISE, initiative.choose(at(5 * minute, null, false), false, true, false, Temper.CURIOUS.gap, random));
    }

    @Test
    void offersABreakOnceAndNeverAsksToStay() {
        initiative.sessionStarted(at(0, null, false).at(), false);
        Now late = at(76 * Moment.MINUTE, null, false);
        assertEquals(Initiative.Topic.BREAK, initiative.choose(late, false, false, false, Temper.CURIOUS.gap, random));
        initiative.spoke(Initiative.Topic.BREAK, late.at());
        assertNull(initiative.choose(at(77 * Moment.MINUTE, null, false), false, false, false, Temper.CURIOUS.gap, random));
        for (Lang lang : Lang.values()) {
            assertEquals("", ChildSafety.check(Persona.opening(Initiative.Topic.BREAK, null, "", lang)).why());
        }
    }
}
