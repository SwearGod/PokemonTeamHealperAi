package ru.forgear.mainai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "pokemon")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pokemon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Integer pokedexNumber;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PokemonType type1;

    @Enumerated(EnumType.STRING)
    private PokemonType type2;

    // Base stats
    @Column(nullable = false)
    private Integer hp;

    @Column(nullable = false)
    private Integer attack;

    @Column(nullable = false)
    private Integer defense;

    @Column(nullable = false)
    private Integer specialAttack;

    @Column(nullable = false)
    private Integer specialDefense;

    @Column(nullable = false)
    private Integer speed;

    // Competitive tier (OU, UU, RU, etc.)
    @Column
    private String tier;

    // Generation introduced
    @Column(nullable = false)
    private Integer generation;

    // Sprite URL
    @Column
    private String spriteUrl;

    // Available abilities
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "pokemon_abilities",
        joinColumns = @JoinColumn(name = "pokemon_id"),
        inverseJoinColumns = @JoinColumn(name = "ability_id")
    )
    @Builder.Default
    private Set<Ability> abilities = new HashSet<>();

    // Available moves
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "pokemon_moves",
        joinColumns = @JoinColumn(name = "pokemon_id"),
        inverseJoinColumns = @JoinColumn(name = "move_id")
    )
    @Builder.Default
    private Set<Move> moves = new HashSet<>();

    /**
     * Calculate base stat total (BST).
     */
    public int getBaseStatTotal() {
        return hp + attack + defense + specialAttack + specialDefense + speed;
    }

    /**
     * Check if this Pokemon has a specific type.
     */
    public boolean hasType(PokemonType type) {
        return type1 == type || type2 == type;
    }

    /**
     * Calculate defensive multiplier when attacked by a specific type.
     */
    public double getDefensiveMultiplier(PokemonType attackingType) {
        return attackingType.getEffectivenessAgainst(type1, type2);
    }

    /**
     * Check if Pokemon is weak to a type (takes 2x or more damage).
     */
    public boolean isWeakTo(PokemonType type) {
        return getDefensiveMultiplier(type) >= 2.0;
    }

    /**
     * Check if Pokemon resists a type (takes 0.5x or less damage).
     */
    public boolean resistsType(PokemonType type) {
        double mult = getDefensiveMultiplier(type);
        return mult > 0 && mult <= 0.5;
    }

    /**
     * Check if Pokemon is immune to a type (takes 0x damage).
     */
    public boolean isImmuneTo(PokemonType type) {
        return getDefensiveMultiplier(type) == 0.0;
    }
}
