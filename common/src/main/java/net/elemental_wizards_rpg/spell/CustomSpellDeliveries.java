package net.elemental_wizards_rpg.spell;

import net.elemental_wizards_rpg.spell.custom_deliveries.TerraCircleDelivery;
import net.elemental_wizards_rpg.spell.custom_deliveries.TidalWaveDelivery;
import net.elemental_wizards_rpg.spell.custom_deliveries.TwisterDelivery;
import net.minecraft.util.Identifier;
import net.spell_engine.api.spell.event.SpellHandlers;

import static net.elemental_wizards_rpg.ElementalMod.MOD_ID;

public class CustomSpellDeliveries {
    public static final Identifier TIDAL_WAVE = Identifier.of(MOD_ID, "tidal_wave");
    public static final Identifier TWISTER = Identifier.of(MOD_ID, "twister");
    public static final Identifier TERRA_CIRCLE = Identifier.of(MOD_ID, "terra_circle");

    public static void registerCustomDeliveries() {
        SpellHandlers.registerCustomDelivery(TIDAL_WAVE, new TidalWaveDelivery());
        SpellHandlers.registerCustomDelivery(TWISTER, new TwisterDelivery());
        SpellHandlers.registerCustomDelivery(TERRA_CIRCLE, new TerraCircleDelivery());
    }
}
