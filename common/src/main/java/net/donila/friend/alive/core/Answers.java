package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Answers about the cat himself, taken straight from memory. They need no model, so they work offline and cannot be made up.
 */
public final class Answers {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    public enum Intent {
        FORGET_ALL("забудь (?:меня|вс[её](?: (?:обо мне|про меня))?)|forget (?:me|everything)|olvida(?:me|te de mí| todo)"),
        FORGET_LAST("забудь (?:это|об этом|последнее)|forget (?:that|it|this)|olvida (?:eso|esto)"),
        HUSH("помолчи|замолчи|\\bтише\\b|be quiet|shush|hush|silencio|cállate|calla\\b"),
        MAY_TALK("можешь (?:снова )?говорить|you (?:can|may) (?:talk|speak)|ya puedes hablar"),
        REAL("ты (?:\\S+ )?(?:живой|настоящий|человек|робот|бот|программа)\\b|are you (?:\\S+ )?(?:real|human|alive|bot|robot|person)\\b|eres (?:\\S+ )?(?:real|humano|robot|persona)\\b"),
        ABOUT_ME("(?:помнишь|знаешь) (?:\\S+ )?(?:обо мне|про меня)|(?:обо мне|про меня) (?:\\S+ )?(?:помнишь|знаешь)|(?:remember|know) about me|(?:sabes|recuerdas) (?:algo )?de mí"),
        YESTERDAY("вчера|в прошлый раз|yesterday|last time|\\bayer\\b|la última vez"),
        PLANS("\\bплан|что (?:ты )?(?:будешь|собираешься|хочешь) (?:сегодня )?делать|\\bplans?\\b|what (?:will you|are you going to|do you want to) do|\\bplanes\\b|qué (?:vas a|quieres) hacer"),
        CAME_FROM("откуда (?:ты |мы )?(?:приш|приход|ид|верн|взял)|где (?:ты|мы) (?:был|ходил|пропадал)|where (?:did (?:you|we) come from|have you been|were (?:you|we))|de dónde (?:vienes|venimos)|dónde (?:estabas|has estado|estuviste)"),
        LOOKING("(?:куда|на что|на кого) (?:ты |это ты )?(?:смотришь|глядишь|уставился)|что (?:ты )?(?:там )?видишь|what (?:are you looking at|do you see)|qué (?:miras|ves|estás mirando)"),
        WHERE("где (?:мы|ты)(?: (?:сейчас|находи\\S+))?\\s*\\??$|where are (?:we|you)|dónde (?:estamos|estás)"),
        TODAY("чем (?:ты |мы )?(?:сегодня )?занимал|что (?:ты |мы )?(?:сегодня )?делал|как прош[её]л (?:твой )?день|what did (?:you|we) do|how was your day|qué (?:hiciste|hicimos|has hecho)|cómo (?:te )?fue (?:tu |el )?día"),
        DOING("что (?:ты )?(?:сейчас )?делаешь|чем (?:ты )?(?:сейчас )?занят|what are you doing|qué (?:haces|estás haciendo)"),
        FEELING("как (?:ты|дела|настроение|себя чувствуешь)|how (?:are you|do you feel)|cómo (?:estás|te sientes)");

        private final Pattern asks;

        Intent(String asks) {
            this.asks = Pattern.compile(Plain.of("(?:" + asks + ")"), FLAGS);
        }

        /** The first matching intent, or null when the question is for the model. */
        public static Intent of(String said) {
            String plain = Plain.of(said);
            for (Intent intent : values()) {
                if (intent.asks.matcher(plain).find()) return intent;
            }
            return null;
        }
    }

    private Answers() {
    }

    /** Answers and, for "forget" and "be quiet", also does what was asked. */
    public static String answer(Intent intent, Memory memory, String who, Lang lang) {
        Now now = memory.now();
        if (now == null) return null;
        return switch (intent) {
            case FORGET_ALL -> {
                memory.forgetAbout(who);
                yield lang.pick("Хорошо. Всё, что было про тебя, я стёр.", "All right. I erased everything about you.",
                    "Vale. He borrado todo lo que sabía de ti.");
            }
            case FORGET_LAST -> memory.facts().forgetLast(who)
                ? lang.pick("Уже забыл.", "Forgotten.", "Olvidado.")
                : lang.pick("А я такого и не запоминал.", "I was not keeping anything like that.", "No tenía nada de eso guardado.");
            case HUSH -> {
                memory.initiative().hush(now.at());
                yield lang.pick("Молчу.", "Quiet as a mouse.", "Me callo.");
            }
            case MAY_TALK -> {
                memory.initiative().mayTalk();
                yield lang.pick("О, снова можно болтать.", "Oh, I can chat again.", "Oh, ya puedo charlar otra vez.");
            }
            case REAL -> lang.pick("Я кот из игры, моими словами управляет программа. Но помню я всё, что у нас тут было, честно.",
                "I am a cat in a game, and a program picks my words. What I remember about our days here is true, though.",
                "Soy un gato de un juego y un programa elige mis palabras. Pero lo que recuerdo de nuestros días aquí es verdad.");
            case ABOUT_ME -> aboutYou(memory, who, lang);
            case YESTERDAY -> before(memory, who, lang);
            case PLANS -> memory.plan() == null || memory.plan().items().isEmpty()
                ? lang.pick("Планов пока нет.", "No plans yet.", "Aún no tengo planes.") : memory.plan().say(lang);
            case CAME_FROM -> cameFrom(memory, lang);
            case LOOKING -> now.gaze().kind() == Now.Gaze.Kind.NOTHING
                ? lang.pick("Ни на что особенное, просто вдаль.", "Nothing special, just into the distance.", "Nada especial, solo a lo lejos.")
                : lang.pick("Смотрю ", "I am looking ", "Estoy mirando ") + now.gaze().say(lang) + ".";
            case WHERE -> where(now, lang);
            case TODAY -> today(memory, who, lang);
            case DOING -> sentence(now.deed() == null ? Vocabulary.doing("idle", lang) : Vocabulary.doing(now.deed(), lang));
            case FEELING -> sentence(memory.feeling().say(lang)) + why(memory, who, lang);
        };
    }

    private static String where(Now now, Lang lang) {
        String weather = Vocabulary.weather(now.weather(), lang);
        return lang.pick("Мы ", "We are ", "Estamos ") + now.place().say(lang) + (weather.isEmpty() ? "" : ", " + weather) + ".";
    }

    private static String cameFrom(Memory memory, Lang lang) {
        Trail.Visit from = memory.trail().cameFrom();
        if (from == null) {
            return lang.pick("Я отсюда пока никуда не уходил.", "I have not been anywhere else yet.", "Todavía no he ido a ningún otro sitio.");
        }
        Place here = memory.now().place();
        boolean sameWorld = here.dimension().equals(from.place().dimension());
        String side = sameWorld ? Vocabulary.side(here.sideOf(from.place()), lang) + ". " : "";
        String deeds = deeds(memory.trail().deeds().stream().filter(deed -> deed.place().sameAs(from.place()) && deed.ticks() > 0)
            .sorted(Comparator.comparingLong(Trail.Deed::ticks).reversed()).toList(), 2, lang);
        String was = lang.pick("Был там: ", "I was there: ", "Estuve allí: ") + from.place().say(lang) + ".";
        String did = deeds.isEmpty() ? "" : lang.pick(" Там я ", " There I ", " Allí ") + deeds + ".";
        return (sameWorld ? lang.pick("Пришёл ", "I came ", "Vengo ") + side : "") + was + did;
    }

    private static String today(Memory memory, String who, Lang lang) {
        String told = recall(memory, memory.now().at().day(), who, lang);
        return told.isEmpty()
            ? lang.pick("День только начался, рассказывать пока нечего.", "The day has only begun, nothing to tell yet.",
                "El día acaba de empezar, aún no hay nada que contar.")
            : lang.pick("Сегодня я ", "Today I ", "Hoy ") + told + ".";
    }

    /** The day before in the game, or the last evening of play when a real night has passed. */
    static String before(Memory memory, String who, Lang lang) {
        Moment at = memory.now().at();
        long day = memory.trail().dayBefore(at.day());
        boolean realNight = memory.trail().deeds().stream().noneMatch(deed -> deed.from().day() < at.day() && deed.from().realDay() == at.realDay());
        String told = day < 0 ? "" : recall(memory, day, who, lang);
        if (told.isEmpty()) {
            return lang.pick("Прошлого дня я не помню.", "I do not remember the day before.", "No recuerdo el día anterior.");
        }
        return (realNight ? lang.pick("В прошлый раз я ", "Last time I ", "La última vez ") : lang.pick("Вчера я ", "Yesterday I ", "Ayer "))
            + told + ".";
    }

    /** Longest deeds and the strongest events of one day, as one phrase after "I". */
    static String day(Memory memory, long day, String who, Lang lang) {
        return tell(deeds(memory.trail().deedsOf(day), 3, lang), strongest(memory, day), who, lang);
    }

    /** Telling a day aloud keeps its events alive; building a prompt does not. */
    private static String recall(Memory memory, long day, String who, Lang lang) {
        String told = day(memory, day, who, lang);
        strongest(memory, day).forEach(memory.journal()::recall);
        return told;
    }

    private static String tell(String deeds, List<Event> events, String who, Lang lang) {
        Set<String> parts = new LinkedHashSet<>();
        if (!deeds.isEmpty()) parts.add(deeds);
        events.forEach(event -> parts.add(event.say(who, lang)));
        return String.join(lang.pick(". Ещё ", ". Also ", ". También "), parts);
    }

    private static List<Event> strongest(Memory memory, long day) {
        return memory.journal().ofDay(day).stream().filter(event -> event.kind() != Event.Kind.PLAN_DONE)
            .sorted(Comparator.comparingDouble(Event::weight).reversed()).limit(2).toList();
    }

    private static String deeds(List<Trail.Deed> deeds, int limit, Lang lang) {
        List<String> words = new ArrayList<>();
        for (Trail.Deed deed : deeds) {
            String did = Vocabulary.did(deed.key(), lang);
            if (did != null && !words.contains(did) && words.size() < limit) words.add(did);
        }
        return DayPlan.join(words, lang);
    }

    private static String aboutYou(Memory memory, String who, Lang lang) {
        List<Facts.Fact> told = memory.facts().about(who, Facts.Status.TOLD);
        List<String> events = memory.journal().all().stream().filter(event -> event.who().equals(who) && event.feeling() > 0)
            .sorted(Comparator.comparingDouble(Event::weight).reversed()).limit(2).map(event -> event.say(who, lang)).toList();
        StringBuilder text = new StringBuilder();
        if (!told.isEmpty()) {
            text.append(lang.pick("С твоих слов: ", "In your own words: ", "Según me contaste: "))
                .append(String.join("; ", told.subList(Math.max(0, told.size() - 3), told.size()).stream().map(fact -> "«" + fact.text() + "»").toList()))
                .append(". ");
        }
        if (!events.isEmpty()) text.append(lang.pick("Помню, как я ", "I remember how I ", "Recuerdo que ")).append(DayPlan.join(events, lang)).append(". ");
        return text.isEmpty() ? lang.pick("Пока почти ничего. Расскажи, что ты любишь?", "Almost nothing yet. What do you like?",
            "Casi nada todavía. ¿Qué te gusta?") : text.toString().strip();
    }

    private static String why(Memory memory, String who, Lang lang) {
        List<Event> all = memory.journal().all();
        if (all.isEmpty()) return "";
        Event last = all.get(all.size() - 1);
        boolean fits = Math.signum(last.feeling()) == switch (memory.feeling()) {
            case HAPPY, PURRING -> 1;
            case SCARED, ANGRY, GRUMPY -> -1;
            case CALM -> 0;
        };
        boolean fresh = memory.now().at().tick() - last.at().tick() < 5 * Moment.MINUTE;
        return fits && fresh ? lang.pick(" Недавно я ", " Not long ago I ", " Hace poco ") + last.say(who, lang) + "." : "";
    }

    static String habit(Habits.Habit habit, Lang lang) {
        String will = Vocabulary.will(habit.deed(), lang);
        return lang.pick("Обычно " + habit.part().say(lang) + " мне хочется ", "I usually feel like this " + habit.part().say(lang) + ": ",
            "Normalmente " + habit.part().say(lang) + " me apetece ") + will;
    }

    private static String sentence(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1) + ".";
    }
}
