package ru.forgear.mainai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.entity.Team;
import ru.forgear.mainai.repository.TeamRepository;
import ru.forgear.mainai.service.analysis.SynergyAnalyzer;
import ru.forgear.mainai.service.analysis.ThreatAnalyzer;
import ru.forgear.mainai.service.analysis.TypeCoverageAnalyzer;
import ru.forgear.mainai.service.ml.ModelInferenceService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/analysis")
@RequiredArgsConstructor
@Tag(name = "Analysis", description = "Team analysis endpoints")
public class AnalysisController {

    private final TeamRepository teamRepository;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;
    private final SynergyAnalyzer synergyAnalyzer;
    private final ThreatAnalyzer threatAnalyzer;
    private final ModelInferenceService modelInferenceService;

    @PostMapping("/team/{teamId}")
    @Operation(summary = "Get full team analysis")
    public ResponseEntity<FullTeamAnalysis> analyzeTeam(
        @PathVariable Long teamId,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(this::performFullAnalysis)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/coverage/{teamId}")
    @Operation(summary = "Get type coverage analysis only")
    public ResponseEntity<CoverageAnalysis> analyzeCoverage(
        @PathVariable Long teamId,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(team -> new CoverageAnalysis(
                typeCoverageAnalyzer.analyzeOffensiveCoverage(team),
                typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team),
                typeCoverageAnalyzer.calculateCoverageScore(team)
            ))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/threats/{teamId}")
    @Operation(summary = "Get threat analysis only")
    public ResponseEntity<ThreatAnalysis> analyzeThreats(
        @PathVariable Long teamId,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(team -> new ThreatAnalysis(
                threatAnalyzer.analyzeThreatCoverage(team),
                threatAnalyzer.suggestCounters(team),
                threatAnalyzer.identifyLiabilities(team)
            ))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/synergy/{teamId}")
    @Operation(summary = "Get synergy analysis only")
    public ResponseEntity<SynergyAnalysis> analyzeSynergy(
        @PathVariable Long teamId,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(team -> new SynergyAnalysis(
                synergyAnalyzer.findDefensiveCores(team),
                synergyAnalyzer.analyzeHazardSupport(team),
                synergyAnalyzer.analyzeSpeedTiers(team),
                synergyAnalyzer.analyzeRoles(team)
            ))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/rating/{teamId}")
    @Operation(summary = "Get AI team rating")
    public ResponseEntity<ModelInferenceService.TeamRatingResult> rateTeam(
        @PathVariable Long teamId,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(modelInferenceService::rateTeam)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    private FullTeamAnalysis performFullAnalysis(Team team) {
        return new FullTeamAnalysis(
            team.getId(),
            team.getName(),
            team.getMemberCount(),
            modelInferenceService.rateTeam(team),
            new CoverageAnalysis(
                typeCoverageAnalyzer.analyzeOffensiveCoverage(team),
                typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team),
                typeCoverageAnalyzer.calculateCoverageScore(team)
            ),
            new SynergyAnalysis(
                synergyAnalyzer.findDefensiveCores(team),
                synergyAnalyzer.analyzeHazardSupport(team),
                synergyAnalyzer.analyzeSpeedTiers(team),
                synergyAnalyzer.analyzeRoles(team)
            ),
            new ThreatAnalysis(
                threatAnalyzer.analyzeThreatCoverage(team),
                threatAnalyzer.suggestCounters(team),
                threatAnalyzer.identifyLiabilities(team)
            )
        );
    }

    // Response records
    public record FullTeamAnalysis(
        Long teamId,
        String teamName,
        int memberCount,
        ModelInferenceService.TeamRatingResult rating,
        CoverageAnalysis coverage,
        SynergyAnalysis synergy,
        ThreatAnalysis threats
    ) {}

    public record CoverageAnalysis(
        TypeCoverageAnalyzer.OffensiveCoverageResult offensive,
        TypeCoverageAnalyzer.DefensiveWeaknessResult defensive,
        double overallScore
    ) {}

    public record SynergyAnalysis(
        List<SynergyAnalyzer.DefensiveCore> defensiveCores,
        SynergyAnalyzer.HazardAnalysisResult hazards,
        SynergyAnalyzer.SpeedTierResult speedTiers,
        SynergyAnalyzer.RoleAnalysisResult roles
    ) {}

    public record ThreatAnalysis(
        ThreatAnalyzer.ThreatAnalysisResult threatCoverage,
        List<ThreatAnalyzer.CounterSuggestion> counterSuggestions,
        List<ThreatAnalyzer.LiabilityEntry> liabilities
    ) {}
}
