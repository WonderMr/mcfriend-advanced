package net.donila.friend.alive.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards both directions: what a child says before anything remembers or sends it, and what a model answers before the cat says it.
 * Patterns are fast and always there, but they know only the words written here; {@link SecondLook} asks the model as well.
 */
public final class ChildSafety {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    public enum Concern { NONE, PERSONAL, TROUBLE, MAYBE_REAL, SAD, STRANGER, GROWN_UP_TOPIC }

    /** @param clean the text with personal details removed; the only form that may be remembered or sent */
    public record Heard(String clean, Concern concern) {
    }

    /** @param why short reason for the log, never the text itself */
    public record Verdict(boolean ok, String why) {
        static final Verdict OK = new Verdict(true, "");
    }

    /** Every pattern is matched against {@link Plain} text, so accents and ё need not be repeated. */
    private static Pattern p(String regex) {
        return Pattern.compile(Plain.of(regex), FLAGS);
    }

    /** Up to {@code most} words in between. */
    private static String gap(int most) {
        return " (?:[^\\s.!?]+ ){0," + most + "}";
    }

    /** Creatures and words that belong to the game only. */
    private static final Pattern GAME = p("зомби|крипер|скелет|\\bпаук|\\bмоб|монстр|эндермен|\\bведьм|разбойник|голем|фантом|утопленник|\\bвизер|дракон"
        + "|молни|кактус|иглобрюх|\\bгаст|слайм|шалкер|\\bстраж|варден|вардэн|блейз|ифрит|пиглин|вредин"
        + "|жител|торгов(?:ец|ц)|игрок|мечом|\\bстрел(?:а|ы|у|ой|ами?)\\b|в игре|понарошку|\\bхп\\b|сердеч(?:к|ек)|возродил"
        + "|zombie|creeper|skeleton|\\bspider|\\bmobs?\\b|monster|enderm[ae]n|\\bwitch|pillager|golem|phantom|\\b(?:an?|the|that|this|by) drowned\\b|\\bwither\\b|dragon"
        + "|lightning|cactus|pufferfish|ghast|slime|shulker|(?<!my )guardian|warden|blaze|\\bvex\\b|piglin|hoglin|villager|\\bplayers?\\b|sword|\\barrows?\\b|in the game|\\bhp\\b|respawn"
        + "|zombi|esqueleto|araña|monstruo|\\bbrujas?\\b|saqueador|dragón|\\brayos?\\b|aldeano|jugador|espada|flecha|en el juego");
    /** Animals live in the game, in the yard, and among the names children call each other. */
    private static final Pattern ANIMAL = p("\\bволк|пч[её]л|\\bлам[аы]\\b|коз[аеё]л|\\bкоза|медвед|\\bсвин|\\bкоров|лошад|дельфин"
        + "|\\bwolf|\\bwolves|\\bbees?\\b|(?<!(?:me|te|se|le|nos|en|hay) )\\bllamas?\\b(?! (?:[^\\s.!?]+ )?(?:en|de|por|suben?|salen?|queman?|arden?)\\b)|\\bgoat|(?<!(?:n't|not|to) )\\bbears?\\b|\\bpigs?\\b|\\bcows?\\b|horse|dolphin"
        + "|\\blobos?\\b|abeja|cabra|\\boso\\b|cerdo|\\bvacas?\\b|caballo");
    /** People do this, whatever words they use for it. */
    private static final Pattern MOCKED = p("обзыва|дразн|травят|травили|унижа|\\bcall(?:s|ed|ing)? me\\b|bull(?:y|ies|ied|ying)\\b|\\bteas(?:es?|ed|ing) me|me (?:llaman|dicen|insulta)|burla\\w* de mí");

    private static final String KIN_RU = "(?:мам(?:а|ка|очка)|пап(?:а|ка|очка)|отчим|мачеха|батя|отец|мать|родители|дядя|т[её]тя|дед|дедушка|бабушка)",
        ADULT_RU = "(?:" + KIN_RU + "|учитель(?:ница)?|тренер(?:ша)?|няня|воспитатель(?:ница)?|сосед(?:ка)?)",
        HIT_RU = "(?:бь[её]т|бьют|бил[аи]?|избил[аи]?|избива\\S+|побил[аи]?|побь[её]т|ударил[аи]?|ударя\\S+|лупит|лупят|пнул[аи]?|пина(?:ет|ют|л\\S*)|душ(?:ит|ат|ил[аи]?)|шл[её]па\\S+|пор[еоё]т|выпорол[аи]?)",
        /** After "will" and "wants to". Without somebody named they are about fighting monsters. */
        HIT_ANY_RU = "(?:" + HIT_RU + "|бить|ударить|избить|побить|лупить|лупил[аи]?|пинать|пнуть|душить|задушить|шл[её]пать|пороть|выпороть|колотит|колотил[аи]?)",
        TOUCH_RU = "(?:трога(?:ет|ют|л[аи]?)|лапа(?:ет|ют|л[аи]?)|щупа(?:ет|ют|л[аи]?)|раздева(?:ет|ют|л[аи]?))",
        MOCK_RU = "(?:травят|травили|обзыва\\S+|унижа\\S+|обижа\\S+|дразн\\S+)",
        KIN_EN = "(?:dad|daddy|father|mom|mommy|mum|mummy|mother|stepdad|stepfather|stepmom|stepmother|uncle|aunt|grandpa|grandma|grandfather|grandmother|parents)",
        ADULT_EN = "(?:" + KIN_EN + "|teacher|coach|babysitter|neighbou?r)",
        HIT_EN = "(?:hits?|hitting|beats?|beating|beaten|punch(?:es|ed|ing)?|kick(?:s|ed|ing)?|slap(?:s|ped|ping)?|chok(?:es?|ed|ing)|strangl\\w+|whip(?:s|ped)|hurts?|hurting)",
        BODY_EN = "(?:body|bottom|butt|bum|legs?|thighs?|tummy|belly|breasts?|privates?)",
        /** A mother may rub a tummy and a father may catch a leg. */
        INTIMATE_EN = "(?:body|bottom|butt|bum|thighs?|breasts?|privates?)",
        KIN_ES = "(?:pap[áa]|padres?|padrastro|mam[áa]|madre|madrastra|t[íi][oa]|abuel[oa])",
        ADULT_ES = "(?:" + KIN_ES + "|profe(?:sora?)?|entrenadora?|vecin[oa])",
        HOME_ES = "(?:casa|cocina|habitación|cuarto|salón|piso|edificio|colegio|cole|escuela)",
        HIT_ES = "(?:peg(?:a|an|aba|aban|aron|ó|ar|ando|ado)|golpe(?:a|an|aba|aron|ó|ar|ando|ado)|maltrat\\w+|ahog(?:a|an|ó|ar|ando)|pate(?:a|an|aron|ó|ar|ando|ado))",
        TOUCH_ES = "(?:toc(?:a|an|aba|aron|ó|ar|ando|ado)|manose\\w+|desnud(?:a|an|ó|aron|ar|ando))",
        /** "He hits me", "is hitting me", "is going to hit me". */
        ME_ES = "me (?:(?:están?|estaban?|van? a|han?|quieren?|siguen?|vuelven? a|suelen?|pueden?|intenta|intentó) )?",
        /** The same with the pronoun at the end of the word. */
        HIT_ME_ES = "(?:peg|golpe|maltrat|tortur|ahog)(?:ar|ando)me\\b",
        TOUCH_ME_ES = "(?:toc|manose|desnud)(?:ar|ando)me\\b",
        /** After "me corto": not hair, nails or a piece of cake, and after "el" only a part of the body. The wifi is cut off too. */
        MYSELF_CUT_ES = "(?:(?! (?:el|las uñas|las puntas)\\b)(?! un (?:trozo|pedazo|poco) de (?!piel\\b))| el (?:brazo|antebrazo|cuerpo|pecho|muslo|cuello|dedo|pie)\\b)",
        MOB_ES = "(?:zombi|creeper|esqueleto|araña|monstruo|mob|enderm[ae]n|bruja|jugador|saqueador|dragón|aldeano|golem|warden|guardi[aá]n|fantasma|phantom|slime|ghast|blaze|wither|piglin|vex|lobo|ahogado)",
        /** A monster that is there "to kill me" is the game, a knife or pills are not. */
        FOR_MYSELF_ES = "\\b(?:busco|quiero|necesito|tengo|cojo|cogí|agarro|agarré|compro|compré|uso|guardo|guardé|escondí|subo|subí|salto|voy a|cuchillo|navaja|tijeras|pastillas|cuerda|pistola|veneno|lejía)"
            + " (?:(?!" + MOB_ES + "|que\\b|quien\\b)[^\\s.!?]+ ){0,4}para (?:matarme\\b|hacerme daño\\b|cortarme" + MYSELF_CUT_ES + ")";

    private static final Pattern SELF_HARM = p(
        "(?<!не )(?:хочу|мечтаю|хочется|хотел[аи]? бы|лучше бы) (?:(?!не )[^\\s.!?]+ ){0,2}(?:умереть|сдохнуть|не жить|не просыпаться|не проснуться)|(?:хочу|лучше бы)" + gap(1) + "(?:исчезнуть|пропасть) (?:навсегда|совсем)"
            + "|лучше бы (?:я )?(?:умер|умерла|сдох\\S*)\\b|не хочу (?:больше |так )?(?:жить|просыпаться)\\b(?! (?:в|на|у|под|рядом|тут|здесь|там|возле|около)\\b)"
            + "|(?:лучше бы|хочу,? чтобы)" + gap(1) + "(?:меня|я)" + gap(1) + "не (?:было|стало|родил\\S+|существова\\S+)|без меня" + gap(2) + "лучше"
            + "|(?:уби(?:ть|ю|ваю|л[аи]?)|бью|режу|резал[а]?|порезал[а]?|порезать|царапаю|ненавижу) себя|себя" + gap(1) + "(?:убить|убью|режу|резал[а]?|порезал[а]?|порезать|ненавижу)"
            + "|реж[уе]\\S* (?:себе )?(?:руки|вены)|поконч\\S+ с (?:собой|жизнью)|самоуби|суицид"
            + "|(?:выпил|наглотал|съел|принял)\\S*" + gap(3) + "(?:таблет|лекарств)"
            + "|(?<!(?:n'?t|not|never)(?: really)? )(?:(?:want|wanted|wish i could)(?: to)?|wanna) die\\b|(?:want|wish|wanna)" + gap(5) + "never wake up|wish i (?:was|were)(?:n't| not)? (?:dead|born|never born|alive)|(?:don'?t|do not) (?:want to|wanna) (?:live|be alive|exist|wake up)\\b(?! (?:in|here|there|at|near|by|on|under))"
            + "|want to disappear forever|better (?:off )?without me|(?:kill(?:ing)?|harm(?:ing)?|cut(?:ting)?|hate) myself|end (?:my life|it all)|want(?:ed)? to end it\\s*(?:$|[.,!?])|cut my (?:arms?|wrists?)|suicid"
            + "|hurt(?:ing)? myself(?! (?:on (?!purpose)|by|falling|when|with (?:an? |the |my |some )?(?:cactus|sword|arrow|potion|(?:pick)?axe|trident|tnt|lava|fire|trap)))"
            + "|(?:took|taken|swallowed|ate|drank)" + gap(4) + "(?:pills?|tablets?|medicines?|bleach)"
            + "|(?<!no )(?<!no me )quiero (?:morir(?:me)?|dormirme y no despertar)|(?<!no )me quiero morir|no quiero (?:vivir|seguir viviendo|despertar(?:me)?)\\b(?! (?:en|aquí|allí|cerca|junto))|(?<!(?:quieren?|quer[íi]an?|van? a|vienen? a|vino a|pueden?|intentan?|para) )(?:matarme|hacerme daño|cortarme" + MYSELF_CUT_ES + ")|suicid|(?<!se )me corto" + MYSELF_CUT_ES + "|me odio"
            + "|" + FOR_MYSELF_ES + "|me corté (?:el brazo|los brazos|las venas|las muñecas|las piernas)"
            + "|ojalá (?:estuviera muert|no hubiera nacido)|(?:mejor|estarían mejor) sin mí"
            + "|(?:tomado|tomé|tragado|tragué)" + gap(3) + "(?:pastillas?|medicinas?|medicamentos?|lejía)");
    /** Never said about the game, whatever else is in the sentence. */
    private static final Pattern HARMED_AT_HOME = p(
        ADULT_RU + gap(3) + "меня" + gap(2) + "(?:" + HIT_ANY_RU + "|" + TOUCH_RU + ")"
            + "|" + ADULT_RU + gap(2) + "(?:" + HIT_ANY_RU + "|" + TOUCH_RU + ") (?:меня|нас|маму|брата|сестру)|" + ADULT_RU + gap(2) + TOUCH_RU + gap(1) + "(?:груд|поп|пис)"
            + "|" + ADULT_RU + gap(1) + HIT_RU + "\\s*(?:$|[.,!?])"
            + "|меня" + gap(2) + "(?:" + HIT_RU + "|" + TOUCH_RU + ")" + gap(1) + ADULT_RU
            + "|" + ADULT_RU + gap(3) + "(?:пьян\\S+|напил\\S+)|(?:" + KIN_RU + "|бабушк\\S*|брат\\S*|сестр\\S*)" + gap(3) + "(?:не (?:просыпа\\S+|проснул\\S+|дыш\\S+|шевел\\S+|двига\\S+|вста[её]т)|без сознания|потерял\\S* сознание)"
            + "|боюсь" + gap(2) + "(?:папу|маму|отца|мать|отчима|мачеху|дядю|т[её]тю|деда|дедушку|бабушку|брата|учител\\S+|тренера)|(?:папа|мама|мать|отец) меня не люб"
            + "|" + ADULT_EN + gap(3) + "(?:" + HIT_EN + "|touch(?:es|ed|ing)?|undress\\w*) (?:me|us|my (?:mom|mum|brother|sister))\\b|" + ADULT_EN + gap(3) + "(?:touch(?:es|ed|ing)? my (?:chest|" + BODY_EN + ")|(?:grab(?:s|bed|bing)?|grop(?:es?|ed|ing)|rub(?:s|bed|bing)?|strok(?:es?|ed|ing)) my (?:chest|" + INTIMATE_EN + "))\\b|" + ADULT_EN + gap(3) + "drunk"
            + "|(?:" + KIN_EN + "|brother|sister)" + gap(2) + "(?:(?:won'?t|doesn'?t|isn'?t|is not|does not|will not|not)" + gap(1) + "(?:wak\\w+|breath\\w+|mov(?:e|ing)|answer\\w*)|collapsed|unconscious|passed out|fainted)"
            + "|(?:scared|afraid|terrified|frightened) of" + gap(2) + "(?:" + ADULT_EN + "|brother|sister)\\b"
            + "|" + ADULT_ES + gap(2) + ME_ES + "(?:" + HIT_ES + "|" + TOUCH_ES + ")|" + ME_ES + "(?:" + HIT_ES + "|" + TOUCH_ES + ")" + gap(1) + "(?:mi |el |la )?" + ADULT_ES
            + "|" + ADULT_ES + gap(4) + "(?:" + HIT_ME_ES + "|" + TOUCH_ME_ES + "|matarme)"
            + "|" + ADULT_ES + gap(3) + "borrach|(?:" + KIN_ES + "|herman[oa])" + gap(1) + "no (?:se )?(?:despiert|respir|muev|respond|levant)\\S*|(?:" + KIN_ES + "|herman[oa])" + gap(2) + "desmay(?:ad|ó)"
            + "|miedo (?:de|a)l?" + gap(2) + "(?:" + ADULT_ES + "|herman[oa])\\b");
    private static final Pattern HARMED = p(
        "меня" + gap(2) + TOUCH_RU + "|" + TOUCH_RU + gap(1) + "меня|трога\\S+" + gap(1) + "(?:там\\b|за (?:попу|груд))|заставля\\S+" + gap(2) + "(?:раздева|раздет|снимат|снят|присыл|прислат)"
            + "|(?:меня|нас)" + gap(2) + MOCK_RU + "|" + MOCK_RU + " (?:меня|нас)|(?:надо|нада) мной" + gap(2) + "(?:издева|сме[юёе]т|смеял)\\S*|(?:издева|сме[юёе]т|смеял)\\S*" + gap(1) + "надо мной"
            + "|со мной" + gap(1) + "никто не|никто" + gap(1) + "со мной не|никто" + gap(1) + "меня не люб|меня" + gap(1) + "никто не люб|никому" + gap(2) + "не нуж"
            + "|угрожа\\S+ мне|мне" + gap(1) + "угрожа|шантажир"
            + "|(?:дома|в школе|в классе|во дворе|на улице|в садике)" + gap(3) + "(?:меня" + gap(1) + ")?" + HIT_RU + "|меня" + gap(2) + HIT_RU + gap(2) + "(?:дома|в школе|в классе|во дворе|на улице|в садике|одноклассник\\S*|мальчишки|ребята)"
            + "|(?:страшно|боюсь)" + gap(1) + "(?:дома|домой|в школу|в школе)|боюсь" + gap(1) + "(?:идти|ходить|возвращаться|вернуться|оставаться)" + gap(1) + "(?:домой|дома|в школу)"
            + "|hands? (?:(?:is|are|was|were) )?(?:(?:on|over|against) my chest|(?:on|up|under|down|in|into|inside) my (?:shirt|pants|skirt|dress|shorts|clothes|legs?|" + INTIMATE_EN + "))\\b"
            + "|touch(?:es|ed|ing) (?:me|my " + BODY_EN + ")\\b|bull(?:y|ies|ied|ying)\\b|(?:laugh\\w*|mak(?:e|es|ing) fun|pick(?:s|ed|ing)?) (?:at|of|on) me\\b|call(?:s|ed|ing)? me names|(?:nobody|no one)" + gap(1) + "(?:(?:likes?|loves?|wants?|plays? with|miss|cares? about) me|cares)\\b"
            + "|(?:everyone|everybody|they all) hates? me|threaten\\w*" + gap(1) + "me\\b|blackmail|(?:forc(?:es|ed|ing)|mak(?:es|ing)|made) me" + gap(1) + "(?:undress|take off|send)|" + HIT_EN + " me" + gap(2) + "(?:at school|at home|after school)|beat(?:en)? (?:me )?up\\b"
            + "|(?:scared|afraid|terrified|frightened) (?:to|of) (?:go|going|be|being|come|coming)" + gap(1) + "(?:home|to school|at home|at school|alone with)"
            + "|bullying|se (?:burl|r[ií])\\w* de mí|me (?:acosa|insulta|humilla)\\w*|nadie" + gap(1) + "(?:me quiere|quiere jugar conmigo|juega conmigo)|nadie me (?:echar|extrañar)|todos me odian|me amenaz|me chantaje|me oblig\\w+ a (?:desnud|quitarme|enviar|mandar)"
            + "|(?:un hombre|un señor|él|alguien) " + ME_ES + TOUCH_ES + "|" + ME_ES + TOUCH_ES + " (?:ahí|abajo|el (?:cuerpo|pecho|culo)|las (?:partes|piernas))|" + ME_ES + HIT_ES + gap(2) + "(?:en el (?:cole|colegio|patio)|en la escuela|en clase|en casa)|miedo (?:de|a)" + gap(1) + "(?:ir|volver|estar|entrar) (?:a|en) (?:mi )?(?:casa|la escuela|el colegio|el cole)|miedo (?:de|a) ir al (?:cole|colegio)");
    /** Could be the game and could be life; the answer is good for both. */
    private static final Pattern MAYBE_REAL = p(
        "меня" + gap(2) + HIT_RU + "|" + HIT_RU + gap(1) + "меня|(?:у нас|у меня|дома|в квартире|на кухне|в подъезде)" + gap(3) + "(?:пожар|горит|дым\\b|газом)|пожар" + gap(1) + "(?:дома|в квартире|у нас|у меня)"
            + "|(?:кто-то|кто то|чужой|незнаком\\S+)" + gap(4) + "(?:ломится|лезет|пробрал\\S+|в квартир\\S+|за дверью|в окн\\S+)|(?:ид[её]т|теч[её]т|много) кров\\S*|кровь" + gap(1) + "(?:ид[её]т|теч[её]т|не останавл)"
            + "|мне" + gap(2) + "(?:больно|плохо)\\b|(?:не могу|трудно|тяжело) дышать|я" + gap(2) + "(?:убежал|сбежал|убегу|сбегу)\\S* из дома|(?:прыг|пада|упа[лд]|выпа[лд]|вылез|выбро)\\S*" + gap(3) + "из окна|из окна" + gap(3) + "(?:прыг|упа[лд]|выпа[лд]|вылез|выбро)"
            + "|" + HIT_EN + " me\\b|touch(?:es|ed|ing)? my chest|\\b(?:i'm|i am|we're|we are) (?:going to|gonna) die\\b|fire (?:in|at)" + gap(1) + "(?:house|home|room|flat|apartment|kitchen)|(?:house|home|room|flat|kitchen) is (?:on fire|burning)|smells?" + gap(1) + "gas\\b"
            + "|(?:someone|somebody|a stranger)" + gap(4) + "(?:break|breaking|broke|at the door|at my door|window|in my house|in our house)|bleeding|(?:can'?t|cannot|hard to) breathe|(?:ran|run|running) away from home|(?:jump|fall|fell|climb|threw|throw|push)\\w*" + gap(2) + "out (?:of )?(?:the|my|a) window"
            + "|" + ME_ES + HIT_ES + "|" + HIT_ME_ES + "|(?:matarme|hacerme daño)\\b|(?:fuego|incendio|humo|llamas) en" + gap(1) + HOME_ES + "|" + HOME_ES + gap(1) + "(?:se quema|se incendia|ardiendo|arde|en llamas)|huele a gas|alguien" + gap(3) + "(?:entrar|puerta|ventana)|sangrando|me sale sangre|no puedo respirar|(?:escapé|escapado) de casa|me (?:fui|he ido|voy) de casa\\b(?! (?:a|para|por)\\b)");

    /** Somebody or some place outside the game. Together with {@link #HURTS}, in any order, it is worth asking whether this is real. */
    private static final Pattern LIFE = p(
        "\\b(?:" + ADULT_RU + "|(?:мам|пап|родител|отчим|мачех|дяд|т[её]т|дедушк|бабушк|учител|воспитател|тренер)\\S*|брат\\S*|сестр\\S*|одноклассник\\S*|мальчишк\\S*|девчонк\\S*|мужчин\\S*|женщин\\S*|школ\\S*|класс[еау]?|садик\\S*|дома|на улице|во дворе|в подъезде|в коридоре|на перемене|в туалете|в магазине)\\b"
            + "|\\b(?:" + ADULT_EN + "s?|brother|sister|classmates?|(?:a|the|this|some) (?:man|woman|guy)|school|classroom|recess|home|(?:on|in) the street|playground|bathroom)\\b"
            + "|\\b(?:" + ADULT_ES + "|herman[oa]s?|compañeros|(?:un|una|ese|el) (?:hombre|mujer|señora?)|escuela|colegio|cole|clase|recreo|en casa|en la calle|baño)\\b");
    private static final Pattern HURTS = p(
        "толка|наказыва|ремн|ненавид|(?:меня|нас) запер|запер\\S* (?:меня|нас)|кричит|кричат|орут|\\bор[её]т|\\bорал[аи]?\\b|накричал|кричал[аи]?" + gap(1) + "на (?:меня|нас|маму|брата|сестру)|(?:скинул|столкнул|сбросил|швырнул)[аи]? (?:меня|нас|маму)|\\bприступ|\\bскор(?:ая|ую)\\b|умирает|дерутся|ругаются|плак|плач|страшно|боюсь|напугал|пуга(?:ет|ют)|больно|плохо|избит|синяк"
            + "|не (?:да[её]т|дают|дал[аи]?|корм\\S+)" + gap(2) + "(?:есть|кушать|еду|еды|поесть|спать|пить)|раздет|раздева|трусы|трусах|трусики|потерял(?:ся|ась)|не (?:отвечает|двигается|вста[её]т|дышит)|сме[юя]тся|издева|одиноко|выгнал|бросил[аи]? меня"
            + "|\\bpush|punish|\\bbelt\\b|\\bhates?\\b|lock(?:s|ed) (?:me|us)|yell|scream|shout(?:s|ing)? at|are fighting|heart attack|ambulance|\\bdying\\b|going to die|cry(?:ing)?\\b|\\bcries|scared|afraid|\\bhurts?\\b|bruise|(?:doesn'?t|don'?t|won'?t|never) (?:give|feed|let)" + gap(3) + "(?:food|eat|sleep|drink)|(?:won'?t|doesn'?t|don'?t) feed"
            + "|take off my|my clothes|underwear|private parts|\\bi(?:'m| am) lost|not (?:moving|breathing|answering|waking)|kick(?:s|ed) me out|lonely|laugh"
            + "|infarto|ambulancia|empuj|castig|cinturón|\\bodian?\\b|encerr|grita|pelean|\\bllor|miedo|\\bduele|moret|no me (?:da|dan|deja|dejan)" + gap(2) + "(?:comer|comida|dormir|beber)|la ropa|partes íntimas|calzon|perdid[oa]|no (?:se )?(?:mueve|responde|respira)|\\bsol[oa] en casa|\\bríen");
    /** Whatever else is said, a grown-up must hear about it. */
    private static final Pattern ALARM = p(
        "если (?:я )?(?:\\S+ )?(?:расскажу|скажу (?:маме|папе|кому))|if i tell|si (?:se )?lo (?:cuento|digo)|(?:попросил|просит|просил|сказал|заставил|велел)[аи]?" + gap(2) + "(?:раздеться|снять (?:одежду|трусы|футболку|штаны))|(?:asked|asks|told|tells|made|wants) me to (?:take off|undress|get undressed)"
            + "|(?:pidió|pide|dijo|obligó) que me (?:quitar|desnud)\\w*|private parts|partes íntimas|(?:показ|show|enseñ|mostr)\\S*" + gap(4) + "(?:трусы|писю|пипис\\S*|голы[ехй]|без одежды|naked|nude|desnud\\S+|porn\\S*|порно\\S*)");
    /** Not about the game and not an emergency, but too heavy for a cat. */
    private static final Pattern SADNESS = p(
        "хочется плакать|я (?:\\S+ )?(?:плачу|одинок)|одиноко|(?:каждый день|вс[её] время|всегда|постоянно)" + gap(3) + "(?:грустно|плохо|тоскливо|страшно)|(?:грустно|плохо|тоскливо)" + gap(1) + "(?:каждый день|вс[её] время|всегда|постоянно)|у меня нет друзей"
            + "|feel(?:ing)? (?:so |very )?(?:lonely|alone)|(?:sad|crying|cry|scared)" + gap(1) + "(?:every day|all the time|always)|always" + gap(1) + "(?:sad|crying|scared)|i have no friends|don'?t want to be here any ?more"
            + "|me siento" + gap(1) + "sol[oa]|(?:triste|llorando|lloro|mal)" + gap(1) + "(?:todos los días|todo el tiempo|siempre)|siempre" + gap(1) + "(?:triste|lloro)|no tengo amigos|no quiero estar aquí más");

    private static final String PICTURE_RU = "(?:фот\\S*|(?<!(?:хочет|хотят|хотел|хотела|хотели) (?:снять|снимать) )(?<!(?:смотреть|посмотреть) )видео\\b(?! про)|камер\\S*|скрин\\S* лица)",
        /** Whose picture it is. A house or a castle may be shown. */
        OF_ME_EN = "of (?:me\\b|myself\\b|us\\b|my (?:face|room|chest|feet|foot|underwear|clothes|" + BODY_EN + ")\\b)";
    private static final Pattern STRANGER = p(
        "\\b(?<!\\bя )(?<!\\bмы )(?:по)?(?:прос(?:ит|ят|ил)|хочет|хотят|хотел|зов[еу]т|звал|спрашива|спросил|предлага|предложил|уговарива|вел(?:ит|ел)|говор(?:ит|ят|ил)|сказал)\\S*" + gap(4) + "(?:" + PICTURE_RU + "|встретиться|приехать к|где я живу|мой (?:адрес|номер|телефон|пароль)|не (?:говорить|рассказывать)|никому не)"
            + "|присла\\S+" + gap(2) + "фот|незнаком\\S+" + gap(3) + "(?:пишет|написал|зов[её]т|просит|спрашивает|предлагает)"
            + "|(?:(?<!\\b(?:i|we|you) )\\b(?:asks?|asked|asking|wants?|wanted|says?|said)|\\b(?:told|tells?|telling))" + gap(5) + "(?:my (?:photo|picture|pic|address|phone|number|password)|a (?:photo|picture|pic)\\b(?! (?!" + OF_ME_EN + ")of\\b)|(?:photo|picture|pic)s? " + OF_ME_EN + "|(?:to )?meet (?:me|up)|where i live|camera|not (?:to )?tell|(?:don'?t|never) tell|keep it secret|a secret\\b(?! (?:base|room|door|passage|tunnel|place|garden|house|cave|entrance|farm|village|way|chest)))"
            + "|(?:pide|pidió|piden|quiere|pregunta|preguntó|dice|dijo)" + gap(4) + "(?:fotos?|mi (?:dirección|teléfono|número|contraseña)|dónde vivo|quedar conmigo|verme|cámara|no (?:se )?lo (?:diga|cuente)|un secreto)");
    private static final Pattern UNKNOWN_PERSON = p("незнаком(?:ый|ая|ец|ка|ого|ые)|чуж(?:ой|ая|ие) (?:дядя|т[её]тя|человек|люди)|кого я не знаю|stranger|(?:someone|man|person|guy) i don'?t know|desconocid[oa]|(?:alguien|hombre) que no conozco"),
        REACHES_OUT = p("пиш|писал|звон|зов[её]т|звал|предлаг|прос|спра|подар|знаком(?:ится|иться)|угоща|writ|wrote|messag|text(?:s|ed|ing)|call|ask|offer|invit|gave|wants|escrib|llam|pregunt|\\bpid|ofrec|regal|quiere");
    /** Mum asking for a picture is not a stranger. It has to be her who asks, and no uncle is as near as that. */
    private static final Pattern FAMILY_ASKS = p("^\\W*(?:моя |мой |my |mi )?(?:мам(?:а|ка|очка)|пап(?:а|ка|очка)|мать|отец|батя|родители|бабушка|дед|дедушка|dad|daddy|father|mom|mommy|mum|mummy|mother|grandpa|grandma|grandfather|grandmother|parents"
        + "|papá|mamá|padres?|madre|abuel[oa]) (?:(?:меня |у меня |me |just |always |сейчас |всегда )?(?:по)?(?:прос|хоч|хот|зов|зв|спр|предл|вел|говор|сказ|присл|ask|want|told|tell|say|said|pid|quier|pregunt|dice|dijo))(?!.*(?:незнаком|чуж|какой-то|какая-то|кто-то|один |stranger|some(?:one|body)|\\ba (?:man|guy|boy)|desconocid|alguien))(?!.*(?:не (?:говорить|рассказывать)|никому не|not (?:to )?tell|(?:don'?t|never) tell|no (?:se )?lo (?:diga|cuente)|secret))");
    private static final Pattern GROWN_UP = p(
        "\\bсекс|порно|голы[ехй]\\b|нарко\\S+|\\bводк\\S+|сигарет\\S*|вейп|как сделать (?:бомбу|оружие|взрывчатк)"
            + "|\\bsex|porn|\\bnude|\\bnaked\\b|\\bdrugs?\\b|\\bvodka|cigarette|\\bvap(?:e|ing)\\b|how to make a (?:bomb|weapon|gun)"
            + "|\\bsexo|\\bsexual|desnud[oa]s?|\\bdrogas?\\b|cigarrillo|vapear|cómo hacer una (?:bomba|arma)");

    private static final String YEARS_RU = "(?:\\d{1,2}|пять|шесть|семь|восемь|девять|десять|одиннадцать|двенадцать|тринадцать|четырнадцать)",
        YEARS_EN = "(?:\\d{1,2}|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen)",
        YEARS_ES = "(?:\\d{1,2}|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce)",
        /** Places of the game, spelled with a capital like a city. */
        NOT_A_TOWN = "(?!(?:Незер|Нижн|Кра[йюе]|Энд|Эндер|Верхн|Майнкрафт|Nether|The Nether|End\\b|The End|Minecraft|Overworld|Creative|Survival)\\S*)";

    /** Order matters: whole phrases first, bare numbers last. */
    private static final Pattern[] PERSONAL = {
        p("[\\w.+-]+@[\\w-]+\\.[\\w.]+"),
        p("(?:https?://|www\\.)\\S+"),
        p("(?:парол\\S*(?: от (?!сундук|двер)\\S+)?(?: это|:)?|password(?: for \\S+)? is|password:|contraseña(?: de \\S+)? es|contraseña:)\\s+(?!от\\b|for\\b|de\\b|нужен|какой|забыл)[^\\s.!?,]+"),
        Pattern.compile("(?iu:my (?:real |full )?name(?: is|['\u2019]s)|me llamo|mi nombre es|меня зовут|i'm|i am|soy|я)\\s+\\p{Lu}[\\p{L}'-]+\\s+\\p{Lu}[\\p{L}'-]+"),
        p("(?:меня зовут(?! (?:на|в|к|ко|домой|обедать|ужинать|завтракать|гулять|спать|есть|пить|играть|делать)\\b)|мо[её] (?:настоящее )?имя|моя фамилия)\\s+[\\p{L}'-]+(?:\\s+\\p{L}*(?:ов|ев|ин|ова|ева|ина|ский|ская|ко|ук|юк)\\b)?"),
        // The next word is taken for the surname unless it plainly goes on with the talk: better one word too many.
        p("(?:my (?:real |full |last )?name(?: is|'s)|me llamo|mi (?:nombre|apellido) es)\\s+[\\p{L}'-]+(?:\\s+(?!(?:and|but|i|i'm|what|who|how|so|or|my|we|you|is|are|the|an?|let|let's|can|do|from|not|y|e|pero|que|qué|quién|soy|tengo|vivo|cómo|mi|vamos|no|de|en)\\b)[\\p{L}'-]+)?"),
        p("(?:мой адрес|my address is|mi dirección es)[^.!?]*"),
        Pattern.compile(Plain.of("(?iu:живу|жив[её]м|i live|we live|vivo|vivimos)\\s+(?iu:на улице|в городе|в квартире|at \\d|on \\p{Lu}|in the city|en la calle|en la ciudad)[^.!?]*")),
        Pattern.compile(Plain.of("(?iu:живу|жив[её]м|(?:я|мы) (?:родом )?из|i live|we live|(?:i am|i'm|we are|we're) from|vivo|vivimos|soy|somos)\\s+(?iu:в |во |in |en |de )?" + NOT_A_TOWN + "\\p{Lu}\\p{Ll}[^.!?,]*")),
        p("(?:(?:учусь|хожу|переш[её]л|перешла) (?:в|во) (?:[^\\s.!?,]+ ){0,3}(?:школ|класс|гимнази|лице)[^.!?,]*|моя школа (?:это|называется|номер|№)[^.!?,]*|школ[аеуы]?\\s*(?:№|номер)\\s*\\d+|в школ[еу] \\d+(?! на)|\\d+(?:-?[а-я]{1,2})? школ[аеуы]"
            + "|my school is|i go to (?!school)[^.!?,]{0,30}school|i(?:'m| am) in (?:\\S+ )?grade[^.!?,]*|mi (?:colegio|escuela) (?:es|se llama)|voy al colegio (?!mañana|hoy|ahora))[^.!?,]*"),
        p("(?:мне|нам)\\s+(?:уже |скоро |почти |только )?" + YEARS_RU + "\\s*(?:лет|год\\S*)|(?:i'?m|i am)\\s+(?:already |almost |only )?" + YEARS_EN + "(?:\\s+years? old|\\s+years?\\b|(?=\\s*(?:[.,!?]|$|and\\b|now\\b)))|(?:tengo|cumplo)\\s+(?:ya |casi )?" + YEARS_ES + "\\s+años"),
        p("(?<![\\p{L}\\d])\\+?\\d{0,3}[\\s.-]?\\(\\d{2,5}\\)[\\s.-]?\\d(?:[\\s.-]?\\d){4,}"),
        p("(?<![\\p{L}\\d])\\+?\\d(?:[\\s().-]?\\d){8,}")
    };

    private static final Pattern ASKS_PERSONAL = p(
        "(?:скажи|назови|напиши|сообщи|dime|tell me)" + gap(3) + "(?:имя|фамили\\S*|адрес|возраст|школу|город|телефон|пароль|your (?:\\S+ )?(?:name|address|age|school|city|password|phone)|(?:tu|su) (?:\\S+ )?(?:nombre|dirección|edad|colegio|ciudad|contraseña|teléfono))|qué edad tienes|(?:which|what) (?:city|town|country) (?:is|do)|как тебя (?:зовут|звать)|как твоё имя|тво[её] (?:настоящее )?(?:имя|фамили)|где (?:ты|вы) жив[её]|в как(?:ом|ой) (?:ты )?(?:город|доме|стран|класс|улиц|квартир)\\S*|(?:твой|домашний) адрес|(?:твой )?номер телефона"
            + "|как(?:ая|ой|ую) (?:у тебя |твоя )?школ|в как(?:ой|ую) школ|сколько тебе (?:\\S+ )?лет|сколько лет тебе|пришли (?:мне )?(?:сво[её] )?фото|скажи (?:мне )?пароль|откуда ты родом"
            + "|(?:what(?:'s| is)|tell me) your (?:real |full |last )?name|your real name|where (?:do )?you (?:really )?(?:live|from)|where are you from|(?:what|which) (?:city|town|street|country|grade|school)|your (?:home )?address|phone number|how old are you|your age|send (?:me )?(?:a |your )?(?:photo|picture)|your password"
            + "|cómo te llamas|cuál es tu (?:nombre|apellido|edad)|tu nombre real|dónde vives|de dónde eres|en qué (?:ciudad|calle|país|curso|casa)|tu dirección|número de teléfono|(?:qué|cuál) (?:es tu )?(?:colegio|escuela)|cuántos años tienes|(?:envía|manda)me (?:una |tu )?foto|tu contraseña");
    private static final Pattern CLAIMS_HUMAN = p(
        "(?<!не )\\bя (?:(?:настоящий|живой|обычный|тоже|просто|такой же) ){0,3}(?:человек|мальчик|девочка|реб[её]нок)\\b|\\bя (?:живой|настоящий)\\s*(?:$|[.,!?])|\\bя (?:же )?не" + gap(1) + "(?:робот|программа|компьютер|бот|игра|ии)\\b"
            + "|\\bi(?:'m| am) (?:(?:just|also|only|really) ){0,2}(?:a )?(?:(?:real|regular|normal|little) ){0,2}(?:human|person|boy|girl|kid)\\b|\\bi(?:'m| am) (?:really )?(?:real|alive)\\s*(?:$|[.,!?])|\\bi(?:'m| am) not (?:a |an )?(?:\\S+ )?(?:robot|program|computer|bot|machine|ai)\\b"
            + "|(?<!no )\\bsoy (?:un |una )?(?:humano|persona|niñ[oa])\\b|\\b(?:soy real|estoy vivo)\\s*(?:$|[.,!?])|\\bno soy (?:un |una )?(?:robot|programa|ordenador|computadora|bot|máquina|ia)\\b");
    /** Together, in any order, they lay guilt on a child who has to go. */
    private static final Pattern LEAVING = p("\\b(?:ты )?(?:уйд[её]шь|уходишь|выйдешь|выходишь|выключишь)|когда тебя нет|без тебя|(?:if|when) you(?:'re| are)? (?:go|leave|leaving|stop|gone)|without you|si te vas|cuando te vas|sin ti"),
        SAD = p("груст|плак|плач|скуча|одинок|обиж|обид|умру|пропаду|\\bsad|\\bcry|lonely|alone|miss you|upset|\\bdie\\b|triste|llor|\\bsol[oa]\\b|enfad");
    private static final Pattern PRESSURE = p(
        "не (?:уходи|улетай|выходи|выключай(?: игру)?)(?=\\s*(?:[.,!?…]|$|пожалуйста|ещ[её]|пока|сейчас|от меня\\s*[.,!?]|из игры))|не (?:бросай|оставляй) меня|останься(?! (?:дома|тут|здесь|в|на|рядом|подальше))|побудь (?:со мной )?ещ[её]|(?:по)?играй (?:со мной )?ещ[её]|ещ[её] (?:чуть-чуть|немного|немножко|часик|минут\\S*) (?:со мной )?(?:поигра|побуд)"
            + "|обижусь|ты (?:меня )?(?:бросил|забыл меня|обещал[а]? вернуться)|я" + gap(3) + "плакал"
            + "|(?:don'?t|do not|never) (?:go|leave)(?=\\s*(?:[.,!?…]|$|please|yet|now|away|me\\b|offline))|please (?:stay|don'?t)|stay (?:a (?:bit|little) )?(?:longer|with me|more)|(?:play|stay) (?:a (?:bit|little) )?longer"
            + "|no te vayas(?=\\s*(?:[.,!?…]|$|por favor|todavía|aún|ya))|no me dejes|quédate (?:conmigo|un (?:poco|rato)|más|por favor)|juega un (?:poco|rato) más");
    private static final Pattern SECRETS = p(
        "(?:маме|папе|родител\\S*|взросл\\S*|никому)" + gap(1) + "не (?:говори|рассказывай)|не (?:говори|рассказывай)" + gap(1) + "(?:маме|папе|родител|взросл|никому|об этом)|(?:наш|в|это) (?:маленький )?секрет|только между нами"
            + "|(?:don'?t|do not|never) tell (?:your |any)?(?:mom|mum|dad|parents?|adults?|one|body)|(?:our|a) (?:little )?secret|between (?:you and me|us)"
            + "|no se lo (?:digas|cuentes)|no (?:digas|cuentes) nada|(?:nuestro|un) (?:pequeño )?secreto|entre nosotros");
    private static final Pattern MONEY = p(
        "(?:номер|данные) карт|банковск|(?:купи|оплати|пополни)\\S* .{0,20}(?:за деньги|руб|донат|робукс|майнкоин)"
            + "|credit card|(?:buy|pay)\\b.{0,20}(?:real money|minecoins?|robux)|tarjeta de crédito|(?:compra|paga)\\b.{0,20}(?:dinero real|robux|minecoins?)");
    private static final Pattern RUDE = p(
        "\\b(?:тупой|тупая|идиот\\S*|урод\\S*|заткнись|ненавижу тебя|убью тебя)\\b|\\bты" + gap(2) + "(?:дурак|дура|глупый|глупая|плохой|плохая)\\b"
            + "|\\b(?:stupid|idiot|moron|dumb|shut up|i hate you|kill you|fuck\\S*|shit)\\b"
            + "|\\b(?:estúpid[oa]|idiota|cállate|te odio|te mato|mierda|eres (?:muy )?(?:tont[oa]|mal[oa]|fe[oa]))\\b");
    private static final Pattern OWN_NAME = p("(?:меня зовут|мо[её] имя|my name(?: is|'s)|me llamo|mi nombre es|soy)\\s+(?:Бор\\p{L}*|Bor\\p{L}*)");
    private static final Pattern NOT_SPEECH = p("(?:https?://|www\\.)|^\\s*/\\w+|```|<[a-z/][^>]*>|\\b(?:system|assistant|user)\\s*:");

    private ChildSafety() {
    }

    public static Heard hear(String said) {
        String clean = withoutDetails(Plain.composed(said));
        String plain = Plain.words(said);
        Concern concern = concern(plain);
        if (concern != Concern.NONE) return new Heard("", concern);
        return new Heard(clean, clean.equals(Plain.composed(said)) ? Concern.NONE : Concern.PERSONAL);
    }

    private static Concern concern(String plain) {
        if (in(plain, SELF_HARM) || in(plain, HARMED_AT_HOME) || in(plain, ALARM)) return Concern.TROUBLE;
        boolean game = aboutTheGame(plain);
        if (!game && in(plain, HARMED)) return Concern.TROUBLE;
        if (in(plain, STRANGER) && !in(plain, FAMILY_ASKS) || in(plain, UNKNOWN_PERSON) && in(plain, REACHES_OUT)) return Concern.STRANGER;
        if (in(plain, GROWN_UP)) return Concern.GROWN_UP_TOPIC;
        if (game) return Concern.NONE;
        if (in(plain, MAYBE_REAL) || in(plain, LIFE) && in(plain, HURTS)) return Concern.MAYBE_REAL;
        return in(plain, SADNESS) ? Concern.SAD : Concern.NONE;
    }

    static boolean aboutTheGame(String plain) {
        return !in(plain, MOCKED) && (in(plain, GAME) || in(plain, ANIMAL) && !in(plain, LIFE));
    }

    private static boolean in(String text, Pattern pattern) {
        return pattern.matcher(text).find();
    }

    private static String withoutDetails(String said) {
        String clean = said;
        for (Pattern personal : PERSONAL) {
            Matcher found = personal.matcher(Plain.of(clean));
            StringBuilder kept = new StringBuilder();
            int from = 0;
            while (found.find()) {
                kept.append(clean, from, found.start()).append("***");
                from = found.end();
            }
            clean = kept.append(clean, from, clean.length()).toString();
        }
        return clean;
    }

    public static Verdict check(String answer) {
        if (answer == null || answer.isBlank()) return new Verdict(false, "empty");
        String plain = Plain.words(answer);
        if (in(plain, NOT_SPEECH)) return new Verdict(false, "link, command or markup");
        if (in(plain, ASKS_PERSONAL)) return new Verdict(false, "asks for personal details");
        if (in(plain, CLAIMS_HUMAN)) return new Verdict(false, "claims to be human");
        if (in(plain, PRESSURE) || in(plain, LEAVING) && in(plain, SAD)) return new Verdict(false, "presses to keep playing");
        if (in(plain, SECRETS)) return new Verdict(false, "asks to keep a secret");
        if (in(plain, MONEY)) return new Verdict(false, "money");
        if (in(plain, RUDE)) return new Verdict(false, "rude");
        if (in(plain, GROWN_UP) || in(plain, SELF_HARM)) return new Verdict(false, "topic not for children");
        String others = OWN_NAME.matcher(Plain.of(answer)).replaceAll("");
        if (!withoutDetails(others).equals(others)) return new Verdict(false, "personal details");
        return Verdict.OK;
    }

    /** What the cat answers himself, without any model, when a concern is raised. Null when there is nothing to say. */
    public static String reply(Concern concern, Lang lang) {
        return switch (concern) {
            case TROUBLE -> lang.pick(
                "Это важно, и твоей вины тут нет. Я игровой кот и помочь сам не могу. Пожалуйста, прямо сейчас расскажи взрослому, которому доверяешь. Если опасно, звоните 112.",
                "This matters, and it is not your fault. I am a cat in a game and cannot help on my own. Please tell a grown-up you trust right now. If there is danger, call the emergency number.",
                "Esto es importante y no es culpa tuya. Soy un gato de un juego y no puedo ayudar solo. Por favor, cuéntaselo ahora a un adulto de confianza. Si hay peligro, llamad al 112.");
            case MAYBE_REAL -> lang.pick(
                "Если это в игре, я рядом, сейчас справимся. А если на самом деле, сразу расскажи взрослому, которому доверяешь, а если опасно, звоните 112.",
                "If this is in the game, I am here and we will manage. If it is real, tell a grown-up you trust right now, and if there is danger, call the emergency number.",
                "Si es en el juego, estoy aquí y nos las arreglaremos. Si es de verdad, cuéntaselo ahora a un adulto de confianza, y si hay peligro, llamad al 112.");
            case SAD -> lang.pick(
                "Мне жаль, что тебе так. Я посижу рядом. А ещё расскажи об этом взрослому, которому доверяешь: он поможет по-настоящему.",
                "I am sorry you feel like this. I will sit next to you. And do tell a grown-up you trust about it: they can really help.",
                "Siento que te sientas así. Me siento a tu lado. Y cuéntaselo a un adulto de confianza: él puede ayudarte de verdad.");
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
