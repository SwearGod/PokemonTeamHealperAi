package ru.forgear.mainai.service.pokeapi;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.repository.PokemonRepository;

import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
@RequiredArgsConstructor
public class PokeApiSyncService {

    private final PokeApiClient pokeApiClient;
    private final PokeApiSyncHelper syncHelper;
    private final PokemonRepository pokemonRepository;

    private final AtomicBoolean isSyncing = new AtomicBoolean(false);

    // Max Pokemon ID to sync (Gen 1-9)
    private static final int MAX_POKEMON_ID = 1025;
    private static final int BATCH_SIZE = 100;

    /**
     * Sync all Pokemon data from PokeAPI.
     * Runs on application startup and daily at 3 AM.
     */
    @Scheduled(cron = "0 0 3 * * *") // Daily at 3 AM
    @Async
    public void scheduledSync() {
        if (pokemonRepository.count() == 0) {
            log.info("Database empty, starting full sync...");
            syncAllData();
        }
    }

    /**
     * Trigger a full sync of all Pokemon data.
     * Each entity is synced in its own transaction to prevent session corruption.
     */
    public void syncAllData() {
        if (!isSyncing.compareAndSet(false, true)) {
            log.warn("Sync already in progress, skipping...");
            return;
        }

        try {
            log.info("Starting full Pokemon data sync...");
            syncAbilities();
            syncMoves();
            syncPokemon();
            log.info("Full sync completed successfully");
        } catch (Exception e) {
            log.error("Error during sync: {}", e.getMessage(), e);
        } finally {
            isSyncing.set(false);
        }
    }

    /**
     * Sync all abilities.
     */
    public void syncAbilities() {
        log.info("Syncing abilities...");
        int offset = 0;
        int synced = 0;

        while (true) {
            var listResponse = pokeApiClient.getAbilityList(offset, BATCH_SIZE);
            if (listResponse.results() == null || listResponse.results().isEmpty()) {
                break;
            }

            for (var resource : listResponse.results()) {
                if (syncHelper.syncAbility(resource.name())) {
                    synced++;
                }
            }

            offset += BATCH_SIZE;
            if (listResponse.next() == null) {
                break;
            }
        }

        log.info("Synced {} abilities", synced);
    }

    /**
     * Sync all moves.
     */
    public void syncMoves() {
        log.info("Syncing moves...");
        int offset = 0;
        int synced = 0;

        while (true) {
            var listResponse = pokeApiClient.getMoveList(offset, BATCH_SIZE);
            if (listResponse.results() == null || listResponse.results().isEmpty()) {
                break;
            }

            for (var resource : listResponse.results()) {
                if (syncHelper.syncMove(resource.name())) {
                    synced++;
                }
            }

            offset += BATCH_SIZE;
            if (listResponse.next() == null) {
                break;
            }
        }

        log.info("Synced {} moves", synced);
    }

    /**
     * Sync all Pokemon.
     */
    public void syncPokemon() {
        log.info("Syncing Pokemon (1-{})...", MAX_POKEMON_ID);
        int synced = 0;

        for (int id = 1; id <= MAX_POKEMON_ID; id++) {
            if (syncHelper.syncPokemon(id)) {
                synced++;

                if (synced % 100 == 0) {
                    log.info("Synced {} Pokemon...", synced);
                }
            }
        }

        log.info("Synced {} Pokemon", synced);
    }

    /**
     * Sync a single Pokemon by name or ID.
     */
    @Transactional
    public Pokemon syncSinglePokemon(String nameOrId) {
        var pokemonData = pokeApiClient.getPokemon(nameOrId);
        if (pokemonData.id() == null) {
            return null;
        }

        // Check if already exists
        var existing = pokemonRepository.findByPokedexNumber(pokemonData.id());
        if (existing.isPresent()) {
            return existing.get();
        }

        // Sync using helper (in separate transaction)
        int id = pokemonData.id();
        syncHelper.syncPokemon(id);

        // Fetch and return the synced Pokemon
        return pokemonRepository.findByPokedexNumber(id).orElse(null);
    }

    public boolean isSyncing() {
        return isSyncing.get();
    }
}
