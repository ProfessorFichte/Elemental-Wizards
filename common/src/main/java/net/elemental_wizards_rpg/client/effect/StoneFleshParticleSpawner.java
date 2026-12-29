package net.elemental_wizards_rpg.client.effect;

import net.minecraft.entity.LivingEntity;
import com.mrpg_lib.compat.spell_engine.particle.MoreSpellParticles;
import net.spell_engine.api.effect.CustomParticleStatusEffect;
import net.spell_engine.api.spell.fx.ParticleGroup;
import net.spell_engine.api.spell.fx.ParticleGroupBuilder;
import net.spell_engine.api.spell.fx.ParticleGroupBuilder.Batches;
import net.spell_engine.fx.ParticleHelper;

public class StoneFleshParticleSpawner implements CustomParticleStatusEffect.Spawner {

    public static final ParticleGroup particles = ParticleGroupBuilder.of(MoreSpellParticles.STONE_PARTICLE)
            .batch(b -> b.shape(ParticleGroup.Shape.PIPE).widthFactor(2F)
                    .count(1F).chance(0.5F).speed(0.001F, 0.1F)
                    .verticalOrigin(Batches.FEET).extent(0.5F));

    @Override
    public void spawnParticles(LivingEntity livingEntity, int amplifier) {
        var world = livingEntity.getWorld();
        if (world.isClient) {
            var scaledParticles = particles.copy();
            // A count below 1 is read as an emission period, not as a probability.
            // So the fraction goes into `chance` and the count only holds the whole part.
            float v1Count = 0.5F * (amplifier + 1);
            if (v1Count < 1F) {
                scaledParticles.batch.count(1F).chance(v1Count);
            } else {
                scaledParticles.batch.count(v1Count).chance(1F);
            }
            scaledParticles.batch.max_speed *= livingEntity.getScaleFactor();
            ParticleHelper.play(world, livingEntity, scaledParticles);
        }
    }
}
