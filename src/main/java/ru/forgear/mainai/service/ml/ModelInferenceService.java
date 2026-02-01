package ru.forgear.mainai.service.ml;

import ai.djl.MalformedModelException;
import ai.djl.Model;
import ai.djl.inference.Predictor;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDList;
import ai.djl.ndarray.NDManager;
import ai.djl.translate.Batchifier;
import ai.djl.translate.Translator;
import ai.djl.translate.TranslatorContext;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.Team;
import ru.forgear.mainai.entity.TeamMember;
import ru.forgear.mainai.repository.PokemonRepository;
import ru.forgear.mainai.service.analysis.TypeCoverageAnalyzer;
import ru.forgear.mainai.service.analysis.SynergyAnalyzer;
import ru.forgear.mainai.service.analysis.ThreatAnalyzer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * ML Model Inference Service for team rating and recommendations.
 * Uses DJL for model loading and inference.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ModelInferenceService {

    private final FeatureExtractor featureExtractor;
    private final PokemonRepository pokemonRepository;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;
    private final SynergyAnalyzer synergyAnalyzer;
    private final ThreatAnalyzer threatAnalyzer;

    @Value("${ml.model.path:models/}")
    private String modelPath;

    private Model teamRatingModel;
    private boolean modelLoaded = false;

    @PostConstruct
    public void init() {
        try {
            loadModels();
        } catch (Exception e) {
            log.warn("Could not load ML models, using heuristic scoring: {}", e.getMessage());
        }
    }

    private void loadModels() throws IOException, MalformedModelException {
        Path modelDir = Paths.get(modelPath);
        if (!Files.exists(modelDir)) {
            Files.createDirectories(modelDir);
            log.info("Created model directory: {}", modelDir);
        }

        Path ratingModelPath = modelDir.resolve("team_rating.pt");
        if (Files.exists(ratingModelPath)) {
            teamRatingModel = Model.newInstance("team_rating");
            teamRatingModel.load(modelDir, "team_rating");
            modelLoaded = true;
            log.info("Loaded team rating model");
        } else {
            log.info("No pre-trained model found at {}, using heuristic scoring", ratingModelPath);
        }
    }

    /**
     * Rate a team using ML model or heuristic fallback.
     */
    public TeamRatingResult rateTeam(Team team) {
        float[] features = featureExtractor.extractFeatures(team);

        double score;
        String method;

        if (modelLoaded && teamRatingModel != null) {
            score = inferTeamRating(features);
            method = "ML Model";
        } else {
            score = calculateHeuristicRating(team);
            method = "Heuristic";
        }

        // Generate detailed breakdown
        var breakdown = generateRatingBreakdown(team);

        return new TeamRatingResult(
            Math.round(score * 10) / 10.0, // Round to 1 decimal
            method,
            breakdown,
            generateStrengths(team),
            generateWeaknesses(team)
        );
    }

    private double inferTeamRating(float[] features) {
        try (NDManager manager = NDManager.newBaseManager()) {
            NDArray input = manager.create(features);
            input = input.reshape(1, FeatureExtractor.FEATURE_SIZE);

            Translator<float[], Float> translator = new Translator<>() {
                @Override
                public NDList processInput(TranslatorContext ctx, float[] input) {
                    NDManager mgr = ctx.getNDManager();
                    return new NDList(mgr.create(input).reshape(1, FeatureExtractor.FEATURE_SIZE));
                }

                @Override
                public Float processOutput(TranslatorContext ctx, NDList list) {
                    return list.singletonOrThrow().getFloat();
                }

                @Override
                public Batchifier getBatchifier() {
                    return null;
                }
            };

            try (Predictor<float[], Float> predictor = teamRatingModel.newPredictor(translator)) {
                return predictor.predict(features) * 100; // Scale to 0-100
            }
        } catch (Exception e) {
            log.warn("Model inference failed, using heuristic: {}", e.getMessage());
            return 50.0; // Default score on failure
        }
    }

    /**
     * Calculate team rating using heuristics (when no ML model available).
     */
    private double calculateHeuristicRating(Team team) {
        double score = 50.0; // Start at baseline

        // Type coverage (max +20)
        var offensiveCoverage = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);
        score += (offensiveCoverage.score() / 100.0) * 10;

        var defensiveWeakness = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);
        score += (defensiveWeakness.score() / 100.0) * 10;

        // Synergy (max +15)
        var cores = synergyAnalyzer.findDefensiveCores(team);
        if (!cores.isEmpty()) {
            score += Math.min(cores.get(0).coverageScore() / 10.0, 10);
        }

        // Hazard support (max +10)
        var hazards = synergyAnalyzer.analyzeHazardSupport(team);
        score += hazards.score() / 10.0;

        // Role balance (max +10)
        var roles = synergyAnalyzer.analyzeRoles(team);
        if (roles.sweepers() >= 1) score += 2.5;
        if (roles.walls() >= 1) score += 2.5;
        if (roles.supports() >= 1) score += 2.5;
        if (roles.pivots() >= 1) score += 2.5;

        // Speed distribution (max +5)
        var speed = synergyAnalyzer.analyzeSpeedTiers(team);
        if (speed.fastCount() >= 1 && speed.slowCount() >= 1) {
            score += 5; // Balanced speed tiers
        }

        // Penalties
        score -= defensiveWeakness.criticalWeaknesses().size() * 5;
        score -= defensiveWeakness.unresistedTypes().size() * 2;
        score -= roles.issues().size() * 3;

        // Team completeness
        if (!team.isComplete()) {
            score -= (6 - team.getMemberCount()) * 5;
        }

        return Math.max(0, Math.min(100, score));
    }

    private Map<String, Double> generateRatingBreakdown(Team team) {
        Map<String, Double> breakdown = new LinkedHashMap<>();

        var offensive = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);
        breakdown.put("Offensive Coverage", offensive.score());

        var defensive = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);
        breakdown.put("Defensive Typing", defensive.score());

        var hazards = synergyAnalyzer.analyzeHazardSupport(team);
        breakdown.put("Hazard Support", hazards.score());

        var roles = synergyAnalyzer.analyzeRoles(team);
        double roleScore = ((roles.sweepers() > 0 ? 25 : 0) +
                          (roles.walls() > 0 ? 25 : 0) +
                          (roles.supports() > 0 ? 25 : 0) +
                          (roles.pivots() > 0 ? 25 : 0));
        breakdown.put("Role Balance", roleScore);

        var cores = synergyAnalyzer.findDefensiveCores(team);
        double synergyScore = cores.isEmpty() ? 0 : cores.get(0).coverageScore();
        breakdown.put("Synergy", synergyScore);

        return breakdown;
    }

    private List<String> generateStrengths(Team team) {
        List<String> strengths = new ArrayList<>();

        var offensive = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);
        if (offensive.uncoveredTypes().isEmpty()) {
            strengths.add("Perfect offensive type coverage");
        } else if (offensive.uncoveredTypes().size() <= 3) {
            strengths.add("Good offensive type coverage");
        }

        var defensive = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);
        if (defensive.criticalWeaknesses().isEmpty()) {
            strengths.add("No critical type weaknesses");
        }

        var hazards = synergyAnalyzer.analyzeHazardSupport(team);
        if (!hazards.hazardSetters().isEmpty() && hazards.hasRemoval()) {
            strengths.add("Complete hazard control (setter + removal)");
        }

        var roles = synergyAnalyzer.analyzeRoles(team);
        if (roles.issues().isEmpty()) {
            strengths.add("Well-balanced team roles");
        }

        var cores = synergyAnalyzer.findDefensiveCores(team);
        if (!cores.isEmpty() && cores.get(0).coverageScore() >= 70) {
            strengths.add("Strong defensive core: " + cores.get(0).pokemon1() + " + " + cores.get(0).pokemon2());
        }

        return strengths;
    }

    private List<String> generateWeaknesses(Team team) {
        List<String> weaknesses = new ArrayList<>();

        var offensive = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);
        if (!offensive.uncoveredTypes().isEmpty()) {
            weaknesses.add("Cannot hit " + offensive.uncoveredTypes().subList(0, Math.min(3, offensive.uncoveredTypes().size())) + " super-effectively");
        }

        var defensive = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);
        if (!defensive.criticalWeaknesses().isEmpty()) {
            weaknesses.add("Critical weakness to: " + defensive.criticalWeaknesses());
        }
        if (!defensive.unresistedTypes().isEmpty()) {
            weaknesses.add("No resist for: " + defensive.unresistedTypes().subList(0, Math.min(3, defensive.unresistedTypes().size())));
        }

        var hazards = synergyAnalyzer.analyzeHazardSupport(team);
        if (hazards.hazardSetters().isEmpty()) {
            weaknesses.add("No hazard setter");
        }
        if (!hazards.hasRemoval()) {
            weaknesses.add("No hazard removal");
        }

        var roles = synergyAnalyzer.analyzeRoles(team);
        weaknesses.addAll(roles.issues());

        return weaknesses;
    }

    /**
     * Recommend the 6th Pokemon for an incomplete team.
     */
    public List<PokemonRecommendation> recommendSixthPokemon(Team team, int topN) {
        if (team.getMembers().size() != 5) {
            throw new IllegalArgumentException("Team must have exactly 5 members for 6th recommendation");
        }

        List<Pokemon> candidates = pokemonRepository.findByTierIgnoreCase("OU");
        List<PokemonRecommendation> recommendations = new ArrayList<>();

        // Get current team Pokemon IDs to exclude
        Set<Long> currentPokemonIds = new HashSet<>();
        for (TeamMember member : team.getMembers()) {
            currentPokemonIds.add(member.getPokemon().getId());
        }

        // Current team analysis
        var currentDefensive = typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team);
        var currentOffensive = typeCoverageAnalyzer.analyzeOffensiveCoverage(team);

        for (Pokemon candidate : candidates) {
            if (currentPokemonIds.contains(candidate.getId())) {
                continue;
            }

            // Score how well this Pokemon addresses team weaknesses
            double score = scoreCandidateAddition(team, candidate, currentDefensive, currentOffensive);

            recommendations.add(new PokemonRecommendation(
                candidate.getDisplayName(),
                candidate.getPokedexNumber(),
                candidate.getType1(),
                candidate.getType2(),
                score,
                generateRecommendationReason(team, candidate, currentDefensive, currentOffensive)
            ));
        }

        // Sort by score and take top N
        recommendations.sort((a, b) -> Double.compare(b.score(), a.score()));
        return recommendations.subList(0, Math.min(topN, recommendations.size()));
    }

    private double scoreCandidateAddition(Team team, Pokemon candidate,
                                          TypeCoverageAnalyzer.DefensiveWeaknessResult currentDefensive,
                                          TypeCoverageAnalyzer.OffensiveCoverageResult currentOffensive) {
        double score = 50.0;

        // Bonus for covering critical weaknesses
        for (var weakness : currentDefensive.criticalWeaknesses()) {
            if (candidate.resistsType(weakness) || candidate.isImmuneTo(weakness)) {
                score += 15;
            }
        }

        // Bonus for covering unresisted types
        for (var type : currentDefensive.unresistedTypes()) {
            if (candidate.resistsType(type) || candidate.isImmuneTo(type)) {
                score += 10;
            }
        }

        // Bonus for hitting uncovered types
        for (var type : currentOffensive.uncoveredTypes()) {
            if (candidate.getType1().isSuperEffectiveAgainst(type) ||
                (candidate.getType2() != null && candidate.getType2().isSuperEffectiveAgainst(type))) {
                score += 8;
            }
        }

        // Bonus for good base stats
        if (candidate.getBaseStatTotal() >= 500) {
            score += 5;
        }

        // Penalty for adding more weaknesses
        for (var weakness : currentDefensive.criticalWeaknesses()) {
            if (candidate.isWeakTo(weakness)) {
                score -= 10;
            }
        }

        return Math.max(0, Math.min(100, score));
    }

    private String generateRecommendationReason(Team team, Pokemon candidate,
                                                TypeCoverageAnalyzer.DefensiveWeaknessResult currentDefensive,
                                                TypeCoverageAnalyzer.OffensiveCoverageResult currentOffensive) {
        List<String> reasons = new ArrayList<>();

        for (var weakness : currentDefensive.criticalWeaknesses()) {
            if (candidate.resistsType(weakness)) {
                reasons.add("Resists " + weakness);
            } else if (candidate.isImmuneTo(weakness)) {
                reasons.add("Immune to " + weakness);
            }
        }

        for (var type : currentOffensive.uncoveredTypes()) {
            if (candidate.getType1().isSuperEffectiveAgainst(type)) {
                reasons.add("Hits " + type + " super-effectively");
            }
        }

        return reasons.isEmpty() ? "Good general addition" : String.join(", ", reasons.subList(0, Math.min(3, reasons.size())));
    }

    /**
     * Suggest a replacement for a specific team member.
     */
    public List<PokemonRecommendation> suggestReplacement(Team team, int slotToReplace, int topN) {
        TeamMember toReplace = team.getMembers().stream()
            .filter(m -> m.getSlot() == slotToReplace)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Invalid slot: " + slotToReplace));

        // Create a copy of team without the member to replace
        Team tempTeam = Team.builder()
            .ownerId(team.getOwnerId())
            .name(team.getName())
            .format(team.getFormat())
            .build();

        for (TeamMember member : team.getMembers()) {
            if (member.getSlot() != slotToReplace) {
                tempTeam.addMember(member);
            }
        }

        return recommendSixthPokemon(tempTeam, topN);
    }

    /**
     * Build a core of 3 Pokemon around a given Pokemon.
     */
    public List<PokemonRecommendation> buildCoreAround(Pokemon starter, int topN) {
        List<Pokemon> candidates = pokemonRepository.findByTierIgnoreCase("OU");
        List<PokemonRecommendation> recommendations = new ArrayList<>();

        for (Pokemon candidate : candidates) {
            if (candidate.getId().equals(starter.getId())) {
                continue;
            }

            // Score synergy with starter
            double score = scoreCoreSynergy(starter, candidate);

            recommendations.add(new PokemonRecommendation(
                candidate.getDisplayName(),
                candidate.getPokedexNumber(),
                candidate.getType1(),
                candidate.getType2(),
                score,
                generateCoreSynergyReason(starter, candidate)
            ));
        }

        recommendations.sort((a, b) -> Double.compare(b.score(), a.score()));
        return recommendations.subList(0, Math.min(topN, recommendations.size()));
    }

    private double scoreCoreSynergy(Pokemon p1, Pokemon p2) {
        double score = 50.0;

        // Check weakness coverage
        for (var type : ru.forgear.mainai.entity.PokemonType.values()) {
            double p1Mult = p1.getDefensiveMultiplier(type);
            double p2Mult = p2.getDefensiveMultiplier(type);

            // One resists what the other is weak to
            if (p1Mult >= 2.0 && p2Mult <= 0.5) score += 8;
            if (p2Mult >= 2.0 && p1Mult <= 0.5) score += 8;

            // Immunity covers weakness
            if (p1Mult >= 2.0 && p2Mult == 0) score += 12;
            if (p2Mult >= 2.0 && p1Mult == 0) score += 12;
        }

        // Offensive synergy
        if (p1.getType1().isSuperEffectiveAgainst(p2.getType1()) ||
            (p2.getType2() != null && p1.getType1().isSuperEffectiveAgainst(p2.getType2()))) {
            score += 5;
        }

        return Math.max(0, Math.min(100, score));
    }

    private String generateCoreSynergyReason(Pokemon p1, Pokemon p2) {
        List<String> reasons = new ArrayList<>();

        for (var type : ru.forgear.mainai.entity.PokemonType.values()) {
            if (p1.isWeakTo(type) && (p2.resistsType(type) || p2.isImmuneTo(type))) {
                reasons.add("Covers " + p1.getDisplayName() + "'s " + type + " weakness");
            }
        }

        return reasons.isEmpty() ? "Complementary typing" : reasons.get(0);
    }

    // Result records
    public record TeamRatingResult(
        double overallScore,
        String scoringMethod,
        Map<String, Double> breakdown,
        List<String> strengths,
        List<String> weaknesses
    ) {}

    public record PokemonRecommendation(
        String name,
        Integer pokedexNumber,
        ru.forgear.mainai.entity.PokemonType type1,
        ru.forgear.mainai.entity.PokemonType type2,
        double score,
        String reason
    ) {}
}
