package net.donila.friend.task;

import java.util.List;
import java.util.function.Predicate;
import net.donila.friend.McFriend;
import net.donila.friend.alive.core.DayPlan;
import net.donila.friend.alive.core.Lang;
import net.donila.friend.alive.core.Memory;
import net.donila.friend.alive.core.Vocabulary;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.talk.PlayerLanguage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The cat carries out his own plan for the day: goes to the water, the flowers, the fire, and sits there for a while. */
public final class OwnWish implements Task {
    private static final int LOOKS_AROUND_EVERY = 100;
    private static final int PAUSE = 2400;
    private static final int STAYS = 260;
    private static final int GIVES_UP = 600;
    private static final int FAR = 10;
    private static final int HIGH = 3;
    private static final double PLAYER_LEFT = 16.0;
    private static final double ARRIVED = 2.2;

    private String wish;
    private BlockPos spot;
    private Vec3 sight;
    private Animal animal;
    private int trip = -1;
    private int began;
    private int arrived;
    private int nextLook;

    @Override
    public String name() {
        return "по своему плану";
    }

    @Override
    public int rank() {
        return 11;
    }

    /** What is true right now: on the way he is only on the way. */
    public String deed() {
        return arrived > 0 ? wish : "errand";
    }

    @Override
    public boolean claims(BoryaEntity who) {
        if (who.tickCount < nextLook || !(who.level() instanceof ServerLevel level)) return false;
        nextLook = who.tickCount + LOOKS_AROUND_EVERY;
        if (who.isSleeping() || who.inFaint() || who.angry() || who.enemy().alert() || who.bubble().say() || !unhurried(who)) return false;
        Memory memory = who.alive().memory();
        DayPlan plan = memory == null ? null : memory.plan();
        if (plan == null) return false;
        for (String open : plan.open()) {
            if (find(who, level, open)) {
                wish = open;
                return true;
            }
        }
        return false;
    }

    /** Only when the player is standing still nearby, or when the cat is at home on his own. */
    private static boolean unhurried(BoryaEntity who) {
        Task now = who.tasks().current();
        return Follow.standsWithYou(who) || now == null || now instanceof NothingToDo || now instanceof HomeIdle;
    }

    private boolean find(BoryaEntity who, ServerLevel level, String what) {
        boolean clear = !level.isRaining();
        boolean day = level.isDay();
        animal = null;
        return switch (what) {
            case "water" -> near(who, level, at -> level.getFluidState(at).is(FluidTags.WATER) && level.getBlockState(at.above()).isAir());
            case "flowers" -> near(who, level, at -> level.getBlockState(at).is(BlockTags.FLOWERS));
            case "fire" -> near(who, level, at -> burns(level.getBlockState(at)));
            case "sun" -> day && clear && openSky(who, level, Vec3.ZERO);
            case "stars" -> !day && clear && openSky(who, level, new Vec3(0, 12, 0));
            case "critters" -> {
                animal = level.getEntitiesOfClass(Animal.class, who.getBoundingBox().inflate(FAR, HIGH, FAR), Animal::isAlive).stream()
                    .filter(who::hasLineOfSight).findFirst().orElse(null);
                if (animal == null) yield false;
                spot = who.blockPosition();
                sight = animal.getEyePosition();
                yield true;
            }
            default -> false;
        };
    }

    private static boolean burns(BlockState state) {
        return state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)
            || state.getBlock() instanceof AbstractFurnaceBlock && state.getValue(AbstractFurnaceBlock.LIT);
    }

    private boolean openSky(BoryaEntity who, ServerLevel level, Vec3 above) {
        BlockPos here = who.blockPosition();
        if (!level.canSeeSky(here)) {
            here = BlockPos.findClosestMatch(here, FAR, HIGH, at -> level.canSeeSky(at) && standable(level, at)).orElse(null);
        }
        if (here == null) return false;
        spot = here;
        sight = Vec3.atCenterOf(here).add(who.getLookAngle().scale(8)).add(above);
        return true;
    }

    private boolean near(BoryaEntity who, ServerLevel level, Predicate<BlockPos> wanted) {
        for (BlockPos found : BlockPos.withinManhattan(who.blockPosition(), FAR, HIGH, FAR)) {
            if (!wanted.test(found)) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (BlockPos stand : List.of(found.relative(side), found.relative(side).above())) {
                    if (standable(level, stand)) {
                        spot = stand;
                        sight = Vec3.atCenterOf(found);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean standable(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getFluidState(at).isEmpty()
            && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP) && !burns(level.getBlockState(at.below()));
    }

    @Override
    public void begin(BoryaEntity who) {
        began = who.tickCount;
        arrived = 0;
        who.hurry(false);
        trip = who.sendTo(spot) ? who.trip() : -1;
        McFriend.LOGGER.info("Боря: по плану на день: {}", wish);
        Player near = who.nearbyOwner(PLAYER_LEFT);
        if (near != null && !who.alive().hushed()) {
            Lang lang = Lang.of(PlayerLanguage.code(near));
            who.bubble().say2(lang.pick("Пойду ", "I am off ", "Me voy a ") + Vocabulary.will(wish, lang) + ".", "спокойно", this);
        }
    }

    @Override
    public void tick(BoryaEntity who) {
        if (arrived == 0 && who.blockPosition().closerThan(spot, ARRIVED)) {
            arrived = who.tickCount;
            who.stop();
        }
        if (arrived > 0 && sight != null) {
            if (animal != null && animal.isAlive()) who.eyes().look2(animal);
            else who.eyes().look2(sight, false);
        }
    }

    @Override
    public boolean done(BoryaEntity who) {
        if (arrived > 0) return who.tickCount - arrived >= STAYS || playerLeft(who);
        return who.tickCount - began >= GIVES_UP || trip < 0 && !who.blockPosition().closerThan(spot, ARRIVED) || playerLeft(who);
    }

    private static boolean playerLeft(BoryaEntity who) {
        return !who.byHome() && who.nearbyOwner(PLAYER_LEFT) == null;
    }

    @Override
    public void end(BoryaEntity who) {
        if (trip >= 0 && who.trip() == trip) who.stop();
        trip = -1;
        nextLook = who.tickCount + PAUSE;
    }
}
