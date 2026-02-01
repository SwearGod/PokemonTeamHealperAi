package ru.forgear.mainai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;
import ru.forgear.mainai.dto.CreateTeamRequest;
import ru.forgear.mainai.dto.TeamDto;
import ru.forgear.mainai.entity.*;
import ru.forgear.mainai.repository.*;
import ru.forgear.mainai.service.ml.ModelInferenceService;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/teams")
@RequiredArgsConstructor
@Tag(name = "Teams", description = "Team management endpoints")
public class TeamController {

    private final TeamRepository teamRepository;
    private final PokemonRepository pokemonRepository;
    private final MoveRepository moveRepository;
    private final AbilityRepository abilityRepository;
    private final ModelInferenceService modelInferenceService;

    @PostMapping
    @Operation(summary = "Create a new team")
    public ResponseEntity<TeamDto> createTeam(
        @Valid @RequestBody CreateTeamRequest request,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        Team team = Team.builder()
            .ownerId(ownerId)
            .name(request.name())
            .format(request.format() != null ? request.format() : "OU")
            .description(request.description())
            .isPublic(request.isPublic() != null && request.isPublic())
            .build();

        // Add team members
        if (request.members() != null) {
            for (var memberReq : request.members()) {
                TeamMember member = createTeamMember(memberReq);
                if (member != null) {
                    team.addMember(member);
                }
            }
        }

        // Calculate AI rating
        if (!team.getMembers().isEmpty()) {
            var rating = modelInferenceService.rateTeam(team);
            team.setAiRating(rating.overallScore());
        }

        Team saved = teamRepository.save(team);
        return ResponseEntity.status(HttpStatus.CREATED).body(TeamDto.fromEntity(saved));
    }

    @GetMapping
    @Operation(summary = "Get all teams for the current user")
    public ResponseEntity<Page<TeamDto>> getMyTeams(
        @AuthenticationPrincipal OAuth2User principal,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    ) {
        String ownerId = principal.getAttribute("sub");
        Page<Team> teams = teamRepository.findByOwnerId(ownerId, PageRequest.of(page, size));
        return ResponseEntity.ok(teams.map(TeamDto::summary));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get team details by ID")
    public ResponseEntity<TeamDto> getTeam(
        @PathVariable Long id,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(TeamDto::fromEntity)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a team")
    public ResponseEntity<TeamDto> updateTeam(
        @PathVariable Long id,
        @Valid @RequestBody CreateTeamRequest request,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdAndOwnerId(id, ownerId)
            .map(team -> {
                team.setName(request.name());
                if (request.format() != null) {
                    team.setFormat(request.format());
                }
                team.setDescription(request.description());
                if (request.isPublic() != null) {
                    team.setIsPublic(request.isPublic());
                }

                // Update members if provided
                if (request.members() != null) {
                    team.getMembers().clear();
                    for (var memberReq : request.members()) {
                        TeamMember member = createTeamMember(memberReq);
                        if (member != null) {
                            team.addMember(member);
                        }
                    }
                }

                // Recalculate AI rating
                if (!team.getMembers().isEmpty()) {
                    var rating = modelInferenceService.rateTeam(team);
                    team.setAiRating(rating.overallScore());
                }

                return teamRepository.save(team);
            })
            .map(TeamDto::fromEntity)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a team")
    public ResponseEntity<Void> deleteTeam(
        @PathVariable Long id,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdAndOwnerId(id, ownerId)
            .map(team -> {
                teamRepository.delete(team);
                return ResponseEntity.noContent().<Void>build();
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/import")
    @Operation(summary = "Import team from Pokemon Showdown paste format")
    public ResponseEntity<TeamDto> importTeam(
        @RequestBody String showdownPaste,
        @Parameter(description = "Team name") @RequestParam(required = false) String name,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        Team team = parseShowdownPaste(showdownPaste, ownerId, name);
        if (team == null) {
            return ResponseEntity.badRequest().build();
        }

        // Calculate AI rating
        if (!team.getMembers().isEmpty()) {
            var rating = modelInferenceService.rateTeam(team);
            team.setAiRating(rating.overallScore());
        }

        Team saved = teamRepository.save(team);
        return ResponseEntity.status(HttpStatus.CREATED).body(TeamDto.fromEntity(saved));
    }

    @GetMapping("/{id}/export")
    @Operation(summary = "Export team to Pokemon Showdown paste format")
    public ResponseEntity<String> exportTeam(
        @PathVariable Long id,
        @AuthenticationPrincipal OAuth2User principal
    ) {
        String ownerId = principal.getAttribute("sub");

        return teamRepository.findByIdWithMembers(id)
            .filter(team -> team.getOwnerId().equals(ownerId) || team.getIsPublic())
            .map(this::toShowdownPaste)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/public")
    @Operation(summary = "Get public teams")
    public ResponseEntity<Page<TeamDto>> getPublicTeams(
        @RequestParam(required = false) String format,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    ) {
        Page<Team> teams;
        if (format != null) {
            teams = teamRepository.findPublicTeamsByFormat(format, PageRequest.of(page, size));
        } else {
            teams = teamRepository.findPublicTeams(PageRequest.of(page, size));
        }
        return ResponseEntity.ok(teams.map(TeamDto::summary));
    }

    private TeamMember createTeamMember(CreateTeamRequest.TeamMemberRequest req) {
        if (req.pokemonId() == null) {
            return null;
        }

        Pokemon pokemon = pokemonRepository.findById(req.pokemonId()).orElse(null);
        if (pokemon == null) {
            return null;
        }

        TeamMember.TeamMemberBuilder builder = TeamMember.builder()
            .pokemon(pokemon)
            .nickname(req.nickname())
            .item(req.item())
            .teraType(req.teraType());

        // Set ability
        if (req.abilityId() != null) {
            abilityRepository.findById(req.abilityId()).ifPresent(builder::ability);
        }

        // Set nature
        if (req.nature() != null) {
            try {
                builder.nature(TeamMember.Nature.valueOf(req.nature().toUpperCase()));
            } catch (IllegalArgumentException ignored) {}
        }

        // Set EVs
        if (req.evs() != null) {
            builder.evHp(req.evs().getHp())
                .evAttack(req.evs().getAttack())
                .evDefense(req.evs().getDefense())
                .evSpecialAttack(req.evs().getSpecialAttack())
                .evSpecialDefense(req.evs().getSpecialDefense())
                .evSpeed(req.evs().getSpeed());
        }

        // Set IVs
        if (req.ivs() != null) {
            builder.ivHp(req.ivs().getHp())
                .ivAttack(req.ivs().getAttack())
                .ivDefense(req.ivs().getDefense())
                .ivSpecialAttack(req.ivs().getSpecialAttack())
                .ivSpecialDefense(req.ivs().getSpecialDefense())
                .ivSpeed(req.ivs().getSpeed());
        }

        TeamMember member = builder.build();

        // Add moves
        if (req.moveIds() != null) {
            for (Long moveId : req.moveIds()) {
                moveRepository.findById(moveId).ifPresent(member::addMove);
            }
        }

        return member;
    }

    private Team parseShowdownPaste(String paste, String ownerId, String name) {
        if (paste == null || paste.isBlank()) {
            return null;
        }

        Team team = Team.builder()
            .ownerId(ownerId)
            .name(name != null ? name : "Imported Team")
            .format("OU")
            .build();

        // Split by double newline to separate Pokemon
        String[] blocks = paste.trim().split("\n\n");

        for (String block : blocks) {
            TeamMember member = parseShowdownBlock(block.trim());
            if (member != null && team.getMemberCount() < 6) {
                team.addMember(member);
            }
        }

        return team.getMemberCount() > 0 ? team : null;
    }

    private TeamMember parseShowdownBlock(String block) {
        if (block.isBlank()) {
            return null;
        }

        String[] lines = block.split("\n");
        if (lines.length == 0) {
            return null;
        }

        // First line: "Nickname (Pokemon) @ Item" or "Pokemon @ Item" or just "Pokemon"
        String firstLine = lines[0].trim();
        String pokemonName;
        String nickname = null;
        String item = null;

        // Extract item
        int atIndex = firstLine.lastIndexOf(" @ ");
        if (atIndex > 0) {
            item = firstLine.substring(atIndex + 3).trim();
            firstLine = firstLine.substring(0, atIndex).trim();
        }

        // Extract nickname and Pokemon name
        if (firstLine.contains("(") && firstLine.contains(")")) {
            int start = firstLine.lastIndexOf("(");
            int end = firstLine.lastIndexOf(")");
            pokemonName = firstLine.substring(start + 1, end).trim();
            nickname = firstLine.substring(0, start).trim();
        } else {
            pokemonName = firstLine.replaceAll("\\s*\\(.*\\)\\s*", "").trim();
        }

        // Find Pokemon in database
        Pokemon pokemon = pokemonRepository.findByNameIgnoreCase(pokemonName.toLowerCase().replace(" ", "-"))
            .orElse(null);

        if (pokemon == null) {
            return null;
        }

        TeamMember.TeamMemberBuilder builder = TeamMember.builder()
            .pokemon(pokemon)
            .nickname(nickname)
            .item(item);

        // Parse remaining lines
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();

            if (line.startsWith("Ability:")) {
                String abilityName = line.substring(8).trim();
                abilityRepository.findByNameIgnoreCase(abilityName.toLowerCase().replace(" ", "-"))
                    .ifPresent(builder::ability);
            } else if (line.endsWith("Nature")) {
                String natureName = line.replace("Nature", "").trim();
                try {
                    builder.nature(TeamMember.Nature.valueOf(natureName.toUpperCase()));
                } catch (IllegalArgumentException ignored) {}
            } else if (line.startsWith("EVs:")) {
                parseEvs(line.substring(4).trim(), builder);
            } else if (line.startsWith("IVs:")) {
                parseIvs(line.substring(4).trim(), builder);
            } else if (line.startsWith("Tera Type:")) {
                String teraTypeName = line.substring(10).trim();
                try {
                    builder.teraType(PokemonType.valueOf(teraTypeName.toUpperCase()));
                } catch (IllegalArgumentException ignored) {}
            } else if (line.startsWith("- ")) {
                // Move - will be added after build
            }
        }

        TeamMember member = builder.build();

        // Add moves
        for (String line : lines) {
            if (line.trim().startsWith("- ")) {
                String moveName = line.trim().substring(2).trim();
                moveRepository.findByNameIgnoreCase(moveName.toLowerCase().replace(" ", "-"))
                    .ifPresent(member::addMove);
            }
        }

        return member;
    }

    private void parseEvs(String evString, TeamMember.TeamMemberBuilder builder) {
        String[] parts = evString.split("/");
        for (String part : parts) {
            part = part.trim();
            if (part.endsWith("HP")) {
                builder.evHp(Integer.parseInt(part.replace("HP", "").trim()));
            } else if (part.endsWith("Atk")) {
                builder.evAttack(Integer.parseInt(part.replace("Atk", "").trim()));
            } else if (part.endsWith("Def")) {
                builder.evDefense(Integer.parseInt(part.replace("Def", "").trim()));
            } else if (part.endsWith("SpA")) {
                builder.evSpecialAttack(Integer.parseInt(part.replace("SpA", "").trim()));
            } else if (part.endsWith("SpD")) {
                builder.evSpecialDefense(Integer.parseInt(part.replace("SpD", "").trim()));
            } else if (part.endsWith("Spe")) {
                builder.evSpeed(Integer.parseInt(part.replace("Spe", "").trim()));
            }
        }
    }

    private void parseIvs(String ivString, TeamMember.TeamMemberBuilder builder) {
        String[] parts = ivString.split("/");
        for (String part : parts) {
            part = part.trim();
            if (part.endsWith("HP")) {
                builder.ivHp(Integer.parseInt(part.replace("HP", "").trim()));
            } else if (part.endsWith("Atk")) {
                builder.ivAttack(Integer.parseInt(part.replace("Atk", "").trim()));
            } else if (part.endsWith("Def")) {
                builder.ivDefense(Integer.parseInt(part.replace("Def", "").trim()));
            } else if (part.endsWith("SpA")) {
                builder.ivSpecialAttack(Integer.parseInt(part.replace("SpA", "").trim()));
            } else if (part.endsWith("SpD")) {
                builder.ivSpecialDefense(Integer.parseInt(part.replace("SpD", "").trim()));
            } else if (part.endsWith("Spe")) {
                builder.ivSpeed(Integer.parseInt(part.replace("Spe", "").trim()));
            }
        }
    }

    private String toShowdownPaste(Team team) {
        StringBuilder sb = new StringBuilder();

        for (TeamMember member : team.getMembers()) {
            Pokemon pokemon = member.getPokemon();

            // First line: nickname and Pokemon name
            if (member.getNickname() != null && !member.getNickname().isBlank()) {
                sb.append(member.getNickname()).append(" (").append(pokemon.getDisplayName()).append(")");
            } else {
                sb.append(pokemon.getDisplayName());
            }

            // Item
            if (member.getItem() != null && !member.getItem().isBlank()) {
                sb.append(" @ ").append(member.getItem());
            }
            sb.append("\n");

            // Ability
            if (member.getAbility() != null) {
                sb.append("Ability: ").append(member.getAbility().getDisplayName()).append("\n");
            }

            // Tera Type
            if (member.getTeraType() != null) {
                sb.append("Tera Type: ").append(capitalizeFirst(member.getTeraType().name())).append("\n");
            }

            // EVs
            if (member.getTotalEvs() > 0) {
                sb.append("EVs: ").append(formatEvs(member)).append("\n");
            }

            // Nature
            if (member.getNature() != null) {
                sb.append(capitalizeFirst(member.getNature().name())).append(" Nature\n");
            }

            // IVs (only non-31 values)
            String ivs = formatIvs(member);
            if (!ivs.isEmpty()) {
                sb.append("IVs: ").append(ivs).append("\n");
            }

            // Moves
            for (Move move : member.getMoves()) {
                sb.append("- ").append(move.getDisplayName()).append("\n");
            }

            sb.append("\n");
        }

        return sb.toString().trim();
    }

    private String formatEvs(TeamMember member) {
        StringBuilder sb = new StringBuilder();
        if (member.getEvHp() > 0) sb.append(member.getEvHp()).append(" HP / ");
        if (member.getEvAttack() > 0) sb.append(member.getEvAttack()).append(" Atk / ");
        if (member.getEvDefense() > 0) sb.append(member.getEvDefense()).append(" Def / ");
        if (member.getEvSpecialAttack() > 0) sb.append(member.getEvSpecialAttack()).append(" SpA / ");
        if (member.getEvSpecialDefense() > 0) sb.append(member.getEvSpecialDefense()).append(" SpD / ");
        if (member.getEvSpeed() > 0) sb.append(member.getEvSpeed()).append(" Spe / ");
        String result = sb.toString();
        return result.endsWith(" / ") ? result.substring(0, result.length() - 3) : result;
    }

    private String formatIvs(TeamMember member) {
        StringBuilder sb = new StringBuilder();
        if (member.getIvHp() != 31) sb.append(member.getIvHp()).append(" HP / ");
        if (member.getIvAttack() != 31) sb.append(member.getIvAttack()).append(" Atk / ");
        if (member.getIvDefense() != 31) sb.append(member.getIvDefense()).append(" Def / ");
        if (member.getIvSpecialAttack() != 31) sb.append(member.getIvSpecialAttack()).append(" SpA / ");
        if (member.getIvSpecialDefense() != 31) sb.append(member.getIvSpecialDefense()).append(" SpD / ");
        if (member.getIvSpeed() != 31) sb.append(member.getIvSpeed()).append(" Spe / ");
        String result = sb.toString();
        return result.endsWith(" / ") ? result.substring(0, result.length() - 3) : result;
    }

    private String capitalizeFirst(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase() + s.substring(1).toLowerCase();
    }
}
