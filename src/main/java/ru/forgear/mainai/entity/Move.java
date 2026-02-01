package ru.forgear.mainai.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "moves")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Move {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private PokemonType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MoveCategory category;

    // Base power (null for status moves)
    private Integer power;

    // Accuracy (null for never-miss moves)
    private Integer accuracy;

    // Power Points
    @Column(nullable = false)
    private Integer pp;

    // Priority bracket (-7 to +5)
    @Column(nullable = false)
    @Builder.Default
    private Integer priority = 0;

    // Effect description
    @Column(length = 1000)
    private String effect;

    // Effect chance percentage (for secondary effects)
    private Integer effectChance;

    // Target (single, all-adjacent, self, etc.)
    @Column
    private String target;

    public enum MoveCategory {
        PHYSICAL,
        SPECIAL,
        STATUS
    }

    /**
     * Check if this is an attacking move.
     */
    public boolean isAttackingMove() {
        return category != MoveCategory.STATUS && power != null && power > 0;
    }

    /**
     * Check if this is a status move.
     */
    public boolean isStatusMove() {
        return category == MoveCategory.STATUS;
    }

    /**
     * Check if this move has priority.
     */
    public boolean hasPriority() {
        return priority != 0;
    }

    /**
     * Calculate expected power considering accuracy.
     */
    public double getExpectedPower() {
        if (power == null || power == 0) {
            return 0.0;
        }
        double acc = accuracy != null ? accuracy / 100.0 : 1.0;
        return power * acc;
    }
}
