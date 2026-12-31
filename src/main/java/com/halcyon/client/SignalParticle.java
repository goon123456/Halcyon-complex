package com.halcyon.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Orange smoke, to be seen from far away: it climbs high, leans with the wind and spreads until nothing is left of it. */
public final class SignalParticle extends TextureSheetParticle {
    private final float full, turn, shade;

    private SignalParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        xd = dx;
        yd = dy;
        zd = dz;
        hasPhysics = false;
        friction = 1;
        lifetime = 230 + random.nextInt(130);
        quadSize = 0.22f + random.nextFloat() * 0.12f;
        full = 0.55f + random.nextFloat() * 0.2f;
        turn = (random.nextFloat() - 0.5f) * 0.025f;
        shade = 0.72f + random.nextFloat() * 0.28f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        look();
    }

    private void look() {
        float t = age / (float) lifetime, pale = Math.min(1, t * 1.3f);
        setColor((0.88f - 0.14f * pale) * shade, (0.26f + 0.26f * pale) * shade, (0.07f + 0.31f * pale) * shade);
        alpha = full * Math.min(1, (age + 1) / 5f) * (1 - t) * (1 - 0.35f * t);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += turn;
        quadSize += 0.0135f * (1 - 0.5f * age / lifetime);
        yd = Math.max(0.05, yd * 0.993);
        xd = Mth.lerp(0.012, xd, 0.052);
        zd = Mth.lerp(0.012, zd, 0.021);
        look();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public SignalParticle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new SignalParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
