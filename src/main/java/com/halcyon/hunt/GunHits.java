package com.halcyon.hunt;

import com.halcyon.entity.Butcher;
import com.halcyon.entity.Echo;
import com.halcyon.entity.EchoPart;
import com.halcyon.entity.HoundPart;
import com.halcyon.entity.Inkhound;
import com.halcyon.entity.Moth;
import com.halcyon.entity.MothPart;
import com.halcyon.entity.Rosemaw;
import com.halcyon.entity.Seeper;
import com.halcyon.entity.SeeperPart;
import com.halcyon.entity.Swallower;
import com.halcyon.entity.SwallowerPart;
import com.halcyon.entity.Viper;
import com.halcyon.entity.ViperPart;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.resource.modifier.custom.SilenceModifier;
import it.unimi.dsi.fastutil.Pair;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.LogicalSide;

/** What bullets from Timeless and Classics do: wake everything in earshot, and take the hound apart. */
public final class GunHits {
    private GunHits() {}

    /** How far a shot is heard, and how far one through a silencer. */
    public static final double LOUD = 64, QUIET = 16;

    public static void onFire(GunFireEvent event) {
        if (event.getLogicalSide() == LogicalSide.SERVER && event.getShooter().level() instanceof ServerLevel level)
            Noise.emit(level, event.getShooter().position(), silenced(event.getShooter(), event.getGunItemStack()) ? QUIET : LOUD, event.getShooter());
    }

    /** Whether what they fire has a silencer on it, or is silent as it comes. A quiet shot does not carry, and does not deafen an Echo either. */
    public static boolean silenced(LivingEntity shooter, ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun == null) return false;
        try { // what Timeless and Classics itself goes by
            var cache = IGunOperator.fromLivingEntity(shooter).getCacheProperty();
            Pair<Integer, Boolean> silence = cache == null ? null : cache.getCache(SilenceModifier.ID);
            if (silence != null && silence.right()) return true;
        } catch (RuntimeException | LinkageError ignored) {}
        return silences(gun.getAttachmentId(stack, AttachmentType.MUZZLE)) || silences(gun.getBuiltInAttachmentId(stack, AttachmentType.MUZZLE))
                || SILENT.matcher(gun.getGunId(stack).getPath()).find();
    }

    /** Guns with a silencer for a barrel. Nothing in a pack says so but their names. */
    private static final Pattern SILENT = Pattern.compile("silence|suppress|_sup(_|$)|welrod");

    /** Whatever it is called, its pack says what it does. */
    private static boolean silences(ResourceLocation part) {
        if (part == null) return false;
        if (part.getPath().contains("silencer")) return true;
        return TimelessAPI.getCommonAttachmentIndex(part).map(index -> index.getData()).map(data -> data.getModifier().get(SilenceModifier.ID))
                .map(does -> does.getValue() instanceof Pair<?, ?> pair && Boolean.TRUE.equals(pair.right())).orElse(false);
    }

    public static void onHit(EntityHurtByGunEvent.Pre event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) return;
        Entity hurt = event.getHurtEntity();
        if (hurt == null) return;
        if (Firepower.ours(hurt)) { // guns of other packs can be anything
            event.setBaseAmount(event.getBaseAmount() * Firepower.share(event.getGunId()));
            event.setHeadshotMultiplier(Math.min(event.getHeadshotMultiplier(), Firepower.HEAD));
        }
        Inkhound hound = hurt instanceof Inkhound h ? h : hurt instanceof HoundPart p ? p.getParent() : null;
        Seeper seeper = hurt instanceof Seeper s ? s : hurt instanceof SeeperPart p ? p.getParent() : null;
        Moth moth = hurt instanceof Moth m ? m : hurt instanceof MothPart p ? p.getParent() : null;
        Echo echo = hurt instanceof Echo e ? e : hurt instanceof EchoPart p ? p.getParent() : null;
        Viper viper = hurt instanceof Viper v ? v : hurt instanceof ViperPart p ? p.getParent() : null;
        Rosemaw rose = hurt instanceof Rosemaw r ? r : null;
        if ((hurt instanceof com.halcyon.entity.BroodPart p ? p.getParent() : hurt) instanceof Butcher butcher) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            float share = butcher.shot(event.getBullet().position(), dir.normalize());
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        if ((hurt instanceof com.halcyon.entity.TitanPart p ? p.getParent() : hurt) instanceof com.halcyon.entity.Titan titan) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            float share = titan.shot(event.getBullet().position(), dir.normalize());
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        Entity whose = hurt instanceof com.halcyon.entity.PaunchPart p ? p.getParent() : hurt;
        if (whose instanceof com.halcyon.entity.Paunch || whose instanceof com.halcyon.entity.Cud) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            dir = dir.normalize();
            float share = whose instanceof com.halcyon.entity.Paunch paunch ? paunch.shot(event.getBullet().position(), dir) : ((com.halcyon.entity.Cud) whose).shot(event.getBullet().position(), dir);
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        if (hurt instanceof com.halcyon.entity.Hollow hollow) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            float share = hollow.shot(event.getBullet().position(), dir.normalize());
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        if (hurt instanceof com.halcyon.entity.Lodger lodger) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            float share = lodger.shot(event.getBullet().position(), dir.normalize());
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        if ((hurt instanceof SwallowerPart p ? p.getParent() : hurt) instanceof Swallower swallower) {
            Vec3 dir = event.getBullet().getDeltaMovement();
            if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
            float share = swallower.shot(event.getBullet().position(), dir.normalize());
            event.setHeadshot(share > 1);
            event.setBaseAmount(event.getBaseAmount() * Math.min(1, share));
            return;
        }
        if (rose == null && hound == null && seeper == null && moth == null && echo == null && viper == null) return;
        Entity bullet = event.getBullet();
        Vec3 dir = bullet.getDeltaMovement();
        if (dir.lengthSqr() < 1e-6 && event.getAttacker() != null) dir = event.getAttacker().getViewVector(1f);
        if (seeper != null) { // most of it is not there to be hit
            event.setBaseAmount(event.getBaseAmount() * seeper.shot(bullet.position(), dir.normalize(), event.getAttacker()));
            event.setHeadshot(false);
            return;
        }
        if (moth != null) { // a hole in a wing does not hurt it much, but it cannot vanish on torn wings
            Moth.Zone zone = moth.shot(event.getBaseAmount(), bullet.position(), dir.normalize(), event.getAttacker());
            event.setHeadshot(zone == Moth.Zone.HEAD);
            if (zone == Moth.Zone.WING) event.setBaseAmount(event.getBaseAmount() * 0.15f);
            return;
        }
        if (echo != null) { // torn wings keep it on the ground, and a hit in the ear leaves it deaf for a while
            Echo.Zone zone = echo.shot(event.getBaseAmount(), bullet.position(), dir.normalize(), event.getAttacker());
            event.setHeadshot(zone == Echo.Zone.HEAD);
            if (zone == Echo.Zone.WING) event.setBaseAmount(event.getBaseAmount() * 0.2f);
            else if (zone == Echo.Zone.EAR) event.setBaseAmount(event.getBaseAmount() * 0.6f);
            return;
        }
        if (viper != null) { // there is a great deal of it, and not much of that matters. Shot in the head as it strikes, it drops
            Viper.Zone zone = viper.shot(bullet.position(), dir.normalize());
            event.setHeadshot(zone == Viper.Zone.HEAD);
            if (zone != Viper.Zone.HEAD) event.setBaseAmount(event.getBaseAmount() * (zone == Viper.Zone.HOOD ? 0.8f : 0.55f));
            return;
        }
        if (rose != null) { // closed, its head is only petals. Open, that is the inside of it, and it lets go of whatever it was doing
            boolean open = rose.isOpen();
            Rosemaw.Zone zone = rose.shot(bullet.position(), dir.normalize(), event.getAttacker());
            event.setHeadshot(zone == Rosemaw.Zone.HEAD && open);
            if (zone != Rosemaw.Zone.HEAD) event.setBaseAmount(event.getBaseAmount() * 0.8f);
            else if (open) rose.shotOpen();
            return;
        }
        BodyZone zone = BodyZone.along(hound, bullet.position(), dir.normalize());
        event.setHeadshot(zone == BodyZone.HEAD);
        event.setBaseAmount(event.getBaseAmount() * zone.damage);
        hound.shot(zone, event.getBaseAmount(), dir.normalize());
    }
}
