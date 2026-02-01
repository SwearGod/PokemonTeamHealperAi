package ru.forgear.mainai.service.analysis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.entity.Team;
import ru.forgear.mainai.entity.TeamMember;
import ru.forgear.mainai.repository.PokemonRepository;
import ru.forgear.mainai.service.ml.ModelInferenceService;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for real-time team analysis during team building.
 * Creates temporary team structures for analysis without database persistence.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RealTimeAnalysisService {

    private final PokemonRepository pokemonRepository;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;
    private final SynergyAnalyzer synergyAnalyzer;
    private final ModelInferenceService modelInferenceService;

    /**
     * Build a temporary Team object from a list of Pokemon IDs for analysis.
     */
    public Team buildTemporaryTeam(List<Long> pokemonIds, String format) {
        List<Pokemon> pokemonList = pokemonRepository.findAllById(pokemonIds);

        Team tempTeam = Team.builder()
            .ownerId("temp")
            .name("Temporary Analysis Team")
            .format(format != null ? format : "OU")
            .build();

        int slot = 1;
        for (Long pokemonId : pokemonIds) {
            Pokemon pokemon = pokemonList.stream()
                .filter(p -> p.getId().equals(pokemonId))
                .findFirst()
                .orElse(null);

            if (pokemon != null) {
                TeamMember member = TeamMember.builder()
                    .pokemon(pokemon)
                    .slot(slot++)
                    .build();
                member.setTeam(tempTeam);
                tempTeam.getMembers().add(member);
            }
        }

        return tempTeam;
    }

    /**
     * Perform a quick real-time analysis for the team builder UI.
     */
    public RealTimeAnalysisResult analyzeTeam(List<Long> pokemonIds, String format) {
        if (pokemonIds == null || pokemonIds.isEmpty()) {
            return RealTimeAnalysisResult.empty();
        }

        Team tempTeam = buildTemporaryTeam(pokemonIds, format);

        if (tempTeam.getMembers().isEmpty()) {
            return RealTimeAnalysisResult.empty();
        }

        // Perform analysis
        var offensiveCoverage = typeCoverageAnalyzer.analyzeOffensiveCoverage(tempTeam);
        var defensiveWeakness = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(tempTeam);
        var defensiveCores = synergyAnalyzer.findDefensiveCores(tempTeam);
        var hazardSupport = synergyAnalyzer.analyzeHazardSupport(tempTeam);
        var roleAnalysis = synergyAnalyzer.analyzeRoles(tempTeam);
        var rating = modelInferenceService.rateTeam(tempTeam);

        // Build quick recommendations
        List<QuickRecommendation> recommendations = new ArrayList<>();

        // Recommend based on critical weaknesses
        if (!defensiveWeakness.criticalWeaknesses().isEmpty()) {
            for (PokemonType weakness : defensiveWeakness.criticalWeaknesses()) {
                recommendations.add(new QuickRecommendation(
                    "WEAKNESS",
                    "Critical weakness to " + weakness,
                    "Add a Pokemon that resists or is immune to " + weakness,
                    "danger"
                ));
            }
        }

        // Recommend based on unresisted types
        if (!defensiveWeakness.unresistedTypes().isEmpty()) {
            recommendations.add(new QuickRecommendation(
                "COVERAGE",
                "No resist for: " + defensiveWeakness.unresistedTypes().stream()
                    .limit(3)
                    .map(PokemonType::name)
                    .collect(Collectors.joining(", ")),
                "Consider adding a Pokemon with these resistances",
                "warning"
            ));
        }

        // Recommend based on offensive gaps
        if (!offensiveCoverage.uncoveredTypes().isEmpty()) {
            recommendations.add(new QuickRecommendation(
                "OFFENSE",
                "Cannot hit " + offensiveCoverage.uncoveredTypes().stream()
                    .limit(3)
                    .map(PokemonType::name)
                    .collect(Collectors.joining(", ")) + " super-effectively",
                "Add Pokemon with moves that hit these types",
                "info"
            ));
        }

        // Role-based recommendations
        for (String issue : roleAnalysis.issues()) {
            recommendations.add(new QuickRecommendation(
                "ROLE",
                issue,
                "Consider adding a Pokemon to fill this role",
                "warning"
            ));
        }

        // Hazard recommendations
        if (hazardSupport.hazardSetters().isEmpty()) {
            recommendations.add(new QuickRecommendation(
                "HAZARDS",
                "No hazard setter",
                "Add a Pokemon with Stealth Rock or Spikes",
                "info"
            ));
        }
        if (!hazardSupport.hasRemoval()) {
            recommendations.add(new QuickRecommendation(
                "HAZARDS",
                "No hazard removal",
                "Add a Pokemon with Defog or Rapid Spin",
                "info"
            ));
        }

        // Create type chart data for visualization
        Map<String, TypeChartEntry> typeChart = buildTypeChart(tempTeam, offensiveCoverage, defensiveWeakness);

        return new RealTimeAnalysisResult(
            tempTeam.getMemberCount(),
            rating.overallScore(),
            rating.scoringMethod(),
            offensiveCoverage.score(),
            defensiveWeakness.score(),
            offensiveCoverage.uncoveredTypes().stream().map(PokemonType::name).toList(),
            defensiveWeakness.criticalWeaknesses().stream().map(PokemonType::name).toList(),
            defensiveWeakness.unresistedTypes().stream().map(PokemonType::name).toList(),
            recommendations,
            typeChart,
            new RolesSummary(
                roleAnalysis.sweepers(),
                roleAnalysis.walls(),
                roleAnalysis.supports(),
                roleAnalysis.pivots()
            ),
            rating.strengths(),
            rating.weaknesses()
        );
    }

    private Map<String, TypeChartEntry> buildTypeChart(Team team,
            TypeCoverageAnalyzer.OffensiveCoverageResult offensive,
            TypeCoverageAnalyzer.DefensiveWeaknessResult defensive) {

        Map<String, TypeChartEntry> chart = new LinkedHashMap<>();

        for (PokemonType type : PokemonType.values()) {
            boolean canHit = offensive.coverage().getOrDefault(type, false);
            int weaknessCount = defensive.weaknessCounts().getOrDefault(type, 0);
            int resistCount = defensive.resistanceCounts().getOrDefault(type, 0);
            int immuneCount = defensive.immunityCounts().getOrDefault(type, 0);
            boolean isCritical = defensive.criticalWeaknesses().contains(type);
            boolean isUnresisted = defensive.unresistedTypes().contains(type);

            chart.put(type.name(), new TypeChartEntry(
                type.name(),
                canHit,
                weaknessCount,
                resistCount,
                immuneCount,
                isCritical,
                isUnresisted
            ));
        }

        return chart;
    }

    /**
     * Get Pokemon recommendations for an incomplete team.
     */
    public List<PokemonRecommendationResult> getRecommendations(List<Long> pokemonIds, String format, int topN) {
        if (pokemonIds == null || pokemonIds.isEmpty()) {
            // Return starter recommendations
            return getStarterRecommendations(format, topN);
        }

        Team tempTeam = buildTemporaryTeam(pokemonIds, format);
        Set<Long> currentIds = new HashSet<>(pokemonIds);

        var defensiveWeakness = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(tempTeam);
        var offensiveCoverage = typeCoverageAnalyzer.analyzeOffensiveCoverage(tempTeam);

        // Get candidates from the same tier
        List<Pokemon> candidates = pokemonRepository.findByTierIgnoreCase(format != null ? format : "OU");

        List<PokemonRecommendationResult> results = new ArrayList<>();

        for (Pokemon candidate : candidates) {
            if (currentIds.contains(candidate.getId())) {
                continue;
            }

            double score = 50.0;
            List<String> reasons = new ArrayList<>();

            // Score for covering weaknesses
            for (PokemonType weakness : defensiveWeakness.criticalWeaknesses()) {
                if (candidate.resistsType(weakness)) {
                    score += 15;
                    reasons.add("Resists " + weakness);
                } else if (candidate.isImmuneTo(weakness)) {
                    score += 20;
                    reasons.add("Immune to " + weakness);
                }
            }

            // Score for covering unresisted types
            for (PokemonType type : defensiveWeakness.unresistedTypes()) {
                if (candidate.resistsType(type) || candidate.isImmuneTo(type)) {
                    score += 10;
                    if (reasons.size() < 3) {
                        reasons.add("Covers " + type);
                    }
                }
            }

            // Score for offensive coverage
            for (PokemonType type : offensiveCoverage.uncoveredTypes()) {
                if (candidate.getType1().isSuperEffectiveAgainst(type) ||
                    (candidate.getType2() != null && candidate.getType2().isSuperEffectiveAgainst(type))) {
                    score += 8;
                    if (reasons.size() < 3) {
                        reasons.add("Hits " + type);
                    }
                }
            }

            // Bonus for good BST
            if (candidate.getBaseStatTotal() >= 500) {
                score += 5;
            }

            // Penalty for adding more weaknesses
            for (PokemonType weakness : defensiveWeakness.criticalWeaknesses()) {
                if (candidate.isWeakTo(weakness)) {
                    score -= 10;
                }
            }

            score = Math.max(0, Math.min(100, score));

            results.add(new PokemonRecommendationResult(
                candidate.getId(),
                candidate.getDisplayName(),
                candidate.getPokedexNumber(),
                candidate.getType1().name(),
                candidate.getType2() != null ? candidate.getType2().name() : null,
                candidate.getSpriteUrl(),
                score,
                reasons.isEmpty() ? List.of("Good general addition") : reasons
            ));
        }

        // Sort by score and return top N
        results.sort((a, b) -> Double.compare(b.score(), a.score()));
        return results.subList(0, Math.min(topN, results.size()));
    }

    private List<PokemonRecommendationResult> getStarterRecommendations(String format, int topN) {
        List<Pokemon> candidates = pokemonRepository.findByTierIgnoreCase(format != null ? format : "OU");

        return candidates.stream()
            .sorted((a, b) -> Integer.compare(b.getBaseStatTotal(), a.getBaseStatTotal()))
            .limit(topN)
            .map(p -> new PokemonRecommendationResult(
                p.getId(),
                p.getDisplayName(),
                p.getPokedexNumber(),
                p.getType1().name(),
                p.getType2() != null ? p.getType2().name() : null,
                p.getSpriteUrl(),
                (double) p.getBaseStatTotal() / 7.0, // Normalize to roughly 0-100
                List.of("Strong starter choice", "High base stats")
            ))
            .toList();
    }

    // Result records
    public record RealTimeAnalysisResult(
        int memberCount,
        double overallScore,
        String scoringMethod,
        double offensiveScore,
        double defensiveScore,
        List<String> uncoveredTypes,
        List<String> criticalWeaknesses,
        List<String> unresistedTypes,
        List<QuickRecommendation> recommendations,
        Map<String, TypeChartEntry> typeChart,
        RolesSummary roles,
        List<String> strengths,
        List<String> weaknesses
    ) {
        public static RealTimeAnalysisResult empty() {
            return new RealTimeAnalysisResult(
                0, 0, "N/A", 0, 0,
                List.of(), List.of(), List.of(), List.of(),
                Map.of(), new RolesSummary(0, 0, 0, 0),
                List.of(), List.of()
            );
        }
    }

    public record QuickRecommendation(
        String type,
        String message,
        String suggestion,
        String severity
    ) {}

    public record TypeChartEntry(
        String type,
        boolean canHitSuperEffective,
        int weaknessCount,
        int resistCount,
        int immuneCount,
        boolean isCriticalWeakness,
        boolean isUnresisted
    ) {}

    public record RolesSummary(
        int sweepers,
        int walls,
        int supports,
        int pivots
    ) {}

    public record PokemonRecommendationResult(
        Long id,
        String name,
        Integer pokedexNumber,
        String type1,
        String type2,
        String spriteUrl,
        double score,
        List<String> reasons
    ) {}
}
