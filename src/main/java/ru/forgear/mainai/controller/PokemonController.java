package ru.forgear.mainai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.dto.PokemonDto;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.repository.PokemonRepository;
import ru.forgear.mainai.service.analysis.TypeCoverageAnalyzer;
import ru.forgear.mainai.service.pokeapi.PokeApiSyncService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/pokemon")
@RequiredArgsConstructor
@Tag(name = "Pokemon", description = "Pokemon data endpoints")
public class PokemonController {

    private final PokemonRepository pokemonRepository;
    private final PokeApiSyncService pokeApiSyncService;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;

    @GetMapping
    @Operation(summary = "List all Pokemon with optional filters")
    public ResponseEntity<Page<PokemonDto>> listPokemon(
        @Parameter(description = "Filter by tier (OU, UU, RU, etc.)")
        @RequestParam(required = false) String tier,

        @Parameter(description = "Filter by type")
        @RequestParam(required = false) PokemonType type,

        @Parameter(description = "Filter by generation (1-9)")
        @RequestParam(required = false) Integer generation,

        @Parameter(description = "Page number (0-indexed)")
        @RequestParam(defaultValue = "0") int page,

        @Parameter(description = "Page size")
        @RequestParam(defaultValue = "20") int size,

        @Parameter(description = "Sort by field")
        @RequestParam(defaultValue = "pokedexNumber") String sortBy
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(sortBy));
        Page<Pokemon> pokemonPage = pokemonRepository.findWithFilters(tier, type, generation, pageable);
        return ResponseEntity.ok(pokemonPage.map(PokemonDto::fromEntity));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Pokemon by ID or Pokedex number")
    public ResponseEntity<PokemonDto> getPokemon(
        @PathVariable Long id
    ) {
        return pokemonRepository.findById(id)
            .map(PokemonDto::fromEntity)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pokedex/{number}")
    @Operation(summary = "Get Pokemon by Pokedex number")
    public ResponseEntity<PokemonDto> getByPokedexNumber(
        @PathVariable Integer number
    ) {
        return pokemonRepository.findByPokedexNumber(number)
            .map(PokemonDto::fromEntity)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    @Operation(summary = "Search Pokemon by name")
    public ResponseEntity<List<PokemonDto>> searchPokemon(
        @Parameter(description = "Search query")
        @RequestParam String q
    ) {
        if (q == null || q.length() < 2) {
            return ResponseEntity.badRequest().build();
        }

        List<PokemonDto> results = pokemonRepository.searchByName(q).stream()
            .map(PokemonDto::fromEntity)
            .limit(20)
            .toList();

        return ResponseEntity.ok(results);
    }

    @GetMapping("/tier/{tier}")
    @Operation(summary = "Get all Pokemon in a specific tier")
    public ResponseEntity<List<PokemonDto>> getByTier(
        @PathVariable String tier
    ) {
        List<PokemonDto> pokemon = pokemonRepository.findByTierIgnoreCase(tier).stream()
            .map(PokemonDto::fromEntity)
            .toList();
        return ResponseEntity.ok(pokemon);
    }

    @GetMapping("/type/{type}")
    @Operation(summary = "Get all Pokemon of a specific type")
    public ResponseEntity<List<PokemonDto>> getByType(
        @PathVariable PokemonType type
    ) {
        List<PokemonDto> pokemon = pokemonRepository.findByType(type).stream()
            .map(PokemonDto::fromEntity)
            .toList();
        return ResponseEntity.ok(pokemon);
    }

    @GetMapping("/{id}/type-chart")
    @Operation(summary = "Get type matchup chart for a Pokemon")
    public ResponseEntity<TypeCoverageAnalyzer.PokemonTypeChart> getTypeChart(
        @PathVariable Long id
    ) {
        return pokemonRepository.findById(id)
            .map(typeCoverageAnalyzer::getPokemonTypeChart)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/sync")
    @Operation(summary = "Trigger Pokemon data sync from PokeAPI")
    public ResponseEntity<Map<String, String>> triggerSync() {
        if (pokeApiSyncService.isSyncing()) {
            return ResponseEntity.ok(Map.of(
                "status", "in_progress",
                "message", "Sync is already in progress"
            ));
        }

        // Run sync asynchronously
        new Thread(pokeApiSyncService::syncAllData).start();

        return ResponseEntity.accepted().body(Map.of(
            "status", "started",
            "message", "Pokemon data sync has been started"
        ));
    }

    @GetMapping("/sync/status")
    @Operation(summary = "Check sync status")
    public ResponseEntity<Map<String, Object>> getSyncStatus() {
        return ResponseEntity.ok(Map.of(
            "syncing", pokeApiSyncService.isSyncing(),
            "totalPokemon", pokemonRepository.count()
        ));
    }
}
