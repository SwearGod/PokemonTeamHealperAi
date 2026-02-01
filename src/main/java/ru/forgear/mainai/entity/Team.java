package ru.forgear.mainai.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "teams")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String ownerId;

    @Column(nullable = false)
    private String name;

    // Format (OU, UU, Ubers, etc.)
    @Column(nullable = false)
    @Builder.Default
    private String format = "OU";

    // Team description
    @Column(length = 2000)
    private String description;

    // AI-generated rating (0-100)
    private Double aiRating;

    // Creation timestamp
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    // Last update timestamp
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    // Team members (1-6 Pokemon)
    @OneToMany(mappedBy = "team", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("slot ASC")
    @Builder.Default
    private List<TeamMember> members = new ArrayList<>();

    // Public visibility
    @Column(nullable = false)
    @Builder.Default
    private Boolean isPublic = false;

    /**
     * Add a team member at the next available slot.
     */
    public void addMember(TeamMember member) {
        if (members.size() >= 6) {
            throw new IllegalStateException("Team cannot have more than 6 members");
        }
        member.setTeam(this);
        member.setSlot(members.size() + 1);
        members.add(member);
    }

    /**
     * Remove a team member.
     */
    public void removeMember(TeamMember member) {
        members.remove(member);
        member.setTeam(null);
        // Reorder slots
        for (int i = 0; i < members.size(); i++) {
            members.get(i).setSlot(i + 1);
        }
    }

    /**
     * Check if team is complete (has 6 members).
     */
    public boolean isComplete() {
        return members.size() == 6;
    }

    /**
     * Get count of team members.
     */
    public int getMemberCount() {
        return members.size();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
