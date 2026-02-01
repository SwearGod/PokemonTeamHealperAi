package ru.forgear.mainai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.dto.RealTimeAnalysisRequest;
import ru.forgear.mainai.service.analysis.RealTimeAnalysisService;

import java.util.List;

/**
 * Controller for real-time team analysis during team building.
 * These endpoints don't require authentication and work with temporary team data.
 */
@RestController
@RequestMapping("/api/v1/realtime")
@RequiredArgsConstructor
@Tag(name = "Real-Time Analysis", description = "Real-time team analysis for the team builder UI")
public class RealTimeAnalysisController {

    private final RealTimeAnalysisService realTimeAnalysisService;

    @PostMapping("/analyze")
    @Operation(summary = "Analyze a team in real-time",
               description = "Provides quick analysis of a team being built, without requiring the team to be saved")
    public ResponseEntity<RealTimeAnalysisService.RealTimeAnalysisResult> analyzeTeam(
        @Valid @RequestBody RealTimeAnalysisRequest request
    ) {
        var result = realTimeAnalysisService.analyzeTeam(
            request.pokemonIds(),
            request.format()
        );
        return ResponseEntity.ok(result);
    }

    @PostMapping("/recommend")
    @Operation(summary = "Get Pokemon recommendations for an incomplete team",
               description = "Suggests Pokemon to add to a team based on current composition")
    public ResponseEntity<List<RealTimeAnalysisService.PokemonRecommendationResult>> getRecommendations(
        @RequestBody(required = false) RealTimeAnalysisRequest request,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "5") int topN
    ) {
        List<Long> pokemonIds = request != null ? request.pokemonIds() : List.of();
        String format = request != null ? request.format() : "OU";

        var recommendations = realTimeAnalysisService.getRecommendations(pokemonIds, format, topN);
        return ResponseEntity.ok(recommendations);
    }

    @GetMapping("/recommend/starters")
    @Operation(summary = "Get recommended starter Pokemon",
               description = "Returns top Pokemon to start building a team with")
    public ResponseEntity<List<RealTimeAnalysisService.PokemonRecommendationResult>> getStarterRecommendations(
        @Parameter(description = "Team format")
        @RequestParam(defaultValue = "OU") String format,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "10") int topN
    ) {
        var recommendations = realTimeAnalysisService.getRecommendations(List.of(), format, topN);
        return ResponseEntity.ok(recommendations);
    }
}
