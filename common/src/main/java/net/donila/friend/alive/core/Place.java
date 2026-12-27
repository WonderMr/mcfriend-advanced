package net.donila.friend.alive.core;

import java.util.List;

/**
 * Where something happened. Traits are keys of {@link Vocabulary}, not text, so one memory can be told in any language.
 *
 * @param homeDistance blocks to the cat's home, or -1 when there is no home in this dimension
 */
public record Place(String dimension, int x, int y, int z, List<String> traits, int homeDistance) {
    private static final int AT_HOME = 12;
    private static final int NEAR_HOME = 64;
    private static final int SAME_SPOT = 24;

    public Place {
        traits = List.copyOf(traits);
    }

    public boolean atHome() {
        return homeDistance >= 0 && homeDistance <= AT_HOME;
    }

    public boolean nearHome() {
        return homeDistance >= 0 && homeDistance <= NEAR_HOME;
    }

    /** Close enough, and of the same kind, that the cat would not call it going somewhere else. */
    public boolean sameAs(Place other) {
        return other != null && dimension.equals(other.dimension) && atHome() == other.atHome()
            && (distanceTo(other) <= SAME_SPOT || traits.equals(other.traits) && distanceTo(other) <= 3 * SAME_SPOT);
    }

    public double distanceTo(Place other) {
        return Math.hypot((double) x - other.x, (double) z - other.z);
    }

    /** Compass side of {@code other} as seen from here; north is towards negative z. */
    public String sideOf(Place other) {
        double angle = Math.toDegrees(Math.atan2(other.x - (double) x, z - (double) other.z));
        String[] sides = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        return sides[Math.floorMod(Math.round((float) (angle / 45.0)), 8)];
    }

    public String say(Lang lang) {
        if (atHome()) return lang.pick("дома", "at home", "en casa");
        String where = traits.isEmpty()
            ? lang.pick("в незнакомом месте", "somewhere I do not know well", "en un lugar que no conozco bien")
            : String.join(", ", traits.stream().map(trait -> Vocabulary.place(trait, lang)).toList());
        String world = switch (dimension) {
            case "minecraft:the_nether" -> lang.pick("в Нижнем мире, ", "in the Nether, ", "en el Nether, ");
            case "minecraft:the_end" -> lang.pick("в Крае, ", "in the End, ", "en el End, ");
            default -> "";
        };
        if (homeDistance < 0) return world + where;
        return world + where + (nearHome()
            ? lang.pick(", рядом с домом", ", close to home", ", cerca de casa")
            : lang.pick(", далеко от дома", ", far from home", ", lejos de casa"));
    }
}
