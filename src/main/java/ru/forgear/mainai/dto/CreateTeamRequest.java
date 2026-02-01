package ru.forgear.mainai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.entity.TeamMember;

import java.util.List;

public record CreateTeamRequest(
    @NotBlank(message = "Team name is required")
    @Size(min = 1, max = 100, message = "Team name must be between 1 and 100 characters")
    String name,

    @Size(max = 20, message = "Format must be at most 20 characters")
    String format,

    @Size(max = 2000, message = "Description must be at most 2000 characters")
    String description,

    Boolean isPublic,

    @Valid
    @Size(max = 6, message = "Team can have at most 6 members")
    List<TeamMemberRequest> members
) {
    public record TeamMemberRequest(
        Long pokemonId,
        String nickname,
        Long abilityId,
        String item,
        String nature,
        PokemonType teraType,
        EvSpreadRequest evs,
        IvSpreadRequest ivs,
        List<Long> moveIds
    ) {}

    public record EvSpreadRequest(
        Integer hp,
        Integer attack,
        Integer defense,
        Integer specialAttack,
        Integer specialDefense,
        Integer speed
    ) {
        public int getHp() { return hp != null ? hp : 0; }
        public int getAttack() { return attack != null ? attack : 0; }
        public int getDefense() { return defense != null ? defense : 0; }
        public int getSpecialAttack() { return specialAttack != null ? specialAttack : 0; }
        public int getSpecialDefense() { return specialDefense != null ? specialDefense : 0; }
        public int getSpeed() { return speed != null ? speed : 0; }
    }

    public record IvSpreadRequest(
        Integer hp,
        Integer attack,
        Integer defense,
        Integer specialAttack,
        Integer specialDefense,
        Integer speed
    ) {
        public int getHp() { return hp != null ? hp : 31; }
        public int getAttack() { return attack != null ? attack : 31; }
        public int getDefense() { return defense != null ? defense : 31; }
        public int getSpecialAttack() { return specialAttack != null ? specialAttack : 31; }
        public int getSpecialDefense() { return specialDefense != null ? specialDefense : 31; }
        public int getSpeed() { return speed != null ? speed : 31; }
    }
}
