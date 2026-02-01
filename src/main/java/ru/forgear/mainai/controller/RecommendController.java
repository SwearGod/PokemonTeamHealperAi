package ru.forgear.mainai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.repository.PokemonRepository;
import ru.forgear.mainai.repository.TeamRepository;
import ru.forgear.mainai.service.ml.ModelInferenceService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/recommend")
@RequiredArgsConstructor
@Tag(name = "Recommendations", description = "AI-powered team recommendations")
public class RecommendController {

    private final TeamRepository teamRepository;
    private final PokemonRepository pokemonRepository;
    private final ModelInferenceService modelInferenceService;

    @PostMapping("/complete/{teamId}")
    @Operation(summary = "Suggest 6th Pokemon for an incomplete team")
    public ResponseEntity<List<ModelInferenceService.PokemonRecommendation>> recommendSixthPokemon(
        @PathVariable Long teamId,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "5") int topN,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId))
            .filter(team -> team.getMemberCount() == 5)
            .map(team -> modelInferenceService.recommendSixthPokemon(team, topN))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.badRequest().build());
    }

    @PostMapping("/replace/{teamId}/{slot}")
    @Operation(summary = "Suggest replacement for a specific team slot")
    public ResponseEntity<List<ModelInferenceService.PokemonRecommendation>> suggestReplacement(
        @PathVariable Long teamId,
        @PathVariable int slot,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "5") int topN,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        if (slot < 1 || slot > 6) {
            return ResponseEntity.badRequest().build();
        }

        return teamRepository.findByIdWithMembers(teamId)
            .filter(team -> team.getOwnerId().equals(ownerId))
            .map(team -> modelInferenceService.suggestReplacement(team, slot, topN))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/core/{pokemonId}")
    @Operation(summary = "Build a core around a specific Pokemon")
    public ResponseEntity<List<ModelInferenceService.PokemonRecommendation>> buildCore(
        @PathVariable Long pokemonId,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "5") int topN
    ) {
        return pokemonRepository.findById(pokemonId)
            .map(pokemon -> modelInferenceService.buildCoreAround(pokemon, topN))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/core/byName")
    @Operation(summary = "Build a core around a Pokemon by name")
    public ResponseEntity<List<ModelInferenceService.PokemonRecommendation>> buildCoreByName(
        @Parameter(description = "Pokemon name")
        @RequestParam String pokemonName,
        @Parameter(description = "Number of recommendations to return")
        @RequestParam(defaultValue = "5") int topN
    ) {
        return pokemonRepository.findByNameIgnoreCase(pokemonName.toLowerCase().replace(" ", "-"))
            .map(pokemon -> modelInferenceService.buildCoreAround(pokemon, topN))
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/starters")
    @Operation(summary = "Get recommended starter Pokemon for team building")
    public ResponseEntity<List<StarterRecommendation>> getStarterRecommendations(
        @Parameter(description = "Team format (OU, UU, etc.)")
        @RequestParam(defaultValue = "OU") String format
    ) {
        List<Pokemon> tierPokemon = pokemonRepository.findByTierIgnoreCase(format);

        // Recommend top Pokemon by base stat total and type diversity
        List<StarterRecommendation> starters = tierPokemon.stream()
            .sorted((a, b) -> Integer.compare(b.getBaseStatTotal(), a.getBaseStatTotal()))
            .limit(20)
            .map(p -> new StarterRecommendation(
                p.getDisplayName(),
                p.getPokedexNumber(),
                p.getType1(),
                p.getType2(),
                p.getBaseStatTotal(),
                getStarterRole(p),
                getStarterReason(p)
            ))
            .toList();

        return ResponseEntity.ok(starters);
    }

    private String getStarterRole(Pokemon pokemon) {
        int offensiveTotal = pokemon.getAttack() + pokemon.getSpecialAttack();
        int defensiveTotal = pokemon.getHp() + pokemon.getDefense() + pokemon.getSpecialDefense();

        if (pokemon.getSpeed() >= 100 && offensiveTotal >= 220) {
            return "Fast Sweeper";
        } else if (offensiveTotal >= 220) {
            return "Wallbreaker";
        } else if (defensiveTotal >= 350) {
            return "Wall";
        } else if (pokemon.getSpeed() >= 100) {
            return "Pivot/Support";
        } else {
            return "Balanced";
        }
    }

    private String getStarterReason(Pokemon pokemon) {
        if (pokemon.getBaseStatTotal() >= 580) {
            return "Excellent overall stats";
        } else if (pokemon.getSpeed() >= 110) {
            return "Great speed tier";
        } else if (pokemon.getAttack() >= 130 || pokemon.getSpecialAttack() >= 130) {
            return "High offensive power";
        } else if (pokemon.getHp() + pokemon.getDefense() + pokemon.getSpecialDefense() >= 300) {
            return "Great bulk";
        } else {
            return "Solid overall Pokemon";
        }
    }

    public record StarterRecommendation(
        String name,
        Integer pokedexNumber,
        ru.forgear.mainai.entity.PokemonType type1,
        ru.forgear.mainai.entity.PokemonType type2,
        int baseStatTotal,
        String role,
        String reason
    ) {}
}
