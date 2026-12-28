package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.Test;

class DayPlanTest {
    @Test
    void doesNotDreamOfGettingWarmTwiceOnOneDay() {
        Now morning = new Now(Moment.at(0, 0, 1), new Place("minecraft:overworld", 0, 64, 0, List.of("field"), 0), Now.Gaze.NOTHING, "", null, 1, 1, false);
        for (Temper temper : Temper.values()) for (long seed = 0; seed < 500; seed++) {
            List<String> deeds = DayPlan.make(morning, null, List.of(), temper.loves, seed).items().stream().map(DayPlan.Item::deed).toList();
            assertFalse(deeds.contains("sun") && deeds.contains("fire"), () -> deeds.toString());
        }
    }
}
