package net.elemental_wizards_rpg.spell.custom_deliveries;

import net.elemental_wizards_rpg.entity.TidalWaveEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.event.SpellHandlers;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.delivery.EntityPlacements;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class TidalWaveDelivery implements SpellHandlers.CustomDelivery {
    private static final float LIFETIME_SECONDS = 4F;
    private static final float FAN_STEP_DEGREES = 20F;

    @Override
    public boolean onSpellDelivery(World world, RegistryEntry<Spell> spellEntry, LivingEntity caster,
                                   List<SpellExecution.DeliveryTarget> targets, SpellExecution.ImpactContext context,
                                   @Nullable Vec3d targetLocation) {
        if (world.isClient()) return false;
        var modifiers = DeliveredEntityModifiers.of(caster, spellEntry, context);
        for (int i = 0; i <= modifiers.extraCount(); i++) {
            var entity = new TidalWaveEntity(TidalWaveEntity.ENTITY_TYPE, world);
            EntityPlacements.applyEntityPlacement(entity, caster, caster.getPos(), new Spell.EntityPlacement());
            entity.launch(caster, spellEntry, context, caster.getYaw() + DeliveredEntityModifiers.fanYaw(i, FAN_STEP_DEGREES),
                    modifiers.lifetimeTicks(LIFETIME_SECONDS), modifiers.scale());
            world.spawnEntity(entity);
        }
        return true;
    }
}
