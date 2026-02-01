package ru.forgear.mainai.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.forgear.mainai.entity.Team;

import java.util.List;
import java.util.Optional;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {

    List<Team> findByOwnerId(String ownerId);

    Page<Team> findByOwnerId(String ownerId, Pageable pageable);

    List<Team> findByOwnerIdAndFormat(String ownerId, String format);

    @Query("SELECT t FROM Team t WHERE t.isPublic = true ORDER BY t.aiRating DESC NULLS LAST")
    Page<Team> findPublicTeams(Pageable pageable);

    @Query("SELECT t FROM Team t WHERE t.isPublic = true AND t.format = :format ORDER BY t.aiRating DESC NULLS LAST")
    Page<Team> findPublicTeamsByFormat(@Param("format") String format, Pageable pageable);

    @Query("SELECT t FROM Team t LEFT JOIN FETCH t.members WHERE t.id = :id")
    Optional<Team> findByIdWithMembers(@Param("id") Long id);

    @Query("SELECT t FROM Team t WHERE t.ownerId = :ownerId AND t.id = :id")
    Optional<Team> findByIdAndOwnerId(@Param("id") Long id, @Param("ownerId") String ownerId);

    @Query("SELECT COUNT(t) FROM Team t WHERE t.ownerId = :ownerId")
    long countByOwnerId(@Param("ownerId") String ownerId);

    @Query("SELECT t FROM Team t WHERE t.aiRating IS NOT NULL AND t.aiRating >= :minRating")
    List<Team> findHighRatedTeams(@Param("minRating") Double minRating);

    boolean existsByOwnerIdAndName(String ownerId, String name);
}
