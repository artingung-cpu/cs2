# TACTICAL STRIKE 2 — PC prototype

Windows 11 / Godot 4.4.1. First-person offline shooter prototype with a Dust2-inspired original layout, WASD + mouse controls, R reload, hitscan weapon, six hostile bots, enemy line-of-sight and incoming fire.

## Run
1. Install Godot 4.4.1.
2. Import this folder (the one containing project.godot).
3. Press F6/F5 to run.
4. Click the game view to capture the mouse. WASD moves, mouse aims, left click fires, R reloads, Esc releases the mouse.

## Current limitations
This is an early playable greybox/art-direction prototype, not a finished Counter-Strike 2-quality remake. It uses generated geometry and simple procedural materials; it does not contain Valve assets, photogrammetry, advanced skeletal animation, navigation meshes, online play, or a compiled Windows executable yet. The current bot AI moves toward the player and fires when it has line of sight; it does not use full tactical squad behavior.

Target: 1080p on a mid-range GPU. Adjust the renderer and quality after testing on the target PC.
