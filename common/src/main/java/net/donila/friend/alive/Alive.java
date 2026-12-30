package net.donila.friend.alive;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.Event;
import net.donila.friend.alive.core.Initiative;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.Memory;
import net.donila.friend.alive.core.MemoryFile;
import net.donila.friend.alive.core.Moment;
import net.donila.friend.alive.core.Now;
import net.donila.friend.alive.core.Persona;
import net.donila.friend.alive.core.Place;
import net.donila.friend.alive.core.Repeats;
import net.donila.friend.alive.core.Temper;
import net.donila.friend.alive.core.Vocabulary;
import net.donila.friend.diary.Where;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.home.HomeMemory;
import net.donila.friend.meter.Meters;
import net.donila.friend.mind.Settings;
import net.donila.friend.platform.Platform;
import net.donila.friend.talk.PlayerLanguage;
import net.donila.friend.task.OwnWish;
import net.donila.friend.task.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Feeds one cat's {@link Memory} with what is true in the game, and lets him speak first when there is a reason to. */
public final class Alive {
    private static final int EVERY = 20;
    private static final double SIGHT = 16.0;
    private static final double MEETS_WITHIN = 16.0;
    private static final double TALKS_WITHIN = 8.0;
    private static final float BADLY_HURT = 6.0F;
    private static final double METER_MAX = 10.0;

    private final BoryaEntity cat;
    private final Repeats repeats = new Repeats();
    private Memory memory;
    private MemoryFile file;
    /** The file is there but could not be opened. What it holds must not be lost to a memory of one evening. */
    private boolean untouchable;

    public Alive(BoryaEntity cat) {
        this.cat = cat;
        cat.diary().listener(this::diary);
    }

    /** Being near when the player is badly hurt is something the cat remembers. */
    public static void register() {
        Platform.get().events().livingDamaged((hurt, source, base, taken, blocked) -> {
            if (hurt instanceof ServerPlayer player && player.isAlive() && player.getHealth() <= BADLY_HURT) {
                player.serverLevel().getEntities(ModEntities.BORYA, cat -> cat.isAlive() && cat.allowsControl(player) && cat.distanceTo(player) <= MEETS_WITHIN)
                    .forEach(cat -> cat.alive().event(Event.Kind.FEAR_FOR_YOU, "", player));
            }
        });
    }

    /** Null on the client and until the world is known. */
    public Memory memory() {
        if (memory == null && cat.level() instanceof ServerLevel level) {
            Path folder = level.getServer().getWorldPath(LevelResource.ROOT).resolve("mcfriend-alive");
            file = new MemoryFile(folder, cat.getStringUUID());
            long seed = cat.getUUID().getLeastSignificantBits();
            try {
                memory = file.load(seed);
            } catch (IOException unreadable) {
                McFriend.LOGGER.warn("Borya: the memory file cannot be read, it stays as it is and today will not be kept", unreadable);
                memory = new Memory(seed);
                untouchable = true;
            }
            memory.usually(Temper.of(Settings.get().character));
        }
        return memory;
    }

    public void save() {
        if (memory == null || untouchable) return;
        try {
            file.save(memory);
        } catch (IOException failed) {
            McFriend.LOGGER.warn("Borya: the memory could not be written", failed);
        }
    }

    /** Forgets everything, including the cat's own life, and removes the file. */
    public void eraseAll() throws IOException {
        Memory old = memory();
        file.erase();
        untouchable = false;
        memory = old.emptied();
        memory.step(now());
    }

    public void tick() {
        if (cat.tickCount % EVERY != 0 || !cat.isAlive() || !(cat.level() instanceof ServerLevel level)) return;
        Memory memory = memory();
        memory.step(now());
        noticeCreature(memory);
        List<ServerPlayer> around = level.getEntitiesOfClass(ServerPlayer.class, cat.getBoundingBox().inflate(MEETS_WITHIN),
            player -> player.isAlive() && !player.isSpectator() && cat.allowsControl(player))
            .stream().sorted(java.util.Comparator.comparingDouble(cat::distanceToSqr)).toList();
        if (around.isEmpty()) return;
        around.forEach(player -> memory.meet(player.getStringUUID(), player.getGameProfile().getName()));
        ServerPlayer near = around.get(0);
        if (cat.distanceTo(near) <= TALKS_WITHIN && !cat.bubble().say()) speakFirst(memory, near);
    }

    private void speakFirst(Memory memory, ServerPlayer to) {
        boolean busy = to.containerMenu != to.inventoryMenu || to.isSleeping() || to.getLastHurtByMob() != null && to.tickCount - to.getLastHurtByMobTimestamp() < 200;
        Random random = new Random(cat);
        Initiative.Topic topic = memory.wantsToSay(to.getStringUUID(), busy, random);
        if (topic == null) return;
        String words = Persona.opening(topic, memory, to.getStringUUID(), Lang.of(PlayerLanguage.code(to)));
        memory.spoke(topic);
        cat.bubble().say2(words, memory.feeling().modWord, this);
    }

    /** Minecraft's own random source behind the plain Java interface the core uses. */
    private static final class Random extends java.util.Random {
        private final transient BoryaEntity cat;

        Random(BoryaEntity cat) {
            this.cat = cat;
        }

        @Override
        public int nextInt(int bound) {
            return cat.getRandom().nextInt(bound);
        }
    }

    public boolean hushed() {
        return memory != null && memory.now() != null && memory.initiative().hushed(memory.now().at());
    }

    public void event(Event.Kind kind, String thing, Player who) {
        if (cat.level().isClientSide || memory() == null || memory.now() == null) return;
        String id = who == null ? "" : who.getStringUUID();
        if (repeats.again(kind, id, cat.level().getGameTime())) return;
        memory.write(kind, thing, id, who == null ? "" : who.getGameProfile().getName());
    }

    public void hurt(DamageSource source) {
        if (source.getEntity() instanceof Player player) {
            event(Event.Kind.HIT_BY_PLAYER, "", player);
        } else {
            event(Event.Kind.HURT, source.getEntity() == null ? "" : source.getEntity().getName().getString(), null);
        }
    }

    /** The mod already writes a diary; what matters in it becomes a memory. */
    private void diary(String what, String detail) {
        Event.Kind kind = switch (what) {
            case "обморок", "без сознания" -> Event.Kind.FAINT;
            case "вздрогнул" -> detail.equals("от молнии") ? Event.Kind.THUNDER : Event.Kind.BLAST;
            case "упал в воду" -> Event.Kind.FELL_IN_WATER;
            case HomeMemory.FOUND -> Event.Kind.HOME_FOUND;
            case HomeMemory.MOVE_HOUSE -> Event.Kind.HOME_MOVED;
            case HomeMemory.TIER, "дом стал" -> Event.Kind.HOME_BETTER;
            case "сломали мою кровать" -> Event.Kind.BED_BROKEN;
            case "спрятался от дождя" -> Event.Kind.HID_FROM_RAIN;
            default -> null;
        };
        if (kind != null) event(kind, "", null);
    }

    /** The first time he looks at a kind of creature is worth remembering. */
    private void noticeCreature(Memory memory) {
        Now.Gaze gaze = memory.now().gaze();
        if (gaze.kind() == Now.Gaze.Kind.CREATURE && memory.journal().all().stream()
            .noneMatch(event -> event.kind() == Event.Kind.SAW && event.thing().equals(gaze.name()))) {
            event(Event.Kind.SAW, gaze.name(), null);
        }
    }

    private Now now() {
        ServerLevel level = (ServerLevel) cat.level();
        Task task = cat.tasks().current();
        String deed = task instanceof OwnWish wish ? wish.deed() : cat.isSleeping() ? "sleep" : task == null ? null : Vocabulary.doingKey(task.name());
        String weather = switch (cat.weather().now2().what()) {
            case RAIN -> "rain";
            case STORM -> "storm";
            case SNOW -> "snow";
            case CLEARLY -> "";
        };
        return new Now(Moment.at(level.getGameTime(), level.getDayTime(), LocalDate.now().toEpochDay()), place(level), gaze(level), weather, deed,
            cat.meters().value(Meters.SATIETY) / METER_MAX, cat.meters().value(Meters.ENERGY) / METER_MAX,
            cat.enemy().alert() || cat.fightHimNow() || cat.isOnFire());
    }

    private Place place(ServerLevel level) {
        Where.Place where = Where.takesApart(level, cat.blockPosition());
        List<String> traits = Arrays.stream(where.word().split(", ")).map(Vocabulary::placeKey)
            .filter(key -> key != null && (!key.equals("roof") || where.lower() <= 0 && !underTree(level))).toList();
        HomeMemory.Home home = cat.home().home();
        int toHome = home == null || level.dimension() != Level.OVERWORLD ? -1 : (int) Math.hypot(cat.getX() - home.x(), cat.getZ() - home.z());
        return new Place(level.dimension().location().toString(), cat.getBlockX(), cat.getBlockY(), cat.getBlockZ(), traits, toHome);
    }

    private static final int HIGHEST_ROOF = 64;

    /** The diary calls everything solid overhead a roof: a branch and an overhanging slope too. */
    private boolean underTree(ServerLevel level) {
        BlockPos above = cat.blockPosition().above(2);
        int free = 0;
        while (free < HIGHEST_ROOF && !level.getBlockState(above.above(free)).blocksMotion()) free++;
        BlockPos cover = above.above(free);
        BlockState state = level.getBlockState(cover);
        return state.getBlock() instanceof LeavesBlock || state.getBlock() instanceof HugeMushroomBlock
            || state.is(BlockTags.LOGS) && BlockPos.betweenClosedStream(cover.offset(-2, -2, -2), cover.offset(2, 2, 2))
                .map(level::getBlockState).anyMatch(near -> near.getBlock() instanceof LeavesBlock && !near.getValue(LeavesBlock.PERSISTENT));
    }

    /** What his eyes are on: the creature the mod aims them at, or whatever block is in line with them. */
    private Now.Gaze gaze(ServerLevel level) {
        if (cat.isSleeping()) return Now.Gaze.NOTHING;
        Entity at = cat.eyes().who2();
        if (at != null && at.isAlive() && at != cat && at.level() == level && cat.distanceTo(at) <= SIGHT) {
            Now.Gaze.Kind kind = at instanceof Player player
                ? cat.allowsControl(player) ? Now.Gaze.Kind.YOU : Now.Gaze.Kind.PLAYER : Now.Gaze.Kind.CREATURE;
            return new Now.Gaze(kind, at.getName().getString(), Math.round(cat.distanceTo(at)));
        }
        Vec3 from = cat.getEyePosition();
        Vec3 point = cat.eyes().point();
        Vec3 way = point == null || point.distanceToSqr(from) < 0.01 ? cat.getViewVector(1.0F) : point.subtract(from).normalize();
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(way.scale(SIGHT)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, cat));
        return hit.getType() == HitResult.Type.MISS ? Now.Gaze.NOTHING
            : new Now.Gaze(Now.Gaze.Kind.THING, level.getBlockState(hit.getBlockPos()).getBlock().getName().getString(),
                (int) Math.round(hit.getLocation().distanceTo(from)));
    }
}
