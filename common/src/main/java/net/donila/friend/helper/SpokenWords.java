package net.donila.friend.helper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.donila.friend.McFriend;
import net.donila.friend.platform.Platform;
import net.donila.friend.talk.BoryaChat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the player has said aloud to the cat, already as text. The sound itself never leaves the player's computer. */
public record SpokenWords(String text) implements CustomPacketPayload {
    /** Twenty seconds of quick speech fit into this. */
    public static final int LONGEST = 400;
    private static final long PAUSE_NANOS = 700_000_000L;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    public static final Type<SpokenWords> TYPE = new Type<>(McFriend.id("spoken_words"));
    public static final StreamCodec<FriendlyByteBuf, SpokenWords> CODEC = CustomPacketPayload.codec(SpokenWords::write, SpokenWords::read);

    public static void register() {
        Platform.get().network().c2s(TYPE, CODEC);
        Platform.get().network().onServer(TYPE, (said, context) -> context.server().execute(() -> {
            long now = System.nanoTime();
            Long last = LAST.get(context.player().getUUID());
            if (last != null && now - last < PAUSE_NANOS) return;
            LAST.put(context.player().getUUID(), now);
            BoryaChat.onSpeech(context.player(), said.text());
        }));
        Platform.get().events().serverStopped(server -> LAST.clear());
    }

    @Override
    public Type<SpokenWords> type() {
        return TYPE;
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(text, LONGEST);
    }

    private static SpokenWords read(FriendlyByteBuf buffer) {
        return new SpokenWords(buffer.readUtf(LONGEST));
    }
}
