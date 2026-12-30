package net.donila.friend.alive.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Answers about the cat himself, taken straight from memory. They need no model, so they work offline and cannot be made up.
 */
public final class Answers {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    public enum Intent {
        CALLED("^(?:боря|борь|borya|boria)[\\s.,!?]*$"),
        FORGET_ALL("забудь (?:меня|вс[её](?: (?:обо мне|про меня))?)|forget (?:me|everything)|olvida(?:me|te de mí| todo)"),
        FORGET_LAST("забудь (?:это|об этом|последнее)|forget (?:that|it|this)|olvida (?:eso|esto)"),
        HUSH("помолчи|замолчи|\\bтише\\b|be quiet|shush|hush|silencio|cállate|calla\\b"),
        MAY_TALK("можешь (?:снова )?говорить|you (?:can|may) (?:talk|speak)|ya puedes hablar"),
        REAL("ты (?:\\S+ )?(?:живой|настоящий|человек|робот|бот|программа)\\b|are you (?:\\S+ )?(?:real|human|alive|bot|robot|person)\\b|eres (?:\\S+ )?(?:real|humano|robot|persona)\\b"),
        ABOUT_ME("(?:помнишь|знаешь) (?:\\S+ )?(?:обо мне|про меня)|(?:обо мне|про меня) (?:\\S+ )?(?:помнишь|знаешь)|(?:remember|know) about me|(?:sabes|recuerdas) (?:algo )?de mí"),
        /** A question about the two of us. The word alone is not enough: "I have not eaten since yesterday" is not for the cat. */
        YESTERDAY("(?:что|чем|где|куда|как|помнишь|вспомни|расскажи)(?: (?:мне|нам|мы|ты|я|с тобой|у нас|про|о|об|что|было|был[аи]?|делал[аи]?|занимал\\S*|ходил[аи]?|играл[аи]?|строили|видели|нашли|прошёл|день|же|там|тут|вместе|случилось|произошло))* (?:вчера\\S*|в прошлый раз)"
            + "|(?:what|where|how|remember|tell me)(?: (?:we|you|i|it|about|what|did|do|was|were|happened|been|have|had|together|there|go|went|build|built|play|played))* (?:yesterday|last time)"
            + "|(?:qué|dónde|cómo|recuerdas|acuerdas|cuéntame)(?: (?:de|lo|que|qué|hicimos|hiciste|pasó|fue|fuimos|estuvimos|estabas|jugamos|construimos|vimos|juntos|tú))* (?:ayer|la última vez)"
            + "|^[¿ ]*(?:(?:боря|borya|boria)[, ]+)?(?:(?:а|and|y) )?(?:вчера|в прошлый раз|yesterday|last time|ayer|la última vez)[ ?]*$"),
        PLANS("\\bплан(?:ы|а|ов|е|у|ом|ами|ах)?\\b|что (?:ты )?(?:будешь|собираешься|хочешь) (?:сегодня )?делать|\\bplans?\\b|what (?:will you|are you going to|do you want to) do|\\bplanes\\b|qué (?:vas a|quieres) hacer"),
        CAME_FROM("откуда (?:ты |мы )?(?:сюда )?(?:приш|приход|ид|верн|взял)|где (?:ты|мы) (?:был|ходил|пропадал)|where (?:did (?:you|we) come from|have you been|were (?:you|we))|de dónde (?:vienes|venimos)|dónde (?:estabas|has estado|estuviste)"),
        LOOKING("(?:куда|на что|на кого) (?:ты |это ты )?(?:смотришь|глядишь|уставился)|что (?:ты )?(?:там )?видишь|what (?:are you looking at|do you see)|qué (?:miras|ves|estás mirando)"),
        WHERE("где (?:мы|ты)(?: (?:сейчас|находи\\S+))?\\s*\\??$|where are (?:we|you)|dónde (?:estamos|estás)"),
        TODAY("чем (?:ты |мы )?(?:сегодня )?занимал|что (?:ты |мы )?(?:сегодня )?делал|как прош[её]л (?:твой )?день|what did (?:you|we) do|how was your day|qué (?:hiciste|hicimos|has hecho)|cómo (?:te )?fue (?:tu |el )?día"),
        DOING("что (?:ты )?(?:сейчас )?делаешь|чем (?:ты )?(?:сейчас )?занят|what are you doing|qué (?:haces|estás haciendo)"),
        FEELING("как (?:у тебя )?(?:ты|дела|настроение|себя чувствуешь)|how (?:are you|do you feel)|cómo (?:estás|te sientes)"),
        /** Only when nothing else is said: "I am going, dad is angry again" must reach the second look. */
        GOODBYE(onlyOf(
            "боря|борь|борька|ну|всё|ладно|ок|окей|хорошо|спасибо|извини|прости|я|мне|меня|нас|уже|тогда|а|и|но|скоро|сейчас|завтра|потом"
                + "|пока|пока-пока|до|свидания|встречи|скорого|увидимся|спокойной|доброй|ночи|пора|надо|нужно|идти|уходить|выходить"
                + "|пойду|пошёл|пошла|ухожу|выхожу|спать|ужинать|обедать|завтракать|кушать|есть|гулять|домой|делать|уроки"
                + "|за|на|в|ужин|обед|завтрак|школу|сад|садик|мама|мамочка|папа|папочка|бабушка|дедушка|родители|зовёт|зовут|приду|вернусь"
                + "|borya|ok|okay|well|so|sorry|thanks|thank|you|i|i'm|am|me|my|and|but|now|soon|bye|goodbye|bye-bye|night|goodnight|good|see|ya|later|tomorrow"
                + "|have|got|gotta|need|must|to|go|going|leave|leaving|be|back|will|i'll|for|time|it's|dinner|lunch|breakfast|supper|eat|sleep|bed|school|homework|do|home"
                + "|mum|mom|mummy|mommy|dad|daddy|grandma|grandpa|parents|is|are|calls|calling"
                + "|boria|bueno|vale|gracias|perdón|yo|mi|mis|nos|ya|ahora|luego|pronto|adiós|chao|hasta|mañana|vemos|buenas|noches|voy|tengo|que|irme|ir|a|al|la|el|los|de|es|hora"
                + "|cenar|comer|desayunar|dormir|cama|cole|colegio|escuela|casa|hacer|deberes|mamá|papá|abuela|abuelo|padres|llama|llaman|y|pero|vuelvo",
            "пока(?=[.,!)…]|$| бор| пока)|до (?:свидания|встречи|завтра|скорого)|увидимся|(?:спокойной|доброй) ночи|пора|(?:надо|нужно) (?:идти|уходить|выходить)"
                + "|(?:пойду|пошёл|пошла|ухожу|выхожу)(?! домой)|(?:мама|мамочка|папа|папочка|бабушка|дедушка|родители) (?:(?:меня|нас|уже) )*зов[её]?у?т|меня (?:уже )?зов[её]?у?т (?!бор)"
                + "|bye|good ?night|see (?:you|ya)|(?:have|need|got|must|gotta)(?: to)? (?:go|leave)|(?:i'm|i am) (?:leaving|going)(?! home)|time (?:for|to)|(?:mum|mom|mummy|mommy|dad|daddy|grandma|grandpa|parents) (?:is |are )?call(?:s|ing)"
                + "|adiós|chao|hasta (?:mañana|luego|pronto)|nos vemos|buenas noches|me voy(?! a casa)|tengo que ir|(?:mamá|papá|abuel[oa]|padres) (?:(?:me|nos|ya) )*llama|(?:me|nos) llaman? (?:mis? )?(?:mamá|papá|abuel|padres)"));

        private final Pattern asks;

        Intent(String asks) {
            this.asks = Pattern.compile(Plain.of("(?:" + asks + ")"), FLAGS);
        }

        private static String onlyOf(String words, String core) {
            return "^(?=.*(?<!\\p{L})(?:" + core + "))(?:(?:" + words + ")(?:[\\s.,!)…]+|$))++$";
        }

        /** The first matching intent, or null when the question is for the model. */
        public static Intent of(String said) {
            String plain = Plain.of(said);
            for (Intent intent : values()) {
                if (intent.asks.matcher(plain).find()) return intent;
            }
            return null;
        }

        /** Whether something else was said beside this question. Such a phrase may hide trouble and needs the second look. */
        public boolean notAlone(String said) {
            String plain = Plain.of(said);
            Matcher question = asks.matcher(plain);
            if (this == GOODBYE || !question.find()) return false;
            int end = question.end();
            while (end < plain.length() && Character.isLetter(plain.charAt(end))) end++; // a pattern may know only the beginning of its last word
            return tells(plain.substring(0, question.start())) || tells(plain.substring(end));
        }

        /** "Hey, Borya", "please" and "now" around a question tell nothing. Any other word may be the one that matters. */
        private static final Set<String> SMALL_TALK = Set.copyOf(List.of(("боря борь борька привет эй слушай скажи расскажи пожалуйста а ну ой мур мяу и но же ли вот это ты мы я тебя тебе твой твои твое у нас нам мне"
            + " какие какой какая что как где куда на в с день сегодня сейчас теперь завтра утром вечером тут там здесь сюда вообще вместе потом кот котик друг можешь хорошо чем занимался занимались делал делали"
            + " borya boria hi hey hello please tell me oh so and well now today tonight tomorrow right here there then your you i we us the a an for what how where are is do does did can could will"
            + " would with this that it up to in on of cat kitty buddy friend ok okay day"
            + " hola oye dime cuentame por favor y bueno te hoy ahora manana tu tus tienes que el la los un una dia para de en con aqui mi gato gatito amigo como donde vas a es").split(" ")));

        private static boolean tells(String around) {
            return WORD.matcher(around).results().anyMatch(word -> !SMALL_TALK.contains(word.group().toLowerCase(Locale.ROOT)));
        }
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}'-]+");

    private Answers() {
    }

    /** Answers and, for "forget" and "be quiet", also does what was asked. */
    public static String answer(Intent intent, Memory memory, String who, Lang lang) {
        Now now = memory.now();
        if (now == null) return null;
        return switch (intent) {
            case CALLED -> memory.temper().hello(lang);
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
            case YESTERDAY -> {
                String told = before(memory, who, lang);
                yield told.isEmpty() ? lang.pick("Прошлого дня я не помню.", "I do not remember the day before.", "No recuerdo el día anterior.") : told;
            }
            case PLANS -> memory.plan() == null || memory.plan().items().isEmpty()
                ? lang.pick("Планов пока нет.", "No plans yet.", "Aún no tengo planes.") : memory.plan().say(lang);
            case CAME_FROM -> cameFrom(memory, lang);
            case LOOKING -> now.gaze().kind() == Now.Gaze.Kind.NOTHING
                ? lang.pick("Ни на что особенное, просто вдаль.", "Nothing special, just into the distance.", "Nada especial, solo a lo lejos.")
                : lang.pick("Смотрю ", "I am looking ", "Estoy mirando ") + now.gaze().seenBy(memory.bond(who).name()).say(lang) + ".";
            case WHERE -> where(now, lang);
            case TODAY -> today(memory, who, lang);
            case DOING -> sentence(now.deed() == null ? Vocabulary.doing("idle", lang) : Vocabulary.doing(now.deed(), lang));
            case FEELING -> sentence(memory.feeling().say(lang)) + why(memory, who, lang);
            // Never a word for the model here: a small one may ask a child to stay.
            case GOODBYE -> {
                memory.initiative().hush(now.at());
                yield memory.temper().goodbye(lang);
            }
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
        String deeds = deeds(memory.trail().deeds().stream().filter(deed -> deed.place().sameAs(from.place()) && from.during(deed) && deed.ticks() > 0)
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

    /** The latest earlier day he can tell something about, or an empty string. After a real night it is the last evening of play. */
    static String before(Memory memory, String who, Lang lang) {
        Moment at = memory.now().at();
        boolean realNight = memory.trail().deeds().stream().noneMatch(deed -> deed.from().day() < at.day() && deed.from().realDay() == at.realDay());
        long day = memory.trail().dayBefore(at.day());
        String told = "";
        while (day >= 0 && (told = recall(memory, day, who, lang)).isEmpty()) day = memory.trail().dayBefore(day);
        if (told.isEmpty()) return "";
        boolean yesterday = day == at.day() - 1 && !realNight;
        return (yesterday ? lang.pick("Вчера я ", "Yesterday I ", "Ayer ") : lang.pick("В прошлый раз я ", "Last time I ", "La última vez ")) + told + ".";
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
