package com.halcyon.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** What comes off the Moth: single scales that catch the light as they turn, and slow banks of dust. */
public final class DustParticle extends TextureSheetParticle {
    private final boolean haze;
    private final float turn, phase;
    private float full;
    private boolean hot;

    DustParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean haze) {
        super(level, x, y, z);
        this.haze = haze;
        pickSprite(sprites);
        xd = dx;
        yd = dy;
        zd = dz;
        hasPhysics = !haze;
        friction = haze ? 0.93f : 0.90f;
        gravity = haze ? 0.0015f : 0.012f + random.nextFloat() * 0.012f;
        lifetime = haze ? 60 + random.nextInt(50) : 50 + random.nextInt(70);
        quadSize = haze ? 0.55f + random.nextFloat() * 0.5f : 0.005f + random.nextFloat() * 0.009f;
        full = haze ? 0.20f + random.nextFloat() * 0.10f : 0.9f;
        turn = (random.nextFloat() - 0.5f) * (haze ? 0.02f : 0.35f);
        phase = random.nextFloat() * Mth.TWO_PI;
        roll = oRoll = phase;
        float shade = 0.75f + random.nextFloat() * 0.25f;
        setColor(0.86f * shade, 0.77f * shade, 0.70f * shade);
        alpha = 0;
    }

    /** The same, of ice or of breath. */
    DustParticle cold() {
        float shade = 0.85f + random.nextFloat() * 0.15f;
        setColor(0.86f * shade, 0.94f * shade, shade);
        if (haze) {
            quadSize = 0.09f + random.nextFloat() * 0.10f;
            lifetime = 16 + random.nextInt(14);
            full = 0.5f;
            gravity = -0.004f;
        } else {
            quadSize = 0.007f + random.nextFloat() * 0.012f;
            gravity = 0.006f + random.nextFloat() * 0.01f;
        }
        return this;
    }

    /** A drop of metal. It falls, and goes from yellow to a dark red on the way. */
    DustParticle hot() {
        quadSize = 0.012f + random.nextFloat() * 0.022f;
        lifetime = 14 + random.nextInt(26);
        gravity = 0.35f + random.nextFloat() * 0.35f;
        friction = 0.97f;
        full = 1;
        hot = true;
        setColor(1, 0.72f, 0.28f);
        return this;
    }

    /** Water, all at once. */
    DustParticle steam() {
        float shade = 0.80f + random.nextFloat() * 0.18f;
        setColor(shade, shade, shade);
        quadSize = 0.35f + random.nextFloat() * 0.45f;
        lifetime = 30 + random.nextInt(34);
        gravity = -0.03f - random.nextFloat() * 0.03f;
        full = 0.30f + random.nextFloat() * 0.18f;
        return this;
    }

    @Override
    protected int getLightColor(float partial) {
        return hot ? 0xF000F0 : super.getLightColor(partial);
    }

    @Override
    public void tick() {
        super.tick();
        if (hot) {
            float left = 1 - age / (float) lifetime;
            setColor(0.35f + 0.65f * left, 0.05f + 0.67f * left * left, 0.02f + 0.26f * left * left * left);
        }
        oRoll = roll;
        roll += turn;
        xd += Mth.sin(age * 0.11f + phase) * 0.0007;
        zd += Mth.cos(age * 0.09f + phase) * 0.0007;
        if (haze) quadSize += 0.006f;
        float t = age / (float) lifetime, in = Math.min(1, age / (haze ? 8f : 2f));
        alpha = full * in * (1 - t * t) * (haze ? 1 : 0.55f + 0.45f * Mth.sin(age * 0.5f + phase));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites, boolean haze) implements ParticleProvider<SimpleParticleType> {
        @Override
        public DustParticle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new DustParticle(level, x, y, z, dx, dy, dz, sprites, haze);
        }
    }
}
