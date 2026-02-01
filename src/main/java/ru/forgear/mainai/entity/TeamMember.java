package ru.forgear.mainai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "team_members")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "pokemon_id", nullable = false)
    private Pokemon pokemon;

    // Position in team (1-6)
    @Column(nullable = false)
    private Integer slot;

    // Nickname
    @Column
    private String nickname;

    // Selected ability
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ability_id")
    private Ability ability;

    // Held item
    @Column
    private String item;

    // Nature
    @Enumerated(EnumType.STRING)
    @Column
    private Nature nature;

    // EVs (Effort Values) - total must be <= 510, each <= 252
    @Column(nullable = false)
    @Builder.Default
    private Integer evHp = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer evAttack = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer evDefense = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer evSpecialAttack = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer evSpecialDefense = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer evSpeed = 0;

    // IVs (Individual Values) - each 0-31
    @Column(nullable = false)
    @Builder.Default
    private Integer ivHp = 31;

    @Column(nullable = false)
    @Builder.Default
    private Integer ivAttack = 31;

    @Column(nullable = false)
    @Builder.Default
    private Integer ivDefense = 31;

    @Column(nullable = false)
    @Builder.Default
    private Integer ivSpecialAttack = 31;

    @Column(nullable = false)
    @Builder.Default
    private Integer ivSpecialDefense = 31;

    @Column(nullable = false)
    @Builder.Default
    private Integer ivSpeed = 31;

    // Tera Type (Gen 9)
    @Enumerated(EnumType.STRING)
    @Column
    private PokemonType teraType;

    // Selected moves (up to 4)
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "team_member_moves",
        joinColumns = @JoinColumn(name = "team_member_id"),
        inverseJoinColumns = @JoinColumn(name = "move_id")
    )
    @Builder.Default
    private List<Move> moves = new ArrayList<>();

    public enum Nature {
        // Neutral natures
        HARDY, DOCILE, SERIOUS, BASHFUL, QUIRKY,
        // +Attack
        LONELY, BRAVE, ADAMANT, NAUGHTY,
        // +Defense
        BOLD, RELAXED, IMPISH, LAX,
        // +Sp.Atk
        MODEST, MILD, QUIET, RASH,
        // +Sp.Def
        CALM, GENTLE, SASSY, CAREFUL,
        // +Speed
        TIMID, HASTY, JOLLY, NAIVE;

        public double getStatMultiplier(String stat) {
            return switch (this) {
                // +Atk -Def
                case LONELY -> stat.equals("attack") ? 1.1 : (stat.equals("defense") ? 0.9 : 1.0);
                // +Atk -Speed
                case BRAVE -> stat.equals("attack") ? 1.1 : (stat.equals("speed") ? 0.9 : 1.0);
                // +Atk -SpAtk
                case ADAMANT -> stat.equals("attack") ? 1.1 : (stat.equals("specialAttack") ? 0.9 : 1.0);
                // +Atk -SpDef
                case NAUGHTY -> stat.equals("attack") ? 1.1 : (stat.equals("specialDefense") ? 0.9 : 1.0);
                // +Def -Atk
                case BOLD -> stat.equals("defense") ? 1.1 : (stat.equals("attack") ? 0.9 : 1.0);
                // +Def -Speed
                case RELAXED -> stat.equals("defense") ? 1.1 : (stat.equals("speed") ? 0.9 : 1.0);
                // +Def -SpAtk
                case IMPISH -> stat.equals("defense") ? 1.1 : (stat.equals("specialAttack") ? 0.9 : 1.0);
                // +Def -SpDef
                case LAX -> stat.equals("defense") ? 1.1 : (stat.equals("specialDefense") ? 0.9 : 1.0);
                // +SpAtk -Atk
                case MODEST -> stat.equals("specialAttack") ? 1.1 : (stat.equals("attack") ? 0.9 : 1.0);
                // +SpAtk -Def
                case MILD -> stat.equals("specialAttack") ? 1.1 : (stat.equals("defense") ? 0.9 : 1.0);
                // +SpAtk -Speed
                case QUIET -> stat.equals("specialAttack") ? 1.1 : (stat.equals("speed") ? 0.9 : 1.0);
                // +SpAtk -SpDef
                case RASH -> stat.equals("specialAttack") ? 1.1 : (stat.equals("specialDefense") ? 0.9 : 1.0);
                // +SpDef -Atk
                case CALM -> stat.equals("specialDefense") ? 1.1 : (stat.equals("attack") ? 0.9 : 1.0);
                // +SpDef -Def
                case GENTLE -> stat.equals("specialDefense") ? 1.1 : (stat.equals("defense") ? 0.9 : 1.0);
                // +SpDef -Speed
                case SASSY -> stat.equals("specialDefense") ? 1.1 : (stat.equals("speed") ? 0.9 : 1.0);
                // +SpDef -SpAtk
                case CAREFUL -> stat.equals("specialDefense") ? 1.1 : (stat.equals("specialAttack") ? 0.9 : 1.0);
                // +Speed -Atk
                case TIMID -> stat.equals("speed") ? 1.1 : (stat.equals("attack") ? 0.9 : 1.0);
                // +Speed -Def
                case HASTY -> stat.equals("speed") ? 1.1 : (stat.equals("defense") ? 0.9 : 1.0);
                // +Speed -SpAtk
                case JOLLY -> stat.equals("speed") ? 1.1 : (stat.equals("specialAttack") ? 0.9 : 1.0);
                // +Speed -SpDef
                case NAIVE -> stat.equals("speed") ? 1.1 : (stat.equals("specialDefense") ? 0.9 : 1.0);
                // Neutral
                default -> 1.0;
            };
        }
    }

    /**
     * Calculate final stat at level 100.
     */
    public int calculateStat(String stat) {
        int base, iv, ev;
        switch (stat) {
            case "hp" -> {
                base = pokemon.getHp();
                iv = ivHp;
                ev = evHp;
                // HP formula is different
                return ((2 * base + iv + ev / 4) * 100 / 100) + 100 + 10;
            }
            case "attack" -> {
                base = pokemon.getAttack();
                iv = ivAttack;
                ev = evAttack;
            }
            case "defense" -> {
                base = pokemon.getDefense();
                iv = ivDefense;
                ev = evDefense;
            }
            case "specialAttack" -> {
                base = pokemon.getSpecialAttack();
                iv = ivSpecialAttack;
                ev = evSpecialAttack;
            }
            case "specialDefense" -> {
                base = pokemon.getSpecialDefense();
                iv = ivSpecialDefense;
                ev = evSpecialDefense;
            }
            case "speed" -> {
                base = pokemon.getSpeed();
                iv = ivSpeed;
                ev = evSpeed;
            }
            default -> throw new IllegalArgumentException("Unknown stat: " + stat);
        }

        double natureMultiplier = nature != null ? nature.getStatMultiplier(stat) : 1.0;
        return (int) ((((2 * base + iv + ev / 4) * 100 / 100) + 5) * natureMultiplier);
    }

    /**
     * Get total EVs used.
     */
    public int getTotalEvs() {
        return evHp + evAttack + evDefense + evSpecialAttack + evSpecialDefense + evSpeed;
    }

    /**
     * Check if EV spread is valid.
     */
    public boolean isValidEvSpread() {
        return getTotalEvs() <= 510 &&
               evHp <= 252 && evAttack <= 252 && evDefense <= 252 &&
               evSpecialAttack <= 252 && evSpecialDefense <= 252 && evSpeed <= 252;
    }

    /**
     * Add a move to this team member.
     */
    public void addMove(Move move) {
        if (moves.size() >= 4) {
            throw new IllegalStateException("Pokemon cannot have more than 4 moves");
        }
        if (!moves.contains(move)) {
            moves.add(move);
        }
    }
}
