package net.donila.friend.alive.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Words of the cat in three languages, and the bridge from the names the mod uses inside.
 * Everything unknown stays unknown: the cat does not name a place or a deed it has no word for.
 */
public final class Vocabulary {
    private record Words(String ru, String en, String es) {
        String in(Lang lang) {
            return lang.pick(ru, en, es);
        }
    }

    private static final Map<String, Words> PLACES = new HashMap<>();
    private static final Map<String, String> PLACE_BY_MOD_WORD = new HashMap<>();
    /** What the cat is busy with right now: "я ...". */
    private static final Map<String, Words> DOING = new HashMap<>();
    /** What the cat did: "я ...". */
    private static final Map<String, Words> DID = new HashMap<>();
    /** What the cat is going to do: "хочу ...". */
    private static final Map<String, Words> WILL = new HashMap<>();
    private static final Map<String, String> DOING_BY_MOD_NAME = new HashMap<>();
    private static final Map<String, Words> SIDES = new HashMap<>();
    private static final Map<String, Words> WEATHER = new HashMap<>();

    private Vocabulary() {
    }

    public static String place(String key, Lang lang) {
        Words words = PLACES.get(key);
        return words == null ? key : words.in(lang);
    }

    /** Key for a word of {@code diary.Where}, or null. */
    public static String placeKey(String modWord) {
        return PLACE_BY_MOD_WORD.get(modWord);
    }

    /** Key for a {@code Task.name()}, or null when the cat has no words for that deed. */
    public static String doingKey(String modName) {
        return modName == null ? null : DOING_BY_MOD_NAME.get(modName);
    }

    public static String doing(String key, Lang lang) {
        return DOING.getOrDefault(key, DOING.get("idle")).in(lang);
    }

    public static String did(String key, Lang lang) {
        Words words = DID.get(key);
        return words == null ? null : words.in(lang);
    }

    public static String will(String key, Lang lang) {
        Words words = WILL.get(key);
        return words == null ? null : words.in(lang);
    }

    public static boolean plannable(String key) {
        return WILL.containsKey(key);
    }

    public static String side(String key, Lang lang) {
        return SIDES.get(key).in(lang);
    }

    /** Weather words, or an empty string for a clear sky. */
    public static String weather(String key, Lang lang) {
        Words words = WEATHER.get(key);
        return words == null ? "" : words.in(lang);
    }

    static java.util.Set<String> deeds() {
        return java.util.Set.copyOf(DOING.keySet());
    }

    private static void place(String key, String modWord, String en, String es) {
        PLACES.put(key, new Words(modWord, en, es));
        PLACE_BY_MOD_WORD.put(modWord, key);
    }

    private static void deed(String key, Words doing, Words did, Words will, String... modNames) {
        DOING.put(key, doing);
        if (did != null) DID.put(key, did);
        if (will != null) WILL.put(key, will);
        for (String name : modNames) DOING_BY_MOD_NAME.put(name, key);
    }

    private static Words w(String ru, String en, String es) {
        return new Words(ru, en, es);
    }

    static {
        place("mineshaft", "в заброшенной шахте", "in an abandoned mineshaft", "en una mina abandonada");
        place("roof", "под крышей", "under a roof", "bajo techo");
        place("underground", "под землёй", "underground", "bajo tierra");
        place("cave", "в пещере", "in a cave", "en una cueva");
        place("pit", "в яме", "in a pit", "en un hoyo");
        place("gorge", "в ущелье", "in a gorge", "en un barranco");
        place("in_puddle", "в луже", "in a puddle", "en un charco");
        place("in_pond", "в пруду", "in a pond", "en un estanque");
        place("in_river", "в реке", "in a river", "en un río");
        place("in_lake", "в озере", "in a lake", "en un lago");
        place("in_sea", "в море", "in the sea", "en el mar");
        place("underwater", "под водой", "under water", "bajo el agua");
        place("village", "в деревне", "in a village", "en una aldea");
        place("puddle", "у лужи", "by a puddle", "junto a un charco");
        place("pond", "у пруда", "by a pond", "junto a un estanque");
        place("river", "у реки", "by a river", "junto a un río");
        place("lake", "у озера", "by a lake", "junto a un lago");
        place("sea", "у моря", "by the sea", "junto al mar");
        place("shore", "на берегу", "on the shore", "en la orilla");
        place("swamp", "на болоте", "in a swamp", "en un pantano");
        place("mushrooms", "на грибном острове", "on a mushroom island", "en una isla de setas");
        place("desert", "в пустыне", "in a desert", "en un desierto");
        place("badlands", "в пустоши", "in the badlands", "en las tierras baldías");
        place("jungle", "в джунглях", "in a jungle", "en la jungla");
        place("savanna", "в саванне", "in a savanna", "en la sabana");
        place("cherry", "в вишнёвой роще", "in a cherry grove", "en un bosque de cerezos");
        place("meadow", "на лугу", "in a meadow", "en un prado");
        place("mountains", "в горах", "in the mountains", "en las montañas");
        place("taiga", "в тайге", "in the taiga", "en la taiga");
        place("forest", "в лесу", "in a forest", "en un bosque");
        place("hills", "на холмах", "on the hills", "en las colinas");
        place("snow", "на снежной равнине", "on a snowy plain", "en una llanura nevada");
        place("field", "в поле", "in a field", "en un campo");

        deed("idle", w("просто сижу и смотрю по сторонам", "just sitting and looking around", "solo estoy sentado mirando alrededor"),
            null, null, "nothing to do");
        deed("follow", w("иду рядом с тобой", "walking next to you", "voy a tu lado"),
            w("гулял с тобой", "walked around with you", "paseé contigo"),
            w("погулять с тобой", "to walk around with you", "pasear contigo"),
            "ходить за мной", "за мной");
        deed("home", w("отдыхаю дома", "resting at home", "descanso en casa"),
            w("отдыхал дома", "rested at home", "descansé en casa"),
            w("полежать дома", "to laze around at home", "holgazanear en casa"), "дома");
        deed("sleep", w("сплю", "sleeping", "duermo"),
            w("спал", "slept", "dormí"),
            w("выспаться", "to get a good sleep", "dormir bien"), "спать", "после сна в шахте");
        deed("eat", w("ем", "eating", "estoy comiendo"),
            w("ел", "ate", "comí"),
            w("вкусно поесть", "to eat something tasty", "comer algo rico"), "Поесть", "тушится", "просит кусочек");
        deed("fish", w("занят рыбой", "busy with a fish", "estoy con un pez"),
            w("возился с рыбой", "was busy with fish", "estuve con peces"),
            w("поймать рыбу", "to catch a fish", "atrapar un pez"), "рыба");
        deed("berries", w("рву ягоды", "picking berries", "recojo bayas"),
            w("рвал ягоды", "picked berries", "recogí bayas"),
            w("набрать ягод", "to pick berries", "recoger bayas"), "рвёт ягоды");
        deed("mine", w("копаю", "digging", "estoy cavando"),
            w("копал", "was digging", "estuve cavando"),
            w("покопать в шахте", "to dig in the mine", "cavar en la mina"),
            "добывает руду", "в своей шахте", "учится копать", "подготовка к шахте");
        deed("go_home", w("иду домой", "walking home", "voy a casa"),
            w("шёл домой", "walked home", "volví a casa"), null, "домой пешком", "ведёт домой");
        deed("build", w("строю", "building", "estoy construyendo"),
            w("строил", "was building", "estuve construyendo"),
            w("подправить дом", "to fix up the house", "arreglar la casa"), "достраивает", "чинит дом", "разобрать стройку");
        deed("grove", w("занимаюсь деревьями", "looking after trees", "cuido los árboles"),
            w("сажал деревья", "planted trees", "planté árboles"),
            w("посадить дерево", "to plant a tree", "plantar un árbol"),
            "собирает саженцы", "сажает рощу", "кладёт саженцы в сундук", "берёт саженцы из сундука");
        deed("flower", w("занят цветком", "busy with a flower", "estoy con una flor"),
            w("искал цветы", "looked for flowers", "busqué flores"),
            w("найти красивый цветок", "to find a pretty flower", "encontrar una flor bonita"), "цветок");
        deed("crystals", w("играю с кристаллами", "playing with crystals", "juego con cristales"),
            w("играл с кристаллами", "played with crystals", "jugué con cristales"), null, "играет с кристаллами");
        deed("shelter", w("прячусь от непогоды", "hiding from bad weather", "me escondo del mal tiempo"),
            w("прятался от непогоды", "hid from bad weather", "me escondí del mal tiempo"), null, "укрыться");
        deed("fight", w("дерусь", "fighting", "estoy peleando"),
            w("дрался", "fought", "peleé"), null, "дерётся", "враг атакует");
        deed("scared", w("прячусь, мне страшно", "hiding, I am scared", "me escondo, tengo miedo"),
            w("прятался, было страшно", "hid because I was scared", "me escondí de miedo"), null,
            "страх", "грохот", "укрыться после странной встречи");
        deed("garden", w("помогаю по хозяйству", "helping around the farm", "ayudo en la granja"),
            w("помогал по хозяйству", "helped around the farm", "ayudé en la granja"),
            w("помочь на грядках", "to help in the garden", "ayudar en el huerto"),
            "Помощь по хозяйству", "помогает на грядках", "помогает разводить зверей");
        deed("campfire", w("греюсь у костра", "warming up by the campfire", "me caliento junto a la hoguera"),
            w("грелся у костра", "warmed up by the campfire", "me calenté junto a la hoguera"),
            w("посидеть у костра", "to sit by the campfire", "sentarme junto a la hoguera"), "Отдых у костра");
        deed("cook", w("готовлю", "cooking", "estoy cocinando"),
            w("готовил", "cooked", "cociné"), null, "готовит рагу");
        deed("craft", w("мастерю", "crafting", "estoy fabricando"),
            w("мастерил", "crafted things", "fabriqué cosas"),
            w("что-нибудь смастерить", "to craft something", "fabricar algo"),
            "делает кирку", "делает топор", "делает себе вещи", "Изготавливает заказ");
        deed("store", w("раскладываю вещи", "sorting things away", "ordeno las cosas"),
            w("раскладывал вещи по сундукам", "sorted things into chests", "ordené cosas en los cofres"), null,
            "кладёт руду в сундук", "кладёт лишнее в сундук", "идёт на склад", "идёт разгрузиться", "берёт блоки из сундука");
        deed("look", w("что-то разглядываю", "studying something", "estoy mirando algo"),
            w("разглядывал всё вокруг", "looked at everything around", "miré todo alrededor"),
            w("посмотреть новые места", "to see new places", "ver sitios nuevos"), "разглядывает");
        deed("listen", w("прислушиваюсь", "listening", "estoy escuchando"), null, null, "прислушивается");
        deed("share", w("делюсь с тобой", "sharing with you", "comparto contigo"),
            w("приносил тебе вещи", "brought you things", "te traje cosas"),
            w("принести тебе подарок", "to bring you a present", "traerte un regalo"),
            "Поделиться припасами", "Подарки с прогулок", "отдаёт твою руду", "отдаёт свою руду", "отдаёт обратно");
        deed("water", w("сижу у воды и смотрю на рыбу", "sitting by the water, watching for fish", "estoy junto al agua mirando si hay peces"),
            w("сидел у воды", "sat by the water", "estuve sentado junto al agua"),
            w("посидеть у воды", "to sit by the water", "sentarme junto al agua"));
        deed("flowers", w("нюхаю цветы", "sniffing flowers", "huelo las flores"),
            w("нюхал цветы", "sniffed flowers", "olí flores"),
            w("понюхать цветы", "to sniff some flowers", "oler flores"));
        deed("sun", w("греюсь на солнышке", "basking in the sun", "tomo el sol"),
            w("грелся на солнышке", "basked in the sun", "tomé el sol"),
            w("погреться на солнышке", "to bask in the sun", "tomar el sol"));
        deed("fire", w("греюсь у огня", "warming up by the fire", "me caliento junto al fuego"),
            w("грелся у огня", "warmed up by the fire", "me calenté junto al fuego"),
            w("погреться у огня", "to warm up by the fire", "calentarme junto al fuego"));
        deed("critters", w("наблюдаю за зверями", "watching the animals", "observo a los animales"),
            w("наблюдал за зверями", "watched the animals", "observé a los animales"),
            w("понаблюдать за зверями", "to watch the animals", "observar a los animales"));
        deed("stars", w("смотрю на звёзды", "looking at the stars", "miro las estrellas"),
            w("смотрел на звёзды", "looked at the stars", "miré las estrellas"),
            w("посмотреть на звёзды", "to look at the stars", "mirar las estrellas"));
        deed("errand", w("иду по своим кошачьим делам", "off on some cat business", "voy a mis asuntos de gato"), null, null);
        deed("faint", w("мне плохо", "not feeling well", "me siento mal"),
            w("падал без сил", "collapsed without strength", "me caí sin fuerzas"), null, "обморок", "без сознания");

        SIDES.put("north", w("с севера", "from the north", "del norte"));
        SIDES.put("north_east", w("с северо-востока", "from the north-east", "del noreste"));
        SIDES.put("east", w("с востока", "from the east", "del este"));
        SIDES.put("south_east", w("с юго-востока", "from the south-east", "del sureste"));
        SIDES.put("south", w("с юга", "from the south", "del sur"));
        SIDES.put("south_west", w("с юго-запада", "from the south-west", "del suroeste"));
        SIDES.put("west", w("с запада", "from the west", "del oeste"));
        SIDES.put("north_west", w("с северо-запада", "from the north-west", "del noroeste"));

        WEATHER.put("rain", w("идёт дождь", "it is raining", "está lloviendo"));
        WEATHER.put("storm", w("гроза", "there is a thunderstorm", "hay tormenta"));
        WEATHER.put("snow", w("идёт снег", "it is snowing", "está nevando"));
    }
}
