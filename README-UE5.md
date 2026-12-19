# Tactical Strike 2 — Unreal Engine 5 foundation

This branch starts the migration from the earlier Godot greybox prototype to an Unreal Engine 5 C++ project.

## Current state

This is a source foundation, **not yet a playable UE5 build**. It contains:
- UE 5.5 project descriptor and C++ game/editor targets
- A basic first-person character with mouse look, WASD movement and jump
- Initial keyboard/mouse input mappings
- Conservative renderer defaults intended as a starting point for a 4 GB GPU

## Open in Unreal Engine

1. Install Unreal Engine 5.5 (or update the project descriptor and target include-order version to match your installed UE5 release).
2. Install Visual Studio 2022 with **Game development with C++** and the Windows SDK.
3. Clone this repository and check out `ue5-dust2-foundation`.
4. Right-click `TacticalStrike2.uproject` and choose **Generate Visual Studio project files**.
5. Open `TacticalStrike2.sln`, build the Development Editor configuration, then open the project.

## Next milestones

1. Create a playable test map and GameMode that spawns `ATS2PlayerCharacter`.
2. Build a greybox Dust2-inspired layout with correct scale and navigation.
3. Add weapon firing/reload, damage and hit reactions.
4. Add AI perception, navigation and combat behavior.
5. Replace blockout geometry with properly licensed high-quality assets; tune scalability for 4 GB VRAM.

Do not package or distribute Counter-Strike 2 assets, maps, sounds or other copyrighted game content. Build an original Dust2-inspired layout and use assets you own or are licensed to use.
