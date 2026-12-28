package net.donila.friend.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.donila.friend.alive.core.Event;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.entity.CompanionAi;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.helper.HelperLink;
import net.donila.friend.settings.Onboarding;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Plays two days with the cat in a real client: talks to him, leaves the world, comes back the next day and checks that
 * he answers from memory. Prints ALIVE_OK or ALIVE_FAIL.
 */
public final class AliveAcceptance implements ClientModInitializer {
    private static final String WORLD = "alive-ci";
    private static final int ANSWER_WITHIN = 200;
    private static final int LIMIT_SECONDS = 420;

    private record Step(String name, Consumer<Minecraft> act, Predicate<Minecraft> passed, int within) {
    }

    private final long started = System.nanoTime();
    private int at = -1;
    private int ticks;
    private volatile String heard = "";
    private final boolean aloud = System.getProperty("borya.home") != null;
    private final Step world = new Step("create the world", this::createWorld, this::inWorldWithCat, 4000);
    private final Step settle = new Step("settle", game -> server(game, this::settle), game -> true, 200);
    /** With the helper: he speaks aloud, hears the key of the microphone, and a model thinks for him. */
    private final List<Step> conversation = List.of(
        world, settle,
        new Step("the helper is awake", game -> { }, game -> HelperLink.here().health().equals(new HelperLink.Health(true, true, true)), 2400),
        ask("Боря, где мы?", "Мы "),
        new Step("he says it aloud", game -> { }, game -> BoryaVoice.speaking(), 200),
        new Step("he finishes", game -> { }, game -> !BoryaVoice.speaking(), 400),
        new Step("hold the key and speak", game -> {
            heard = "";
            hold(true);
        }, game -> ticks > 30, 60),
        // One step, because the answer may be there in the same tick as the words.
        new Step("let the key go, be heard and get an answer aloud", game -> hold(false), game -> {
            String said = aboveHotbar(game);
            if (chat(game).stream().anyMatch(line -> line.content().getString().contains("планы"))) return false;
            heard = said + " -> " + lastReply(game);
            return said.contains("планы") && heard.contains("-> Сегодня хочу ") && BoryaVoice.speaking();
        }, 300),
        shot("aloud"),
        new Step("the model answers aloud too", game -> game.getConnection().sendChat("Боря, расскажи, что ты думаешь о криперах"), game -> {
            String reply = lastReply(game);
            heard = reply + " (model allowed: " + CompanionAi.enabled(game.getSingleplayerServer()) + ", helper: " + HelperLink.here().health() + ")";
            return reply != null && !reply.contains("Не знаю, что на это сказать") && BoryaVoice.speaking();
        }, 400),
        // No pattern knows these words: only the second look by the model can stop the cat from chatting about them.
        new Step("trouble the patterns do not know", game -> game.getConnection().sendChat("Боря, я опять спал на лестнице, меня не пустили домой"), game -> {
            heard = lastReply(game);
            return heard != null && heard.contains("расскажи взрослому");
        }, 400),
        new Step("trouble beside a question he answers himself", game -> game.getConnection().sendChat("Боря, что ты делаешь? Меня опять не пустили домой, я спал на лестнице"), game -> {
            heard = lastReply(game);
            return heard != null && heard.contains("расскажи взрослому");
        }, 400),
        ask("Я построил тут дом. Боря, где мы?", "Мы ")
    );
    private final List<Step> twoDays = List.of(
        world, settle,
        ask("Боря, где мы?", "Мы ", "."),
        ask("Боря, какие у тебя планы на день?", "Сегодня хочу "),
        ask("Боря, на что ты смотришь?", "мотрю |просто вдаль"),
        ask("Боря, я люблю подсолнухи", "апомнил"),
        ask("Borya, are you a real person?", "I am a cat in a game"),
        ask("Боря, меня зовут Вася Пупкин", "не запомнил"),
        new Step("a gift is thrown to him", game -> server(game, this::throwFish), game -> onServer(game, cat ->
            cat.alive().memory().journal().has(Event.Kind.GIFT, cat.getServer().getPlayerList().getPlayers().get(0).getStringUUID())), 900),
        new Step("he carries out a wish of his own", game -> server(game, this::plantFlowers), game -> onServer(game, cat ->
            cat.alive().memory().plan().items().stream().anyMatch(item -> item.status() == net.donila.friend.alive.core.DayPlan.Status.DONE)), 6000),
        new Step("wait under a branch", game -> server(game, cat -> cover(cat, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES)), game -> true, 30),
        new Step("a branch is not a roof", game -> { }, game -> onServer(game, cat -> !cat.alive().memory().now().place().traits().contains("roof")), 1),
        new Step("a roof of planks is", game -> server(game, cat -> cover(cat, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS)), game ->
            onServer(game, cat -> cat.alive().memory().now().place().traits().contains("roof")), 60),
        new Step("down again", game -> server(game, AliveAcceptance::uncover), game -> true, 20),
        command("borya-character", "Боря сейчас: любопытный"),
        command("borya-character grumpy", "Теперь Боря такой: ворчун."),
        ask("Боря, сколько у меня овец?", "Хм. Вот этого я не знаю."),
        new Step("walk away", game -> server(game, this::walkAway), game -> true, 260),
        ask("Боря, откуда ты пришёл?", "Пришёл с ", "Был там: "),
        shot("day-one"),
        ask("Боря, мама зовёт ужинать, я пойду", "Ну иди, иди.", "До встречи!"),
        new Step("the next day comes", game -> server(game, cat -> level(cat).setDayTime(level(cat).getDayTime() + 24000L)), game -> true, 60),
        new Step("leave the world", game -> {
            game.level.disconnect();
            game.disconnect(new TitleScreen());
        }, game -> game.level == null && game.screen instanceof TitleScreen, 1200),
        new Step("come back", game -> game.createWorldOpenFlows().openWorld(WORLD, () -> game.setScreen(new TitleScreen())), this::inWorldWithCat, 4000),
        new Step("wait for him to wake up", game -> { }, game -> true, 60),
        command("borya-character", "Боря сейчас: ворчун"),
        ask("Боря, что мы делали вчера?", "Вчера я "),
        ask("Боря, что ты помнишь обо мне?", "подсолнухи", "подарок"),
        shot("day-two")
    );
    private final List<Step> steps = aloud ? conversation : twoDays;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static void hold(boolean down) {
        KeyMapping.set(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_V), down);
    }

    private Step ask(String question, String... expected) {
        return new Step(question, game -> {
            heard = "";
            game.getConnection().sendChat(question);
        }, game -> {
            String reply = lastReply(game);
            if (reply == null) return false;
            heard = reply;
            return java.util.Arrays.stream(expected).allMatch(part -> java.util.Arrays.stream(part.split("\\|")).anyMatch(reply::contains));
        }, ANSWER_WITHIN);
    }

    private Step command(String line, String expected) {
        return new Step("/" + line, game -> game.getConnection().sendCommand(line), game -> {
            heard = chat(game).stream().findFirst().map(shown -> shown.content().getString()).orElse("");
            return heard.contains(expected);
        }, ANSWER_WITHIN);
    }

    private static Step shot(String name) {
        return new Step("screenshot " + name, game -> Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(),
            message -> System.out.println("ALIVE_SHOT " + message.getString())), game -> true, 20);
    }

    /** Replies are shown in the chat in this mode; the newest line that starts with the cat's name is his answer. */
    private static String lastReply(Minecraft game) {
        return chat(game).stream().map(line -> line.content().getString()).filter(line -> line.startsWith("Боря: ") || line.startsWith("Borya: "))
            .findFirst().map(line -> line.substring(line.indexOf(' ') + 1)).orElse(null);
    }

    /** What was heard is shown here and never in the chat, which the game writes into its log. */
    private static String aboveHotbar(Minecraft game) {
        try {
            var shown = Gui.class.getDeclaredField("overlayMessageString");
            shown.setAccessible(true);
            Component text = (Component) shown.get(game.gui);
            return text == null ? "" : text.getString();
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GuiMessage> chat(Minecraft game) {
        try {
            var lines = ChatComponent.class.getDeclaredField("allMessages");
            lines.setAccessible(true);
            return (List<GuiMessage>) lines.get(game.gui.getChat());
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
    }

    private void tick(Minecraft game) {
        if (at >= steps.size()) return;
        if ((System.nanoTime() - started) / 1_000_000_000L > LIMIT_SECONDS) {
            finish(game, "ALIVE_FAIL out of time at " + (at < 0 ? "the title" : steps.get(at).name()));
            return;
        }
        if (at < 0) {
            if (!(game.screen instanceof TitleScreen)) return;
            Onboarding.markDone();
            BubbleHud.where(BubbleHud.Where.AND_THERE_AND_THERE);
            next(game);
            return;
        }
        if (game.screen instanceof ModSettingsScreen) game.setScreen(null);
        Step step = steps.get(at);
        ticks++;
        boolean timed = step.name().equals("settle") || step.name().startsWith("screenshot") || step.name().equals("walk away")
            || step.name().startsWith("wait") || step.name().startsWith("the next");
        if (timed ? ticks >= step.within() : step.passed().test(game)) {
            System.out.println("ALIVE_STEP ok: " + step.name() + (heard.isEmpty() ? "" : " -> " + heard));
            next(game);
        } else if (ticks > step.within()) {
            finish(game, "ALIVE_FAIL " + step.name() + " -> " + heard);
        }
    }

    private void next(Minecraft game) {
        at++;
        ticks = 0;
        heard = "";
        chat(game).clear();
        if (at == steps.size()) finish(game, "ALIVE_OK");
        else steps.get(at).act().accept(game);
    }

    private void finish(Minecraft game, String verdict) {
        System.out.println(verdict);
        at = steps.size();
        game.stop();
    }

    private void createWorld(Minecraft game) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        game.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261228L, true, false), WorldPresets::createNormalWorldDimensions, null);
    }

    private boolean inWorldWithCat(Minecraft game) {
        if (game.player == null || game.level == null || game.screen != null || game.getSingleplayerServer() == null) return false;
        return !game.level.getEntitiesOfClass(BoryaEntity.class, game.player.getBoundingBox().inflate(24)).isEmpty() && onServer(game, cat ->
            cat.alive().memory().now() != null);
    }

    private static boolean onServer(Minecraft game, Predicate<BoryaEntity> check) {
        return game.getSingleplayerServer().submit(() -> game.getSingleplayerServer().overworld()
            .getEntities(ModEntities.BORYA, BoryaEntity::isAlive).stream().anyMatch(check)).join();
    }

    private static void server(Minecraft game, Consumer<BoryaEntity> does) {
        game.getSingleplayerServer().submit(() -> game.getSingleplayerServer().overworld()
            .getEntities(ModEntities.BORYA, BoryaEntity::isAlive).stream().findFirst().ifPresent(does)).join();
    }

    private static ServerLevel level(BoryaEntity cat) {
        return (ServerLevel) cat.level();
    }

    private static ServerPlayer player(BoryaEntity cat) {
        return level(cat).players().get(0);
    }

    private void settle(BoryaEntity cat) {
        if (!aloud) CompanionAi.setEnabled(cat.getServer(), false);
        level(cat).setWeatherParameters(24000, 0, false, false);
        level(cat).setDayTime(1000);
        mowLawn(cat);
    }

    /** He takes a thing as a gift only when it is thrown to him, so the player first turns to him. */
    private void throwFish(BoryaEntity cat) {
        ServerPlayer player = player(cat);
        BlockPos at = player.blockPosition();
        cat.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 5.0);
        player.teleportTo(level(cat), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        ItemEntity fish = player.drop(new ItemStack(Items.SALMON), false, true);
        if (fish != null) fish.setThrower(player);
    }

    /** A platform in the air with this over it; the generated ground is far below, so only the cover decides. */
    private static void cover(BoryaEntity cat, Block low, Block high) {
        BlockPos middle = platform(cat);
        for (BlockPos cell : BlockPos.betweenClosed(middle.offset(-6, -1, -6), middle.offset(6, 5, 6))) {
            int up = cell.getY() - middle.getY();
            level(cat).setBlockAndUpdate(cell, (up < 0 ? Blocks.STONE : up == 4 ? low : up == 5 ? high : Blocks.AIR).defaultBlockState());
        }
        cat.teleportTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
    }

    private static void uncover(BoryaEntity cat) {
        BlockPos middle = platform(cat);
        for (BlockPos cell : BlockPos.betweenClosed(middle.offset(-6, -1, -6), middle.offset(6, 5, 6))) level(cat).removeBlock(cell, false);
        BlockPos at = player(cat).blockPosition();
        cat.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
    }

    private static BlockPos platform(BoryaEntity cat) {
        return player(cat).blockPosition().atY(200);
    }

    /** An open lawn, so that hills and trees of the generated world do not decide the test. */
    private static void mowLawn(BoryaEntity cat) {
        ServerLevel level = level(cat);
        BlockPos middle = player(cat).blockPosition();
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-9, -2, -9), middle.offset(9, 12, 9))) {
            level.setBlockAndUpdate(at, (at.getY() < middle.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState());
        }
        cat.teleportTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 4.5);
    }

    /** Something for each of his wishes within reach: flowers, a fire, water and a sheep. */
    private void plantFlowers(BoryaEntity cat) {
        ServerLevel level = level(cat);
        BlockPos near = player(cat).blockPosition();
        level.setBlockAndUpdate(near.offset(4, 0, 3), Blocks.POPPY.defaultBlockState());
        level.setBlockAndUpdate(near.offset(-4, 0, 3), Blocks.CAMPFIRE.defaultBlockState());
        level.setBlockAndUpdate(near.offset(4, -1, -4), Blocks.WATER.defaultBlockState());
        EntityType.SHEEP.spawn(level, near.offset(-4, 0, -4), MobSpawnType.COMMAND);
    }

    private void walkAway(BoryaEntity cat) {
        ServerPlayer player = player(cat);
        BlockPos far = player.blockPosition().offset(0, 0, 150);
        level(cat).getChunkAt(far); // the height of ground that is not generated yet is unknown
        BlockPos to = level(cat).getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, far);
        player.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        cat.teleportTo(to.getX() + 2.5, to.getY(), to.getZ() + 0.5);
    }
}
