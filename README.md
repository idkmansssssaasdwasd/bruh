# Nightmare Night (Fabric 1.21.11)

A votable, server-side horror event. Players vote, two wheels spin (blue = **Saviour**, red = **Nightmare**),
everyone is teleported into untouched spruce/taiga forest, the moon is forced full, sleeping is blocked, and a
"NIGHTMARES LEFT" counter ticks down until dawn. Inspired by the reference video's wheel-and-counter structure;
all creatures, mechanics, art and sounds here are original takes on public folklore.

> **Status: prototype; build fixes in progress.** The first GitHub Actions compile identified several Minecraft 1.21.11 mapping/API mismatches, which have been corrected in this revision. This revision still needs a fresh CI build and an in-game test before it can be considered working. Everything version-sensitive is isolated in `McCompat.java`.

## Gameplay
1. `/nightmare start` (admin) or a random chance at dusk opens a vote:
   *"A nightmare is coming to invade you, do you accept the nightmare night or do you ignore it?"* with clickable **[Accept] [Ignore]**
   (also `/nightmareAccept`, `/nightmareIgnore`). Progress shows as `Accept 1/4 | Ignore 0/4`.
   More than half accept -> go. Accept becomes impossible -> cancelled. Timeout -> accepts must beat ignores.
2. Accepted: time jumps to a full-moon midnight, the daylight cycle freezes, beds say **"Nightmare Night is unskippable."**
3. **Wheel**: a title-screen wheel spins on every participant's screen (names flip, slowing down, ticking sound) and lands on a role.
4. Everyone is teleported (original position, dimension, rotation and gamemode are saved first). Saviours cluster at a base;
   nightmares are scattered 48-150 blocks away, ≥40 apart. Empty nightmare slots are filled by AI nightmares.
5. Fight with normal Minecraft gear. Each role has passive buffs plus a **right-click Nether Star ability** with a cooldown.
   Nightmare players who die are out; saviours who die become spectators. Saviours win by killing every nightmare or surviving until dawn.
6. Everyone is returned (safe-position checked), items/effects stripped, mobs removed, daylight cycle restored.

### Special wave (10 vs 1)
Rare (default 12%) or `/nightmare start special`: **one** random player becomes a heavily buffed saviour (Strength III, Resistance III,
Speed II, Regeneration II, +10 hearts), **10 AI nightmares** spawn, and every other player is an *ally* with temporary buffs.

### Roles
| Saviours (blue) | Ability | Nightmares (red) | Ability |
|---|---|---|---|
| Sasquatch | Forest Roar - knockback + weakness | Wendigo | Famine Howl - hunger, darkness, slow |
| Mothman | Red-Eyed Omen - glow all nightmares in 48 blocks | Banshee (flies) | Death Wail - damage, nausea, blind |
| El Silbón | The Whistle - stun + damage | Kuchisake-Onna | Am I Pretty? - blink behind target |
| Krampus | Chain Lash - yank target to you | Doppelgänger | Borrowed Place - swap positions |
| Kitsune | Foxfire Veil - invisibility + speed | The Hollow Warden (original) | Lights Out - darkness on everyone nearby |

Saviours hear a **heartbeat** that speeds up as a nightmare gets close; random whispers play otherwise.

## Commands
| Command | Who | |
|---|---|---|
| `/nightmareAccept`, `/nightmareIgnore` | all | vote |
| `/nightmare start [special]` | op | open a vote now (ignores cooldown) |
| `/nightmare stop` | op | abort and return everyone |
| `/nightmare status` | op | debug state |
| `/nightmare reload` | op | reload `config/nightmare_night.json` |

## Config (`config/nightmare_night.json`)
Chances, cooldown, vote timeout, wave sizes, saviour fraction, event length, wheel length, search radius, spacing, crowd limits,
taiga preference, "naturally generated" threshold, AI health/damage/speed, and more. Defaults are commented in `NNConfig.java`.
`minPlayers: 1` lets you solo-test (you are a saviour, 5 AI nightmares hunt you).

## Install
**Server:** Java 21, Fabric Loader ≥0.18.0, Fabric API for 1.21.11. Drop `nightmare-night-0.1.0.jar` in `mods/`.
**Clients need no mod.** Serve the resource pack so masks and sounds appear:
```
# server.properties
resource-pack=https://your.host/NightmareNight-resourcepack.zip
resource-pack-sha1=<contents of NightmareNight-resourcepack.sha1>
require-resource-pack=true
```
Without the pack everything still works; masks show as paper and custom sounds are silent.

## Build
```
git clone <your repo> && cd nightmare-night
gradle wrapper --gradle-version 9.2.1     # once, then commit the wrapper
./gradlew build                            # -> build/libs/nightmare-night-0.1.0.jar
python3 tools/gen_assets.py                # regenerates resourcepack/ (needs Pillow + ffmpeg)
(cd resourcepack && zip -r ../NightmareNight-resourcepack.zip .)
```
GitHub Actions (`.github/workflows/build.yml`) does all of this on every push and attaches both files to releases for `v*` tags.
Dev server: `./gradlew runServer`.

**Windows PowerShell:** after installing Gradle 9.2.1 once, generate the wrapper with `gradle wrapper --gradle-version 9.2.1`, then build with `.\gradlew.bat build`.

## Safety / robustness
* Return points are written to `config/nightmare_night_state.json` **before** anyone moves (atomic write).
* Crash or restart mid-event: on next start the daylight cycle is re-enabled; each player is sent home the moment they join.
* Disconnect mid-event: counted as eliminated; sent home on rejoin.
* Tagged event mobs (`nn_mob`) are deleted whenever their chunk loads and no event owns them.
* Original spot unsafe at return time (lava, void, blocked)? The nearest safe spot is used and the player gets brief Resistance.
* `SERVER_STOPPING` ends the event cleanly.

## Known risk points (check first if the build fails)
`McCompat` isolates: `ServerLevel.getDayTime()`, gamerule names (`advance_time` vs `doDaylightCycle`), the 1.21.11 permission set check (`CommandSourceStack.permissions()`),
`Entity.teleportTo(...)`. Elsewhere: `ClickEvent.RunCommand`/`HoverEvent.ShowText` records, `LivingEntity.hurtServer`,
`EntityType.spawn(level,pos,EntitySpawnReason)`, `Mob.setDropChance`, and the Fabric API callback signatures. The resource pack is separately targeted at Minecraft 1.21.11 (format 75.0).

## Limitations (honest list)
* **This revision has not yet been recompiled or playtested** - the source fixes are based on the compiler errors and the 1.21.11 API mappings. Run GitHub Actions again and test with `docs/TEST_PLAN.md`.
* Custom monsters are **vanilla mobs** (Zombie/Husk/Vex) with names, stats, a mask item and abilities - not new entity types with
  animated 3D models. That keeps clients mod-free, but true custom mobs need a client mod or a Display-entity/Polymer approach (next phase).
* Masks are static block-style models; head placement (`display.head` in the model JSONs) will likely need a tweak in Blockbench.
* The wheel is a title-screen text wheel with sound, not a graphical wheel (vanilla clients can't draw custom screens).
* Sounds are synthesized (drones, sweeps, noise) - atmospheric but not studio quality. Swap any `.ogg` in `resourcepack/` freely.
* Chunk generation during spot search is spread across ticks but can still cause small hitches on slow disks.
* Daylight cycle is restored to *on*; if your server had it off beforehand, set it back after events.
* Players in the Nether/End are pulled to the Overworld and returned afterwards.
