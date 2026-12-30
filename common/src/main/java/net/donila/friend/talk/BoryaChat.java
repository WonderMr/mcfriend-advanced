package net.donila.friend.talk;

import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Address;
import net.donila.friend.alive.core.Answers;
import net.donila.friend.alive.core.ChildSafety;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.Memory;
import net.donila.friend.alive.core.Mood;
import net.donila.friend.alive.core.Persona;
import net.donila.friend.alive.core.SecondLook;
import net.donila.friend.alive.core.Temper;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.entity.CompanionAi;
import net.donila.friend.helper.HelperLink;
import net.donila.friend.mind.Llm;
import net.donila.friend.mind.Settings;
import net.donila.friend.platform.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class BoryaChat {
    private static final Set<BoryaEntity> PENDING = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private BoryaChat() {
    }

    public static void onMessage(ServerPlayer from, String message) {
        if (from.isSpectator()) return;
        MinecraftServer server = from.serverLevel().getServer();
        if (server.isSameThread()) request(server, from, message);
        else server.execute(() -> request(server, from, message));
    }

    private static String question(BoryaEntity borya, String message) {
        return Address.question(message, borya.hasCustomName() ? borya.getName().getString() : null);
    }

    /** What the player said into the microphone: it is always meant for the cat, so no name is needed. */
    public static void onSpeech(ServerPlayer from, String said) {
        BoryaEntity borya = listener(from);
        if (borya != null && !said.isBlank()) {
            String addressed = question(borya, said);
            hear(from.serverLevel().getServer(), from, borya, addressed == null ? said : addressed);
        }
    }

    private static void request(MinecraftServer server, ServerPlayer from, String message) {
        BoryaEntity borya = listener(from);
        String question = borya == null ? null : question(borya, message);
        if (question != null) hear(server, from, borya, question);
    }

    private static BoryaEntity listener(ServerPlayer from) {
        double range = range();
        return from.serverLevel().getEntities(ModEntities.BORYA, candidate -> canAnswer(from, candidate, range * range))
            .stream().min(Comparator.comparingDouble(from::distanceToSqr)).orElse(null);
    }

    private static double range() {
        return Math.max(0.0, Math.min(24.0, Settings.get().hearingRange));
    }

    /** Safety first, then what the cat knows himself, and only then the model. */
    private static void hear(MinecraftServer server, ServerPlayer from, BoryaEntity borya, String said) {
        Memory memory = borya.alive().memory();
        if (memory == null || memory.now() == null || server.getPlayerList().getPlayer(from.getUUID()) != from) return;
        String who = from.getStringUUID();
        Lang lang = Lang.detect(said, Lang.of(PlayerLanguage.code(from)));

        ChildSafety.Heard heard = ChildSafety.hear(said);
        String fixed = ChildSafety.reply(heard.concern(), lang);
        if (fixed != null) {
            tell(borya, from, fixed);
            return;
        }
        Answers.Intent intent = Answers.Intent.of(heard.clean());
        boolean model = CompanionAi.enabled(server) && (!Settings.get().throughHelper() || HelperLink.here().health().brain());
        // A game asks the helper how it is every now and then. A server without a screen asks here, for the next phrase.
        if (!model && Settings.get().throughHelper()) HelperLink.here().refresh();
        if (intent != null && !(model && intent.notAlone(heard.clean()))) {
            answer(borya, from, intent, lang);
            return;
        }
        if (!model) {
            say(borya, from, Persona.withoutModel(memory.hear(who, heard.clean()), memory.temper(), lang));
            return;
        }
        askModel(server, from, borya, heard.clean(), intent, lang);
    }

    /** @param intent what the cat answers from memory after the second look, or null when the model answers */
    private static void askModel(MinecraftServer server, ServerPlayer from, BoryaEntity borya, String question, Answers.Intent intent, Lang lang) {
        Memory memory = borya.alive().memory();
        String who = from.getStringUUID();
        // While he is thinking about one phrase he does not answer another, but he does listen whether it tells of trouble.
        boolean thinking = !PENDING.add(borya);
        int forgets = memory.forgets();
        Llm.Settings provider = Settings.get().forRequest();
        CompletableFuture<Boolean> trouble = !SecondLook.needed(question) ? CompletableFuture.completedFuture(false)
            : unlessBusy(() -> Llm.check(provider, SecondLook.PROMPT, SecondLook.question(question)))
                .handle((verdict, failure) -> SecondLook.sawTrouble(verdict));
        CompletableFuture<String> response = thinking || intent != null ? CompletableFuture.completedFuture(null)
            : unlessBusy(() -> Llm.ask(provider, Persona.system(memory, who, lang), question));

        CompletableFuture.allOf(trouble, response).whenComplete((both, failure) ->
            server.execute(() -> {
                if (!thinking) PENDING.remove(borya);
                boolean real = trouble.join();
                // Real trouble is not for the cat to keep, and neither is what was said before "forget me".
                if (!real && memory.forgets() == forgets) memory.hear(who, question);
                if (real && server.getPlayerList().getPlayer(from.getUUID()) == from && !borya.isRemoved()) {
                    tell(borya, from, ChildSafety.reply(ChildSafety.Concern.MAYBE_REAL, lang));
                    return;
                }
                double range = range();
                if (real || !CompanionAi.enabled(server) || !provider.equals(Settings.get().forRequest())
                        || server.getPlayerList().getPlayer(from.getUUID()) != from || !canAnswer(from, borya, range * range)) return;
                if (intent != null) {
                    answer(borya, from, intent, lang);
                    return;
                }
                if (thinking) return;
                if (failure != null) McFriend.LOGGER.warn("Боря: модель не ответила на обращение в чате");
                say(borya, from, checked(failure == null ? response.join() : null, memory.temper(), lang));
            }));
    }

    private static void answer(BoryaEntity borya, ServerPlayer to, Answers.Intent intent, Lang lang) {
        Memory memory = borya.alive().memory();
        memory.initiative().answered();
        String words = Answers.answer(intent, memory, to.getStringUUID(), lang);
        // "I erased it" must be true for the file too, not only from the next saving of the world.
        boolean forgot = intent == Answers.Intent.FORGET_ALL || intent == Answers.Intent.FORGET_LAST;
        if (forgot) borya.alive().save();
        boolean onlyForThem = intent == Answers.Intent.ABOUT_ME && borya.sharedCompanion();
        if (onlyForThem || forgot && borya.angrySilent(BoryaChat.class)) tell(borya, to, words);
        else say(borya, to, words);
    }

    private static CompletableFuture<String> unlessBusy(Supplier<CompletableFuture<String>> request) {
        try {
            return request.get();
        } catch (RejectedExecutionException full) {
            return CompletableFuture.failedFuture(full);
        }
    }

    private static String checked(String answer, Temper temper, Lang lang) {
        String text = answer == null ? "" : Persona.speakable(answer);
        if (text.isBlank()) return Persona.fallback(temper, lang);
        ChildSafety.Verdict verdict = ChildSafety.check(text);
        if (verdict.ok()) return text;
        McFriend.LOGGER.info("Боря: ответ модели не прошёл детский фильтр ({})", verdict.why());
        return Persona.fallback(temper, lang);
    }

    private static void say(BoryaEntity borya, ServerPlayer to, String text) {
        borya.bubble().say2(text, borya.alive().memory().feeling().modWord, BoryaChat.class);
        Platform.get().sendToPlayer(to, new ChatReply(borya.getName().getString(), text));
    }

    /** What must reach this player and nobody else, even when the cat is offended and would keep silent. */
    private static void tell(BoryaEntity borya, ServerPlayer to, String text) {
        borya.bubble().fallSilent();
        Platform.get().sendToPlayer(to, new CarrySpeech(text, Mood.Feeling.CALM.modWord));
        Platform.get().sendToPlayer(to, new ChatReply(borya.getName().getString(), text));
    }

    private static boolean canAnswer(ServerPlayer from, BoryaEntity borya, double maxDistance) {
        return from.isAlive() && !from.isSpectator() && borya.allowsControl(from) && borya.isAlive() && !borya.isSleeping() && !borya.inFaint()
            && borya.level() == from.level() && borya.distanceToSqr(from) <= maxDistance;
    }
}
