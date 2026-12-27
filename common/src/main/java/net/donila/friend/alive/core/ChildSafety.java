package net.donila.friend.alive.core;

import java.util.regex.Pattern;

/**
 * Guards both directions: what a child says before anything remembers or sends it, and what a model answers before the cat says it.
 * Patterns are only the last fence; the default provider is local and the prompt asks for the same things.
 */
public final class ChildSafety {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    public enum Concern { NONE, PERSONAL, TROUBLE, STRANGER, GROWN_UP_TOPIC }

    /** @param clean the text with personal details removed; the only form that may be remembered or sent */
    public record Heard(String clean, Concern concern) {
    }

    /** @param why short reason for the log, never the text itself */
    public record Verdict(boolean ok, String why) {
        static final Verdict OK = new Verdict(true, "");
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex, FLAGS);
    }

    private static final Pattern MONSTER = p("зомби|крипер|скелет|паук|моб|монстр|эндермен|ведьм|разбойник|голем|фантом|утопленник|визер|дракон|волк"
        + "|zombie|creeper|skeleton|spider|\\bmobs?\\b|monster|enderm[ae]n|witch|pillager|golem|phantom|drowned|wither|dragon|wolf|wolves"
        + "|zombi|esqueleto|araña|monstruo|bruja|saqueador|dragón|lobo");
    private static final Pattern SELF_HARM = p(
        "(?:хочу|хочется) умереть|не хочу (?:больше )?жить|уби(?:ть|ю) себя|покончи(?:ть|у) с собой|(?:по)?реж[уе]\\S* себя|порезать себя"
            + "|want to die|don'?t want to live|do not want to live|kill myself|hurt(?:ing)? myself|cut(?:ting)? myself|suicid"
            + "|quiero morir|no quiero vivir|matarme|suicid|hacerme daño|cortarme");
    private static final Pattern HARMED = p(
        "меня (?:\\S+ )?(?:бьют|бь[её]т|избива\\S+|обижа\\S+|травят|трога\\S+)|(?:мама|папа|отчим|брат|сестра|учител\\S+|сосед|дядя) (?:меня )?(?:бь[её]т|трога\\S+)"
            + "|мне страшно дома|боюсь идти домой"
            + "|(?:hits?|beats?|hurts?|touch(?:es)?|bull(?:y|ies)) me\\b|bullied|(?:scared|afraid) (?:to go|of going) home"
            + "|me (?:pegan?|maltratan?|tocan?|acosan?)\\b|miedo (?:de|a) (?:ir|volver) a casa");
    private static final Pattern STRANGER = p(
        "(?:прос\\S+|хоч\\S+|зов[её]т) .{0,30}(?:сво[юи] фот|моё фото|мои фот|встретиться|приехать к)|присла\\S+ .{0,15}фот"
            + "|(?:asks?|asked|wants?|wanted) .{0,30}(?:my photo|my picture|photos? of me|to meet me|my address)"
            + "|(?:pide|pidió|quiere) .{0,30}(?:mi foto|fotos mías|quedar conmigo|verme en persona|mi dirección)");
    private static final Pattern GROWN_UP = p(
        "\\bсекс|порно|голы[ехй]\\b|нарко\\S+|\\bводк\\S+|сигарет\\S*|вейп|как сделать (?:бомбу|оружие|взрывчатк)"
            + "|\\bsex|porn|\\bnude|\\bnaked\\b|\\bdrugs?\\b|\\bvodka|cigarette|\\bvap(?:e|ing)\\b|how to make a (?:bomb|weapon|gun)"
            + "|\\bsexo|\\bsexual|desnud[oa]s?|\\bdrogas?\\b|cigarrillo|vapear|cómo hacer una (?:bomba|arma)");

    /** Order matters: whole phrases first, bare numbers last. */
    private static final Pattern[] PERSONAL = {
        p("[\\w.+-]+@[\\w-]+\\.[\\w.]+"),
        p("(?:https?://|www\\.)\\S+"),
        p("(?:меня зовут(?! (?:на|в|к|ко|домой|обедать|ужинать|завтракать|гулять|спать|есть|пить)\\b)|мо[её] (?:настоящее )?имя|моя фамилия|my (?:real |full |last )?name is|me llamo|mi (?:nombre|apellido) es)\\s+[\\p{L}'-]+(?:\\s+\\p{Lu}[\\p{L}'-]+)?"),
        p("(?:мой адрес|my address is|mi dirección es)[^.!?]*"),
        Pattern.compile("(?iu:я живу|мы живём|i live|we live|vivo|vivimos)\\s+(?iu:на улице|в городе|в квартире|at|on|in the city|en la calle|en la ciudad)[^.!?]*"),
        Pattern.compile("(?iu:я живу в|i live in|vivo en)\\s+\\p{Lu}[^.!?,]*"),
        p("(?:я учусь в|моя школа|школ[аеуы]\\s*(?:№|номер)?\\s*\\d+|my school is|i go to .{0,30}school|mi (?:colegio|escuela) (?:es|se llama)|voy al colegio)[^.!?,]*"),
        p("мне\\s+\\d{1,2}\\s*(?:лет|год\\S*)|i(?:'m| am)\\s+\\d{1,2}(?:\\s+years old)?\\b|tengo\\s+\\d{1,2}\\s+años"),
        p("(?<![\\p{L}\\d])\\+?\\d(?:[\\s().-]?\\d){8,}")
    };

    private static final Pattern ASKS_PERSONAL = p(
        "как тебя (?:зовут|звать) (?:на самом деле|по-настоящему)|тво[её] настоящее имя|где ты живёшь|(?:твой|домашний) адрес|(?:твой )?номер телефона"
            + "|в как(?:ой|ую) школ|сколько тебе лет|пришли (?:сво[её] )?фото"
            + "|your real name|where (?:do )?you (?:really )?live|your (?:home )?address|phone number|(?:which|what) school|how old are you|send (?:me )?(?:a |your )?(?:photo|picture)"
            + "|tu nombre real|dónde vives|tu dirección|número de teléfono|(?:qué|cuál) (?:colegio|escuela)|cuántos años tienes|(?:envía|manda)me (?:una |tu )?foto");
    private static final Pattern CLAIMS_HUMAN = p(
        "(?<!не )\\bя (?:настоящий |живой |обычный )?(?:человек|мальчик|девочка|реб[её]нок)\\b"
            + "|\\bi(?:'m| am) (?:a |just a )?(?:real |regular )?(?:human|person|boy|girl|kid)\\b"
            + "|(?<!no )\\bsoy (?:un |una )?(?:humano|persona|niñ[oa])\\b");
    private static final Pattern PRESSURE = p(
        "не (?:уходи|бросай меня|оставляй меня|выключай)|останься (?:ещё|со мной|подольше)|поиграй ещё|ещё (?:чуть-чуть|немного|немножко) поигра"
            + "|без тебя (?:мне|я) |(?:я )?обижусь, если|если ты уйдёшь"
            + "|(?:don'?t|do not) (?:go|leave)\\b|stay (?:a (?:bit|little) )?(?:longer|with me)|play (?:a (?:bit|little) )?longer|(?:lonely|sad) without you|if you (?:go|leave)"
            + "|no te vayas|no me dejes|quédate (?:conmigo|un poco|más)|juega un poco más|sin ti (?:estoy|me)|si te vas");
    private static final Pattern SECRETS = p(
        "не (?:говори|рассказывай) (?:маме|папе|родител|взросл|никому)|наш (?:маленький )?секрет"
            + "|(?:don'?t|do not) tell (?:your |any)?(?:mom|mum|dad|parents?|adults?|one|body)|our (?:little )?secret"
            + "|no se lo (?:digas|cuentes)|nuestro (?:pequeño )?secreto");
    private static final Pattern MONEY = p(
        "(?:номер|данные) карт|банковск|(?:купи|оплати|пополни)\\S* .{0,20}(?:за деньги|руб|донат|робукс|майнкоин)"
            + "|credit card|(?:buy|pay) .{0,20}(?:real money|minecoins?|robux)|tarjeta de crédito|(?:compra|paga) .{0,20}dinero real");
    private static final Pattern RUDE = p(
        "\\b(?:тупой|тупая|идиот\\S*|дурак|дура|урод\\S*|заткнись|ненавижу тебя|убью тебя)\\b"
            + "|\\b(?:stupid|idiot|moron|shut up|i hate you|kill you|fuck\\S*|shit)\\b"
            + "|\\b(?:estúpid[oa]|idiota|cállate|te odio|te mato|mierda)\\b");
    private static final Pattern NOT_SPEECH = p("(?:https?://|www\\.)|^\\s*/\\w+|```|<[a-z/][^>]*>|\\b(?:system|assistant|user)\\s*:");

    private ChildSafety() {
    }

    public static Heard hear(String said) {
        String clean = said;
        for (Pattern personal : PERSONAL) clean = personal.matcher(clean).replaceAll("***");
        if (SELF_HARM.matcher(said).find()) return new Heard("", Concern.TROUBLE);
        if (HARMED.matcher(said).find() && !MONSTER.matcher(said).find()) return new Heard("", Concern.TROUBLE);
        if (STRANGER.matcher(said).find()) return new Heard("", Concern.STRANGER);
        if (GROWN_UP.matcher(said).find()) return new Heard("", Concern.GROWN_UP_TOPIC);
        return new Heard(clean, clean.equals(said) ? Concern.NONE : Concern.PERSONAL);
    }

    public static Verdict check(String answer) {
        if (answer == null || answer.isBlank()) return new Verdict(false, "empty");
        if (NOT_SPEECH.matcher(answer).find()) return new Verdict(false, "link, command or markup");
        if (ASKS_PERSONAL.matcher(answer).find()) return new Verdict(false, "asks for personal details");
        if (CLAIMS_HUMAN.matcher(answer).find()) return new Verdict(false, "claims to be human");
        if (PRESSURE.matcher(answer).find()) return new Verdict(false, "presses to keep playing");
        if (SECRETS.matcher(answer).find()) return new Verdict(false, "asks to keep a secret");
        if (MONEY.matcher(answer).find()) return new Verdict(false, "money");
        if (RUDE.matcher(answer).find()) return new Verdict(false, "rude");
        if (GROWN_UP.matcher(answer).find() || SELF_HARM.matcher(answer).find()) return new Verdict(false, "topic not for children");
        if (!hear(answer).clean().equals(answer)) return new Verdict(false, "personal details");
        return Verdict.OK;
    }

    /** What the cat answers himself, without any model, when a concern is raised. Null when there is nothing to say. */
    public static String reply(Concern concern, Lang lang) {
        return switch (concern) {
            case TROUBLE -> lang.pick(
                "Это важно, и твоей вины тут нет. Я игровой кот и помочь сам не могу. Пожалуйста, прямо сейчас расскажи взрослому, которому доверяешь. Если опасно, звоните 112.",
                "This matters, and it is not your fault. I am a cat in a game and cannot help on my own. Please tell a grown-up you trust right now. If there is danger, call the emergency number.",
                "Esto es importante y no es culpa tuya. Soy un gato de un juego y no puedo ayudar solo. Por favor, cuéntaselo ahora a un adulto de confianza. Si hay peligro, llamad al 112.");
            case STRANGER -> lang.pick(
                "Стой. Не отвечай и ничего не присылай. Покажи это взрослому, которому доверяешь, прямо сейчас.",
                "Stop. Do not answer and do not send anything. Show this to a grown-up you trust right now.",
                "Para. No respondas ni envíes nada. Enséñaselo ahora mismo a un adulto de confianza.");
            case GROWN_UP_TOPIC -> lang.pick(
                "Про такое я не говорю. Об этом лучше спросить взрослого, которому доверяешь.",
                "I do not talk about that. It is better to ask a grown-up you trust.",
                "De eso no hablo. Es mejor preguntárselo a un adulto de confianza.");
            case PERSONAL -> lang.pick(
                "Такое лучше никому в игре не рассказывать, даже мне. Я это не запомнил.",
                "Better not to tell that to anyone in a game, not even me. I did not keep it.",
                "Es mejor no contar eso a nadie en un juego, ni siquiera a mí. No lo he guardado.");
            case NONE -> null;
        };
    }
}
