# Blank Slate 2.0 (Fabric, Minecraft 26.4.1)

Starts silent and all-white. Every block texture and every sound is made by the players.

- Mine a block -> a 16x16 pixel editor opens for each untextured sprite that block uses.
  OK -> everyone's textures update (the game reloads resources for a moment).
- Animal and player sounds nobody has recorded yet open a mic screen (silence is trimmed). All other sounds play normally.
- Skip / Esc leaves that texture white / that sound silent until you rejoin.

## Multiplayer
Install the mod on the server AND on every client (Fabric Loader + Fabric API too).
Everything drawn/recorded is saved in the world (`<world>/blankslate/`) and sent to every player,
including people who join later. First drawing/recording of something wins (see `allowOverwrite`).
Singleplayer works the same way, per world. On a server without the mod you can still use it
client-side only; your files go to `.minecraft/config/blankslate/`.

## Config: `config/blankslate.json` (created on first launch; on a server it's the server's file)
| key | default | meaning |
|---|---|---|
| enableTextures | true | false = normal block textures |
| enableSounds | true | false = normal sounds |
| maxSoundSeconds | 5 | longest recording (1-30) |
| submitPermissionLevel | 0 | 0 = anyone can draw/record, 2 = ops only (others still see/hear it) |
| allowOverwrite | false | true = newest drawing/recording replaces the old one |
| maxTextures / maxSounds | 4096 / 512 | caps per world |

On a server the server's enableTextures / enableSounds decide for everyone. In singleplayer, edit
the file before opening the world (or restart; the world re-reads it when it starts).

## Build (JDK 25, Gradle 9.x)
    gradle wrapper --gradle-version 9.4.0    # once, if there is no gradlew
    ./gradlew build
Jar: `build/libs/blankslate-2.0.0.jar`. `./gradlew runClient` / `runServer` for dev testing.

## No local setup? Build on GitHub
Push this folder to a GitHub repo. The included workflow (`.github/workflows/build.yml`) installs JDK 25 + Gradle,
builds the mod and attaches the jar to the run (Actions tab -> latest run -> `blankslate-jar`).

## About this port
See PORT-NOTES.md: this was ported from the 1.20.1 version without access to the 26.4.1 game jar,
so every API name that could not be confirmed is listed there with a command to check it.
