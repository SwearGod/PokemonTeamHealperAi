package ru.forgear.mainai.service.analysis;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.*;

import java.util.*;

@Service
@RequiredArgsConstructor
public class SynergyAnalyzer {

    private static final Set<String> HAZARD_MOVES = Set.of(
        "stealth-rock", "spikes", "toxic-spikes", "sticky-web"
    );

    private static final Set<String> HAZARD_REMOVAL_MOVES = Set.of(
        "defog", "rapid-spin", "mortal-spin", "tidy-up"
    );

    private static final Set<String> SETUP_MOVES = Set.of(
        "swords-dance", "dragon-dance", "nasty-plot", "calm-mind",
        "quiver-dance", "shell-smash", "bulk-up", "iron-defense",
        "agility", "rock-polish", "autotomize", "shift-gear"
    );

    private static final Set<String> PRIORITY_MOVES = Set.of(
        "extreme-speed", "bullet-punch", "mach-punch", "ice-shard",
        "aqua-jet", "quick-attack", "shadow-sneak", "sucker-punch",
        "accelerock", "grassy-glide", "jet-punch", "first-impression"
    );

    private static final Set<String> PIVOT_MOVES = Set.of(
        "u-turn", "volt-switch", "flip-turn", "parting-shot",
        "teleport", "baton-pass", "shed-tail"
    );

    /**
     * Find defensive cores - Pokemon pairs that cover each other's weaknesses.
     */
    public List<DefensiveCore> findDefensiveCores(Team team) {
        List<DefensiveCore> cores = new ArrayList<>();
        List<TeamMember> members = team.getMembers();

        for (int i = 0; i < members.size(); i++) {
            for (int j = i + 1; j < members.size(); j++) {
                Pokemon p1 = members.get(i).getPokemon();
                Pokemon p2 = members.get(j).getPokemon();

                // Check if they cover each other's weaknesses
                int coverageScore = calculateCoreCoverage(p1, p2);

                if (coverageScore >= 50) {
                    cores.add(new DefensiveCore(
                        p1.getDisplayName(),
                        p2.getDisplayName(),
                        coverageScore,
                        findSharedResistances(p1, p2),
                        findCoveredWeaknesses(p1, p2)
                    ));
                }
            }
        }

        // Sort by coverage score
        cores.sort((a, b) -> Integer.compare(b.coverageScore(), a.coverageScore()));
        return cores;
    }

    private int calculateCoreCoverage(Pokemon p1, Pokemon p2) {
        int score = 0;

        for (PokemonType type : PokemonType.values()) {
            double mult1 = p1.getDefensiveMultiplier(type);
            double mult2 = p2.getDefensiveMultiplier(type);

            // If one is weak and other resists/immune
            if (mult1 >= 2.0 && mult2 <= 0.5) score += 10;
            if (mult2 >= 2.0 && mult1 <= 0.5) score += 10;

            // If one is weak and other is neutral (partial coverage)
            if (mult1 >= 2.0 && mult2 == 1.0) score += 3;
            if (mult2 >= 2.0 && mult1 == 1.0) score += 3;
        }

        return Math.min(score, 100);
    }

    private List<PokemonType> findSharedResistances(Pokemon p1, Pokemon p2) {
        List<PokemonType> shared = new ArrayList<>();
        for (PokemonType type : PokemonType.values()) {
            if (p1.resistsType(type) && p2.resistsType(type)) {
                shared.add(type);
            }
        }
        return shared;
    }

    private List<PokemonType> findCoveredWeaknesses(Pokemon p1, Pokemon p2) {
        List<PokemonType> covered = new ArrayList<>();
        for (PokemonType type : PokemonType.values()) {
            double mult1 = p1.getDefensiveMultiplier(type);
            double mult2 = p2.getDefensiveMultiplier(type);

            if ((mult1 >= 2.0 && mult2 <= 0.5) || (mult2 >= 2.0 && mult1 <= 0.5)) {
                covered.add(type);
            }
        }
        return covered;
    }

    /**
     * Analyze hazard support in the team.
     */
    public HazardAnalysisResult analyzeHazardSupport(Team team) {
        List<String> hazardSetters = new ArrayList<>();
        List<String> hazardRemovers = new ArrayList<>();
        Set<String> availableHazards = new HashSet<>();
        boolean hasRemoval = false;

        for (TeamMember member : team.getMembers()) {
            String pokemonName = member.getPokemon().getDisplayName();

            for (Move move : member.getMoves()) {
                String moveName = move.getName().toLowerCase();

                if (HAZARD_MOVES.contains(moveName)) {
                    hazardSetters.add(pokemonName + " (" + move.getDisplayName() + ")");
                    availableHazards.add(move.getDisplayName());
                }

                if (HAZARD_REMOVAL_MOVES.contains(moveName)) {
                    hazardRemovers.add(pokemonName + " (" + move.getDisplayName() + ")");
                    hasRemoval = true;
                }
            }
        }

        // Calculate score
        double score = 0;
        if (!hazardSetters.isEmpty()) score += 30;
        if (availableHazards.contains("Stealth Rock")) score += 20;
        if (hasRemoval) score += 30;
        if (availableHazards.size() >= 2) score += 20;

        return new HazardAnalysisResult(
            hazardSetters, hazardRemovers, new ArrayList<>(availableHazards), hasRemoval, score
        );
    }

    /**
     * Analyze speed tiers of the team.
     */
    public SpeedTierResult analyzeSpeedTiers(Team team) {
        List<SpeedTierEntry> entries = new ArrayList<>();
        int fastCount = 0;  // >= 100 base speed
        int slowCount = 0;  // < 60 base speed
        int midCount = 0;   // 60-99 base speed

        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            int baseSpeed = pokemon.getSpeed();
            int calculatedSpeed = member.calculateStat("speed");

            // Check for priority moves
            boolean hasPriority = member.getMoves().stream()
                .anyMatch(m -> PRIORITY_MOVES.contains(m.getName().toLowerCase()));

            // Check for speed boosting moves
            boolean hasSpeedBoost = member.getMoves().stream()
                .anyMatch(m -> m.getName().toLowerCase().contains("dance") ||
                          m.getName().toLowerCase().contains("rock-polish") ||
                          m.getName().toLowerCase().contains("agility"));

            // Check for Choice Scarf
            boolean hasScarf = "Choice Scarf".equalsIgnoreCase(member.getItem());

            String tier;
            if (baseSpeed >= 100) {
                tier = "Fast";
                fastCount++;
            } else if (baseSpeed >= 60) {
                tier = "Mid";
                midCount++;
            } else {
                tier = "Slow";
                slowCount++;
            }

            entries.add(new SpeedTierEntry(
                pokemon.getDisplayName(),
                baseSpeed,
                calculatedSpeed,
                tier,
                hasPriority,
                hasSpeedBoost,
                hasScarf
            ));
        }

        // Sort by calculated speed descending
        entries.sort((a, b) -> Integer.compare(b.calculatedSpeed(), a.calculatedSpeed()));

        // Evaluate distribution
        String distribution;
        if (fastCount >= 3) {
            distribution = "Offense-oriented (fast)";
        } else if (slowCount >= 3) {
            distribution = "Bulky/Trick Room oriented";
        } else {
            distribution = "Balanced";
        }

        return new SpeedTierResult(entries, fastCount, midCount, slowCount, distribution);
    }

    /**
     * Analyze team roles and composition.
     */
    public RoleAnalysisResult analyzeRoles(Team team) {
        int sweepers = 0;
        int walls = 0;
        int supports = 0;
        int pivots = 0;
        List<RoleEntry> roleEntries = new ArrayList<>();

        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            Set<String> roles = new HashSet<>();

            // Determine role based on stats and moves
            int offensiveTotal = pokemon.getAttack() + pokemon.getSpecialAttack();
            int defensiveTotal = pokemon.getDefense() + pokemon.getSpecialDefense() + pokemon.getHp();

            // Check moves for role hints
            boolean hasSetup = member.getMoves().stream()
                .anyMatch(m -> SETUP_MOVES.contains(m.getName().toLowerCase()));
            boolean hasPivot = member.getMoves().stream()
                .anyMatch(m -> PIVOT_MOVES.contains(m.getName().toLowerCase()));

            // Sweeper: high offense, setup moves
            if (offensiveTotal >= 220 || hasSetup) {
                roles.add("Sweeper");
                sweepers++;
            }

            // Wall: high defense, low offense
            if (defensiveTotal >= 300 && offensiveTotal < 180) {
                roles.add("Wall");
                walls++;
            }

            // Support: has utility moves
            if (hasHazardMoves(member) || hasStatusMoves(member)) {
                roles.add("Support");
                supports++;
            }

            // Pivot: has pivot moves
            if (hasPivot) {
                roles.add("Pivot");
                pivots++;
            }

            // Default to balanced if no clear role
            if (roles.isEmpty()) {
                roles.add("Balanced");
            }

            roleEntries.add(new RoleEntry(pokemon.getDisplayName(), new ArrayList<>(roles)));
        }

        // Evaluate team composition
        List<String> issues = new ArrayList<>();
        if (sweepers == 0) issues.add("No clear win condition/sweeper");
        if (walls == 0) issues.add("Lacks defensive backbone");
        if (supports == 0) issues.add("No hazard/status support");
        if (pivots == 0) issues.add("Lacks momentum tools (U-turn, Volt Switch)");

        return new RoleAnalysisResult(roleEntries, sweepers, walls, supports, pivots, issues);
    }

    private boolean hasHazardMoves(TeamMember member) {
        return member.getMoves().stream()
            .anyMatch(m -> HAZARD_MOVES.contains(m.getName().toLowerCase()) ||
                      HAZARD_REMOVAL_MOVES.contains(m.getName().toLowerCase()));
    }

    private boolean hasStatusMoves(TeamMember member) {
        return member.getMoves().stream()
            .anyMatch(Move::isStatusMove);
    }

    // Result records
    public record DefensiveCore(
        String pokemon1,
        String pokemon2,
        int coverageScore,
        List<PokemonType> sharedResistances,
        List<PokemonType> coveredWeaknesses
    ) {}

    public record HazardAnalysisResult(
        List<String> hazardSetters,
        List<String> hazardRemovers,
        List<String> availableHazards,
        boolean hasRemoval,
        double score
    ) {}

    public record SpeedTierResult(
        List<SpeedTierEntry> entries,
        int fastCount,
        int midCount,
        int slowCount,
        String distribution
    ) {}

    public record SpeedTierEntry(
        String pokemonName,
        int baseSpeed,
        int calculatedSpeed,
        String tier,
        boolean hasPriority,
        boolean hasSpeedBoost,
        boolean hasChoiceScarf
    ) {}

    public record RoleAnalysisResult(
        List<RoleEntry> roles,
        int sweepers,
        int walls,
        int supports,
        int pivots,
        List<String> issues
    ) {}

    public record RoleEntry(
        String pokemonName,
        List<String> roles
    ) {}
}
