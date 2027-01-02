package com.halcyon.registry;

import com.halcyon.Halcyon;
import com.halcyon.entity.Flare;
import com.halcyon.entity.Frost;
import com.halcyon.entity.Anaconda;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Glutton;
import com.halcyon.entity.Gullet;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Likeness;
import com.halcyon.entity.Outgrowth;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Nocturnal;
import com.halcyon.entity.Reef;
import com.halcyon.entity.Remains;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.VentRat;
import com.halcyon.entity.Viper;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Halcyon.MODID);

    /** Where someone sits: in the lift, and wherever a scene wants them sat. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.lift.Seat>> SEAT = ENTITIES.register("seat",
            () -> EntityType.Builder.<com.halcyon.lift.Seat>of(com.halcyon.lift.Seat::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f).clientTrackingRange(8).updateInterval(20).noSummon().noSave().build("seat"));

    /** A crate on its way down, or lying where it came down. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Airdrop>> AIRDROP = ENTITIES.register("airdrop",
            () -> EntityType.Builder.<com.halcyon.entity.Airdrop>of(com.halcyon.entity.Airdrop::new, MobCategory.MISC)
                    .sized(1.45f, 0.98f).clientTrackingRange(20).updateInterval(20).fireImmune().build("airdrop"));

    /** Whoever hides in a locker rides on this. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Hideout>> HIDEOUT = ENTITIES.register("hideout",
            () -> EntityType.Builder.<com.halcyon.entity.Hideout>of(com.halcyon.entity.Hideout::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f).clientTrackingRange(8).updateInterval(20).noSummon().noSave().build("hideout"));

    /** Whoever is put to sleep on the floor of the trials rides on this until they wake up. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Taken>> TAKEN = ENTITIES.register("taken",
            () -> EntityType.Builder.<com.halcyon.entity.Taken>of(com.halcyon.entity.Taken::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f).clientTrackingRange(8).updateInterval(1).noSummon().noSave().build("taken"));

    /** What people have to put their hands into there. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Fixture>> FIXTURE = ENTITIES.register("fixture",
            () -> EntityType.Builder.<com.halcyon.entity.Fixture>of(com.halcyon.entity.Fixture::new, MobCategory.MISC)
                    .sized(1.35f, 0.5f).clientTrackingRange(8).updateInterval(20).noSummon().noSave().fireImmune().build("fixture"));

    /** Whoever runs the trials. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Proctor>> PROCTOR = ENTITIES.register("proctor",
            () -> EntityType.Builder.of(com.halcyon.entity.Proctor::new, MobCategory.MONSTER)
                    .sized(0.8f, 2.25f).eyeHeight(2.05f).clientTrackingRange(8).updateInterval(1).noSave().build("proctor"));

    public static final DeferredHolder<EntityType<?>, EntityType<Inkhound>> INKHOUND = ENTITIES.register("inkhound",
            () -> EntityType.Builder.of(Inkhound::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.45f).eyeHeight(1.3f).clientTrackingRange(8).updateInterval(1).build("inkhound"));

    public static final DeferredHolder<EntityType<?>, EntityType<Seeper>> SEEPER = ENTITIES.register("seeper",
            () -> EntityType.Builder.of(Seeper::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.6f).eyeHeight(1.45f).clientTrackingRange(8).updateInterval(1).build("seeper"));

    public static final DeferredHolder<EntityType<?>, EntityType<Moth>> MOTH = ENTITIES.register("moth",
            () -> EntityType.Builder.of(Moth::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f).eyeHeight(1.75f).clientTrackingRange(8).updateInterval(1).build("moth"));

    public static final DeferredHolder<EntityType<?>, EntityType<Echo>> ECHO = ENTITIES.register("echo",
            () -> EntityType.Builder.of(Echo::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.35f).eyeHeight(1.0f).clientTrackingRange(8).updateInterval(1).build("echo"));

    /** Low enough to follow someone through a gap one block high. */
    public static final DeferredHolder<EntityType<?>, EntityType<Viper>> VIPER = ENTITIES.register("viper",
            () -> EntityType.Builder.of(Viper::new, MobCategory.MONSTER)
                    .sized(0.8f, 0.8f).eyeHeight(0.7f).clientTrackingRange(8).updateInterval(1).build("viper"));

    public static final DeferredHolder<EntityType<?>, EntityType<Rosemaw>> ROSEMAW = ENTITIES.register("rosemaw",
            () -> EntityType.Builder.of(Rosemaw::new, MobCategory.MONSTER)
                    .sized(0.65f, 1.95f).eyeHeight(1.75f).clientTrackingRange(8).updateInterval(1).build("rosemaw"));

    /** Drawn taller than this. Under a low ceiling it bends over, so it can follow anyone through a mine. */
    public static final DeferredHolder<EntityType<?>, EntityType<Nocturnal>> NOCTURNAL = ENTITIES.register("nocturnal",
            () -> EntityType.Builder.of(Nocturnal::new, MobCategory.MONSTER)
                    .sized(0.8f, 1.95f).eyeHeight(1.85f).clientTrackingRange(8).updateInterval(1).build("nocturnal"));

    /** Too big for a tunnel two blocks high or one block wide. */
    public static final DeferredHolder<EntityType<?>, EntityType<Reef>> REEF = ENTITIES.register("reef",
            () -> EntityType.Builder.of(Reef::new, MobCategory.MONSTER)
                    .sized(1.2f, 2.3f).eyeHeight(1.9f).clientTrackingRange(8).updateInterval(1).build("reef"));

    public static final DeferredHolder<EntityType<?>, EntityType<Remains>> REMAINS = ENTITIES.register("remains",
            () -> EntityType.Builder.<Remains>of(Remains::new, MobCategory.MISC)
                    .sized(0.5f, 0.25f).fireImmune().clientTrackingRange(6).updateInterval(1).build("remains"));

    /** Someone's last seconds, and what is left of them. */
    public static final DeferredHolder<EntityType<?>, EntityType<Ending>> ENDING = ENTITIES.register("ending",
            () -> EntityType.Builder.<Ending>of(Ending::new, MobCategory.MISC)
                    .sized(0.6f, 0.4f).fireImmune().clientTrackingRange(6).updateInterval(20).build("ending"));

    /** Twelve blocks long, and all of it fits down a tunnel one block wide. */
    public static final DeferredHolder<EntityType<?>, EntityType<Anaconda>> ANACONDA = ENTITIES.register("anaconda",
            () -> EntityType.Builder.of(Anaconda::new, MobCategory.MONSTER)
                    .sized(0.95f, 0.9f).eyeHeight(0.7f).clientTrackingRange(8).updateInterval(1).build("anaconda"));

    public static final DeferredHolder<EntityType<?>, EntityType<Gullet>> GULLET = ENTITIES.register("gullet",
            () -> EntityType.Builder.of(Gullet::new, MobCategory.MONSTER)
                    .sized(0.95f, 0.9f).eyeHeight(0.7f).clientTrackingRange(8).updateInterval(1).build("gullet"));

    public static final DeferredHolder<EntityType<?>, EntityType<Glutton>> GLUTTON = ENTITIES.register("glutton",
            () -> EntityType.Builder.of(Glutton::new, MobCategory.MONSTER)
                    .sized(1.35f, 1.95f).eyeHeight(1.8f).clientTrackingRange(8).updateInterval(1).build("glutton"));
    /** Its own size. While it is in something else's hide it has that one's. */
    public static final DeferredHolder<EntityType<?>, EntityType<Guise>> GUISE = ENTITIES.register("guise",
            () -> EntityType.Builder.of(Guise::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f).eyeHeight(1.85f).clientTrackingRange(8).updateInterval(1).build("guise"));

    /** As tall as the person it is a copy of, until it stands up. */
    /** Only ever comes out of a player, or an egg. */
    public static final DeferredHolder<EntityType<?>, EntityType<Outgrowth>> OUTGROWTH = ENTITIES.register("outgrowth",
            () -> EntityType.Builder.of(Outgrowth::new, MobCategory.MONSTER)
                    .sized(0.9f, 1.4f).eyeHeight(1.05f).clientTrackingRange(8).updateInterval(1).build("outgrowth"));
    public static final DeferredHolder<EntityType<?>, EntityType<Likeness>> LIKENESS = ENTITIES.register("likeness",
            () -> EntityType.Builder.of(Likeness::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f).eyeHeight(1.85f).clientTrackingRange(8).updateInterval(1).build("likeness"));

    /** A mini boss. Its tails are longer than this and go through walls. */
    public static final DeferredHolder<EntityType<?>, EntityType<Frost>> FROST = ENTITIES.register("frost",
            () -> EntityType.Builder.of(Frost::new, MobCategory.MONSTER)
                    .sized(0.95f, 2.1f).eyeHeight(1.95f).clientTrackingRange(8).updateInterval(1).build("frost"));

    /** The boss of the Core, those it brings up, and what it brings up. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Paunch>> PAUNCH = ENTITIES.register("paunch",
            () -> EntityType.Builder.of(com.halcyon.entity.Paunch::new, MobCategory.MONSTER)
                    .sized(4.4f, 6.2f).eyeHeight(3.8f).fireImmune().clientTrackingRange(8).updateInterval(1).build("paunch"));
    /** He is as long as a floor is wide, and this is only his head. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.LongMan>> LONG_MAN = ENTITIES.register("long_man",
            () -> EntityType.Builder.of(com.halcyon.entity.LongMan::new, MobCategory.MONSTER)
                    .sized(0.9f, 0.9f).eyeHeight(0.55f).fireImmune().clientTrackingRange(8).updateInterval(1).build("long_man"));
    /** Every dog of the kennels, and one of them. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Litter>> LITTER = ENTITIES.register("litter",
            () -> EntityType.Builder.of(com.halcyon.entity.Litter::new, MobCategory.MONSTER)
                    .sized(2.0f, 2.9f).fireImmune().clientTrackingRange(8).updateInterval(1).build("litter"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Dog>> DOG = ENTITIES.register("dog",
            () -> EntityType.Builder.of(com.halcyon.entity.Dog::new, MobCategory.MONSTER)
                    .sized(0.75f, 0.95f).clientTrackingRange(8).updateInterval(1).build("dog"));
    /** What outgrows its skin, and the skins. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Molt>> MOLT = ENTITIES.register("molt",
            () -> EntityType.Builder.of(com.halcyon.entity.Molt::new, MobCategory.MONSTER)
                    .sized(0.72f, 1.8f).fireImmune().clientTrackingRange(8).updateInterval(1).build("molt"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Husk>> HUSK = ENTITIES.register("husk",
            () -> EntityType.Builder.of(com.halcyon.entity.Husk::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f).clientTrackingRange(8).updateInterval(3).build("husk"));
    /** All of the patients of the long ward, in one. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Ward>> WARD = ENTITIES.register("ward",
            () -> EntityType.Builder.of(com.halcyon.entity.Ward::new, MobCategory.MONSTER)
                    .sized(2.1f, 4.3f).eyeHeight(3.9f).fireImmune().clientTrackingRange(8).updateInterval(1).build("ward"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Patient>> PATIENT = ENTITIES.register("patient",
            () -> EntityType.Builder.of(com.halcyon.entity.Patient::new, MobCategory.MONSTER)
                    .sized(0.9f, 0.55f).eyeHeight(0.4f).clientTrackingRange(8).updateInterval(1).build("patient"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Hurled>> HURLED = ENTITIES.register("hurled",
            () -> EntityType.Builder.<com.halcyon.entity.Hurled>of(com.halcyon.entity.Hurled::new, MobCategory.MISC)
                    .sized(1.0f, 0.8f).noSummon().fireImmune().clientTrackingRange(6).updateInterval(2).build("hurled"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Passing>> PASSING = ENTITIES.register("passing",
            () -> EntityType.Builder.of(com.halcyon.entity.Passing::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).noSummon().fireImmune().clientTrackingRange(4).updateInterval(40).build("passing"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Cud>> CUD = ENTITIES.register("cud",
            () -> EntityType.Builder.of(com.halcyon.entity.Cud::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.15f).eyeHeight(0.62f).clientTrackingRange(8).updateInterval(1).build("cud"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Gob>> GOB = ENTITIES.register("gob",
            () -> EntityType.Builder.<com.halcyon.entity.Gob>of(com.halcyon.entity.Gob::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).noSummon().fireImmune().clientTrackingRange(6).updateInterval(20).build("gob"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Root>> ROOT = ENTITIES.register("root",
            () -> EntityType.Builder.<com.halcyon.entity.Root>of(com.halcyon.entity.Root::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f).noSummon().fireImmune().clientTrackingRange(6).updateInterval(20).build("root"));

    /** Its arms reach further than this, and fold when it goes through a doorway. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Fathom>> FATHOM = ENTITIES.register("fathom",
            () -> EntityType.Builder.of(com.halcyon.entity.Fathom::new, MobCategory.MONSTER)
                    .sized(1.9f, 1.9f).eyeHeight(1.4f).clientTrackingRange(8).updateInterval(1).build("fathom"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Clinger>> CLINGER = ENTITIES.register("clinger",
            () -> EntityType.Builder.of(com.halcyon.entity.Clinger::new, MobCategory.MONSTER)
                    .sized(0.5f, 0.4f).eyeHeight(0.2f).clientTrackingRange(6).updateInterval(1).build("clinger"));

    /** The boss of the Foundry. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Cast>> CAST = ENTITIES.register("cast",
            () -> EntityType.Builder.of(com.halcyon.entity.Cast::new, MobCategory.MONSTER)
                    .sized(1.2f, 2.3f).eyeHeight(2.05f).fireImmune().clientTrackingRange(8).updateInterval(1).build("cast"));

    /** The hunter of the maze. Its shoulders are wider than this, and fill a hallway there. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Callus>> CALLUS = ENTITIES.register("callus",
            () -> EntityType.Builder.of(com.halcyon.entity.Callus::new, MobCategory.MONSTER)
                    .sized(1.4f, 2.8f).eyeHeight(2.1f).fireImmune().clientTrackingRange(8).updateInterval(1).build("callus"));

    /** What she drags behind her is a part of its own. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.BroodMother>> BROOD_MOTHER = ENTITIES.register("brood_mother",
            () -> EntityType.Builder.of(com.halcyon.entity.BroodMother::new, MobCategory.MONSTER)
                    .sized(1.35f, 2.3f).eyeHeight(2.15f).clientTrackingRange(8).updateInterval(1).build("brood_mother"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Crawler>> CRAWLER = ENTITIES.register("crawler",
            () -> EntityType.Builder.of(com.halcyon.entity.Crawler::new, MobCategory.MONSTER)
                    .sized(0.5f, 0.35f).eyeHeight(0.2f).clientTrackingRange(6).updateInterval(1).build("crawler"));

    /** Whoever they come out of. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Host>> BROOD_HOST = ENTITIES.register("brood_host",
            () -> EntityType.Builder.of(com.halcyon.entity.Host::new, MobCategory.MISC)
                    .sized(1.0f, 1.5f).eyeHeight(1.3f).clientTrackingRange(6).updateInterval(3).build("brood_host"));

    /** Small enough for a duct, with room to pass whoever is lying in it. */
    public static final DeferredHolder<EntityType<?>, EntityType<VentRat>> VENT_RAT = ENTITIES.register("vent_rat",
            () -> EntityType.Builder.of(VentRat::new, MobCategory.MONSTER)
                    .sized(0.4f, 0.3f).eyeHeight(0.16f).clientTrackingRange(6).updateInterval(1).build("vent_rat"));

    /** Only ever in a locker, and only while it is busy. What is saved is the locker, so this never is. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Lodger>> LODGER = ENTITIES.register("lodger",
            () -> EntityType.Builder.of(com.halcyon.entity.Lodger::new, MobCategory.MONSTER)
                    .sized(0.8f, 1.85f).eyeHeight(1.6f).noSave().clientTrackingRange(8).updateInterval(1).build("lodger"));

    /** An empty skin on the floor. The keeper of the floors puts them there again, so none is saved. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Hollow>> HOLLOW = ENTITIES.register("hollow",
            () -> EntityType.Builder.of(com.halcyon.entity.Hollow::new, MobCategory.MONSTER)
                    .sized(1.1f, 0.2f).eyeHeight(0.15f).noSave().clientTrackingRange(8).updateInterval(1).build("hollow"));

    /** A burning flare that was thrown or let go. */
    public static final DeferredHolder<EntityType<?>, EntityType<Flare>> FLARE = ENTITIES.register("flare",
            () -> EntityType.Builder.<Flare>of(Flare::new, MobCategory.MISC)
                    .sized(0.2f, 0.14f).fireImmune().clientTrackingRange(6).updateInterval(5).build("flare"));
    /** What somebody with the Brood Mother's pouch throws. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Foundling>> FOUNDLING = ENTITIES.register("foundling",
            () -> EntityType.Builder.<com.halcyon.entity.Foundling>of(com.halcyon.entity.Foundling::new, MobCategory.MISC)
                    .sized(0.4f, 0.3f).noSummon().clientTrackingRange(6).updateInterval(2).build("foundling"));
    /** Low and wide. Its legs reach a good way past this, and through walls. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Weaver>> WEAVER = ENTITIES.register("weaver",
            () -> EntityType.Builder.of(com.halcyon.entity.Weaver::new, MobCategory.MONSTER)
                    .sized(0.95f, 1.5f).eyeHeight(1.05f).clientTrackingRange(8).updateInterval(1).build("weaver"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Weaverling>> WEAVERLING = ENTITIES.register("weaverling",
            () -> EntityType.Builder.of(com.halcyon.entity.Weaverling::new, MobCategory.MONSTER)
                    .sized(0.5f, 0.8f).eyeHeight(0.35f).clientTrackingRange(6).updateInterval(2).build("weaverling"));

    /** Silk with somebody in it. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Cocoon>> COCOON = ENTITIES.register("cocoon",
            () -> EntityType.Builder.<com.halcyon.entity.Cocoon>of(com.halcyon.entity.Cocoon::new, MobCategory.MISC)
                    .sized(0.7f, 0.4f).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(1).build("cocoon"));

    /** Somebody who is down: on the floor, dragged, or over a shoulder. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Fallen>> FALLEN = ENTITIES.register("fallen",
            () -> EntityType.Builder.<com.halcyon.entity.Fallen>of(com.halcyon.entity.Fallen::new, MobCategory.MISC)
                    .sized(0.7f, 0.5f).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(1).build("fallen"));

    /** Somebody on a table who is being cut open. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Surgery>> SURGERY = ENTITIES.register("surgery",
            () -> EntityType.Builder.<com.halcyon.entity.Surgery>of(com.halcyon.entity.Surgery::new, MobCategory.MISC)
                    .sized(0.7f, 0.4f).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(1).build("surgery"));

    /** It has a theatre of its own, and never comes by itself anywhere else. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Surgeon>> SURGEON = ENTITIES.register("surgeon",
            () -> EntityType.Builder.of(com.halcyon.entity.Surgeon::new, MobCategory.MONSTER)
                    .sized(0.8f, 1.95f).eyeHeight(1.85f).clientTrackingRange(8).updateInterval(1).build("surgeon"));

    /** What it has taken, on a floor somewhere. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.limb.ArmJar>> ARM_JAR = ENTITIES.register("arm_jar",
            () -> EntityType.Builder.<com.halcyon.limb.ArmJar>of(com.halcyon.limb.ArmJar::new, MobCategory.MISC)
                    .sized(0.52f, 1.08f).fireImmune().clientTrackingRange(6).updateInterval(20).build("arm_jar"));
    /** What the doors of a lift have taken off. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.limb.Severed>> SEVERED = ENTITIES.register("severed",
            () -> EntityType.Builder.<com.halcyon.limb.Severed>of(com.halcyon.limb.Severed::new, MobCategory.MISC)
                    .sized(0.4f, 0.15f).fireImmune().clientTrackingRange(4).updateInterval(3).build("severed"));
    /** Sits in a safe room and sells things. As wide as a doorway, and it never moves. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.entity.Quartermaster>> QUARTERMASTER = ENTITIES.register("quartermaster",
            () -> EntityType.Builder.of(com.halcyon.entity.Quartermaster::new, MobCategory.MISC)
                    .sized(1.3f, 2.1f).eyeHeight(1.8f).fireImmune().clientTrackingRange(6).updateInterval(20).build("quartermaster"));

    /** Where a hallway has healed shut. It is never saved. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.halcyon.alive.Scar>> SCAR = ENTITIES.register("scar",
            () -> EntityType.Builder.<com.halcyon.alive.Scar>of(com.halcyon.alive.Scar::new, MobCategory.MISC)
                    .sized(5, 4).noSave().noSummon().fireImmune().clientTrackingRange(6).updateInterval(2).build("scar"));

    private ModEntities() {}
}
