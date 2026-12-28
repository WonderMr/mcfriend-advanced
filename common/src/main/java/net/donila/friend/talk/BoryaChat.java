package net.donila.friend.talk;

import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Answers;
import net.donila.friend.alive.core.ChildSafety;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.Memory;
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
    private static final Pattern ADDRESS = Pattern.compile(
        "^(?:@?(?:Боря|Borya)\\s*[,!:—-]\\s*|@(?:Боря|Borya)\\s+)(\\S.*)$",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS
    );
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
        var standard = ADDRESS.matcher(message.strip());
        if (standard.matches()) return standard.group(1);
        if (!borya.hasCustomName()) return null;
        String name = Pattern.quote(borya.getName().getString());
        var custom = Pattern.compile("^(?:@?" + name + "\\s*[,!:—-]\\s*|@" + name + "\\s+)(\\S.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS).matcher(message.strip());
        return custom.matches() ? custom.group(1) : null;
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
        if (server.getPlayerList().getPlayer(from.getUUID()) != from) return;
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
        if (memory == null || memory.now() == null) return;
        String who = from.getStringUUID();
        Lang lang = Lang.detect(said, Lang.of(PlayerLanguage.code(from)));

        ChildSafety.Heard heard = ChildSafety.hear(said);
        String fixed = ChildSafety.reply(heard.concern(), lang);
        if (fixed != null) {
            say(borya, from, fixed);
            return;
        }
        Answers.Intent intent = Answers.Intent.of(heard.clean());
        if (intent != null) {
            memory.initiative().answered();
            say(borya, from, Answers.answer(intent, memory, who, lang));
            return;
        }
        if (!CompanionAi.enabled(server) || Settings.get().throughHelper() && !HelperLink.here().health().brain()) {
            say(borya, from, Persona.withoutModel(memory.hear(who, heard.clean()), memory.temper(), lang));
            return;
        }
        askModel(server, from, borya, heard.clean(), lang);
    }

    private static void askModel(MinecraftServer server, ServerPlayer from, BoryaEntity borya, String question, Lang lang) {
        Memory memory = borya.alive().memory();
        String who = from.getStringUUID();
        if (!PENDING.add(borya)) {
            memory.hear(who, question);
            return;
        }
        Llm.Settings provider = Settings.get().forRequest();
        CompletableFuture<Boolean> trouble = !SecondLook.needed(question) ? CompletableFuture.completedFuture(false)
            : unlessBusy(() -> Llm.check(provider, SecondLook.PROMPT, SecondLook.question(question)))
                .handle((verdict, failure) -> SecondLook.sawTrouble(verdict));
        CompletableFuture<String> response = unlessBusy(() -> Llm.ask(provider, Persona.system(memory, who, lang), question));

        CompletableFuture.allOf(trouble, response).whenComplete((both, failure) ->
            server.execute(() -> {
                PENDING.remove(borya);
                boolean real = trouble.join();
                // Real trouble is not for the cat to keep.
                if (!real) memory.hear(who, question);
                if (real && server.getPlayerList().getPlayer(from.getUUID()) == from && !borya.isRemoved()) {
                    say(borya, from, ChildSafety.reply(ChildSafety.Concern.MAYBE_REAL, lang));
                    return;
                }
                double range = range();
                if (real || !CompanionAi.enabled(server) || !provider.equals(Settings.get().forRequest())
                        || server.getPlayerList().getPlayer(from.getUUID()) != from || !canAnswer(from, borya, range * range)) return;
                if (failure != null) McFriend.LOGGER.warn("Боря: модель не ответила на обращение в чате");
                say(borya, from, checked(failure == null ? response.join() : null, memory.temper(), lang));
            }));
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

    private static boolean canAnswer(ServerPlayer from, BoryaEntity borya, double maxDistance) {
        return from.isAlive() && !from.isSpectator() && borya.allowsControl(from) && borya.isAlive() && !borya.isSleeping() && !borya.inFaint()
            && borya.level() == from.level() && borya.distanceToSqr(from) <= maxDistance;
    }
}
