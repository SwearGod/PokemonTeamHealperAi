package ru.forgear.mainai.dto;

import ru.forgear.mainai.entity.Pokemon;
import ru.forgear.mainai.entity.PokemonType;

public record PokemonDto(
    Long id,
    Integer pokedexNumber,
    String name,
    String displayName,
    PokemonType type1,
    PokemonType type2,
    Integer hp,
    Integer attack,
    Integer defense,
    Integer specialAttack,
    Integer specialDefense,
    Integer speed,
    Integer baseStatTotal,
    String tier,
    Integer generation,
    String spriteUrl
) {
    public static PokemonDto fromEntity(Pokemon pokemon) {
        return new PokemonDto(
            pokemon.getId(),
            pokemon.getPokedexNumber(),
            pokemon.getName(),
            pokemon.getDisplayName(),
            pokemon.getType1(),
            pokemon.getType2(),
            pokemon.getHp(),
            pokemon.getAttack(),
            pokemon.getDefense(),
            pokemon.getSpecialAttack(),
            pokemon.getSpecialDefense(),
            pokemon.getSpeed(),
            pokemon.getBaseStatTotal(),
            pokemon.getTier(),
            pokemon.getGeneration(),
            pokemon.getSpriteUrl()
        );
    }
}
