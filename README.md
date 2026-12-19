# Tactical Strike — Android tactical FPS

An original Android first-person tactical shooter prototype using native Android and OpenGL ES 2.0. Its desert tactical arena is inspired by classic map layouts, with original geometry and no Counter-Strike game assets.

## Visual and gameplay systems
- Dust2-inspired route layout: Long A, central Mid, Catwalk-style connector and B Tunnels.
- Two bomb sites (A and B), planting and a 35-second round timer.
- Procedural shader materials for sandstone, stone, wood and metal, with layered noise/grain and surface variation.
- Directional diffuse lighting, ambient fill, animated light variation and distance fog.
- First-person rifle assembly with stock, receiver, barrel, magazine, grip, rail and optic.
- Weapon recoil, walking camera/weapon bob, reload movement and muzzle flash.
- Animated enemy body bob, arms and alternating leg movement.
- Tactical reticle, health bar, ammo and kill HUD.
- Touch movement, swipe aiming, firing, reloading and pursuing enemy bots.
- GitHub Actions builds a debug APK artifact.

## Build
Open in Android Studio or run `gradle assembleDebug` with Android SDK installed.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

Minimum Android: 6.0 (API 23). This remains a lightweight mobile prototype. Materials are generated procedurally in the shader rather than using high-resolution photographed texture maps. It does not yet include full real-time shadow maps, advanced skeletal animation, online multiplayer, full bomb defusal or spatial audio.

Installable sideload build: the Android package ID is `com.tacticalstrike.game.v2`; the CI workflow builds a signed release APK and verifies its signature before publishing the artifact.
