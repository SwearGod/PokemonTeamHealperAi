package ru.forgear.mainai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.forgear.mainai.entity.Move;
import ru.forgear.mainai.entity.PokemonType;

import java.util.List;
import java.util.Optional;

@Repository
public interface MoveRepository extends JpaRepository<Move, Long> {

    Optional<Move> findByNameIgnoreCase(String name);

    List<Move> findByType(PokemonType type);

    List<Move> findByCategory(Move.MoveCategory category);

    List<Move> findByTypeAndCategory(PokemonType type, Move.MoveCategory category);

    @Query("SELECT m FROM Move m WHERE m.power IS NOT NULL AND m.power >= :minPower ORDER BY m.power DESC")
    List<Move> findStrongMoves(@Param("minPower") Integer minPower);

    @Query("SELECT m FROM Move m WHERE m.priority > 0 ORDER BY m.priority DESC")
    List<Move> findPriorityMoves();

    @Query("SELECT m FROM Move m WHERE LOWER(m.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(m.displayName) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Move> searchByName(@Param("query") String query);

    @Query("SELECT m FROM Move m WHERE m.category != 'STATUS' AND m.power IS NOT NULL ORDER BY m.power DESC")
    List<Move> findAllAttackingMoves();

    boolean existsByNameIgnoreCase(String name);
}
