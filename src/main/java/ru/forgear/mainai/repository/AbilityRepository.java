package ru.forgear.mainai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.forgear.mainai.entity.Ability;

import java.util.List;
import java.util.Optional;

@Repository
public interface AbilityRepository extends JpaRepository<Ability, Long> {

    Optional<Ability> findByNameIgnoreCase(String name);

    List<Ability> findByIsHidden(Boolean isHidden);

    List<Ability> findByGeneration(Integer generation);

    @Query("SELECT a FROM Ability a WHERE LOWER(a.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(a.displayName) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Ability> searchByName(@Param("query") String query);

    boolean existsByNameIgnoreCase(String name);
}
