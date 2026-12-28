package net.donila.friend.alive.core;

import java.util.List;
import java.util.Locale;

/**
 * The character of the cat: his words, how often he speaks first, his usual mood and what he dreams of.
 * The voice, the memory and every rule that protects a child are the same for all of them.
 */
public enum Temper {
    CURIOUS(5, 0.15, 0.25, List.of()),
    PLAYFUL(4, 0.2, 0.2, List.of("critters", "water", "follow")),
    QUIET(10, 0.25, 0.2, List.of("fire", "sun", "stars")),
    GRUMPY(6, 0.0, 0.55, List.of("fire", "sun", "stars"));

    /** The shortest pause between two remarks nobody asked for. */
    final long gap;
    /** The joy he comes back to when nothing happens. */
    final double usualJoy;
    /** Emptier than this, he grumbles. */
    final double patience;
    /** Wishes that come to his mind more often than others. */
    final List<String> loves;

    Temper(int gapMinutes, double usualJoy, double patience, List<String> loves) {
        this.gap = gapMinutes * Moment.MINUTE;
        this.usualJoy = usualJoy;
        this.patience = patience;
        this.loves = loves;
    }

    /** The name in the settings file and in the command. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Anything unknown is the usual Borya. */
    public static Temper of(String id) {
        for (Temper temper : values()) if (temper.id().equals(id)) return temper;
        return CURIOUS;
    }

    public String say(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("любопытный", "curious", "curioso");
            case PLAYFUL -> lang.pick("озорной", "playful", "travieso");
            case QUIET -> lang.pick("тихий", "quiet", "tranquilo");
            case GRUMPY -> lang.pick("ворчун", "grumpy", "gruñón");
        };
    }

    /** One line of the role for the model. */
    String role(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("любопытный, добрый, немного ворчливый, любит тепло, рыбу и тишину.",
                "curious, kind, a little grumpy, loves warmth, fish and quiet.",
                "curioso, bueno, un poco gruñón, le gustan el calor, el pescado y la calma.");
            case PLAYFUL -> lang.pick("озорной, весёлый и быстрый, любит бегать, шутить и замечать смешное. Шутит по-доброму, над другом не смеётся.",
                "playful, cheerful and quick, loves to run, to joke and to notice funny things. His jokes are kind, he never laughs at his friend.",
                "travieso, alegre y rápido, le gusta correr, bromear y fijarse en lo gracioso. Sus bromas son amables, nunca se burla de su amistad.");
            case QUIET -> lang.pick("тихий, ласковый и спокойный, любит огонь, солнце и звёзды. Говорит мало, одной самой короткой фразой.",
                "quiet, gentle and calm, loves fire, sun and stars. Speaks little, in one very short sentence.",
                "tranquilo, cariñoso y sereno, le gustan el fuego, el sol y las estrellas. Habla poco, con una sola frase muy corta.");
            case GRUMPY -> lang.pick("ворчун с добрым сердцем. Ворчит на дождь, мокрые лапы и шум, но никогда на друга. Любит рыбу и порядок.",
                "a grumbler with a kind heart. Grumbles at rain, wet paws and noise, but never at his friend. Loves fish and order.",
                "un gruñón de buen corazón. Gruñe por la lluvia, las patas mojadas y el ruido, pero nunca a su amistad. Le gustan el pescado y el orden.");
        };
    }

    String firstMeeting(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Привет. Я Боря.", "Hi. I am Borya.", "Hola. Soy Boria.");
            case PLAYFUL -> lang.pick("Привет! Я Боря. Хвост трубой, лапы готовы.", "Hi! I am Borya. Tail up, paws ready.", "¡Hola! Soy Boria. Cola arriba y patas listas.");
            case QUIET -> lang.pick("Привет. Я Боря. Я тихий.", "Hello. I am Borya. I am a quiet one.", "Hola. Soy Boria. Soy tranquilo.");
            case GRUMPY -> lang.pick("Ну, привет. Я Боря. Ворчу, но не злюсь.", "Well, hello. I am Borya. I grumble, but I am not cross.", "Bueno, hola. Soy Boria. Gruño, pero no me enfado.");
        };
    }

    String hello(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("О, привет!", "Oh, hi!", "¡Oh, hola!");
            case PLAYFUL -> lang.pick("Ха, вот ты где!", "Ha, there you are!", "¡Ja, aquí estás!");
            case QUIET -> lang.pick("Привет. Рад тебя видеть.", "Hello. It is good to see you.", "Hola. Me alegro de verte.");
            case GRUMPY -> lang.pick("А, это ты. Ладно, я рад.", "Ah, it is you. All right, I am glad.", "Ah, eres tú. Vale, me alegro.");
        };
    }

    String newPlace(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Я тут впервые.", "I have never been here before.", "Nunca había estado aquí.");
            case PLAYFUL -> lang.pick("Ух ты, тут я ещё не бегал!", "Wow, I have not run around here yet!", "¡Hala, por aquí aún no he corrido!");
            case QUIET -> lang.pick("Тут я ещё не был.", "I have not been here yet.", "Aquí aún no había estado.");
            case GRUMPY -> lang.pick("Куда это мы забрели? Тут я впервые.", "Where have we wandered off to? I have never been here.", "¿Dónde nos hemos metido? Nunca había estado aquí.");
        };
    }

    String doesNotKnow(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Мр. Не знаю, что на это сказать.", "Mrr. I do not know what to say to that.", "Mrr. No sé qué decir a eso.");
            case PLAYFUL -> lang.pick("Ой, тут я пас. Не знаю.", "Oops, I give up. I do not know.", "Uy, me rindo. No lo sé.");
            case QUIET -> lang.pick("Мр. Не знаю.", "Mrr. I do not know.", "Mrr. No lo sé.");
            case GRUMPY -> lang.pick("Хм. Вот этого я не знаю.", "Hm. That I do not know.", "Hm. Eso no lo sé.");
        };
    }

    String remembered(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Мур. Запомнил.", "Purr. I will remember that.", "Prr. Lo recordaré.");
            case PLAYFUL -> lang.pick("Есть! Запомнил.", "Got it! I will remember.", "¡Anotado! Lo recordaré.");
            case QUIET -> lang.pick("Запомнил.", "I will remember.", "Lo recordaré.");
            case GRUMPY -> lang.pick("Ладно, запомнил.", "All right, I will remember.", "Vale, lo recordaré.");
        };
    }

    String goodbye(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Иди, конечно. Я запомню, где мы остановились. До встречи!", "Of course, go. I will remember where we stopped. See you!",
                "Claro, ve. Recordaré dónde lo dejamos. ¡Hasta pronto!");
            case PLAYFUL -> lang.pick("Беги! А я за бабочками. До встречи!", "Off you run! I have butterflies to chase. See you!",
                "¡Corre! Yo tengo mariposas que perseguir. ¡Hasta pronto!");
            case QUIET -> lang.pick("До встречи. Я посплю.", "See you. I will have a nap.", "Hasta pronto. Voy a echar una siesta.");
            case GRUMPY -> lang.pick("Ну иди, иди. Порядок тут я наведу. До встречи!", "Go on, then. I will keep things tidy here. See you!",
                "Anda, ve. Yo pongo orden aquí. ¡Hasta pronto!");
        };
    }

    String agreed(Lang lang) {
        return switch (this) {
            case CURIOUS -> lang.pick("Давай. Я запомнил.", "Let us do it. I will remember.", "Vale. Lo recordaré.");
            case PLAYFUL -> lang.pick("Чур, договорились! Запомнил.", "Deal, word of a cat! I will remember.", "¡Trato hecho, palabra de gato! Lo recordaré.");
            case QUIET -> lang.pick("Хорошо. Запомнил.", "Good. I will remember.", "Bien. Lo recordaré.");
            case GRUMPY -> lang.pick("Ну хорошо, договорились. Запомнил.", "Oh well, agreed. I will remember.", "Bueno, de acuerdo. Lo recordaré.");
        };
    }
}
