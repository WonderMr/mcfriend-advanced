package net.donila.friend.alive;

import java.io.IOException;
import java.util.List;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Answers;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.MemoryFile;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.platform.Platform;
import net.donila.friend.talk.PlayerLanguage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /borya-memory} shows what the cat remembers; {@code forget} erases the player, {@code erase} erases everything. */
public final class AliveCommand {
    private static final double WITHIN = 64.0;

    private AliveCommand() {
    }

    public static void register() {
        Platform.get().events().registerCommands((dispatcher, registry, environment) -> dispatcher.register(Commands.literal("borya-memory")
            .requires(CommandSourceStack::isPlayer)
            .executes(c -> show(c.getSource()))
            .then(Commands.literal("forget").executes(c -> forget(c.getSource())))
            .then(Commands.literal("erase").executes(c -> erase(c.getSource())))));
    }

    private static BoryaEntity cat(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        BoryaEntity cat = player.serverLevel().getEntities(ModEntities.BORYA, it -> it.isAlive() && it.allowsControl(player) && it.distanceTo(player) <= WITHIN)
            .stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (cat == null || cat.alive().memory().now() == null) {
            source.sendFailure(Component.literal(lang(source).pick("Бори рядом нет.", "Borya is not around.", "Boria no está cerca.")));
            return null;
        }
        return cat;
    }

    private static Lang lang(CommandSourceStack source) {
        return Lang.of(PlayerLanguage.code(source.getPlayer()));
    }

    private static int show(CommandSourceStack source) {
        BoryaEntity cat = cat(source);
        if (cat == null) return 0;
        List<String> lines = MemoryFile.view(cat.alive().memory(), source.getPlayer().getStringUUID(), lang(source));
        lines.forEach(line -> source.sendSystemMessage(Component.literal(line)));
        return lines.size();
    }

    private static int forget(CommandSourceStack source) {
        BoryaEntity cat = cat(source);
        if (cat == null) return 0;
        String done = Answers.answer(Answers.Intent.FORGET_ALL, cat.alive().memory(), source.getPlayer().getStringUUID(), lang(source));
        cat.alive().save();
        source.sendSystemMessage(Component.literal(done));
        return 1;
    }

    private static int erase(CommandSourceStack source) {
        BoryaEntity cat = cat(source);
        if (cat == null) return 0;
        try {
            cat.alive().eraseAll();
        } catch (IOException failed) {
            McFriend.LOGGER.warn("Borya: the memory file could not be erased", failed);
            source.sendFailure(Component.literal(lang(source).pick("Файл памяти стереть не вышло.", "The memory file could not be erased.",
                "No se pudo borrar el archivo de memoria.")));
            return 0;
        }
        source.sendSystemMessage(Component.literal(lang(source).pick("Память кота стёрта целиком.", "The cat's memory is fully erased.",
            "La memoria del gato se ha borrado por completo.")));
        return 1;
    }
}
