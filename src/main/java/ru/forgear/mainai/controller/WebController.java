package ru.forgear.mainai.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.entity.Team;
import ru.forgear.mainai.repository.PokemonRepository;
import ru.forgear.mainai.repository.TeamRepository;
import ru.forgear.mainai.service.analysis.SynergyAnalyzer;
import ru.forgear.mainai.service.analysis.ThreatAnalyzer;
import ru.forgear.mainai.service.analysis.TypeCoverageAnalyzer;
import ru.forgear.mainai.service.ml.ModelInferenceService;
import ru.forgear.mainai.service.pokeapi.PokeApiSyncService;

import java.util.Arrays;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class WebController {

    private final PokemonRepository pokemonRepository;
    private final TeamRepository teamRepository;
    private final PokeApiSyncService pokeApiSyncService;
    private final TypeCoverageAnalyzer typeCoverageAnalyzer;
    private final SynergyAnalyzer synergyAnalyzer;
    private final ThreatAnalyzer threatAnalyzer;
    private final ModelInferenceService modelInferenceService;

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("pokemonCount", pokemonRepository.count());
        model.addAttribute("syncing", pokeApiSyncService.isSyncing());
        return "index";
    }

    @GetMapping("/pokemon")
    public String pokemonList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) PokemonType type,
            @RequestParam(required = false) String tier,
            Model model
    ) {
        Page<Pokemon> pokemonPage;

        if (search != null && !search.isBlank()) {
            List<Pokemon> results = pokemonRepository.searchByName(search);
            model.addAttribute("pokemon", results);
            model.addAttribute("totalPages", 1);
            model.addAttribute("currentPage", 0);
        } else {
            pokemonPage = pokemonRepository.findWithFilters(
                tier, type, null,
                PageRequest.of(page, size, Sort.by("pokedexNumber"))
            );
            model.addAttribute("pokemon", pokemonPage.getContent());
            model.addAttribute("totalPages", pokemonPage.getTotalPages());
            model.addAttribute("currentPage", page);
        }

        model.addAttribute("types", PokemonType.values());
        model.addAttribute("tiers", List.of("OU", "UU", "RU", "NU", "PU", "Ubers"));
        model.addAttribute("search", search);
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedTier", tier);

        return "pokemon/list";
    }

    @GetMapping("/pokemon/{id}")
    public String pokemonDetail(@PathVariable Long id, Model model) {
        return pokemonRepository.findById(id)
            .map(pokemon -> {
                model.addAttribute("pokemon", pokemon);
                model.addAttribute("typeChart", typeCoverageAnalyzer.getPokemonTypeChart(pokemon));
                return "pokemon/detail";
            })
            .orElse("redirect:/pokemon");
    }

    @GetMapping("/teams")
    public String teamList(Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        String ownerId = principal.getAttribute("sub");
        List<Team> teams = teamRepository.findByOwnerId(ownerId);
        model.addAttribute("teams", teams);
        model.addAttribute("username", principal.getAttribute("preferred_username"));

        return "team/list";
    }

    @GetMapping("/teams/new")
    public String newTeam(Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        model.addAttribute("pokemon", pokemonRepository.findByTierIgnoreCase("OU"));
        model.addAttribute("allPokemon", pokemonRepository.findAll());
        model.addAttribute("types", PokemonType.values());

        return "team/builder";
    }

    @GetMapping("/teams/{id}")
    public String teamDetail(@PathVariable Long id, Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(team -> {
                model.addAttribute("team", team);
                return "team/detail";
            })
            .orElse("redirect:/teams");
    }

    @GetMapping("/teams/{id}/edit")
    public String editTeam(@PathVariable Long id, Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId))
            .map(team -> {
                model.addAttribute("team", team);
                model.addAttribute("pokemon", pokemonRepository.findByTierIgnoreCase("OU"));
                model.addAttribute("allPokemon", pokemonRepository.findAll());
                model.addAttribute("types", PokemonType.values());
                return "team/builder";
            })
            .orElse("redirect:/teams");
    }

    @GetMapping("/teams/{id}/analysis")
    public String teamAnalysis(@PathVariable Long id, Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(team -> {
                model.addAttribute("team", team);
                model.addAttribute("rating", modelInferenceService.rateTeam(team));
                model.addAttribute("offensive", typeCoverageAnalyzer.analyzeOffensiveCoverage(team));
                model.addAttribute("defensive", typeCoverageAnalyzer.analyzeDefensiveWeaknesses(team));
                model.addAttribute("cores", synergyAnalyzer.findDefensiveCores(team));
                model.addAttribute("hazards", synergyAnalyzer.analyzeHazardSupport(team));
                model.addAttribute("speed", synergyAnalyzer.analyzeSpeedTiers(team));
                model.addAttribute("roles", synergyAnalyzer.analyzeRoles(team));
                model.addAttribute("threats", threatAnalyzer.analyzeThreatCoverage(team));
                return "team/analysis";
            })
            .orElse("redirect:/teams");
    }

    @GetMapping("/teams/{id}/recommend")
    public String teamRecommend(@PathVariable Long id, Model model, @AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return "redirect:/oauth2/authorization/keycloak";
        }

        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId))
            .filter(team -> team.getMemberCount() == 5)
            .map(team -> {
                model.addAttribute("team", team);
                model.addAttribute("recommendations", modelInferenceService.recommendSixthPokemon(team, 10));
                return "team/recommend";
            })
            .orElse("redirect:/teams");
    }

    @GetMapping("/sync")
    public String syncPage(Model model) {
        model.addAttribute("syncing", pokeApiSyncService.isSyncing());
        model.addAttribute("pokemonCount", pokemonRepository.count());
        return "sync";
    }

    @PostMapping("/sync/start")
    public String startSync() {
        if (!pokeApiSyncService.isSyncing()) {
            new Thread(pokeApiSyncService::syncAllData).start();
        }
        return "redirect:/sync";
    }
}
