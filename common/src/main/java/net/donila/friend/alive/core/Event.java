package net.donila.friend.alive.core;

/**
 * One thing that really happened to the cat. The game writes these, never the language model.
 *
 * @param thing   display name of the thing or creature involved, or an empty string
 * @param who     id of the player involved, or an empty string
 * @param whoName that player's name in the game
 * @param weight  how much it matters, 0 to 1
 * @param feeling from -1 (awful) to 1 (wonderful)
 * @param recalls how many times the cat came back to it; remembering keeps a memory alive
 */
public record Event(long id, Moment at, Kind kind, String thing, String who, String whoName, Place place,
                    double weight, double feeling, int recalls) {

    public enum Kind {
        MET(1.0, 0.6),
        REUNION(0.35, 0.5),
        GIFT(0.5, 0.6),
        HIT_BY_PLAYER(0.5, -0.6),
        HURT(0.3, -0.5),
        SAVED(0.9, 0.9),
        FAINT(0.7, -0.7),
        BLAST(0.45, -0.6),
        THUNDER(0.2, -0.4),
        FELL_IN_WATER(0.25, -0.3),
        FEAR_FOR_YOU(0.6, -0.5),
        HOME_FOUND(0.9, 0.8),
        HOME_MOVED(0.8, 0.4),
        HOME_BETTER(0.5, 0.6),
        BED_BROKEN(0.5, -0.5),
        HID_FROM_RAIN(0.15, -0.1),
        FIRST_PLACE(0.45, 0.4),
        SAW(0.2, 0.2),
        PLAN_DONE(0.4, 0.5);

        final double weight;
        final double feeling;

        Kind(double weight, double feeling) {
            this.weight = weight;
            this.feeling = feeling;
        }
    }

    Event recalled() {
        return new Event(id, at, kind, thing, who, whoName, place, weight, feeling, recalls + 1);
    }

    /** Told by the cat about himself, without a leading "I": he is always the subject, so nobody's gender is guessed. */
    public String say(String listener, Lang lang) {
        boolean you = !who.isEmpty() && who.equals(listener);
        String fromRu = you ? "от тебя" : "от игрока " + whoName;
        String byEn = you ? "you" : whoName;
        String deEs = you ? "de ti" : "de " + whoName;
        String about = thing.isEmpty() ? "" : ": " + thing;
        return switch (kind) {
            case MET -> you
                ? lang.pick("познакомился с тобой", "met you", "te conocí")
                : lang.pick("познакомился с игроком " + whoName, "met " + whoName, "conocí a " + whoName);
            case REUNION -> you
                ? lang.pick("снова увиделся с тобой", "saw you again", "volví a verte")
                : lang.pick("снова увиделся с игроком " + whoName, "saw " + whoName + " again", "volví a ver a " + whoName);
            case GIFT -> lang.pick("получил " + fromRu + " подарок" + about, "got a present from " + byEn + about,
                "recibí un regalo " + deEs + about);
            case HIT_BY_PLAYER -> lang.pick("получил удар " + fromRu, "was hit by " + byEn, "recibí un golpe " + deEs);
            case HURT -> lang.pick("ушибся" + about, "got hurt" + about, "me hice daño" + about);
            case SAVED -> lang.pick("пришёл в себя, помощь пришла " + fromRu, "came round with help from " + byEn,
                "me recuperé con la ayuda " + deEs);
            case FAINT -> lang.pick("упал без сил", "collapsed without strength", "me caí sin fuerzas");
            case BLAST -> lang.pick("испугался взрыва", "was scared by an explosion", "me asusté por una explosión");
            case THUNDER -> lang.pick("вздрогнул от молнии", "jumped at the lightning", "me sobresalté con un rayo");
            case FELL_IN_WATER -> lang.pick("свалился в воду", "fell into the water", "me caí al agua");
            case FEAR_FOR_YOU -> you
                ? lang.pick("испугался за тебя", "was scared for you", "me asusté por ti")
                : lang.pick("испугался за игрока " + whoName, "was scared for " + whoName, "me asusté por " + whoName);
            case HOME_FOUND -> lang.pick("нашёл себе дом", "found myself a home", "encontré un hogar");
            case HOME_MOVED -> lang.pick("переехал в новый дом", "moved to a new home", "me mudé a una casa nueva");
            case HOME_BETTER -> lang.pick("заметил, что дома стало лучше", "noticed that home got better", "noté que la casa mejoró");
            case BED_BROKEN -> lang.pick("остался без кровати", "lost my bed", "me quedé sin cama");
            case HID_FROM_RAIN -> lang.pick("прятался от дождя", "hid from the rain", "me escondí de la lluvia");
            case FIRST_PLACE -> lang.pick("впервые побывал здесь: " + place.say(lang), "visited a new place: " + place.say(lang),
                "visité un lugar nuevo: " + place.say(lang));
            case SAW -> lang.pick("видел" + about, "saw" + about, "vi" + about);
            case PLAN_DONE -> {
                String will = Vocabulary.will(thing, lang);
                yield lang.pick("успел, как хотел, ", "managed, as I wanted, ", "logré, como quería, ") + (will == null ? thing : will);
            }
        };
    }
}
