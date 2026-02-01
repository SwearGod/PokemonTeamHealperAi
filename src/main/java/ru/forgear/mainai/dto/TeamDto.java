package ru.forgear.mainai.dto;

import ru.forgear.mainai.entity.Team;
import ru.forgear.mainai.entity.TeamMember;

import java.time.LocalDateTime;
import java.util.List;

public record TeamDto(
    Long id,
    String name,
    String format,
    String description,
    Double aiRating,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    Boolean isPublic,
    int memberCount,
    List<TeamMemberDto> members
) {
    public static TeamDto fromEntity(Team team) {
        return new TeamDto(
            team.getId(),
            team.getName(),
            team.getFormat(),
            team.getDescription(),
            team.getAiRating(),
            team.getCreatedAt(),
            team.getUpdatedAt(),
            team.getIsPublic(),
            team.getMemberCount(),
            team.getMembers().stream()
                .map(TeamMemberDto::fromEntity)
                .toList()
        );
    }

    public static TeamDto summary(Team team) {
        return new TeamDto(
            team.getId(),
            team.getName(),
            team.getFormat(),
            team.getDescription(),
            team.getAiRating(),
            team.getCreatedAt(),
            team.getUpdatedAt(),
            team.getIsPublic(),
            team.getMemberCount(),
            List.of()
        );
    }
}
