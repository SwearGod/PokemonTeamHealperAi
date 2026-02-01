package ru.forgear.mainai.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;

import java.util.List;
import java.util.Optional;

@Repository
public interface PokemonRepository extends JpaRepository<Pokemon, Long> {

    Optional<Pokemon> findByPokedexNumber(Integer pokedexNumber);

    Optional<Pokemon> findByNameIgnoreCase(String name);

    List<Pokemon> findByType1OrType2(PokemonType type1, PokemonType type2);

    default List<Pokemon> findByType(PokemonType type) {
        return findByType1OrType2(type, type);
    }

    List<Pokemon> findByTierIgnoreCase(String tier);

    List<Pokemon> findByGeneration(Integer generation);

    @Query("SELECT p FROM Pokemon p WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(p.displayName) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Pokemon> searchByName(@Param("query") String query);

    @Query("SELECT p FROM Pokemon p WHERE p.tier = :tier " +
           "AND (p.type1 = :type OR p.type2 = :type)")
    List<Pokemon> findByTierAndType(@Param("tier") String tier, @Param("type") PokemonType type);

    Page<Pokemon> findByTierIgnoreCase(String tier, Pageable pageable);

    @Query("SELECT p FROM Pokemon p WHERE " +
           "(:tier IS NULL OR p.tier = :tier) AND " +
           "(:type IS NULL OR p.type1 = :type OR p.type2 = :type) AND " +
           "(:generation IS NULL OR p.generation = :generation)")
    Page<Pokemon> findWithFilters(
        @Param("tier") String tier,
        @Param("type") PokemonType type,
        @Param("generation") Integer generation,
        Pageable pageable
    );

    @Query("SELECT p FROM Pokemon p WHERE p.tier = 'OU' ORDER BY p.name")
    List<Pokemon> findAllOU();

    @Query("SELECT COUNT(p) FROM Pokemon p WHERE p.tier = :tier")
    long countByTier(@Param("tier") String tier);

    boolean existsByPokedexNumber(Integer pokedexNumber);
}
