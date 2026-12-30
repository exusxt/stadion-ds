#pragma once

// Only used inside the optional post-KO prompt. Never run the AI a second time.
// A reactive CPU must see the player's choice first, so it cannot offer a preview.
static inline int KoPreviewPending(ActivePokemon* player, ActivePokemon* cpu) {
    return Port_KoPreviewEnabled() && cpu->state.selectedCommandOption != 3 &&
           !PortRule_ComWaitsForPlayer(player);
}

static inline int KoPreviewSpecies(ActivePokemon* cpu) {
    const int slot = cpu->state.actionChosen;
    const TeamRoster* team = cpu->teamRoster;
    if (!Port_KoPreviewEnabled() || cpu->state.replacementState != 0x10 ||
        cpu->state.selectedCommandOption != 3 || cpu->state.selectedCommand != 2 ||
        slot < 0 || slot >= team->numberOfPokemonBrought || slot >= 6 ||
        slot == cpu->state.rosterIndex || !team->pokemonPicked[slot].hp) return 0;
    return team->pokemonPicked[slot].species.id;
}
