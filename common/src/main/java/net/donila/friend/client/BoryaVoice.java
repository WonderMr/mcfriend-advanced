package net.donila.friend.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.donila.friend.McFriend;
import net.donila.friend.helper.HelperLink;
import net.donila.friend.platform.ClientOnly;
import net.donila.friend.talk.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.system.MemoryUtil;

/**
 * The cat's words as sound, coming from where he stands. Without the helper he meows, exactly as before.
 *
 * <p>The samples go straight to OpenAL, whose context the game has already opened: the game itself plays only files known
 * in advance, and every loader offers another way around that.
 */
@ClientOnly
public final class BoryaVoice {
    private static final float NEAR = 4.0F;
    private static final float FAR = 28.0F;
    private static final Map<Integer, Playing> NOW = new HashMap<>();
    /** The latest phrase of everybody who speaks: an older one that comes late is not played. */
    private static final Map<Integer, Integer> LATEST = new HashMap<>();
    private static int phrases;

    private record Playing(int source, int buffer, Entity who) {
    }

    private BoryaVoice() {
    }

    /** Says the phrase aloud, or meows when there is no voice for it. */
    public static void speak(Entity who, String text, String mood) {
        HelperLink helper = HelperLink.here();
        if (text.isBlank() || !helper.health().voice()) {
            Sounds.meow(who, mood);
            return;
        }
        // Pain must be heard at once, the words follow.
        if (Sounds.DAMAGE.equals(mood)) Sounds.meow(who, mood);
        Minecraft game = Minecraft.getInstance();
        // What is said to this player alone is heard to the end: nobody talks over it.
        if (who == game.player) hush();
        else if (game.player != null && talking(game.player)) return;
        int mine = ++phrases;
        LATEST.put(who.getId(), mine);
        stop(who);
        helper.say(text, game.getLanguageManager().getSelected(), mood).whenComplete((sound, failure) -> game.execute(() -> {
            if (!LATEST.remove(who.getId(), mine)) return;
            if (who.isRemoved() || game.level != who.level()) return;
            if (sound == null || !play(game, who, sound)) {
                if (failure != null) McFriend.LOGGER.warn("Боря: помощник не озвучил фразу");
                if (!Sounds.DAMAGE.equals(mood)) Sounds.meow(who, mood);
            }
        }));
    }

    /** He stops talking, for example because he is being talked to. */
    public static void hush() {
        LATEST.clear();
        NOW.values().forEach(BoryaVoice::free);
        NOW.clear();
    }

    public static boolean speaking() {
        return !NOW.isEmpty();
    }

    private static boolean talking(Entity who) {
        return LATEST.containsKey(who.getId()) || NOW.containsKey(who.getId());
    }

    public static void tick(Minecraft game) {
        if (NOW.isEmpty()) return;
        if (game.level == null) {
            hush();
            return;
        }
        for (Iterator<Playing> all = NOW.values().iterator(); all.hasNext();) {
            Playing playing = all.next();
            if (playing.who().isRemoved() || !AL10.alIsSource(playing.source())
                    || AL10.alGetSourcei(playing.source(), AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED) {
                free(playing);
                all.remove();
            } else {
                place(game, playing);
            }
        }
    }

    private static void stop(Entity who) {
        Playing before = NOW.remove(who.getId());
        if (before != null) free(before);
    }

    private static boolean play(Minecraft game, Entity who, HelperLink.Sound sound) {
        if (sound.samples().length < 2) return false;
        ByteBuffer samples = MemoryUtil.memAlloc(sound.samples().length & ~1).order(ByteOrder.nativeOrder());
        try {
            samples.put(sound.samples(), 0, samples.capacity()).flip();
            AL10.alGetError();
            int buffer = AL10.alGenBuffers();
            AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, samples, sound.rate());
            int source = AL10.alGenSources();
            Playing playing = new Playing(source, buffer, who);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcei(source, AL10.AL_DISTANCE_MODEL, AL11.AL_LINEAR_DISTANCE);
            AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, NEAR);
            AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, FAR);
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1.0F);
            place(game, playing);
            AL10.alSourcePlay(source);
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                free(playing);
                return false;
            }
            stop(who);
            NOW.put(who.getId(), playing);
            return true;
        } catch (IllegalStateException noSoundDevice) {
            return false;
        } finally {
            MemoryUtil.memFree(samples);
        }
    }

    private static void place(Minecraft game, Playing playing) {
        Entity who = playing.who();
        AL10.alSource3f(playing.source(), AL10.AL_POSITION, (float)who.getX(), (float)who.getEyeY(), (float)who.getZ());
        AL10.alSourcef(playing.source(), AL10.AL_GAIN, game.options.getSoundSourceVolume(SoundSource.NEUTRAL));
    }

    private static void free(Playing playing) {
        if (AL10.alIsSource(playing.source())) {
            AL10.alSourceStop(playing.source());
            AL10.alDeleteSources(playing.source());
        }
        if (AL10.alIsBuffer(playing.buffer())) AL10.alDeleteBuffers(playing.buffer());
        AL10.alGetError();
    }
}
