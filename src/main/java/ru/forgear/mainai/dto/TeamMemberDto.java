package ru.forgear.mainai.dto;

import ru.forgear.mainai.entity.Move;
import ru.forgear.mainai.entity.PokemonType;
import ru.forgear.mainai.entity.TeamMember;

import java.util.List;

public record TeamMemberDto(
    Long id,
    Integer slot,
    String nickname,
    PokemonDto pokemon,
    String ability,
    String item,
    String nature,
    PokemonType teraType,
    EvSpread evs,
    IvSpread ivs,
    List<MoveDto> moves
) {
    public record EvSpread(int hp, int attack, int defense, int specialAttack, int specialDefense, int speed) {}
    public record IvSpread(int hp, int attack, int defense, int specialAttack, int specialDefense, int speed) {}
    public record MoveDto(Long id, String name, String displayName, PokemonType type, String category) {
        public static MoveDto fromEntity(Move move) {
            return new MoveDto(
                move.getId(),
                move.getName(),
                move.getDisplayName(),
                move.getType(),
                move.getCategory().name()
            );
        }
    }

    public static TeamMemberDto fromEntity(TeamMember member) {
        return new TeamMemberDto(
            member.getId(),
            member.getSlot(),
            member.getNickname(),
            PokemonDto.fromEntity(member.getPokemon()),
            member.getAbility() != null ? member.getAbility().getDisplayName() : null,
            member.getItem(),
            member.getNature() != null ? member.getNature().name() : null,
            member.getTeraType(),
            new EvSpread(
                member.getEvHp(), member.getEvAttack(), member.getEvDefense(),
                member.getEvSpecialAttack(), member.getEvSpecialDefense(), member.getEvSpeed()
            ),
            new IvSpread(
                member.getIvHp(), member.getIvAttack(), member.getIvDefense(),
                member.getIvSpecialAttack(), member.getIvSpecialDefense(), member.getIvSpeed()
            ),
            member.getMoves().stream().map(MoveDto::fromEntity).toList()
        );
    }
}
