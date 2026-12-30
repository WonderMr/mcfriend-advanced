package net.donila.friend.client;

import java.util.concurrent.CompletableFuture;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.helper.HelperLink;
import net.donila.friend.helper.SpokenWords;
import net.donila.friend.platform.ClientOnly;
import net.donila.friend.platform.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Talking to the cat: hold the key, say it, let go. The microphone is open only while the key is down.
 *
 * <p>Also keeps the helper awake while the game runs, starts it with the game and again if it is gone.
 */
@ClientOnly
public final class BoryaEars {
    private static final int V = 86;
    private static final int LONGEST_TICKS = 19 * 20;
    private static final int ASK_OFTEN = 40;
    private static final int ASK_SELDOM = 600;

    private static KeyMapping key;
    private static CompletableFuture<Void> opened;
    /** The words before: until the helper is done with them, it cannot open the microphone for the next ones. */
    private static CompletableFuture<?> before = CompletableFuture.completedFuture(null);
    private static int heldTicks;
    private static int ticks;

    private BoryaEars() {
    }

    public static void register() {
        key = Platform.get().client().registerKeyBinding(new KeyMapping("key.mcfriend.talk", V, "category.mcfriend"));
        Platform.get().client().tickEnd(BoryaEars::tick);
        Platform.get().client().tickEnd(BoryaVoice::tick);
        Platform.get().client().playDisconnect((handler, client) -> {
            cancel();
            BoryaVoice.hush();
        });
    }

    private static void tick(Minecraft game) {
        keepHelperAwake();
        if (game.player == null) return;
        boolean down = key.isDown() && game.screen == null;
        if (down && before.isDone()) {
            if (heldTicks == 0) begin(game);
            heldTicks++;
        } else if (down) {
            tell(game, lang(game).pick("Секунду, Боря разбирает прошлые слова", "One second, Borya is still making out your last words",
                "Un segundo, Borya todavía está entendiendo lo anterior"));
        }
        if (opened != null) {
            if (game.screen != null) cancel();
            else if (!down || heldTicks >= LONGEST_TICKS) finish(game);
            else tell(game, lang(game).pick("Боря слушает. Отпусти кнопку, когда договоришь",
                "Borya is listening. Let go of the key when you have finished", "Borya te escucha. Suelta la tecla cuando termines"));
        }
        if (!down) heldTicks = 0;
    }

    private static void keepHelperAwake() {
        HelperLink helper = HelperLink.here();
        boolean settled = helper.health().ears() && helper.health().voice();
        if (ticks++ % (settled ? ASK_SELDOM : ASK_OFTEN) != 0) return;
        helper.wake().thenAccept(started -> {
            if (started) McFriend.LOGGER.info("Боря: запускаю помощника");
        });
    }

    private static void begin(Minecraft game) {
        HelperLink helper = HelperLink.here();
        Lang lang = lang(game);
        if (!Platform.get().canSendToServer(SpokenWords.TYPE)) {
            tell(game, lang.pick("На этом сервере Бори нет", "Borya is not on this server", "Boria no está en este servidor"));
            return;
        }
        if (helper.door() == null) {
            tell(game, lang.pick("Чтобы говорить голосом, нужен помощник «Боря». Пока можно писать в чат: Боря, привет",
                "To talk aloud you need the Borya helper. For now write in the chat: Borya, hello",
                "Para hablar en voz alta necesitas el ayudante Borya. Por ahora escribe en el chat: Borya, hola"));
            return;
        }
        if (!helper.health().ears()) {
            helper.refresh();
            tell(game, lang.pick("Боря ещё просыпается, попробуй через полминуты", "Borya is still waking up, try again in half a minute",
                "Borya todavía se está despertando, prueba en medio minuto"));
            return;
        }
        BoryaVoice.hush();
        opened = helper.listen();
    }

    private static void finish(Minecraft game) {
        // The key may be released before the microphone has opened.
        CompletableFuture<HelperLink.Heard> words = opened.thenCompose(open -> HelperLink.here().heard());
        before = words.handle((heard, failure) -> null);
        opened = null;
        words.whenComplete((heard, failure) -> game.execute(() -> {
            if (game.player == null || !Platform.get().canSendToServer(SpokenWords.TYPE)) return;
            Lang lang = lang(game);
            if (failure != null || heard.problem() != null) {
                tell(game, problem(failure != null ? "no_microphone" : heard.problem(), lang));
                return;
            }
            String text = heard.text().length() > SpokenWords.LONGEST ? heard.text().substring(0, SpokenWords.LONGEST) : heard.text();
            // Above the hotbar and not in the chat: the game writes every line of the chat into its log file.
            tell(game, lang.pick("Ты: ", "You: ", "Tú: ") + text);
            Platform.get().sendToServer(new SpokenWords(text));
        }));
    }

    private static void cancel() {
        if (opened == null) return;
        before = opened.thenCompose(open -> HelperLink.here().forget()).handle((done, failure) -> null);
        opened = null;
    }

    private static String problem(String what, Lang lang) {
        return switch (what) {
            case "not_allowed" -> lang.pick("Микрофон закрыт. Попроси взрослого разрешить его программе «Боря» в настройках компьютера",
                "The microphone is closed. Ask an adult to allow it for Borya in the computer's settings",
                "El micrófono está cerrado. Pide a un adulto que lo permita para Borya en los ajustes del ordenador");
            case "no_microphone" -> lang.pick("Не нашёл микрофон", "No microphone found", "No encuentro el micrófono");
            case "too_short" -> lang.pick("Держи кнопку, пока говоришь", "Hold the key while you talk", "Mantén la tecla mientras hablas");
            default -> lang.pick("Не расслышал, скажи ещё раз", "I did not catch that, say it again", "No te he oído, repítelo");
        };
    }

    private static Lang lang(Minecraft game) {
        return Lang.of(game.getLanguageManager().getSelected());
    }

    private static void tell(Minecraft game, String text) {
        if (game.player != null) game.player.displayClientMessage(Component.literal(text), true);
    }
}
