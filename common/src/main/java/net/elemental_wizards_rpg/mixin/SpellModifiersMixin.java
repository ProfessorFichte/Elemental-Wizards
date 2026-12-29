package net.elemental_wizards_rpg.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Mixin(SpellModifiers.class)
public abstract class SpellModifiersMixin {
    /** Helper spell -> the spell it belongs to. */
    @Unique
    private static final Map<Identifier, Identifier> elementalWizards$PARENT_SPELLS = Map.of(
            Identifier.of("elemental_wizards_rpg:helper/terra_earthquake_impact"), Identifier.of("elemental_wizards_rpg:terra_earthquake"),
            Identifier.of("elemental_wizards_rpg:avatar_passives/air_draft"), Identifier.of("elemental_wizards_rpg:elemental_avatar"),
            Identifier.of("elemental_wizards_rpg:avatar_passives/earth_stoning"), Identifier.of("elemental_wizards_rpg:elemental_avatar"),
            Identifier.of("elemental_wizards_rpg:avatar_passives/water_undercurrent"), Identifier.of("elemental_wizards_rpg:elemental_avatar")
    );

    /** Modifiers are matched by spell id, so helper spells would never receive those of the spell they belong to. */
    @Inject(method = "of(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/registry/entry/RegistryEntry;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true)
    private static void elementalWizards$inheritParentModifiers(PlayerEntity player, RegistryEntry<Spell> spellEntry,
                                                       CallbackInfoReturnable<List<Spell.Modifier>> cir) {
        var parentId = spellEntry.getKey().map(key -> elementalWizards$PARENT_SPELLS.get(key.getValue())).orElse(null);
        if (parentId == null) return;
        SpellRegistry.from(player.getWorld()).getEntry(parentId).ifPresent(parent -> {
            var inherited = SpellModifiers.of(player, parent);
            if (inherited.isEmpty()) return;
            // A modifier with a wide pattern can match both spells and must only count once.
            var merged = new LinkedHashSet<>(cir.getReturnValue());
            merged.addAll(inherited);
            cir.setReturnValue(new ArrayList<>(merged));
        });
    }
}
