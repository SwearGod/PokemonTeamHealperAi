package ru.forgear.mainai.service.analysis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.forgear.mainai.entity.*;
import ru.forgear.mainai.repository.PokemonRepository;

import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class ThreatAnalyzer {

    private final PokemonRepository pokemonRepository;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;

    // Top OU threats (common usage stats Pokemon)
    // This would ideally be fetched from Smogon usage stats
    private static final List<String> TOP_OU_THREATS = List.of(
        "landorus-therian", "dragapult", "heatran", "ferrothorn", "toxapex",
        "corviknight", "clefable", "rillaboom", "urshifu-rapid-strike", "cinderace",
        "garchomp", "volcarona", "tapu-koko", "kartana", "blacephalon",
        "weavile", "magnezone", "slowking-galar", "tyranitar", "gyarados",
        "dragonite", "blaziken", "lucario", "gengar", "alakazam",
        "scizor", "rotom-wash", "pelipper", "kingambit", "iron-valiant"
    );

    /**
     * Analyze how well the team handles top meta threats.
     */
    public ThreatAnalysisResult analyzeThreatCoverage(Team team) {
        List<ThreatEntry> threatEntries = new ArrayList<>();
        List<String> unbeatableThreats = new ArrayList<>();
        int threatsHandled = 0;

        for (String threatName : TOP_OU_THREATS) {
            Optional<Pokemon> threatOpt = pokemonRepository.findByNameIgnoreCase(threatName);
            if (threatOpt.isEmpty()) {
                continue;
            }

            Pokemon threat = threatOpt.get();
            ThreatAssessment assessment = assessThreat(team, threat);

            threatEntries.add(new ThreatEntry(
                threat.getDisplayName(),
                threat.getType1(),
                threat.getType2(),
                assessment.canHandle(),
                assessment.counters(),
                assessment.checks(),
                assessment.severity()
            ));

            if (assessment.canHandle()) {
                threatsHandled++;
            } else if (assessment.severity().equals("Critical")) {
                unbeatableThreats.add(threat.getDisplayName());
            }
        }

        double coverageScore = (threatsHandled / (double) threatEntries.size()) * 100;

        return new ThreatAnalysisResult(
            threatEntries,
            unbeatableThreats,
            threatsHandled,
            threatEntries.size(),
            coverageScore
        );
    }

    private ThreatAssessment assessThreat(Team team, Pokemon threat) {
        List<String> counters = new ArrayList<>();
        List<String> checks = new ArrayList<>();

        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            CounterType counterType = evaluateMatchup(pokemon, member, threat);

            switch (counterType) {
                case COUNTER -> counters.add(pokemon.getDisplayName());
                case CHECK -> checks.add(pokemon.getDisplayName());
                case NEUTRAL, LOSES -> {}
            }
        }

        boolean canHandle = !counters.isEmpty() || checks.size() >= 2;
        String severity;
        if (!counters.isEmpty()) {
            severity = "Low";
        } else if (!checks.isEmpty()) {
            severity = "Medium";
        } else {
            severity = "Critical";
        }

        return new ThreatAssessment(canHandle, counters, checks, severity);
    }

    private CounterType evaluateMatchup(Pokemon teamMon, TeamMember member, Pokemon threat) {
        // Check type matchup
        double offensiveAdvantage = 0;
        double defensiveAdvantage = 0;

        // Can we hit the threat super-effectively?
        for (Move move : member.getMoves()) {
            if (move.isAttackingMove()) {
                double mult = move.getType().getEffectivenessAgainst(threat.getType1(), threat.getType2());
                offensiveAdvantage = Math.max(offensiveAdvantage, mult);
            }
        }

        // How well do we resist the threat's STAB?
        double threatDamage1 = threat.getType1().getEffectivenessAgainst(teamMon.getType1(), teamMon.getType2());
        double threatDamage2 = threat.getType2() != null ?
            threat.getType2().getEffectivenessAgainst(teamMon.getType1(), teamMon.getType2()) : 1.0;
        defensiveAdvantage = 1.0 / Math.max(threatDamage1, threatDamage2);

        // Compare stats
        int teamMonBulk = teamMon.getHp() + teamMon.getDefense() + teamMon.getSpecialDefense();
        int threatOffense = threat.getAttack() + threat.getSpecialAttack();

        // Counter: can switch in repeatedly and win
        if (offensiveAdvantage >= 2.0 && defensiveAdvantage >= 2.0) {
            return CounterType.COUNTER;
        }

        // Counter: extremely bulky with advantage
        if (teamMonBulk > 350 && (offensiveAdvantage >= 2.0 || defensiveAdvantage >= 2.0)) {
            return CounterType.COUNTER;
        }

        // Check: can revenge kill or trade
        if (offensiveAdvantage >= 2.0) {
            return CounterType.CHECK;
        }

        // Check: can take a hit and do significant damage
        if (defensiveAdvantage >= 1.5 && member.calculateStat("speed") > threat.getSpeed()) {
            return CounterType.CHECK;
        }

        // Neutral or loses
        if (defensiveAdvantage < 1.0 && offensiveAdvantage < 1.5) {
            return CounterType.LOSES;
        }

        return CounterType.NEUTRAL;
    }

    /**
     * Suggest counters for threats the team struggles with.
     */
    public List<CounterSuggestion> suggestCounters(Team team) {
        ThreatAnalysisResult analysis = analyzeThreatCoverage(team);
        List<CounterSuggestion> suggestions = new ArrayList<>();

        for (String threatName : analysis.unbeatableThreats()) {
            Optional<Pokemon> threatOpt = pokemonRepository.findByNameIgnoreCase(threatName.toLowerCase().replace(" ", "-"));
            if (threatOpt.isEmpty()) continue;

            Pokemon threat = threatOpt.get();
            List<Pokemon> potentialCounters = findPotentialCounters(threat);

            suggestions.add(new CounterSuggestion(
                threatName,
                potentialCounters.stream()
                    .map(Pokemon::getDisplayName)
                    .limit(5)
                    .toList()
            ));
        }

        return suggestions;
    }

    private List<Pokemon> findPotentialCounters(Pokemon threat) {
        List<Pokemon> counters = new ArrayList<>();

        // Find Pokemon that resist threat's STAB and hit it super-effectively
        List<Pokemon> ouPokemon = pokemonRepository.findByTierIgnoreCase("OU");

        for (Pokemon candidate : ouPokemon) {
            // Resist threat's STAB
            double resist1 = threat.getType1().getEffectivenessAgainst(candidate.getType1(), candidate.getType2());
            double resist2 = threat.getType2() != null ?
                threat.getType2().getEffectivenessAgainst(candidate.getType1(), candidate.getType2()) : 1.0;

            // Hit threat super-effectively
            double hit1 = candidate.getType1().getEffectivenessAgainst(threat.getType1(), threat.getType2());
            double hit2 = candidate.getType2() != null ?
                candidate.getType2().getEffectivenessAgainst(threat.getType1(), threat.getType2()) : 1.0;

            if ((resist1 <= 0.5 || resist2 <= 0.5) && (hit1 >= 2.0 || hit2 >= 2.0)) {
                counters.add(candidate);
            }
        }

        // Sort by base stat total
        counters.sort((a, b) -> Integer.compare(b.getBaseStatTotal(), a.getBaseStatTotal()));

        return counters;
    }

    /**
     * Identify Pokemon on the team that are liabilities.
     */
    public List<LiabilityEntry> identifyLiabilities(Team team) {
        List<LiabilityEntry> liabilities = new ArrayList<>();
        ThreatAnalysisResult threats = analyzeThreatCoverage(team);

        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();
            List<String> threatenedBy = new ArrayList<>();
            int threatCount = 0;

            for (String threatName : TOP_OU_THREATS) {
                Optional<Pokemon> threatOpt = pokemonRepository.findByNameIgnoreCase(threatName);
                if (threatOpt.isEmpty()) continue;

                Pokemon threat = threatOpt.get();
                CounterType matchup = evaluateMatchup(pokemon, member, threat);

                if (matchup == CounterType.LOSES) {
                    threatenedBy.add(threat.getDisplayName());
                    threatCount++;
                }
            }

            if (threatCount >= 5) {
                liabilities.add(new LiabilityEntry(
                    pokemon.getDisplayName(),
                    threatenedBy,
                    "High - loses to many common threats"
                ));
            } else if (threatCount >= 3) {
                liabilities.add(new LiabilityEntry(
                    pokemon.getDisplayName(),
                    threatenedBy,
                    "Medium - several problematic matchups"
                ));
            }
        }

        return liabilities;
    }

    private enum CounterType {
        COUNTER,  // Can switch in and win
        CHECK,    // Can revenge kill or trade favorably
        NEUTRAL,  // Even matchup
        LOSES     // Threat wins
    }

    private record ThreatAssessment(
        boolean canHandle,
        List<String> counters,
        List<String> checks,
        String severity
    ) {}

    // Result records
    public record ThreatAnalysisResult(
        List<ThreatEntry> threats,
        List<String> unbeatableThreats,
        int threatsHandled,
        int totalThreats,
        double coverageScore
    ) {}

    public record ThreatEntry(
        String pokemonName,
        PokemonType type1,
        PokemonType type2,
        boolean canHandle,
        List<String> counters,
        List<String> checks,
        String severity
    ) {}

    public record CounterSuggestion(
        String threat,
        List<String> suggestedCounters
    ) {}

    public record LiabilityEntry(
        String pokemonName,
        List<String> threatenedBy,
        String severity
    ) {}
}
