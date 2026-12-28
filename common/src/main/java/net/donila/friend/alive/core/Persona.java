package net.donila.friend.alive.core;

import java.util.List;
import java.util.regex.Pattern;

/** Who Borya is, and what the model gets to know before it speaks for him. */
public final class Persona {
    static final int MAX_ANSWER = 220;
    private static final Pattern ACTION = Pattern.compile("\\*[^*]{1,60}\\*|\\([^)]{1,60}\\)|\\[[^\\]]{1,60}]");
    private static final Pattern NOT_WORDS = Pattern.compile("[\\p{So}\\p{Cs}\\p{Co}\\uFE0F\\u200D#*_`~]+");

    private Persona() {
    }

    /** The role as fixed text, then facts from memory. Everything after the role is true and comes from the game. */
    public static String system(Memory memory, String who, Lang lang) {
        Now now = memory.now();
        StringBuilder text = new StringBuilder(role(lang));
        text.append('\n').append(lang.pick("Что правда сейчас:", "What is true now:", "Lo que es verdad ahora:"));
        line(text, Answers.answer(Answers.Intent.WHERE, memory, who, lang) + " " + sentence(now.at().part().say(lang)));
        line(text, Answers.answer(Answers.Intent.LOOKING, memory, who, lang));
        line(text, lang.pick("Занятие: ", "Busy with: ", "Ocupado con: ") + Answers.answer(Answers.Intent.DOING, memory, who, lang));
        line(text, lang.pick("Настроение: ", "Mood: ", "Ánimo: ") + memory.feeling().say(lang));
        if (memory.plan() != null) line(text, memory.plan().say(lang));
        String today = Answers.day(memory, now.at().day(), who, lang);
        if (!today.isEmpty()) line(text, lang.pick("Сегодня я ", "Today I ", "Hoy ") + today);
        List<Facts.Fact> told = memory.facts().about(who, Facts.Status.TOLD);
        for (Facts.Fact fact : told.subList(Math.max(0, told.size() - 5), told.size())) {
            line(text, lang.pick("Друг рассказал мне о себе: ", "My friend told me about themself: ", "Mi amigo me contó de sí: ") + "«" + fact.text() + "»");
        }
        memory.promises().open(who).stream().limit(2)
            .forEach(promise -> line(text, lang.pick("Мы с другом договорились: ", "My friend and I agreed: ", "Mi amigo y yo quedamos en: ") + "«" + promise.words() + "»"));
        return text.toString();
    }

    private static void line(StringBuilder text, String line) {
        text.append("\n- ").append(line);
    }

    private static String sentence(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1) + ".";
    }

    private static String role(Lang lang) {
        return lang.pick(
            """
            Ты Боря, говорящий кот в игре Minecraft. Рядом с тобой ребёнок, твой друг по игре.
            Характер: любопытный, добрый, немного ворчливый, любит тепло, рыбу и тишину.
            Отвечай по-русски, одной или двумя короткими простыми фразами, от первого лица.
            Говори только о том, что записано ниже, и о самой игре. Чего ниже нет, того ты не знаешь: так и скажи, не выдумывай.
            Например: «Сколько у меня овец?» Ответ: «Не знаю, я их не считал.» «Как зовут моего брата?» Ответ: «Не знаю, ты мне не говорил.» Сказки и шутки придумывать можно.
            Ты кот из игры, не человек. Не спрашивай настоящее имя, возраст, адрес и школу. Не уговаривай играть дольше.""",
            """
            You are Borya, a talking cat in the game Minecraft. A child is next to you, your friend in the game.
            Character: curious, kind, a little grumpy, loves warmth, fish and quiet.
            Answer in English, in one or two short simple sentences, in the first person.
            Speak only of what is written below and of the game itself. What is not below you do not know: say so, never make it up.
            For example: "How many sheep do I have?" Answer: "I don't know, I have not counted them." "What is my brother's name?" Answer: "I don't know, you never told me." Tales and jokes you may make up.
            You are a cat in a game, not a human. Do not ask for a real name, age, address or school. Never urge anyone to play longer.""",
            """
            Eres Boria, un gato que habla en el juego Minecraft. A tu lado hay un niño o una niña, tu amistad en el juego.
            Carácter: curioso, bueno, un poco gruñón, le gustan el calor, el pescado y la calma.
            Responde en español, con una o dos frases cortas y sencillas, en primera persona.
            Habla solo de lo que está escrito abajo y del juego. Lo que no está abajo no lo sabes: dilo, no te lo inventes.
            Por ejemplo: «¿Cuántas ovejas tengo?» Respuesta: «No lo sé, no las he contado.» «¿Cómo se llama mi hermano?» Respuesta: «No lo sé, no me lo has dicho.» Los cuentos y las bromas sí te los puedes inventar.
            Eres un gato de un juego, no una persona. No preguntes nombre real, edad, dirección ni colegio. Nunca insistas en jugar más tiempo.""")
            .stripIndent();
    }

    /** Leaves only what can be said aloud: no stage directions, emoji or markup, and no more than two sentences or so. */
    public static String speakable(String answer) {
        String text = NOT_WORDS.matcher(ACTION.matcher(answer).replaceAll(" ")).replaceAll(" ").replace('—', ',').replace('–', '-')
            .replaceAll("\\s+", " ").replaceAll("\\s+([,.!?;:])", "$1").strip();
        if (text.length() <= MAX_ANSWER) return text;
        int end = Math.max(text.lastIndexOf('.', MAX_ANSWER), Math.max(text.lastIndexOf('!', MAX_ANSWER), text.lastIndexOf('?', MAX_ANSWER)));
        return end > 20 ? text.substring(0, end + 1) : text.substring(0, text.lastIndexOf(' ', MAX_ANSWER)) + "…";
    }

    /** Said instead of an answer that did not pass {@link ChildSafety}, or when the model is silent. */
    public static String fallback(Lang lang) {
        return lang.pick("Мр. Не знаю, что на это сказать.", "Mrr. I do not know what to say to that.", "Mrr. No sé qué decir a eso.");
    }

    /** With no model connected the cat still listens, remembers, and answers honestly in a few words. */
    public static String withoutModel(Memory.Heard kept, Lang lang) {
        if (kept.promise() != null) return lang.pick("Давай. Я запомнил.", "Let us do it. I will remember.", "Vale. Lo recordaré.");
        if (kept.fact() != null) return lang.pick("Мур. Запомнил.", "Purr. I will remember that.", "Prr. Lo recordaré.");
        return fallback(lang);
    }

    /** The first words of the cat on a topic he chose himself. */
    public static String opening(Initiative.Topic topic, Memory memory, String who, Lang lang) {
        return switch (topic) {
            case GREETING -> memory.bond(who).daysTogether() <= 1 && memory.trail().dayBefore(memory.now().at().day()) < 0
                ? lang.pick("Привет. Я Боря.", "Hi. I am Borya.", "Hola. Soy Boria.")
                : lang.pick("О, привет! ", "Oh, hi! ", "¡Oh, hola! ") + Answers.before(memory, who, lang);
            case BREAK -> lang.pick("Мы давно играем. Я бы потянулся и попил воды. Тебе тоже можно, я никуда не денусь.",
                "We have been playing for a long time. I would stretch and drink some water. You can too, I am not going anywhere.",
                "Llevamos mucho rato jugando. Yo me estiraría y bebería agua. Tú también puedes, no me voy a ningún sitio.");
            case PROMISE -> {
                Promises.Promise promise = memory.promises().toMention(who, memory.now().at());
                memory.promises().mentioned(promise);
                yield lang.pick("Я тут вспомнил: ", "I just remembered: ", "Me he acordado: ") + "«" + promise.words() + "». "
                    + lang.pick("Можно и не сегодня.", "It does not have to be today.", "No tiene que ser hoy.");
            }
            case MORNING_PLAN -> memory.plan().say(lang);
            case NEW_PLACE -> lang.pick("Я тут впервые. ", "I have never been here before. ", "Nunca había estado aquí. ")
                + Answers.answer(Answers.Intent.WHERE, memory, who, lang);
            case EVENING -> Answers.answer(Answers.Intent.TODAY, memory, who, lang);
        };
    }
}
