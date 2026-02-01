package ru.forgear.mainai.service.pokeapi;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.forgear.mainai.entity.Ability;
import ru.forgear.mainai.entity.Move;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.repository.AbilityRepository;
import ru.forgear.mainai.repository.MoveRepository;
import ru.forgear.mainai.repository.PokemonRepository;

import java.util.HashSet;
import java.util.Set;

/**
 * Helper service for syncing individual entities in separate transactions.
 * This prevents session corruption from propagating across sync operations.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PokeApiSyncHelper {

    private final PokeApiClient pokeApiClient;
    private final PokemonRepository pokemonRepository;
    private final MoveRepository moveRepository;
    private final AbilityRepository abilityRepository;
    private final EntityManager entityManager;

    /**
     * Sync a single ability in a new transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = Exception.class)
    public boolean syncAbility(String name) {
        try {
            if (abilityRepository.existsByNameIgnoreCase(name)) {
                return false;
            }

            var abilityData = pokeApiClient.getAbility(name);
            if (abilityData.id() == null) {
                return false;
            }

            Ability ability = mapAbility(abilityData);
            abilityRepository.save(ability);
            abilityRepository.flush();
            return true;
        } catch (Exception e) {
            log.warn("Error syncing ability {}: {}", name, e.getMessage());
            entityManager.clear();
            return false;
        }
    }

    /**
     * Sync a single move in a new transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = Exception.class)
    public boolean syncMove(String name) {
        try {
            if (moveRepository.existsByNameIgnoreCase(name)) {
                return false;
            }

            var moveData = pokeApiClient.getMove(name);
            if (moveData.id() == null) {
                return false;
            }

            Move move = mapMove(moveData);
            moveRepository.save(move);
            moveRepository.flush();
            return true;
        } catch (Exception e) {
            log.warn("Error syncing move {}: {}", name, e.getMessage());
            // Clear session to prevent corruption
            entityManager.clear();
            return false;
        }
    }

    /**
     * Sync a single Pokemon in a new transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = Exception.class)
    public boolean syncPokemon(int id) {
        try {
            if (pokemonRepository.existsByPokedexNumber(id)) {
                return false;
            }

            var pokemonData = pokeApiClient.getPokemon(String.valueOf(id));
            if (pokemonData.id() == null) {
                return false;
            }

            var
                    speciesData = pokeApiClient.getPokemonSpecies(String.valueOf(id));
            Pokemon pokemon = mapPokemon(pokemonData, speciesData);
            pokemonRepository.save(pokemon);
            pokemonRepository.flush();

            return true;
        } catch (Exception e) {
            log.warn("Error syncing Pokemon {}: {}", id, e.getMessage());
            entityManager.clear();
            return false;
        }
    }

    private Pokemon mapPokemon(PokeApiClient.PokemonResponse data, PokeApiClient.SpeciesResponse species) {
        // Extract types
        PokemonType type1 = null;
        PokemonType type2 = null;
        for (var typeSlot : data.types()) {
            try {
                PokemonType type = PokemonType.fromString(typeSlot.type().name());
                if (typeSlot.slot() == 1) {
                    type1 = type;
                } else {
                    type2 = type;
                }
            } catch (Exception e) {
                log.warn("Unknown type: {}", typeSlot.type().name());
            }
        }

        // Extract stats
        int hp = 0, atk = 0, def = 0, spa = 0, spd = 0, spe = 0;
        for (var stat : data.stats()) {
            switch (stat.stat().name()) {
                case "hp" -> hp = stat.base_stat();
                case "attack" -> atk = stat.base_stat();
                case "defense" -> def = stat.base_stat();
                case "special-attack" -> spa = stat.base_stat();
                case "special-defense" -> spd = stat.base_stat();
                case "speed" -> spe = stat.base_stat();
            }
        }

        // Extract generation
        int generation = 1;
        if (species != null && species.generation() != null) {
            String genName = species.generation().name();
            generation = parseGeneration(genName);
        }

        // Map abilities - fresh query to avoid session issues
        Set<Ability> abilities = new HashSet<>();
        for (var abilitySlot : data.abilities()) {
            abilityRepository.findByNameIgnoreCase(abilitySlot.ability().name())
                .ifPresent(abilities::add);
        }

        // Map moves - limit to first 20 moves to avoid session overload
        Set<Move> moves = new HashSet<>();
        int moveCount = 0;
        for (var moveSlot : data.moves()) {
            if (moveCount >= 20) break; // Limit moves per Pokemon to prevent session issues
            moveRepository.findByNameIgnoreCase(moveSlot.move().name())
                .ifPresent(m -> moves.add(m));
            moveCount++;
        }

        return Pokemon.builder()
            .pokedexNumber(data.id())
            .name(data.name())
            .displayName(formatDisplayName(data.name()))
            .type1(type1)
            .type2(type2)
            .hp(hp)
            .attack(atk)
            .defense(def)
            .specialAttack(spa)
            .specialDefense(spd)
            .speed(spe)
            .generation(generation)
            .spriteUrl(data.sprites() != null ? data.sprites().front_default() : null)
            .abilities(abilities)
            .moves(moves)
            .tier("OU")
            .build();
    }

    private Move mapMove(PokeApiClient.MoveResponse data) {
        PokemonType type = null;
        try {
            if (data.type() != null) {
                type = PokemonType.fromString(data.type().name());
            }
        } catch (Exception e) {
            log.warn("Unknown move type: {}", data.type().name());
        }

        Move.MoveCategory category = Move.MoveCategory.STATUS;
        if (data.damage_class() != null) {
            category = switch (data.damage_class().name().toLowerCase()) {
                case "physical" -> Move.MoveCategory.PHYSICAL;
                case "special" -> Move.MoveCategory.SPECIAL;
                default -> Move.MoveCategory.STATUS;
            };
        }

        String effect = null;
        if (data.effect_entries() != null) {
            for (var entry : data.effect_entries()) {
                if (entry.language() != null && "en".equals(entry.language().name())) {
                    effect = entry.short_effect();
                    break;
                }
            }
        }

        return Move.builder()
            .name(data.name())
            .displayName(formatDisplayName(data.name()))
            .type(type)
            .category(category)
            .power(data.power())
            .accuracy(data.accuracy())
            .pp(data.pp() != null ? data.pp() : 5)
            .priority(data.priority() != null ? data.priority() : 0)
            .effect(effect)
            .effectChance(data.effect_chance())
            .target(data.target() != null ? data.target().name() : null)
            .build();
    }

    private Ability mapAbility(PokeApiClient.AbilityResponse data) {
        String effect = null;
        if (data.effect_entries() != null) {
            for (var entry : data.effect_entries()) {
                if (entry.language() != null && "en".equals(entry.language().name())) {
                    effect = entry.short_effect();
                    break;
                }
            }
        }

        int generation = 1;
        if (data.generation() != null) {
            generation = parseGeneration(data.generation().name());
        }

        return Ability.builder()
            .name(data.name())
            .displayName(formatDisplayName(data.name()))
            .effect(effect)
            .generation(generation)
            .isHidden(false)
            .build();
    }

    private int parseGeneration(String genName) {
        return switch (genName.replace("generation-", "")) {
            case "i" -> 1;
            case "ii" -> 2;
            case "iii" -> 3;
            case "iv" -> 4;
            case "v" -> 5;
            case "vi" -> 6;
            case "vii" -> 7;
            case "viii" -> 8;
            case "ix" -> 9;
            default -> 1;
        };
    }

    private String formatDisplayName(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        String[] parts = name.split("-");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                result.append(" ");
            }
            String part = parts[i];
            if (!part.isEmpty()) {
                result.append(Character.toUpperCase(part.charAt(0)));
                if (part.length() > 1) {
                    result.append(part.substring(1));
                }
            }
        }
        return result.toString();
    }
}
