# Nightmare Night — review notes

Review date: 2026-12-14

## Changes made in this review

- `NNConfig.load()` now merges stored settings over a fresh default config before deserializing. Gson does not apply Java field initializers when it creates an object from JSON, so a config file from an older build could otherwise turn newly added settings into `false` or `0`.
- Player role assignment now reshuffles a role pool when more than five players are assigned to one team, instead of attempting to pop from an empty deque.
- `ReturnStore.save()` now creates its config directory and falls back to a normal replace move when atomic moves are unsupported by the host filesystem.
- The resource-pack metadata now uses the 1.21.9+ `min_format` / `max_format` fields for exactly 75.0 and omits the deprecated `pack_format` field. The asset generator now emits the same metadata.
- The README and Paper port notes record that this pack is targeted at Minecraft 1.21.11 and is not declared compatible with the separate Paper 26.3 target.

## Static checks performed

- Parsed the mod metadata and resource-pack JSON files.
- Parsed all item-model JSON files and checked their texture references.
- Checked all ten mask PNG files.
- Checked all sixteen sound-event references, audio-file paths, and subtitle translations.
- Verified the supplied resource-pack ZIP is valid; the reviewed pack is rebuilt with corrected metadata and a newly generated SHA-1.
- Python syntax check passed for `tools/gen_assets.py`.

## Not verified

- The Fabric mod has **not** been compiled, launched, or play-tested in Minecraft.
- This environment has Java 21, but no Gradle installation or Gradle Wrapper files were included in the project ZIP. Downloading Gradle was also unavailable in this environment, so no Gradle build could be run.
- The GitHub Actions workflow has not been executed. It is the next practical build check once the project is pushed to GitHub.
- The separate Paper plugin port is not included. A Fabric mod does not load on a Paper server.

Do not install this as a production server mod until a real Gradle build and in-game test pass.


## Follow-up: first GitHub Actions compiler errors

The first CI run reported these Minecraft 1.21.11 API mismatches, now corrected in this revision:

- Updated the Zombie import to `net.minecraft.world.entity.monster.zombie.Zombie` (the class moved into the `zombie` subpackage).
- Replaced `CustomData.contains(String)` with `CustomData.copyTag().contains(String)` for the item marker checks.
- Replaced the removed `CommandSourceStack.hasPermission(int)` call with `src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)`.

These corrections address the five diagnostics in that CI log (the Zombie import/use errors account for two; the custom-data checks account for two; the permission check accounts for one). This revision has not yet been rebuilt by GitHub Actions, so a clean compile is not claimed.
