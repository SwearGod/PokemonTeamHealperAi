package ru.forgear.mainai.service.pokeapi;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

@Service
@Slf4j
public class PokeApiClient {

    private final WebClient webClient;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    public PokeApiClient(@Value("${pokeapi.url:https://pokeapi.co/api/v2}") String baseUrl) {
        ExchangeStrategies strategies = ExchangeStrategies.builder()
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(2 * 1024 * 1024)) // 2MB buffer
            .build();

        this.webClient = WebClient.builder()
            .baseUrl(baseUrl)
            .exchangeStrategies(strategies)
            .build();
    }

    /**
     * Fetch Pokemon data by ID or name.
     */
    @Cacheable(value = "pokemon", key = "#idOrName")
    public PokemonResponse getPokemon(String idOrName) {
        log.debug("Fetching Pokemon: {}", idOrName);

            return webClient.get()
                    .uri("/pokemon/{idOrName}", idOrName.toLowerCase())
                    .retrieve()
                    .bodyToMono(PokemonResponse.class)
                    .timeout(TIMEOUT)
                    .doOnError(e -> log.error("Error fetching Pokemon {}: {}", idOrName, e.getMessage()))
                    .onErrorReturn(new PokemonResponse())
                    .block();

    }

    /**
     * Fetch Pokemon species data (for generation info).
     */
    @Cacheable(value = "species", key = "#idOrName")
    public SpeciesResponse getPokemonSpecies(String idOrName) {
        log.debug("Fetching Pokemon species: {}", idOrName);

        return webClient.get()
                    .uri("/pokemon-species/{idOrName}", idOrName.toLowerCase())
                    .retrieve()
                    .bodyToMono(SpeciesResponse.class)
                    .timeout(TIMEOUT)
                    .doOnError(e -> log.error("Error fetching species {}: {}", idOrName, e.getMessage()))
                    .onErrorReturn(new SpeciesResponse())
                    .block();

    }

    /**
     * Fetch move data by ID or name.
     */
    @Cacheable(value = "moves", key = "#idOrName")
    public MoveResponse getMove(String idOrName) {
        log.debug("Fetching Move: {}", idOrName);
        return webClient.get()
            .uri("/move/{idOrName}", idOrName.toLowerCase())
            .retrieve()
            .bodyToMono(MoveResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching move {}: {}", idOrName, e.getMessage()))
            .onErrorReturn(new MoveResponse())
            .block();
    }

    /**
     * Fetch ability data by ID or name.
     */
    @Cacheable(value = "abilities", key = "#idOrName")
    public AbilityResponse getAbility(String idOrName) {
        log.debug("Fetching Ability: {}", idOrName);
        return webClient.get()
            .uri("/ability/{idOrName}", idOrName.toLowerCase())
            .retrieve()
            .bodyToMono(AbilityResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching ability {}: {}", idOrName, e.getMessage()))
            .onErrorReturn(new AbilityResponse())
            .block();
    }

    /**
     * Fetch type data.
     */
    @Cacheable(value = "types", key = "#idOrName")
    public TypeResponse getType(String idOrName) {
        log.debug("Fetching Type: {}", idOrName);
        return webClient.get()
            .uri("/type/{idOrName}", idOrName.toLowerCase())
            .retrieve()
            .bodyToMono(TypeResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching type {}: {}", idOrName, e.getMessage()))
            .onErrorReturn(new TypeResponse())
            .block();
    }

    /**
     * Fetch list of all Pokemon (paginated).
     */
    public ResourceListResponse getPokemonList(int offset, int limit) {
        log.debug("Fetching Pokemon list: offset={}, limit={}", offset, limit);
        return webClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/pokemon")
                .queryParam("offset", offset)
                .queryParam("limit", limit)
                .build())
            .retrieve()
            .bodyToMono(ResourceListResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching Pokemon list: {}", e.getMessage()))
            .onErrorReturn(new ResourceListResponse())
            .block();
    }

    /**
     * Fetch list of all moves (paginated).
     */
    public ResourceListResponse getMoveList(int offset, int limit) {
        log.debug("Fetching Move list: offset={}, limit={}", offset, limit);
        return webClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/move")
                .queryParam("offset", offset)
                .queryParam("limit", limit)
                .build())
            .retrieve()
            .bodyToMono(ResourceListResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching Move list: {}", e.getMessage()))
            .onErrorReturn(new ResourceListResponse())
            .block();
    }

    /**
     * Fetch list of all abilities (paginated).
     */
    public ResourceListResponse getAbilityList(int offset, int limit) {
        log.debug("Fetching Ability list: offset={}, limit={}", offset, limit);
        return webClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/ability")
                .queryParam("offset", offset)
                .queryParam("limit", limit)
                .build())
            .retrieve()
            .bodyToMono(ResourceListResponse.class)
            .timeout(TIMEOUT)
            .doOnError(e -> log.error("Error fetching Ability list: {}", e.getMessage()))
            .onErrorReturn(new ResourceListResponse())
            .block();
    }

    // Response DTOs
    public record PokemonResponse(
        Integer id,
        String name,
        List<TypeSlot> types,
        List<StatEntry> stats,
        List<AbilitySlot> abilities,
        List<MoveSlot> moves,
        Sprites sprites
    ) {
        public PokemonResponse() {
            this(null, null, List.of(), List.of(), List.of(), List.of(), null);
        }
    }

    public record TypeSlot(Integer slot, NamedResource type) {}
    public record StatEntry(Integer base_stat, NamedResource stat) {}
    public record AbilitySlot(NamedResource ability, Boolean is_hidden, Integer slot) {}
    public record MoveSlot(NamedResource move) {}
    public record Sprites(String front_default) {}

    public record SpeciesResponse(
        Integer id,
        String name,
        NamedResource generation
    ) {
        public SpeciesResponse() {
            this(null, null, null);
        }
    }

    public record MoveResponse(
        Integer id,
        String name,
        Integer power,
        Integer accuracy,
        Integer pp,
        Integer priority,
        NamedResource type,
        NamedResource damage_class,
        List<EffectEntry> effect_entries,
        Integer effect_chance,
        NamedResource target
    ) {
        public MoveResponse() {
            this(null, null, null, null, null, null, null, null, List.of(), null, null);
        }
    }

    public record EffectEntry(String effect, String short_effect, NamedResource language) {}

    public record AbilityResponse(
        Integer id,
        String name,
        NamedResource generation,
        List<EffectEntry> effect_entries
    ) {
        public AbilityResponse() {
            this(null, null, null, List.of());
        }
    }

    public record TypeResponse(
        Integer id,
        String name,
        DamageRelations damage_relations
    ) {
        public TypeResponse() {
            this(null, null, null);
        }
    }

    public record DamageRelations(
        List<NamedResource> double_damage_from,
        List<NamedResource> double_damage_to,
        List<NamedResource> half_damage_from,
        List<NamedResource> half_damage_to,
        List<NamedResource> no_damage_from,
        List<NamedResource> no_damage_to
    ) {}

    public record ResourceListResponse(
        Integer count,
        String next,
        String previous,
        List<NamedResource> results
    ) {
        public ResourceListResponse() {
            this(0, null, null, List.of());
        }
    }

    public record NamedResource(String name, String url) {}
}
