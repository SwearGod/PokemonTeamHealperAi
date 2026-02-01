package ru.forgear.mainai.service.ml;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.*;
import ru.forgear.mainai.service.analysis.SynergyAnalyzer;
import ru.forgear.mainai.service.analysis.TypeCoverageAnalyzer;

import java.util.*;

/**
 * Extracts feature vectors from Pokemon teams for ML models.
 * Feature vector size: ~150 dimensions
 */
@Service
@RequiredArgsConstructor
public class FeatureExtractor {

    private final TypeCoverageAnalyzer typeCoverageAnalyzer;
    private final SynergyAnalyzer synergyAnalyzer;

    // Feature vector size
    public static final int FEATURE_SIZE = 150;

    /**
     * Extract feature vector from a team.
     */
    public float[] extractFeatures(Team team) {
        float[] features = new float[FEATURE_SIZE];
        int idx = 0;

        // 1. Type coverage features (36 dimensions)
        // Offensive coverage for each type (18)
        idx = extractOffensiveCoverage(team, features, idx);
        // Defensive weakness counts (18)
        idx = extractDefensiveWeaknesses(team, features, idx);

        // 2. Stat distribution features (30 dimensions)
        idx = extractStatFeatures(team, features, idx);

        // 3. Role distribution features (10 dimensions)
        idx = extractRoleFeatures(team, features, idx);

        // 4. Speed tier features (6 dimensions)
        idx = extractSpeedFeatures(team, features, idx);

        // 5. Hazard support features (8 dimensions)
        idx = extractHazardFeatures(team, features, idx);

        // 6. Synergy features (10 dimensions)
        idx = extractSynergyFeatures(team, features, idx);

        // 7. Move coverage features (30 dimensions)
        idx = extractMoveCoverageFeatures(team, features, idx);

        // 8. Type diversity features (12 dimensions)
        idx = extractTypeDiversityFeatures(team, features, idx);

        // 9. Team composition flags (18 dimensions)
        extractCompositionFlags(team, features, idx);

        return features;
    }

    private int extractOffensiveCoverage(Team team, float[] features, int idx) {
        var coverage = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);

        for (PokemonType type : PokemonType.values()) {
            features[idx++] = coverage.coverage().getOrDefault(type, false) ? 1.0f : 0.0f;
        }

        return idx;
    }

    private int extractDefensiveWeaknesses(Team team, float[] features, int idx) {
        var weaknesses = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);

        for (PokemonType type : PokemonType.values()) {
            // Normalize weakness count (0-6 team members)
            int count = weaknesses.weaknessCounts().getOrDefault(type, 0);
            features[idx++] = count / 6.0f;
        }

        return idx;
    }

    private int extractStatFeatures(Team team, float[] features, int idx) {
        // Aggregate stat features for the team
        int totalHp = 0, totalAtk = 0, totalDef = 0;
        int totalSpA = 0, totalSpD = 0, totalSpe = 0;
        int minSpeed = Integer.MAX_VALUE, maxSpeed = 0;
        int minBulk = Integer.MAX_VALUE, maxBulk = 0;

        for (TeamMember member : team.getMembers()) {
            Pokemon p = member.getPokemon();
            totalHp += p.getHp();
            totalAtk += p.getAttack();
            totalDef += p.getDefense();
            totalSpA += p.getSpecialAttack();
            totalSpD += p.getSpecialDefense();
            totalSpe += p.getSpeed();

            minSpeed = Math.min(minSpeed, p.getSpeed());
            maxSpeed = Math.max(maxSpeed, p.getSpeed());

            int bulk = p.getHp() + p.getDefense() + p.getSpecialDefense();
            minBulk = Math.min(minBulk, bulk);
            maxBulk = Math.max(maxBulk, bulk);
        }

        int teamSize = Math.max(1, team.getMembers().size());

        // Average stats (normalized by 150 - typical high stat)
        features[idx++] = (totalHp / teamSize) / 150.0f;
        features[idx++] = (totalAtk / teamSize) / 150.0f;
        features[idx++] = (totalDef / teamSize) / 150.0f;
        features[idx++] = (totalSpA / teamSize) / 150.0f;
        features[idx++] = (totalSpD / teamSize) / 150.0f;
        features[idx++] = (totalSpe / teamSize) / 150.0f;

        // Total offensive power
        features[idx++] = ((totalAtk + totalSpA) / teamSize) / 300.0f;
        // Total defensive bulk
        features[idx++] = ((totalHp + totalDef + totalSpD) / teamSize) / 400.0f;

        // Speed range
        features[idx++] = minSpeed == Integer.MAX_VALUE ? 0 : minSpeed / 150.0f;
        features[idx++] = maxSpeed / 150.0f;
        features[idx++] = (maxSpeed - (minSpeed == Integer.MAX_VALUE ? 0 : minSpeed)) / 100.0f;

        // Bulk range
        features[idx++] = minBulk == Integer.MAX_VALUE ? 0 : minBulk / 400.0f;
        features[idx++] = maxBulk / 400.0f;

        // BST stats
        int totalBst = 0;
        int minBst = Integer.MAX_VALUE, maxBst = 0;
        for (TeamMember member : team.getMembers()) {
            int bst = member.getPokemon().getBaseStatTotal();
            totalBst += bst;
            minBst = Math.min(minBst, bst);
            maxBst = Math.max(maxBst, bst);
        }

        features[idx++] = (totalBst / teamSize) / 600.0f;
        features[idx++] = minBst == Integer.MAX_VALUE ? 0 : minBst / 600.0f;
        features[idx++] = maxBst / 600.0f;

        // Physical vs Special balance
        features[idx++] = (float) totalAtk / Math.max(1, totalAtk + totalSpA);
        features[idx++] = (float) totalSpA / Math.max(1, totalAtk + totalSpA);

        // Padding for 30 dimensions
        for (int i = idx; i < 36 + 30; i++) {
            features[i] = 0.0f;
        }

        return 36 + 30;
    }

    private int extractRoleFeatures(Team team, float[] features, int idx) {
        var roles = synergyAnalyzer.analyzeRoles(team);
        int teamSize = Math.max(1, team.getMembers().size());

        // Role counts normalized by team size
        features[idx++] = roles.sweepers() / (float) teamSize;
        features[idx++] = roles.walls() / (float) teamSize;
        features[idx++] = roles.supports() / (float) teamSize;
        features[idx++] = roles.pivots() / (float) teamSize;

        // Role balance indicators
        features[idx++] = roles.sweepers() >= 1 ? 1.0f : 0.0f;  // Has sweeper
        features[idx++] = roles.walls() >= 1 ? 1.0f : 0.0f;     // Has wall
        features[idx++] = roles.supports() >= 1 ? 1.0f : 0.0f;  // Has support
        features[idx++] = roles.pivots() >= 1 ? 1.0f : 0.0f;    // Has pivot

        // Issue count
        features[idx++] = roles.issues().size() / 4.0f;

        // Balance score
        boolean balanced = roles.sweepers() >= 1 && roles.walls() >= 1 && roles.supports() >= 1;
        features[idx++] = balanced ? 1.0f : 0.0f;

        return idx;
    }

    private int extractSpeedFeatures(Team team, float[] features, int idx) {
        var speed = synergyAnalyzer.analyzeSpeedTiers(team);
        int teamSize = Math.max(1, team.getMembers().size());

        features[idx++] = speed.fastCount() / (float) teamSize;
        features[idx++] = speed.midCount() / (float) teamSize;
        features[idx++] = speed.slowCount() / (float) teamSize;

        // Has priority users
        long priorityCount = speed.entries().stream().filter(e -> e.hasPriority()).count();
        features[idx++] = priorityCount / (float) teamSize;

        // Has speed boosters
        long boostCount = speed.entries().stream().filter(e -> e.hasSpeedBoost()).count();
        features[idx++] = boostCount / (float) teamSize;

        // Has Choice Scarf
        long scarfCount = speed.entries().stream().filter(e -> e.hasChoiceScarf()).count();
        features[idx++] = scarfCount / (float) teamSize;

        return idx;
    }

    private int extractHazardFeatures(Team team, float[] features, int idx) {
        var hazards = synergyAnalyzer.analyzeHazardSupport(team);

        features[idx++] = hazards.hazardSetters().isEmpty() ? 0.0f : 1.0f;
        features[idx++] = hazards.hasRemoval() ? 1.0f : 0.0f;
        features[idx++] = hazards.hazardSetters().size() / 6.0f;
        features[idx++] = hazards.hazardRemovers().size() / 6.0f;

        // Specific hazards
        features[idx++] = hazards.availableHazards().contains("Stealth Rock") ? 1.0f : 0.0f;
        features[idx++] = hazards.availableHazards().contains("Spikes") ? 1.0f : 0.0f;
        features[idx++] = hazards.availableHazards().contains("Toxic Spikes") ? 1.0f : 0.0f;
        features[idx++] = hazards.availableHazards().contains("Sticky Web") ? 1.0f : 0.0f;

        return idx;
    }

    private int extractSynergyFeatures(Team team, float[] features, int idx) {
        var cores = synergyAnalyzer.findDefensiveCores(team);

        // Number of good defensive cores
        long goodCores = cores.stream().filter(c -> c.coverageScore() >= 70).count();
        features[idx++] = Math.min(goodCores, 3) / 3.0f;

        // Best core score
        int bestCore = cores.isEmpty() ? 0 : cores.get(0).coverageScore();
        features[idx++] = bestCore / 100.0f;

        // Average core score
        double avgCore = cores.stream().mapToInt(c -> c.coverageScore()).average().orElse(0);
        features[idx++] = (float) (avgCore / 100.0);

        // Number of cores
        features[idx++] = Math.min(cores.size(), 5) / 5.0f;

        // Padding
        for (int i = 0; i < 6; i++) {
            features[idx++] = 0.0f;
        }

        return idx;
    }

    private int extractMoveCoverageFeatures(Team team, float[] features, int idx) {
        Map<PokemonType, Integer> moveTypeCounts = new EnumMap<>(PokemonType.class);
        int physicalMoves = 0, specialMoves = 0, statusMoves = 0;
        int priorityMoves = 0;

        for (TeamMember member : team.getMembers()) {
            for (Move move : member.getMoves()) {
                if (move.getType() != null) {
                    moveTypeCounts.merge(move.getType(), 1, Integer::sum);
                }

                switch (move.getCategory()) {
                    case PHYSICAL -> physicalMoves++;
                    case SPECIAL -> specialMoves++;
                    case STATUS -> statusMoves++;
                }

                if (move.hasPriority()) {
                    priorityMoves++;
                }
            }
        }

        // Move type distribution (18 dimensions)
        int totalMoves = Math.max(1, physicalMoves + specialMoves + statusMoves);
        for (PokemonType type : PokemonType.values()) {
            features[idx++] = moveTypeCounts.getOrDefault(type, 0) / (float) totalMoves;
        }

        // Move category distribution
        features[idx++] = physicalMoves / (float) totalMoves;
        features[idx++] = specialMoves / (float) totalMoves;
        features[idx++] = statusMoves / (float) totalMoves;

        // Priority moves
        features[idx++] = priorityMoves / (float) totalMoves;

        // Unique types covered
        long uniqueTypes = moveTypeCounts.values().stream().filter(c -> c > 0).count();
        features[idx++] = uniqueTypes / 18.0f;

        // Padding for 30 dimensions
        for (int i = 0; i < 7; i++) {
            features[idx++] = 0.0f;
        }

        return idx;
    }

    private int extractTypeDiversityFeatures(Team team, float[] features, int idx) {
        Set<PokemonType> uniqueTypes = new HashSet<>();
        Map<PokemonType, Integer> typeCounts = new EnumMap<>(PokemonType.class);

        for (TeamMember member : team.getMembers()) {
            Pokemon p = member.getPokemon();
            uniqueTypes.add(p.getType1());
            typeCounts.merge(p.getType1(), 1, Integer::sum);
            if (p.getType2() != null) {
                uniqueTypes.add(p.getType2());
                typeCounts.merge(p.getType2(), 1, Integer::sum);
            }
        }

        // Unique types count
        features[idx++] = uniqueTypes.size() / 18.0f;

        // Type repetition (duplicate types)
        long duplicates = typeCounts.values().stream().filter(c -> c > 1).count();
        features[idx++] = duplicates / 18.0f;

        // Has all major types representation
        features[idx++] = uniqueTypes.contains(PokemonType.STEEL) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.FAIRY) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.DRAGON) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.GROUND) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.WATER) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.FIRE) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.FLYING) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.GHOST) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.DARK) ? 1.0f : 0.0f;
        features[idx++] = uniqueTypes.contains(PokemonType.FIGHTING) ? 1.0f : 0.0f;

        return idx;
    }

    private void extractCompositionFlags(Team team, float[] features, int idx) {
        // Various team composition flags
        boolean hasGroundImmunity = team.getMembers().stream()
            .anyMatch(m -> m.getPokemon().isImmuneTo(PokemonType.GROUND));
        boolean hasElectricImmunity = team.getMembers().stream()
            .anyMatch(m -> m.getPokemon().isImmuneTo(PokemonType.ELECTRIC));

        features[idx++] = hasGroundImmunity ? 1.0f : 0.0f;
        features[idx++] = hasElectricImmunity ? 1.0f : 0.0f;
        features[idx++] = team.isComplete() ? 1.0f : 0.0f;
        features[idx++] = team.getMembers().size() / 6.0f;

        // Fill remaining with zeros
        while (idx < FEATURE_SIZE) {
            features[idx++] = 0.0f;
        }
    }

    /**
     * Extract features for a single Pokemon (for recommendation).
     */
    public float[] extractPokemonFeatures(Pokemon pokemon) {
        float[] features = new float[50];
        int idx = 0;

        // Type encoding (one-hot for primary, secondary)
        for (PokemonType type : PokemonType.values()) {
            features[idx++] = pokemon.getType1() == type ? 1.0f : 0.0f;
        }

        // Secondary type (or -1 for none)
        if (pokemon.getType2() != null) {
            for (PokemonType type : PokemonType.values()) {
                if (idx < 36) {
                    features[idx] += pokemon.getType2() == type ? 0.5f : 0.0f;
                }
                idx++;
            }
            idx = 36;
        } else {
            idx = 36;
        }

        // Base stats normalized
        features[idx++] = pokemon.getHp() / 150.0f;
        features[idx++] = pokemon.getAttack() / 150.0f;
        features[idx++] = pokemon.getDefense() / 150.0f;
        features[idx++] = pokemon.getSpecialAttack() / 150.0f;
        features[idx++] = pokemon.getSpecialDefense() / 150.0f;
        features[idx++] = pokemon.getSpeed() / 150.0f;
        features[idx++] = pokemon.getBaseStatTotal() / 700.0f;

        // Fill remaining
        while (idx < 50) {
            features[idx++] = 0.0f;
        }

        return features;
    }
}
