package net.donila.friend.alive;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Answers;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.MemoryFile;
import net.donila.friend.alive.core.Temper;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.platform.Platform;
import net.donila.friend.talk.PlayerLanguage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /borya-memory} shows what the cat remembers; {@code forget} erases the player, {@code erase} erases everything.
 * {@code /borya-character} tells what he is like and changes it.
 */
public final class AliveCommand {
    private static final double WITHIN = 64.0;

    private AliveCommand() {
    }

    public static void register() {
        Platform.get().events().registerCommands((dispatcher, registry, environment) -> {
            dispatcher.register(Commands.literal("borya-memory")
                .requires(CommandSourceStack::isPlayer)
                .executes(c -> show(c.getSource()))
                .then(Commands.literal("forget").executes(c -> forget(c.getSource())))
                .then(Commands.literal("erase").executes(c -> erase(c.getSource()))));
            var character = Commands.literal("borya-character")
                .requires(CommandSourceStack::isPlayer)
                .executes(c -> tellCharacter(c.getSource()));
            for (Temper temper : Temper.values()) {
                character.then(Commands.literal(temper.id()).executes(c -> become(c.getSource(), temper)));
            }
            dispatcher.register(character);
        });
    }

    private static int tellCharacter(CommandSourceStack source) {
        BoryaEntity cat = cat(source);
        if (cat == null) return 0;
        Lang lang = lang(source);
        String all = Arrays.stream(Temper.values()).map(temper -> temper.say(lang) + " (" + temper.id() + ")").collect(Collectors.joining(", "));
        source.sendSystemMessage(Component.literal(lang.pick("Боря сейчас: ", "Borya is now: ", "Boria es ahora: ") + cat.alive().memory().temper().say(lang)
            + lang.pick(". Можно выбрать: ", ". To choose from: ", ". Para elegir: ") + all + "."));
        return 1;
    }

    private static int become(CommandSourceStack source, Temper temper) {
        BoryaEntity cat = cat(source);
        if (cat == null) return 0;
        cat.alive().memory().become(temper);
        cat.alive().save();
        Lang lang = lang(source);
        source.sendSystemMessage(Component.literal(lang.pick("Теперь Боря такой: ", "Borya is now: ", "Ahora Boria es: ") + temper.say(lang) + "."));
        return 1;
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
        ServerPlayer player = source.getPlayer();
        boolean owner = source.hasPermission(2) || player.server.isSingleplayerOwner(player.getGameProfile());
        if (!owner && cat.sharedCompanion() && cat.alive().memory().knowsOthers(player.getStringUUID())) {
            source.sendFailure(Component.literal(lang(source).pick(
                "Этот кот общий и помнит не только тебя. Стереть всё может хозяин мира, а «/borya-memory forget» сотрёт то, что кот помнит о тебе.",
                "This cat is shared and remembers others too. Only the owner of the world can erase everything; /borya-memory forget erases what he remembers about you.",
                "Este gato es de todos y también recuerda a otros. Solo el dueño del mundo puede borrarlo todo; /borya-memory forget borra lo que recuerda de ti.")));
            return 0;
        }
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
