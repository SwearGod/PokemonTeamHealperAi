package ru.forgear.mainai.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "abilities")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Ability {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private String displayName;

    @Column(length = 1000)
    private String effect;

    // Whether this is a hidden ability
    @Column(nullable = false)
    @Builder.Default
    private Boolean isHidden = false;

    // Generation introduced
    @Column
    private Integer generation;
}
