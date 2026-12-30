package net.donila.friend.helper;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * The way to the helper program on this computer: it has the microphone, the voice and the model, the game has the cat.
 *
 * <p>The helper writes into its own folder where it listens and which token opens the door. Without that file nothing here
 * does anything, and the cat meows as before. No Minecraft class is used here, so it is tested without the game.
 */
public final class HelperLink {
    /** The value of {@code provider} in {@code mcfriend.json} that sends the questions to the helper. */
    public static final String PROVIDER = "helper";

    private static final Gson GSON = new Gson();
    private static final Duration PATIENCE = Duration.ofSeconds(30);
    private static final long LOOK_AGAIN_NANOS = Duration.ofSeconds(2).toNanos();
    private static final long START_AGAIN_NANOS = Duration.ofMinutes(1).toNanos();
    private static final HelperLink HERE = new HelperLink(home());

    private final Path home;
    private final HttpClient http = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NEVER)
        .proxy(HttpClient.Builder.NO_PROXY)
        .build();
    private volatile Health health = Health.AWAY;
    private volatile Door door;
    private volatile long looked = System.nanoTime() - LOOK_AGAIN_NANOS;
    /** Somebody answered at the last look. One that is still reading its models answers too. */
    private volatile boolean there;
    private volatile long started = System.nanoTime() - START_AGAIN_NANOS;

    public HelperLink(Path home) {
        this.home = home;
    }

    public static HelperLink here() {
        return HERE;
    }

    public record Door(int port, String token) {
        public String url(String path) {
            return "http://127.0.0.1:" + port + path;
        }
    }

    /** What the helper can do right now. */
    public record Health(boolean ears, boolean voice, boolean brain) {
        public static final Health AWAY = new Health(false, false, false);
    }

    /** What the helper has heard; {@code problem} is null when there are words. */
    public record Heard(String text, String problem) {
    }

    /** Signed 16-bit mono samples, lowest byte first. */
    public record Sound(int rate, byte[] samples) {
    }

    private static Path home() {
        String chosen = System.getProperty("borya.home");
        if (chosen != null) return Path.of(chosen);
        String system = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (system.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            return local == null ? null : Path.of(local, "Borya data");
        }
        String user = System.getProperty("user.home", "");
        return system.contains("mac")
            ? Path.of(user, "Library", "Application Support", "Borya")
            : Path.of(user, ".local", "share", "Borya");
    }

    /** Where the helper listens, or null when it does not run. */
    public Door door() {
        long now = System.nanoTime();
        if (now - looked >= LOOK_AGAIN_NANOS) {
            looked = now;
            door = read();
        }
        return door;
    }

    private Door read() {
        JsonObject note = json(home == null ? null : home.resolve("running.json"));
        try {
            int port = note == null ? 0 : note.get("port").getAsInt();
            String token = note == null ? "" : note.get("token").getAsString();
            return port > 0 && port < 65536 && token.matches("[0-9a-f]{64}") ? new Door(port, token) : null;
        } catch (RuntimeException damaged) {
            return null;
        }
    }

    public Health health() {
        return health;
    }

    /** Asks how the helper is. This is also how it knows that a game is still running. */
    public CompletableFuture<Health> refresh() {
        Door to = door();
        if (to == null) {
            there = false;
            health = Health.AWAY;
            return CompletableFuture.completedFuture(health);
        }
        HttpRequest request = request(to, "/health").timeout(Duration.ofSeconds(5)).GET().build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenApply(reply -> {
                JsonObject said = GSON.fromJson(ok(reply).body(), JsonObject.class);
                return new Health(flag(said, "ears"), flag(said, "voice"), flag(said, "brain"));
            })
            .handle((now, failure) -> {
                there = failure == null;
                return health = there ? now : Health.AWAY;
            });
    }

    /**
     * Looks how the helper is, and starts it when nobody answers. The note with its address is no sign of life: a helper
     * that was killed, or a computer that was switched off, leaves it behind.
     *
     * @return true when it has just been started
     */
    public CompletableFuture<Boolean> wake() {
        return refresh().thenApply(now -> {
            long time = System.nanoTime();
            if (there || time - started < START_AGAIN_NANOS) return false;
            started = time;
            return start();
        });
    }

    /** Opens the microphone. It closes on {@link #heard}, on {@link #forget} and by itself after 20 seconds. */
    public CompletableFuture<Void> listen() {
        return post("/listen/start", null, HttpResponse.BodyHandlers.discarding()).thenApply(reply -> null);
    }

    public CompletableFuture<Heard> heard() {
        return post("/listen/stop", null, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(reply -> {
            JsonObject said = GSON.fromJson(reply.body(), JsonObject.class);
            boolean fine = said.get("problem") == null || said.get("problem").isJsonNull();
            return new Heard(said.get("text").getAsString(), fine ? null : said.get("problem").getAsString());
        });
    }

    public CompletableFuture<Void> forget() {
        return post("/listen/cancel", null, HttpResponse.BodyHandlers.discarding()).thenApply(reply -> null);
    }

    /** The cat's voice, or null when he cannot pronounce this text. */
    public CompletableFuture<Sound> say(String text, String lang, String mood) {
        String body = GSON.toJson(Map.of("text", text, "lang", lang, "mood", mood));
        return post("/say", body, HttpResponse.BodyHandlers.ofByteArray()).thenApply(reply -> {
            if (reply.statusCode() == 204) return null;
            return new Sound((int)reply.headers().firstValueAsLong("x-sample-rate").orElseThrow(), reply.body());
        });
    }

    /**
     * Starts the installed helper without a window and without taking the keyboard from the game.
     *
     * @return false when it is not installed on this computer
     */
    public boolean start() {
        JsonObject installed = json(home == null ? null : home.resolve("installed.json"));
        if (installed == null || !installed.has("app") || !installed.get("app").isJsonPrimitive()) return false;
        Path app = Path.of(installed.get("app").getAsString());
        if (!app.isAbsolute() || Files.notExists(app)) return false;
        // On a Mac the system starts the application itself, so the microphone permission belongs to it and not to the game.
        List<String> command = Files.isDirectory(app)
            ? List.of("/usr/bin/open", "-g", app.toString(), "--args", "--background")
            : List.of(app.toString(), "--background");
        try {
            new ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private <T> CompletableFuture<HttpResponse<T>> post(String path, String body, HttpResponse.BodyHandler<T> reader) {
        Door to = door();
        if (to == null) return CompletableFuture.failedFuture(new IOException("the helper does not run"));
        HttpRequest request = request(to, path)
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build();
        return http.sendAsync(request, reader).thenApply(HelperLink::ok);
    }

    private static HttpRequest.Builder request(Door to, String path) {
        return HttpRequest.newBuilder(URI.create(to.url(path))).timeout(PATIENCE).header("Authorization", "Bearer " + to.token());
    }

    private static <T> HttpResponse<T> ok(HttpResponse<T> reply) {
        if (reply.statusCode() / 100 != 2) throw new CompletionException(new IOException("the helper answered " + reply.statusCode()));
        return reply;
    }

    private static boolean flag(JsonObject from, String name) {
        return from.has(name) && from.get(name).getAsBoolean();
    }

    private static JsonObject json(Path file) {
        if (file == null || Files.notExists(file)) return null;
        try {
            return GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
        } catch (IOException | RuntimeException damaged) {
            return null;
        }
    }
}
