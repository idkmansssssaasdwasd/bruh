# Manual test plan (run on `./gradlew runServer`, op yourself, join with 1-2 clients)

Each item is a mechanic tested in isolation. Tick when it works.

- [ ] Server boots, `config/nightmare_night.json` created.
- [ ] `/nightmare start` -> message with green [Accept] / grey [Ignore]; clicking runs the command.
- [ ] `/nightmareAccept` shows `Accept 1/N`; with one player the event begins immediately.
- [ ] `/nightmareIgnore` cancels with "The nightmare passes...".
- [ ] Vote timeout (set `voteTimeoutSeconds` to 10) resolves correctly with 0 votes (cancel).
- [ ] After accept: moon is full (`/time query daytime`, look up), daylight frozen, weather clear.
- [ ] Wheel: title flips and slows over `wheelSeconds`, lands on the role later shown in chat; click sounds play (with pack).
- [ ] Teleport: player lands in taiga, on solid dry ground, away from lava/cactus; boss bar "NIGHTMARES LEFT n" shows.
- [ ] Mask appears on head (with pack) and Nether Star ability item is in inventory.
- [ ] Each of the 10 abilities fires (use `/nightmare start` repeatedly; edit nothing, roles are random - or temporarily reorder `Role` enum).
- [ ] Sleeping in a bed shows "Nightmare Night is unskippable." and does not skip.
- [ ] Killing an AI nightmare lowers the counter; killing all ends the event with a saviour win.
- [ ] Dying as saviour -> spectator; last saviour dying ends the event (nightmares win).
- [ ] Waiting for the timer (`eventDurationSeconds: 60`) -> dawn win.
- [ ] After the event: you are back at original coords/dimension/rotation/gamemode; Nether Star and mask gone; effects cleared; no leftover mobs (`/kill @e[tag=nn_mob]` reports none).
- [ ] `/nightmare start special`: exactly 1 saviour with big buffs, 10 AI nightmares, others are allies with temporary buffs.
- [ ] Disconnect mid-event, rejoin -> sent home.
- [ ] `kill -9` the server mid-event, restart, join -> sent home, daylight cycle back on.
- [ ] `/nightmare stop` mid-event returns everyone.
- [ ] Return spot made unsafe (place lava where you started) -> you're moved to a safe spot nearby.
