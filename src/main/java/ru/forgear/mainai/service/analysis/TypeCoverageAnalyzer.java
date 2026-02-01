package ru.forgear.mainai.service.analysis;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.*;

import java.util.*;

@Service
@RequiredArgsConstructor
public class TypeCoverageAnalyzer {

    /**
     * Analyze offensive type coverage of a team.
     * Returns which types the team can hit super-effectively.
     */
    public OffensiveCoverageResult analyzeOffensiveCoverage(Team team) {
        Map<PokemonType, Boolean> coverage = new EnumMap<>(PokemonType.class);
        Map<PokemonType, List<String>> coverageDetails = new EnumMap<>(PokemonType.class);

        // Initialize all types as not covered
        for (PokemonType type : PokemonType.values()) {
            coverage.put(type, false);
            coverageDetails.put(type, new ArrayList<>());
        }

        // Check each team member's moves
        for (TeamMember member : team.getMembers()) {
            for (Move move : member.getMoves()) {
                if (move.isAttackingMove()) {
                    PokemonType moveType = move.getType();
                    for (PokemonType defenderType : PokemonType.values()) {
                        if (moveType.isSuperEffectiveAgainst(defenderType)) {
                            coverage.put(defenderType, true);
                            coverageDetails.get(defenderType).add(
                                member.getPokemon().getDisplayName() + " - " + move.getDisplayName()
                            );
                        }
                    }
                }
            }
        }

        // Also consider STAB moves from Pokemon types
        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            for (PokemonType defenderType : PokemonType.values()) {
                if (pokemon.getType1().isSuperEffectiveAgainst(defenderType)) {
                    coverage.put(defenderType, true);
                }
                if (pokemon.getType2() != null && pokemon.getType2().isSuperEffectiveAgainst(defenderType)) {
                    coverage.put(defenderType, true);
                }
            }
        }

        // Calculate coverage score
        int coveredTypes = (int) coverage.values().stream().filter(b -> b).count();
        double score = (coveredTypes / (double) PokemonType.values().length) * 100;

        // Find uncovered types
        List<PokemonType> uncoveredTypes = coverage.entrySet().stream()
            .filter(e -> !e.getValue())
            .map(Map.Entry::getKey)
            .toList();

        return new OffensiveCoverageResult(coverage, coverageDetails, uncoveredTypes, score);
    }

    /**
     * Analyze defensive weaknesses of a team.
     * Returns common weaknesses across the team.
     */
    public DefensiveWeaknessResult analyzeDefensiveWeaknesses(Team team) {
        Map<PokemonType, Integer> weaknessCounts = new EnumMap<>(PokemonType.class);
        Map<PokemonType, Integer> resistanceCounts = new EnumMap<>(PokemonType.class);
        Map<PokemonType, Integer> immunityCounts = new EnumMap<>(PokemonType.class);

        for (PokemonType type : PokemonType.values()) {
            weaknessCounts.put(type, 0);
            resistanceCounts.put(type, 0);
            immunityCounts.put(type, 0);
        }

        // Count weaknesses, resistances, and immunities for each type
        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            for (PokemonType attackType : PokemonType.values()) {
                double mult = pokemon.getDefensiveMultiplier(attackType);
                if (mult >= 2.0) {
                    weaknessCounts.merge(attackType, 1, Integer::sum);
                } else if (mult == 0.0) {
                    immunityCounts.merge(attackType, 1, Integer::sum);
                } else if (mult <= 0.5) {
                    resistanceCounts.merge(attackType, 1, Integer::sum);
                }
            }
        }

        // Find critical weaknesses (3+ Pokemon weak to the same type)
        List<PokemonType> criticalWeaknesses = weaknessCounts.entrySet().stream()
            .filter(e -> e.getValue() >= 3)
            .map(Map.Entry::getKey)
            .toList();

        // Find unresisted types (no Pokemon resists or is immune)
        List<PokemonType> unresistedTypes = new ArrayList<>();
        for (PokemonType type : PokemonType.values()) {
            if (resistanceCounts.get(type) == 0 && immunityCounts.get(type) == 0) {
                unresistedTypes.add(type);
            }
        }

        // Calculate defensive score (fewer weaknesses = higher score)
        int totalWeaknesses = weaknessCounts.values().stream().mapToInt(Integer::intValue).sum();
        int totalResistances = resistanceCounts.values().stream().mapToInt(Integer::intValue).sum();
        int totalImmunities = immunityCounts.values().stream().mapToInt(Integer::intValue).sum();

        // Score formula: more resistances/immunities, fewer weaknesses = better
        double score = Math.max(0, 100 - (criticalWeaknesses.size() * 15) - (unresistedTypes.size() * 5));

        return new DefensiveWeaknessResult(
            weaknessCounts, resistanceCounts, immunityCounts,
            criticalWeaknesses, unresistedTypes, score
        );
    }

    /**
     * Calculate overall type coverage score (0-100).
     */
    public double calculateCoverageScore(Team team) {
        OffensiveCoverageResult offensive = analyzeOffensiveCoverage(team);
        DefensiveWeaknessResult defensive = analyzeDefensiveWeaknesses(team);

        // Weight: 40% offensive, 60% defensive
        return (offensive.score() * 0.4) + (defensive.score() * 0.6);
    }

    /**
     * Get detailed type chart for a single Pokemon.
     */
    public PokemonTypeChart getPokemonTypeChart(Pokemon pokemon) {
        Map<PokemonType, Double> defensiveMultipliers = new EnumMap<>(PokemonType.class);
        List<PokemonType> weaknesses = new ArrayList<>();
        List<PokemonType> resistances = new ArrayList<>();
        List<PokemonType> immunities = new ArrayList<>();

        for (PokemonType type : PokemonType.values()) {
            double mult = pokemon.getDefensiveMultiplier(type);
            defensiveMultipliers.put(type, mult);

            if (mult >= 2.0) {
                weaknesses.add(type);
            } else if (mult == 0.0) {
                immunities.add(type);
            } else if (mult <= 0.5) {
                resistances.add(type);
            }
        }

        return new PokemonTypeChart(pokemon.getPokedexNumber(), pokemon.getDisplayName(),
            pokemon.getType1(), pokemon.getType2(),
            defensiveMultipliers, weaknesses, resistances, immunities);
    }

    // Result records
    public record OffensiveCoverageResult(
        Map<PokemonType, Boolean> coverage,
        Map<PokemonType, List<String>> coverageDetails,
        List<PokemonType> uncoveredTypes,
        double score
    ) {}

    public record DefensiveWeaknessResult(
        Map<PokemonType, Integer> weaknessCounts,
        Map<PokemonType, Integer> resistanceCounts,
        Map<PokemonType, Integer> immunityCounts,
        List<PokemonType> criticalWeaknesses,
        List<PokemonType> unresistedTypes,
        double score
    ) {}

    public record PokemonTypeChart(
        Integer pokedexNumber,
        String name,
        PokemonType type1,
        PokemonType type2,
        Map<PokemonType, Double> defensiveMultipliers,
        List<PokemonType> weaknesses,
        List<PokemonType> resistances,
        List<PokemonType> immunities
    ) {}
}
