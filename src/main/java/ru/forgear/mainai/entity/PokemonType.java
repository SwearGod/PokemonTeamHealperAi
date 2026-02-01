package ru.forgear.mainai.entity;

import java.util.EnumMap;
import java.util.Map;

/**
 * Pokemon types with effectiveness matrix for damage calculations.
 */
public enum PokemonType {
    NORMAL,
    FIRE,
    WATER,
    ELECTRIC,
    GRASS,
    ICE,
    FIGHTING,
    POISON,
    GROUND,
    FLYING,
    PSYCHIC,
    BUG,
    ROCK,
    GHOST,
    DRAGON,
    DARK,
    STEEL,
    FAIRY;

    private static final Map<PokemonType, Map<PokemonType, Double>> EFFECTIVENESS = new EnumMap<>(PokemonType.class);

    static {
        // Initialize all to 1.0 (neutral)
        for (PokemonType attacker : values()) {
            EFFECTIVENESS.put(attacker, new EnumMap<>(PokemonType.class));
            for (PokemonType defender : values()) {
                EFFECTIVENESS.get(attacker).put(defender, 1.0);
            }
        }

        // Normal
        setEffectiveness(NORMAL, ROCK, 0.5);
        setEffectiveness(NORMAL, GHOST, 0.0);
        setEffectiveness(NORMAL, STEEL, 0.5);

        // Fire
        setEffectiveness(FIRE, FIRE, 0.5);
        setEffectiveness(FIRE, WATER, 0.5);
        setEffectiveness(FIRE, GRASS, 2.0);
        setEffectiveness(FIRE, ICE, 2.0);
        setEffectiveness(FIRE, BUG, 2.0);
        setEffectiveness(FIRE, ROCK, 0.5);
        setEffectiveness(FIRE, DRAGON, 0.5);
        setEffectiveness(FIRE, STEEL, 2.0);

        // Water
        setEffectiveness(WATER, FIRE, 2.0);
        setEffectiveness(WATER, WATER, 0.5);
        setEffectiveness(WATER, GRASS, 0.5);
        setEffectiveness(WATER, GROUND, 2.0);
        setEffectiveness(WATER, ROCK, 2.0);
        setEffectiveness(WATER, DRAGON, 0.5);

        // Electric
        setEffectiveness(ELECTRIC, WATER, 2.0);
        setEffectiveness(ELECTRIC, ELECTRIC, 0.5);
        setEffectiveness(ELECTRIC, GRASS, 0.5);
        setEffectiveness(ELECTRIC, GROUND, 0.0);
        setEffectiveness(ELECTRIC, FLYING, 2.0);
        setEffectiveness(ELECTRIC, DRAGON, 0.5);

        // Grass
        setEffectiveness(GRASS, FIRE, 0.5);
        setEffectiveness(GRASS, WATER, 2.0);
        setEffectiveness(GRASS, GRASS, 0.5);
        setEffectiveness(GRASS, POISON, 0.5);
        setEffectiveness(GRASS, GROUND, 2.0);
        setEffectiveness(GRASS, FLYING, 0.5);
        setEffectiveness(GRASS, BUG, 0.5);
        setEffectiveness(GRASS, ROCK, 2.0);
        setEffectiveness(GRASS, DRAGON, 0.5);
        setEffectiveness(GRASS, STEEL, 0.5);

        // Ice
        setEffectiveness(ICE, FIRE, 0.5);
        setEffectiveness(ICE, WATER, 0.5);
        setEffectiveness(ICE, GRASS, 2.0);
        setEffectiveness(ICE, ICE, 0.5);
        setEffectiveness(ICE, GROUND, 2.0);
        setEffectiveness(ICE, FLYING, 2.0);
        setEffectiveness(ICE, DRAGON, 2.0);
        setEffectiveness(ICE, STEEL, 0.5);

        // Fighting
        setEffectiveness(FIGHTING, NORMAL, 2.0);
        setEffectiveness(FIGHTING, ICE, 2.0);
        setEffectiveness(FIGHTING, POISON, 0.5);
        setEffectiveness(FIGHTING, FLYING, 0.5);
        setEffectiveness(FIGHTING, PSYCHIC, 0.5);
        setEffectiveness(FIGHTING, BUG, 0.5);
        setEffectiveness(FIGHTING, ROCK, 2.0);
        setEffectiveness(FIGHTING, GHOST, 0.0);
        setEffectiveness(FIGHTING, DARK, 2.0);
        setEffectiveness(FIGHTING, STEEL, 2.0);
        setEffectiveness(FIGHTING, FAIRY, 0.5);

        // Poison
        setEffectiveness(POISON, GRASS, 2.0);
        setEffectiveness(POISON, POISON, 0.5);
        setEffectiveness(POISON, GROUND, 0.5);
        setEffectiveness(POISON, ROCK, 0.5);
        setEffectiveness(POISON, GHOST, 0.5);
        setEffectiveness(POISON, STEEL, 0.0);
        setEffectiveness(POISON, FAIRY, 2.0);

        // Ground
        setEffectiveness(GROUND, FIRE, 2.0);
        setEffectiveness(GROUND, ELECTRIC, 2.0);
        setEffectiveness(GROUND, GRASS, 0.5);
        setEffectiveness(GROUND, POISON, 2.0);
        setEffectiveness(GROUND, FLYING, 0.0);
        setEffectiveness(GROUND, BUG, 0.5);
        setEffectiveness(GROUND, ROCK, 2.0);
        setEffectiveness(GROUND, STEEL, 2.0);

        // Flying
        setEffectiveness(FLYING, ELECTRIC, 0.5);
        setEffectiveness(FLYING, GRASS, 2.0);
        setEffectiveness(FLYING, FIGHTING, 2.0);
        setEffectiveness(FLYING, BUG, 2.0);
        setEffectiveness(FLYING, ROCK, 0.5);
        setEffectiveness(FLYING, STEEL, 0.5);

        // Psychic
        setEffectiveness(PSYCHIC, FIGHTING, 2.0);
        setEffectiveness(PSYCHIC, POISON, 2.0);
        setEffectiveness(PSYCHIC, PSYCHIC, 0.5);
        setEffectiveness(PSYCHIC, DARK, 0.0);
        setEffectiveness(PSYCHIC, STEEL, 0.5);

        // Bug
        setEffectiveness(BUG, FIRE, 0.5);
        setEffectiveness(BUG, GRASS, 2.0);
        setEffectiveness(BUG, FIGHTING, 0.5);
        setEffectiveness(BUG, POISON, 0.5);
        setEffectiveness(BUG, FLYING, 0.5);
        setEffectiveness(BUG, PSYCHIC, 2.0);
        setEffectiveness(BUG, GHOST, 0.5);
        setEffectiveness(BUG, DARK, 2.0);
        setEffectiveness(BUG, STEEL, 0.5);
        setEffectiveness(BUG, FAIRY, 0.5);

        // Rock
        setEffectiveness(ROCK, FIRE, 2.0);
        setEffectiveness(ROCK, ICE, 2.0);
        setEffectiveness(ROCK, FIGHTING, 0.5);
        setEffectiveness(ROCK, GROUND, 0.5);
        setEffectiveness(ROCK, FLYING, 2.0);
        setEffectiveness(ROCK, BUG, 2.0);
        setEffectiveness(ROCK, STEEL, 0.5);

        // Ghost
        setEffectiveness(GHOST, NORMAL, 0.0);
        setEffectiveness(GHOST, PSYCHIC, 2.0);
        setEffectiveness(GHOST, GHOST, 2.0);
        setEffectiveness(GHOST, DARK, 0.5);

        // Dragon
        setEffectiveness(DRAGON, DRAGON, 2.0);
        setEffectiveness(DRAGON, STEEL, 0.5);
        setEffectiveness(DRAGON, FAIRY, 0.0);

        // Dark
        setEffectiveness(DARK, FIGHTING, 0.5);
        setEffectiveness(DARK, PSYCHIC, 2.0);
        setEffectiveness(DARK, GHOST, 2.0);
        setEffectiveness(DARK, DARK, 0.5);
        setEffectiveness(DARK, FAIRY, 0.5);

        // Steel
        setEffectiveness(STEEL, FIRE, 0.5);
        setEffectiveness(STEEL, WATER, 0.5);
        setEffectiveness(STEEL, ELECTRIC, 0.5);
        setEffectiveness(STEEL, ICE, 2.0);
        setEffectiveness(STEEL, ROCK, 2.0);
        setEffectiveness(STEEL, STEEL, 0.5);
        setEffectiveness(STEEL, FAIRY, 2.0);

        // Fairy
        setEffectiveness(FAIRY, FIRE, 0.5);
        setEffectiveness(FAIRY, FIGHTING, 2.0);
        setEffectiveness(FAIRY, POISON, 0.5);
        setEffectiveness(FAIRY, DRAGON, 2.0);
        setEffectiveness(FAIRY, DARK, 2.0);
        setEffectiveness(FAIRY, STEEL, 0.5);
    }

    private static void setEffectiveness(PokemonType attacker, PokemonType defender, double multiplier) {
        EFFECTIVENESS.get(attacker).put(defender, multiplier);
    }

    /**
     * Get the damage multiplier when this type attacks the defender type.
     */
    public double getEffectivenessAgainst(PokemonType defender) {
        return EFFECTIVENESS.get(this).get(defender);
    }

    /**
     * Get the damage multiplier when this type attacks a dual-typed Pokemon.
     */
    public double getEffectivenessAgainst(PokemonType type1, PokemonType type2) {
        double mult1 = getEffectivenessAgainst(type1);
        double mult2 = type2 != null ? getEffectivenessAgainst(type2) : 1.0;
        return mult1 * mult2;
    }

    /**
     * Check if this type is super effective (2x) against defender.
     */
    public boolean isSuperEffectiveAgainst(PokemonType defender) {
        return getEffectivenessAgainst(defender) >= 2.0;
    }

    /**
     * Check if this type is not very effective (0.5x) against defender.
     */
    public boolean isNotVeryEffectiveAgainst(PokemonType defender) {
        return getEffectivenessAgainst(defender) > 0 && getEffectivenessAgainst(defender) <= 0.5;
    }

    /**
     * Check if this type has no effect (0x) against defender.
     */
    public boolean hasNoEffectAgainst(PokemonType defender) {
        return getEffectivenessAgainst(defender) == 0.0;
    }

    /**
     * Convert from PokeAPI type name to enum.
     */
    public static PokemonType fromString(String typeName) {
        if (typeName == null || typeName.isBlank()) {
            return null;
        }
        return valueOf(typeName.toUpperCase().trim());
    }
}
