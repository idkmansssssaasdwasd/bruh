# Paper 26.x port plan

Fabric mods cannot run on Paper, so the Paper version is a separate plugin sharing this design. Nothing here needs client mods.

| Feature | Fabric (this repo) | Paper plugin |
|---|---|---|
| Entry / lifecycle | `ModInitializer`, `ServerLifecycleEvents` | `JavaPlugin#onEnable/onDisable` |
| Commands | Brigadier via `CommandRegistrationCallback` | Paper `LifecycleEvents.COMMANDS` Brigadier (same tree) |
| Clickable chat | `ClickEvent.RunCommand` | Adventure `Component.text().clickEvent(ClickEvent.runCommand(..))` |
| Tick | `END_SERVER_TICK` | `Bukkit.getScheduler().runTaskTimer` (1 tick) |
| Sleep block | `EntitySleepEvents.ALLOW_SLEEPING` | `PlayerBedEnterEvent#setUseBed(DENY)` |
| Death handling | `ALLOW_DEATH` / `AFTER_DEATH` | `EntityDamageEvent` (cancel lethal) / `EntityDeathEvent` |
| Ability item | `UseItemCallback` + custom_data | `PlayerInteractEvent` + `PersistentDataContainer` |
| Spectator on death | `setGameMode` | `Player#setGameMode` |
| Boss bar / titles | packets | `BossBar`, `Player#showTitle` (Adventure) |
| AI mobs | `EntityType.spawn` | `World#spawn` + `Mob#setTarget`, Mob Goals API for abilities |
| Safe teleport | `Entity#teleportTo` | `Player#teleportAsync` (required on Paper/Folia-style threading) |
| Spot search | heightmap + `BiomeTags.IS_TAIGA` | `World#getHighestBlockAt`, `Biome` check against TAIGA/OLD_GROWTH_*, `Chunk#getInhabitedTime` |
| Return store | JSON in config dir | JSON in plugin data folder (same format) |
| Masks | `custom_model_data` strings | `ItemMeta#setCustomModelDataComponent`; reuse model/texture assets only after validating them against the 26.3 item-model format |
| Sounds | `/playsound` | `Player#playSound(Sound.sound(Key.key("nightmare_night","..")...))`; sound assets/events should be re-tested with the 26.3 pack |
| Config | Gson | `config.yml` (same keys) |

Paper 26.x ships unobfuscated, so the official-Mojang-mapping names used here (`ServerPlayer`, `ServerLevel`...) line up with what you see
when you reach for NMS - but prefer the Bukkit/Paper API wherever the table has one.

**Suggested order:** (1) event state machine + vote + wheel + teleport/return + cleanup; (2) roles/abilities; (3) AI mobs;
(4) special wave. Port `EventManager` almost line-for-line; only the API calls in the table change. `Role`, `NNConfig` keys,
`ReturnStore` JSON, model textures, and sound files are reusable starting points. The current `pack.mcmeta` targets Minecraft 1.21.11 (resource-pack format 75.0), while Minecraft 26.3 uses resource-pack format 97.1; update the pack metadata and validate the model definitions before serving it to 26.3 clients.
