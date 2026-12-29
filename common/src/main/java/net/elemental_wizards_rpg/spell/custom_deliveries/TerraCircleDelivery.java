package net.elemental_wizards_rpg.spell.custom_deliveries;

import net.elemental_wizards_rpg.entity.TerraStoneEntity;
import net.elemental_wizards_rpg.spell.ElementalSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.event.SpellHandlers;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.delivery.EntityPlacements;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class TerraCircleDelivery implements SpellHandlers.CustomDelivery {
    private static final float LIFETIME_SECONDS = 8F;
    private static final int STONE_COUNT = 11;
    private static final float RADIUS = 3F;

    @Override
    public boolean onSpellDelivery(World world, RegistryEntry<Spell> spellEntry, LivingEntity caster,
                                   List<SpellExecution.DeliveryTarget> targets, SpellExecution.ImpactContext context,
                                   @Nullable Vec3d targetLocation) {
        if (world.isClient()) return false;
        Entity enclosed = targets.isEmpty() ? caster : targets.getFirst().entity();
        var center = enclosed.getPos();
        var modifiers = DeliveredEntityModifiers.of(caster, spellEntry, context);
        var stones = STONE_COUNT + modifiers.extraCount();

        for (int i = 0; i < stones; i++) {
            var placement = new Spell.EntityPlacement();
            placement.apply_yaw = true;
            placement.location_offset_by_look = RADIUS;
            placement.location_yaw_offset = i * 360F / stones;

            var stone = new TerraStoneEntity(TerraStoneEntity.ENTITY_TYPE, world);
            EntityPlacements.applyEntityPlacement(stone, caster, center, placement);
            stone.raise(caster, spellEntry, context, center, RADIUS, modifiers.lifetimeTicks(LIFETIME_SECONDS), modifiers.scale());
            world.spawnEntity(stone);
        }
        world.playSound(null, center.x, center.y, center.z, ElementalSounds.EARTH_SUMMON.soundEvent(), SoundCategory.PLAYERS, 0.6F, 1F);
        return true;
    }
}
