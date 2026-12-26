package net.elemental_wizards_rpg.effect;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;
import com.mrpg_lib.compat.spell_engine.particle.MoreSpellParticles;
import net.minecraft.server.world.ServerWorld;


public class CleansingWaterEffect extends StatusEffect {
    public CleansingWaterEffect(StatusEffectCategory statusEffectCategory, int color) {
        super(statusEffectCategory, color);
    }


    public boolean applyUpdateEffect(LivingEntity pLivingEntity, int pAmplifier) {
        World world = pLivingEntity.getEntityWorld();

        if (pLivingEntity.getHealth() < pLivingEntity.getMaxHealth()) {
            pLivingEntity.heal(1.0F);
        }
        if(pLivingEntity.isOnFire()){
            pLivingEntity.playSound(SoundEvents.BLOCK_FIRE_EXTINGUISH,2,1);
            if(world.isClient){
                world.addParticle(MoreSpellParticles.WATER_MIST.type(),1,1,1,2,2,2);
                world.addParticle(ParticleTypes.LARGE_SMOKE,1,1,1,2,2,2);
            }else{
                if (world instanceof ServerWorld serverWorld) {
                    serverWorld.spawnParticles(MoreSpellParticles.WATER_MIST.type(),pLivingEntity.getX(),pLivingEntity.getBodyY(0.5),pLivingEntity.getZ(),10,0.3,0.5,0.3,0.05);
                    serverWorld.spawnParticles(ParticleTypes.LARGE_SMOKE,pLivingEntity.getX(),pLivingEntity.getBodyY(0.5),pLivingEntity.getZ(),4,0.3,0.5,0.3,0.02);
                }
            }
            pLivingEntity.extinguish();
        }
        if(pLivingEntity.isInLava()){
            if(world.isClient){
                world.addParticle(MoreSpellParticles.WATER_MIST.type(),1,1,1,2,2,2);
                world.addParticle(ParticleTypes.LARGE_SMOKE,1,1,1,2,2,2);
            }else{
                if (world instanceof ServerWorld serverWorld) {
                    serverWorld.spawnParticles(MoreSpellParticles.WATER_MIST.type(),pLivingEntity.getX(),pLivingEntity.getBodyY(0.5),pLivingEntity.getZ(),10,0.3,0.5,0.3,0.05);
                    serverWorld.spawnParticles(ParticleTypes.LARGE_SMOKE,pLivingEntity.getX(),pLivingEntity.getBodyY(0.5),pLivingEntity.getZ(),4,0.3,0.5,0.3,0.02);
                }
            }
            pLivingEntity.playSound(SoundEvents.BLOCK_FIRE_EXTINGUISH,2,1);
            pLivingEntity.removeStatusEffect(ElementalEffects.getEntry(ElementalEffects.CLEANSING_WATER));
        }
        return true;
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        int i;
        i = 40 >> amplifier;
        if (i > 0) {
            return duration % i == 0;
        } else {
            return true;
        }
    }
}
