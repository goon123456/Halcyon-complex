package com.halcyon.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** What a flare spits out: white-hot specks that redden as they fall, and smoke that is red only as long as the fire lights it. */
public final class FlareParticle extends TextureSheetParticle {
    private final boolean smoke;
    private final float full, turn;

    private FlareParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean smoke) {
        super(level, x, y, z);
        this.smoke = smoke;
        pickSprite(sprites);
        xd = dx;
        yd = dy;
        zd = dz;
        friction = smoke ? 0.95f : 0.93f;
        gravity = smoke ? -0.02f : 0.45f;
        hasPhysics = !smoke;
        lifetime = smoke ? 45 + random.nextInt(35) : 6 + random.nextInt(14);
        quadSize = smoke ? 0.07f + random.nextFloat() * 0.05f : 0.011f + random.nextFloat() * 0.013f;
        full = smoke ? 0.20f + random.nextFloat() * 0.08f : 1;
        turn = (random.nextFloat() - 0.5f) * 0.06f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        shade();
    }

    private void shade() {
        float t = age / (float) lifetime;
        if (smoke) {
            float lit = (1 - Math.min(1, t * 2.2f)) * (1 - Math.min(1, t * 2.2f));
            setColor(0.20f + 0.75f * lit, 0.17f + 0.06f * lit, 0.17f + 0.02f * lit);
            alpha = full * Math.min(1, (age + 1) / 4f) * (1 - t);
        } else {
            setColor(1, Mth.clamp(1.05f - 1.0f * t, 0, 1), Mth.clamp(0.85f - 1.7f * t, 0, 1));
            alpha = 1 - t * t * t;
        }
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += turn;
        if (smoke) quadSize += 0.009f;
        shade();
    }

    @Override
    protected int getLightColor(float partial) {
        if (!smoke) return 0xF000F0;
        int around = super.getLightColor(partial), own = (int) (240 * (1 - Math.min(1, age * 2.2f / lifetime))) & 0xF0;
        return around & 0xFF0000 | Math.max(around & 0xFF, own);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites, boolean smoke) implements ParticleProvider<SimpleParticleType> {
        @Override
        public FlareParticle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new FlareParticle(level, x, y, z, dx, dy, dz, sprites, smoke);
        }
    }
}
