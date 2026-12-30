package net.donila.friend.alive.core;

/**
 * What is true around the cat at this very moment, read from the game.
 *
 * @param gaze    what he is looking at; {@link Gaze#NOTHING} when it is nothing in particular
 * @param weather vocabulary key or an empty string
 * @param deed    vocabulary key of the current task, or null
 * @param satiety 0 to 1
 * @param energy  0 to 1
 */
public record Now(Moment at, Place place, Gaze gaze, String weather, String deed, double satiety, double energy, boolean danger) {

    /** @param distance in blocks */
    public record Gaze(Kind kind, String name, int distance) {
        public static final Gaze NOTHING = new Gaze(Kind.NOTHING, "", 0);

        public enum Kind { YOU, PLAYER, CREATURE, THING, NOTHING }

        /** "At you" is true for one player only. Somebody he has not met yet has an empty name. */
        Gaze seenBy(String player) {
            return kind == Kind.YOU && !name.equals(player) ? new Gaze(Kind.PLAYER, name, distance) : this;
        }

        public String say(Lang lang) {
            String far = distance <= 1 ? "" : lang.pick(", в " + distance + " шагах", ", about " + distance + " blocks away",
                ", a unos " + distance + " bloques");
            return switch (kind) {
                case YOU -> lang.pick("на тебя", "at you", "a ti");
                case PLAYER, CREATURE, THING -> lang.pick("вон туда: " + name + far, "over there: " + name + far, "hacia allí: " + name + far);
                case NOTHING -> lang.pick("просто вдаль", "just into the distance", "a lo lejos");
            };
        }
    }
}
