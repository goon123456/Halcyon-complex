package com.halcyon;

import com.halcyon.command.HalcyonCommand;
import com.halcyon.compat.Corpses;
import com.halcyon.entity.Anaconda;
import com.halcyon.entity.Butcher;
import com.halcyon.entity.Echo;
import com.halcyon.entity.Ending;
import com.halcyon.entity.Glutton;
import com.halcyon.entity.Gullet;
import com.halcyon.entity.Guise;
import com.halcyon.entity.Frost;
import com.halcyon.entity.Likeness;
import com.halcyon.entity.Outgrowth;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.Nocturnal;
import com.halcyon.entity.Reef;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.VentRat;
import com.halcyon.entity.Viper;
import com.halcyon.hunt.Chill;
import com.halcyon.hunt.Burrow;
import com.halcyon.hunt.GunHits;
import com.halcyon.hunt.Noise;
import com.halcyon.hunt.Prompts;
import com.halcyon.hunt.Pulse;
import com.halcyon.hunt.Stamina;
import com.halcyon.hunt.Voices;
import com.halcyon.infection.Fits;
import com.halcyon.infection.Infection;
import com.halcyon.network.GorePayload;
import com.halcyon.network.GripPayload;
import com.halcyon.network.HearingPayload;
import com.halcyon.network.InfectionPayload;
import com.halcyon.network.PinPayload;
import com.halcyon.deco.Crawl;
import com.halcyon.item.FlashlightItem;
import com.halcyon.item.Radios;
import com.halcyon.network.CrawlPayload;
import com.halcyon.network.FlashlightPayload;
import com.halcyon.network.PressPayload;
import com.halcyon.network.RadioPayload;
import com.halcyon.network.PromptEndPayload;
import com.halcyon.network.PromptPayload;
import com.halcyon.network.StaminaPayload;
import com.halcyon.lift.Lifts;
import com.halcyon.network.LiftArrivedPayload;
import com.halcyon.network.LiftPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModEffects;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModItems;
import com.halcyon.registry.ModParticles;
import com.halcyon.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

@Mod(Halcyon.MODID)
public class Halcyon {
    public static final String MODID = "halcyon";
    public static final Logger LOGGER = LogUtils.getLogger();
    /** Whether a check is being run: only then does everything that happens go into the log. */
    public static final boolean CHECKING = System.getProperty("halcyon.shots") != null;

    public Halcyon(IEventBus modBus, ModContainer container) {
        if (CHECKING) com.halcyon.hunt.Barrel.check();
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ModEntities.ENTITIES.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModParticles.PARTICLES.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, id("annex"), () -> com.halcyon.facility.AnnexGenerator.CODEC));
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, id("scrap"), () -> com.halcyon.trade.Scrap.InBoxes.CODEC));
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, id("gear"), () -> com.halcyon.trade.Gear.InBoxes.CODEC));
        com.halcyon.facility.RuinStructure.init(); // before the next two, which it adds to
        com.halcyon.facility.SurfaceStructure.TYPES.register(modBus);
        com.halcyon.facility.SurfaceStructure.PIECES.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.ENTITIES.register(modBus);
        ModBlocks.TABS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModComponents.COMPONENTS.register(modBus);
        com.halcyon.dive.DivingSuitItem.MATERIALS.register(modBus);
        com.halcyon.item.SurgeonOutfit.MATERIALS.register(modBus);
        modBus.addListener(ModBlocks::onCapabilities);
        modBus.addListener(Halcyon::onAttributes);
        modBus.addListener(Halcyon::onSpawnPlacements);
        modBus.addListener(Halcyon::onPayloads);

        NeoForge.EVENT_BUS.addListener(Infection::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Fits::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Fits::onShoot);
        NeoForge.EVENT_BUS.addListener(Infection::onLogin);
        NeoForge.EVENT_BUS.addListener(Infection::onRespawn);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Outgrowth::onRespawn);
        NeoForge.EVENT_BUS.addListener(Infection::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(Noise::onGameEvent);
        NeoForge.EVENT_BUS.addListener(Noise::onChat);
        NeoForge.EVENT_BUS.addListener(Likeness::onChat);
        NeoForge.EVENT_BUS.addListener(Likeness::onLogout);
        NeoForge.EVENT_BUS.addListener(Pulse::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Crawl::onTick);
        NeoForge.EVENT_BUS.addListener(FlashlightItem::onTick);
        NeoForge.EVENT_BUS.addListener(Radios::onTick);
        NeoForge.EVENT_BUS.addListener(Radios::onLogout);
        NeoForge.EVENT_BUS.addListener(Radios::onStopped);
        NeoForge.EVENT_BUS.addListener(Lifts::onTick);
        NeoForge.EVENT_BUS.addListener(Lifts::onStarted);
        NeoForge.EVENT_BUS.addListener(Lifts::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.lift.Meltdown::onJoin);
        NeoForge.EVENT_BUS.addListener(com.halcyon.lift.Escape::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.lift.Escape::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.lift.Escape::onLeave);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onChunk);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onDig);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onHit);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onPiston);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onBreak);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onMob);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Annex::onExplosion);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Keys::onDrop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Keys::onClose);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.halcyon.facility.Keys::onDeath); // once it is sure
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Keys::onLeave);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Keys::onStopping);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.halcyon.entity.Worn::onDeath); // once it is sure
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.halcyon.entity.Host::onDeath);
        NeoForge.EVENT_BUS.addListener(VentRat::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Burrow::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Stamina::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Stamina::onRespawn);
        NeoForge.EVENT_BUS.addListener(Chill::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Chill::onRespawn);
        NeoForge.EVENT_BUS.addListener(com.halcyon.hunt.Heat::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.hunt.Heat::onRespawn);
        NeoForge.EVENT_BUS.addListener(Voices::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Prompts::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Prompts::onLogout);
        NeoForge.EVENT_BUS.addListener(Prompts::onHurt);
        NeoForge.EVENT_BUS.addListener(Echo::onMount);
        NeoForge.EVENT_BUS.addListener(Butcher::onMount);
        NeoForge.EVENT_BUS.addListener(Butcher::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Surgeon::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onShoot);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onReload);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onUse);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onSwap);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onDig);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.limb.Arms::onStrike);
        NeoForge.EVENT_BUS.addListener(Swallower::onMount);
        NeoForge.EVENT_BUS.addListener(Swallower::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Hollow::onMount);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Hollow::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Hollow::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Indoors::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Indoors::onJoin);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Indoors::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Airdrops::onTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Airdrops::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Skins::onTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Skins::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Lodger::onMount);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Lodgings::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Lodger::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Lodger::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Bound::onMount);
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Bound::onHurt);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, com.halcyon.entity.Bound::onLogout); // before how long the eggs have left is written down
        NeoForge.EVENT_BUS.addListener(com.halcyon.entity.Surgery::onUse);
        NeoForge.EVENT_BUS.addListener(com.halcyon.infection.Drip::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.halcyon.graft.Grafts::onDeath);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, com.halcyon.graft.Grafts::onDrops);
        NeoForge.EVENT_BUS.addListener(com.halcyon.graft.Grafts::onClone);
        NeoForge.EVENT_BUS.addListener(com.halcyon.graft.Grafts::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.graft.Grafts::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.graft.Grafts::onHeal);
        NeoForge.EVENT_BUS.addListener(com.halcyon.hunt.Clutch::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.hunt.Clutch::onLogin);
        NeoForge.EVENT_BUS.addListener(com.halcyon.hunt.Clutch::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Lodgings::onTick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, com.halcyon.facility.Trials::onUse);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Lodgings::onUse);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Tasks::onUse);
        NeoForge.EVENT_BUS.addListener(com.halcyon.repair.Repairs::onHurt);
        NeoForge.EVENT_BUS.addListener(com.halcyon.repair.Repairs::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.repair.Repairs::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.donor.Donations::onPlayer);
        NeoForge.EVENT_BUS.addListener(com.halcyon.donor.Donations::onStop);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Lodgings::onHit);
        NeoForge.EVENT_BUS.addListener(com.halcyon.facility.Lodgings::onShot);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Ending::onBlow);
        NeoForge.EVENT_BUS.addListener(com.halcyon.dive.Diving::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(com.halcyon.dive.Diving::onShoot);
        com.halcyon.facility.Deep.join();
        NeoForge.EVENT_BUS.addListener(com.halcyon.alive.Living::onLogin);
        NeoForge.EVENT_BUS.addListener(com.halcyon.alive.Living::onLogout);
        NeoForge.EVENT_BUS.addListener(com.halcyon.alive.Living::onShot);
        NeoForge.EVENT_BUS.addListener(com.halcyon.alive.Living::onStrike);
        NeoForge.EVENT_BUS.addListener(GunHits::onFire);
        NeoForge.EVENT_BUS.addListener(GunHits::onHit);
        Corpses.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(HalcyonCommand::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.INKHOUND.get(), Inkhound.createAttributes().build());
        event.put(ModEntities.SEEPER.get(), Seeper.createAttributes().build());
        event.put(ModEntities.MOTH.get(), Moth.createAttributes().build());
        event.put(ModEntities.ECHO.get(), Echo.createAttributes().build());
        event.put(ModEntities.VIPER.get(), Viper.createAttributes().build());
        event.put(ModEntities.ROSEMAW.get(), Rosemaw.createAttributes().build());
        event.put(ModEntities.NOCTURNAL.get(), Nocturnal.createAttributes().build());
        event.put(ModEntities.REEF.get(), Reef.createAttributes().build());
        event.put(ModEntities.ANACONDA.get(), Anaconda.createAttributes().build());
        event.put(ModEntities.GULLET.get(), Gullet.createAttributes().build());
        event.put(ModEntities.GLUTTON.get(), Glutton.createAttributes().build());
        event.put(ModEntities.GUISE.get(), Guise.createAttributes().build());
        event.put(ModEntities.FROST.get(), Frost.createAttributes().build());
        event.put(ModEntities.LIKENESS.get(), Likeness.createAttributes().build());
        event.put(ModEntities.OUTGROWTH.get(), Outgrowth.createAttributes().build());
        event.put(ModEntities.PROCTOR.get(), com.halcyon.entity.Proctor.createAttributes().build());
        event.put(ModEntities.CALLUS.get(), com.halcyon.entity.Callus.createAttributes().build());
        event.put(ModEntities.CAST.get(), com.halcyon.entity.Cast.createAttributes().build());
        com.halcyon.mixin.RangedAttributeMixin most = (com.halcyon.mixin.RangedAttributeMixin) net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value();
        if (((net.minecraft.world.entity.ai.attributes.RangedAttribute) net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()).getMaxValue() < 20000) most.halcyon$setMaxValue(20000); // it stops at 1024
        event.put(ModEntities.PAUNCH.get(), com.halcyon.entity.Paunch.createAttributes().build());
        event.put(ModEntities.LITTER.get(), com.halcyon.entity.Litter.createAttributes().build());
        event.put(ModEntities.DOG.get(), com.halcyon.entity.Dog.createAttributes().build());
        event.put(ModEntities.MOLT.get(), com.halcyon.entity.Molt.createAttributes().build());
        event.put(ModEntities.HUSK.get(), com.halcyon.entity.Husk.createAttributes().build());
        event.put(ModEntities.WARD.get(), com.halcyon.entity.Ward.createAttributes().build());
        event.put(ModEntities.PATIENT.get(), com.halcyon.entity.Patient.createAttributes().build());
        event.put(ModEntities.LONG_MAN.get(), com.halcyon.entity.LongMan.createAttributes().build());
        event.put(ModEntities.CUD.get(), com.halcyon.entity.Cud.createAttributes().build());
        event.put(ModEntities.BROOD_MOTHER.get(), com.halcyon.entity.BroodMother.createAttributes().build());
        event.put(ModEntities.CRAWLER.get(), com.halcyon.entity.Crawler.createAttributes().build());
        event.put(ModEntities.BROOD_HOST.get(), com.halcyon.entity.Host.createAttributes().build());
        event.put(ModEntities.VENT_RAT.get(), VentRat.createAttributes().build());
        event.put(ModEntities.FATHOM.get(), com.halcyon.entity.Fathom.createAttributes().build());
        event.put(ModEntities.CLINGER.get(), com.halcyon.entity.Clinger.createAttributes().build());
        event.put(ModEntities.WEAVER.get(), com.halcyon.entity.Weaver.createAttributes().build());
        event.put(ModEntities.WEAVERLING.get(), com.halcyon.entity.Weaverling.createAttributes().build());
        event.put(ModEntities.SURGEON.get(), com.halcyon.entity.Surgeon.createAttributes().build());
        event.put(ModEntities.HOLLOW.get(), com.halcyon.entity.Hollow.createAttributes().build());
        event.put(ModEntities.LODGER.get(), com.halcyon.entity.Lodger.createAttributes().build());
        event.put(ModEntities.QUARTERMASTER.get(), com.halcyon.entity.Quartermaster.createAttributes().build());
    }

    private static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(ModEntities.INKHOUND.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Inkhound::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.SEEPER.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Seeper::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.MOTH.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Moth::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.ECHO.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Echo::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.VIPER.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Viper::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.ROSEMAW.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Rosemaw::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.NOCTURNAL.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Butcher::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.REEF.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Butcher::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.ANACONDA.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Swallower::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.GULLET.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Swallower::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.GLUTTON.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Swallower::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.GUISE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Guise::canSpawnInTheOpen, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.LIKENESS.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Likeness::canSpawnBelow, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private static void onPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(com.halcyon.network.FlightPayload.TYPE, com.halcyon.network.FlightPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.AirdropRenderer.flight(p)));
        registrar.playToClient(InfectionPayload.TYPE, InfectionPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Senses.infection(p.level())));
        registrar.playToClient(PinPayload.TYPE, PinPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Senses.pinned(p.hound())));
        registrar.playToClient(GorePayload.TYPE, GorePayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Senses.gore(p.amount())));
        registrar.playToClient(HearingPayload.TYPE, HearingPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Senses.hearing(p.pulse(), p.ringing())));
        registrar.playToClient(PromptPayload.TYPE, PromptPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.PromptHud.show(p)));
        registrar.playToClient(PromptEndPayload.TYPE, PromptEndPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.PromptHud.end(p.id(), p.outcome(), p.stuck())));
        registrar.playToClient(GripPayload.TYPE, GripPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.PromptHud.loose(p.loose())));
        registrar.playToClient(StaminaPayload.TYPE, StaminaPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Panting.set(p.left(), p.winded())));
        registrar.playToClient(com.halcyon.network.HeldPayload.TYPE, com.halcyon.network.HeldPayload.CODEC, (payload, context) -> com.halcyon.facility.Annex.held(payload.pos()));
        registrar.playToClient(LiftPayload.TYPE, LiftPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.LiftRide.on(p)));
        registrar.playToClient(com.halcyon.network.BoardingPayload.TYPE, com.halcyon.network.BoardingPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.BoardingView.on(p)));
        registrar.playToClient(com.halcyon.network.RushPayload.TYPE, com.halcyon.network.RushPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.RushView.on(p)));
        registrar.playToClient(com.halcyon.network.PartingPayload.TYPE, com.halcyon.network.PartingPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.PartingView.on(p)));
        registrar.playToClient(com.halcyon.network.ShowingPayload.TYPE, com.halcyon.network.ShowingPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.ShowingView.on(p)));
        registrar.playToClient(com.halcyon.network.AnnexEndPayload.TYPE, com.halcyon.network.AnnexEndPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Daylight.on(p)));
        registrar.playToServer(com.halcyon.network.RepairTouchPayload.TYPE, com.halcyon.network.RepairTouchPayload.CODEC, com.halcyon.repair.Repairs::onTouch);
        registrar.playToServer(com.halcyon.network.DonorPayload.TYPE, com.halcyon.network.DonorPayload.CODEC, com.halcyon.donor.Donations::onHold);
        registrar.playToServer(LiftArrivedPayload.TYPE, LiftArrivedPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> Lifts.arrived((net.minecraft.server.level.ServerPlayer) c.player())));
        registrar.playToClient(com.halcyon.network.ShopPayload.TYPE, com.halcyon.network.ShopPayload.CODEC,
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.Stall.on(p)));
        registrar.playToClient(com.halcyon.network.GoopPayload.TYPE, com.halcyon.network.GoopPayload.CODEC, (p, c) -> c.enqueueWork(() -> com.halcyon.client.Goop.on(p)));
        registrar.playToServer(com.halcyon.network.DealPayload.TYPE, com.halcyon.network.DealPayload.CODEC, com.halcyon.entity.Quartermaster::onDeal);
        registrar.playBidirectional(com.halcyon.network.SurgeryPayload.TYPE, com.halcyon.network.SurgeryPayload.CODEC, new net.neoforged.neoforge.network.handling.DirectionalPayloadHandler<>(
                (p, c) -> c.enqueueWork(() -> com.halcyon.client.SurgeryView.on(p)), com.halcyon.entity.Surgery::onAct));
        registrar.playToClient(com.halcyon.network.FleshPayload.TYPE, com.halcyon.network.FleshPayload.CODEC, (p, c) -> c.enqueueWork(() -> com.halcyon.client.FleshRenderer.on(p)));
        registrar.playToClient(com.halcyon.network.WoundPayload.TYPE, com.halcyon.network.WoundPayload.CODEC, (p, c) -> c.enqueueWork(() -> com.halcyon.client.FleshRenderer.on(p)));
        registrar.playToServer(com.halcyon.network.GraftPayload.TYPE, com.halcyon.network.GraftPayload.CODEC, com.halcyon.graft.Grafts::onKey);
        registrar.playToServer(com.halcyon.network.HidePayload.TYPE, com.halcyon.network.HidePayload.CODEC, com.halcyon.entity.Hideout::on);
        registrar.playToServer(PressPayload.TYPE, PressPayload.CODEC, Prompts::onPress);
        registrar.playToServer(CrawlPayload.TYPE, CrawlPayload.CODEC, Crawl::onPush);
        registrar.playToServer(FlashlightPayload.TYPE, FlashlightPayload.CODEC, FlashlightItem::onKey);
        registrar.playToServer(com.halcyon.network.BarrelPayload.TYPE, com.halcyon.network.BarrelPayload.CODEC, com.halcyon.hunt.Barrel::onPayload);
        registrar.playToServer(RadioPayload.TYPE, RadioPayload.CODEC, Radios::onKey);
    }
}
