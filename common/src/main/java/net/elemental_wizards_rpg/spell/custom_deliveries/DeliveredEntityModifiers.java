package net.elemental_wizards_rpg.spell.custom_deliveries;

import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.SpellModifiers;

/** Sum of the spell modifiers that shape the delivered entities. */
public record DeliveredEntityModifiers(int extraCount, float scale, float extraSeconds) {
    private static final float MIN_SCALE = 0.1F;

    public static DeliveredEntityModifiers of(LivingEntity caster, RegistryEntry<Spell> spellEntry, SpellExecution.ImpactContext context) {
        var extraCount = 0;
        var scale = 1F;
        var extraSeconds = 0F;
        for (var modifier : SpellModifiers.of(caster, spellEntry, context.chargeModifier())) {
            if (modifier.projectile_launch != null) {
                extraCount += modifier.projectile_launch.extra_launch_count;
            }
            scale += modifier.projectile_scale_multiply;
            extraSeconds += modifier.spawn_duration_add;
        }
        return new DeliveredEntityModifiers(Math.max(0, extraCount), Math.max(MIN_SCALE, scale), extraSeconds);
    }

    public int lifetimeTicks(float baseSeconds) {
        return Math.max(1, Math.round((baseSeconds + extraSeconds) * 20F));
    }

    /** 0 for the first entity, the following ones alternate right and left of it. */
    public static float fanYaw(int index, float stepDegrees) {
        var side = index % 2 == 0 ? 1 : -1;
        return side * ((index + 1) / 2) * stepDegrees;
    }
}
