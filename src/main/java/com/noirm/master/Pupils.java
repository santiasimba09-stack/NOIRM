package com.noirm.master;

import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.NinjaLook;
import com.noirm.registry.NoirmEntities;
import com.noirm.entity.SparringNinja;
import com.noirm.talk.People;
import com.noirm.talk.Talk;
import com.noirm.talk.TalkFacts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/**
 * A master's other students: young ninjas with a name and a way of talking ({@code pupil} in the master's file), who live near them, drill together by the clock
 * ({@code workout/NinjaDrills}), talk, and will spar with you. They come with their master the first time somebody is near; one who fell is back after a day.
 */
public final class Pupils {
    /** How far from their master they live, and how often it is looked after. */
    public static final int NEAR = 40, LOOK = 200;
    private static final String DAY = "NoirmPupilDay", ANSWER = "NoirmPupilAnswer";
    /** Speed and taijutsu of a pupil: a good start, no more. */
    private static final float SPEED = 15, TAIJUTSU = 17;

    private Pupils() {}

    /** The pupils of {@code master} who are here, in order. */
    public static List<SparringNinja> near(MasterNinja master) {
        if (master.masterId() == null || MasterTalk.person(master).pupils().isEmpty()) {
            return List.of();
        }
        String tag = master.masterId().getPath() + "/";
        List<SparringNinja> out = new ArrayList<>(master.level().getEntitiesOfClass(SparringNinja.class, master.getBoundingBox().inflate(NEAR, 16, NEAR),
                n -> n.isAlive() && n.getPersistentData().getString(TalkFacts.PUPIL).startsWith(tag)));
        out.sort(Comparator.comparing(n -> n.getPersistentData().getString(TalkFacts.PUPIL)));
        return out;
    }

    public static boolean is(net.minecraft.world.entity.Entity e) {
        return e.getPersistentData().contains(TalkFacts.PUPIL);
    }

    /** Who a pupil is, by their tag; null for anybody else. */
    public static People.PupilDef def(SparringNinja ninja) {
        String[] tag = ninja.getPersistentData().getString(TalkFacts.PUPIL).split("/");
        if (tag.length != 2) {
            return null;
        }
        List<People.PupilDef> all = People.get(tag[0]).pupils();
        int n = Integer.parseInt(tag[1]);
        return n < all.size() ? all.get(n) : null;
    }

    /** Their way of talking. */
    public static People.Person person(SparringNinja ninja) {
        People.PupilDef def = def(ninja);
        return People.get(def == null ? "trainee" : def.tone());
    }

    /** Looks after the class of a master: who is missing comes (back). */
    public static void attend(MasterNinja master) {
        People.Person person = MasterTalk.person(master);
        if (person.pupils().isEmpty() || !(master.level() instanceof ServerLevel level) || !NoirmConfig.MASTER_PUPILS.get()) {
            return;
        }
        List<SparringNinja> here = near(master);
        long today = Apprentices.day(level);
        for (int i = 0; i < person.pupils().size(); i++) {
            String tag = master.masterId().getPath() + "/" + i;
            if (here.stream().anyMatch(n -> n.getPersistentData().getString(TalkFacts.PUPIL).equals(tag))) {
                continue;
            }
            CompoundTag data = master.getPersistentData();
            if (data.contains(DAY + i) && data.getLong(DAY + i) >= today) {
                continue; // they were here today: they'll be back tomorrow
            }
            data.putLong(DAY + i, today);
            join(level, master, person.pupils().get(i), tag, i);
        }
    }

    private static SparringNinja join(ServerLevel level, MasterNinja master, People.PupilDef def, String tag, int i) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        BlockPos home = master.hasRestriction() ? master.getRestrictCenter() : master.blockPosition();
        Vec3 at = MasterLife.ground(level, Vec3.atBottomCenterOf(home).add(i == 0 ? 2.5 : -2.5, 0, 1.5));
        if (at == null) {
            at = master.position();
        }
        n.moveTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360f, 0f);
        n.getPersistentData().putString(TalkFacts.PUPIL, tag);
        n.setVillageRole("TRAINEE");
        n.setRoute(List.of(home));
        n.setCombatStats(SPEED, TAIJUTSU);
        n.makeResident(home, 9);
        master.definition().style().ifPresent(n::setCombatStyle); // what they are here to learn
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(n.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        n.changeOutfit(NinjaLook.normalize(def.look()));
        n.setCustomName(Component.literal(def.name()));
        n.setPersistenceRequired();
        level.addFreshEntityWithPassengers(n);
        return n;
    }

    /** A pupil answers their teacher in a moment. */
    static void reply(SparringNinja pupil, long at) {
        pupil.getPersistentData().putLong(ANSWER, at);
    }

    /** From the master's own tick. */
    public static void tick(MasterNinja master) {
        long now = master.level().getGameTime();
        if ((now + master.getId()) % LOOK == 0 && master.level().getNearestPlayer(master, 64) != null) {
            attend(master);
        }
        if (now % 10 != 0 || MasterTalk.person(master).pupils().isEmpty() || !"teach".equals(master.life().doing())) {
            return;
        }
        for (SparringNinja n : near(master)) {
            long answer = n.getPersistentData().getLong(ANSWER);
            if (answer > 0 && now >= answer) {
                n.getPersistentData().remove(ANSWER);
                People.Person person = person(n);
                List<People.Line> lines = People.lines(person, "street");
                if (!lines.isEmpty()) {
                    Talk.mutter(n, person, lines.get(0).text(), 14);
                }
            }
        }
    }
}
