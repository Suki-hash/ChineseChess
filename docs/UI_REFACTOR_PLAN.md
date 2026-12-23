# ChineseChess UI 2.0 Refactor Plan

## Goals

Rebuild the app as a cohesive, bright, touch-friendly Chinese chess experience while preserving the existing game rules, AI engine, and LAN protocol.

## Visual direction

- Warm ivory surfaces, restrained jade-green primary actions, and natural wood for the board.
- Clear hierarchy: the board is the primary content during a match; controls should not compete with it.
- Consistent spacing, typography, corner radii, borders, and selected/disabled/loading states.
- Responsive layouts for compact phones and larger screens. Avoid compressing every control into a single fixed-height column.

## Screen map

1. Home: local game, LAN game, recent game entry (only if persistence exists), settings.
2. Local mode: AI or same-device two-player.
3. AI setup: difficulty and clearly described thinking-strength presets.
4. Match: board, turn/status, player sides, contextual actions, undo/restart, and match menu.
5. LAN lobby: host, discover rooms, manual address entry, connection/waiting/error states.
6. Settings: board appearance, piece appearance, sound and interaction preferences, where supported.
7. Match result: win/draw state and replay/home actions.

## Architecture constraints

- Keep the current native Android Activity + View stack; do not migrate the project to Compose as part of this redesign.
- Keep XiangqiGame and its rules/search implementation outside the visual refactor unless a concrete integration defect requires a separate change.
- Keep LanManager and its wire protocol stable.
- Move reusable visual primitives and palette definitions into dedicated UI files.
- Keep screen rendering separate from game/network state transitions where practical.
- Do not present unfinished features as functional. If replay/history or a setting has no backing implementation, mark it unavailable or omit it.

## Delivery phases

1. Establish shared design tokens and reusable native View components.
2. Rebuild the match screen around a board-first responsive layout.
3. Consolidate home, mode selection, and AI difficulty flows.
4. Rebuild LAN lobby and connection feedback.
5. Add only settings that have real persisted behavior; remove placeholder entry points.
6. Run CI and manually verify AI turns, same-device turns, LAN host/join, undo, restart, theme changes, and compact-screen layout.

## Acceptance criteria

- Existing AI and LAN behavior remains intact.
- The board remains legible and usable on compact screens.
- No placeholder action silently pretends to work.
- UI colors and components are consistent across all screens.
- Debug APK builds successfully in GitHub Actions.
