package com.halcyon.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** A petal, rocking as it falls, that lies where it lands for a while. A trail of them means something is walking there. */
public final class PetalParticle extends TextureSheetParticle {
    private final float phase, full;

    private PetalParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        xd = dx;
        yd = dy;
        zd = dz;
        friction = 0.92f;
        gravity = 0.045f;
        lifetime = 180 + random.nextInt(140);
        quadSize = 0.035f + random.nextFloat() * 0.03f;
        phase = random.nextFloat() * Mth.TWO_PI;
        roll = oRoll = phase;
        full = 0.95f;
        float shade = 0.6f + random.nextFloat() * 0.4f;
        setColor(shade, shade, shade);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        if (!onGround) {
            roll += 0.07f * Mth.sin(age * 0.16f + phase);
            xd += Mth.sin(age * 0.17f + phase) * 0.0022;
            zd += Mth.cos(age * 0.14f + phase) * 0.0022;
        }
        alpha = full * Math.min(1, (lifetime - age) / 40f);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public PetalParticle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new PetalParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
