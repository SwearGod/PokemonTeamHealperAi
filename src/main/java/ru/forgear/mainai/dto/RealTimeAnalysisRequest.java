package ru.forgear.mainai.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request DTO for real-time team analysis during team building.
 * Allows analysis of teams that haven't been saved yet.
 */
public record RealTimeAnalysisRequest(
    @NotEmpty(message = "Pokemon list cannot be empty")
    @Size(max = 6, message = "Team cannot have more than 6 Pokemon")
    List<Long> pokemonIds,

    String format
) {
    public RealTimeAnalysisRequest {
        if (format == null || format.isBlank()) {
            format = "OU";
        }
    }
}
