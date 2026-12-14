package dev.nightmarenight;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.GameType;

import java.util.*;

/** The whole event as a small state machine: IDLE -> VOTING -> WHEEL -> RUNNING -> ENDING -> IDLE. */
public final class EventManager {
    public enum Phase { IDLE, VOTING, WHEEL, RUNNING, ENDING }

    static final class Participant {
        final UUID id; Team team; Role role; boolean eliminated; boolean ally;
        final Set<Holder<MobEffect>> applied = new HashSet<>();
        Participant(UUID id) { this.id = id; }
    }

    private final MinecraftServer server;
    private final NNConfig cfg;
    private final ReturnStore store;
    private final RandomSource rnd = RandomSource.create();

    private Phase phase = Phase.IDLE;
    private long now;
    private long lastEndedAt = -1_000_000;
    private long lastRolledDay = -1;

    // vote
    private final Set<UUID> eligible = new LinkedHashSet<>(), accepts = new HashSet<>(), ignores = new HashSet<>();
    private int voteTicks;
    private boolean wantSpecial;

    // run state
    private boolean special;
    private final Map<UUID, Participant> parts = new LinkedHashMap<>();
    private final Map<UUID, Role> mobRoles = new HashMap<>();
    private final Set<UUID> aliveMobs = new HashSet<>();
    private final Map<UUID, Long> cooldownUntil = new HashMap<>();
    private SpotSearch search;
    private ServerBossEvent bar;
    private int wheelTicks, wheelTotal, nextFlip, runTicks, endTicks, searchWait, aiCount;
    private final List<Integer> flipTicks = new ArrayList<>();
    private final Map<UUID, Integer> wheelStart = new HashMap<>();
    private String winnerLine = "";

    public EventManager(MinecraftServer server, NNConfig cfg, ReturnStore store) {
        this.server = server; this.cfg = cfg; this.store = store;
    }

    // =============================================================== queries
    public Phase phase() { return phase; }
    public boolean isActive() { return phase == Phase.WHEEL || phase == Phase.RUNNING || phase == Phase.ENDING; }
    public boolean isParticipant(ServerPlayer p) { return parts.containsKey(p.getUUID()); }
    public boolean isEventMob(UUID id) { return mobRoles.containsKey(id); }

    public String status() {
        return "phase=" + phase + (special ? " (special 10v1)" : "") + " participants=" + parts.size()
                + " nightmaresLeft=" + nightmaresLeft() + " votes=" + accepts.size() + "/" + eligible.size();
    }

    Team teamOf(LivingEntity e) {
        if (e instanceof ServerPlayer p) {
            Participant pt = parts.get(p.getUUID());
            return (pt == null || pt.eliminated) ? null : pt.team;
        }
        return aliveMobs.contains(e.getUUID()) ? Team.NIGHTMARE : null;
    }

    List<LivingEntity> enemiesNear(LivingEntity u, double r) {
        Team ut = teamOf(u);
        if (ut == null) return List.of();
        return u.level().getEntitiesOfClass(LivingEntity.class, u.getBoundingBox().inflate(r),
                e -> e != u && e.isAlive() && teamOf(e) != null && teamOf(e) != ut && e.distanceToSqr(u) <= r * r);
    }

    private int nightmaresLeft() {
        int n = aliveMobs.size();
        for (Participant p : parts.values()) if (p.team == Team.NIGHTMARE && !p.eliminated) n++;
        return n;
    }
    private int saviousLeft() {
        int n = 0;
        for (Participant p : parts.values()) if (p.team == Team.SAVIOUR && !p.eliminated) n++;
        return n;
    }

    // =============================================================== voting
    public String startVote(boolean forceSpecial, boolean ignoreCooldown) {
        if (phase != Phase.IDLE) return "An event is already in progress (" + phase + ").";
        if (!ignoreCooldown && now - lastEndedAt < cfg.cooldownMinutes * 1200L) return "Nightmare Night is on cooldown.";
        List<ServerPlayer> online = eligiblePlayers();
        if (online.size() < cfg.minPlayers) return "Need at least " + cfg.minPlayers + " player(s) online.";
        if (!cfg.fillWithMobs && online.size() < 2) return "fillWithMobs=false needs at least 2 players.";

        eligible.clear(); accepts.clear(); ignores.clear();
        for (ServerPlayer p : online) eligible.add(p.getUUID());
        wantSpecial = forceSpecial;
        voteTicks = cfg.voteTimeoutSeconds * 20;
        phase = Phase.VOTING;

        MutableComponent msg = Component.literal("A nightmare is coming to invade you, do you accept the nightmare night or do you ignore it? ")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        msg.append(button("[Accept]", ChatFormatting.GREEN, "/nightmareAccept", "Accept the nightmare"));
        msg.append(Component.literal(" "));
        msg.append(button("[Ignore]", ChatFormatting.GRAY, "/nightmareIgnore", "Ignore it and stay safe"));
        broadcast(msg);
        broadcast(voteLine());
        for (ServerPlayer p : online) McCompat.soundTo(server, p, "nightmare_night:event.start", 1f, 1f);
        return null;
    }

    private static Component button(String label, ChatFormatting color, String cmd, String hover) {
        return Component.literal(label).withStyle(s -> s.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(cmd))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private Component voteLine() {
        return Component.literal("Votes: Accept " + accepts.size() + "/" + eligible.size()
                + "  |  Ignore " + ignores.size() + "/" + eligible.size()).withStyle(ChatFormatting.GRAY);
    }

    public void castVote(ServerPlayer p, boolean accept) {
        if (phase != Phase.VOTING) { p.sendSystemMessage(Component.literal("There is no nightmare vote open right now.").withStyle(ChatFormatting.GRAY)); return; }
        if (!eligible.contains(p.getUUID())) { p.sendSystemMessage(Component.literal("You joined after the vote started.").withStyle(ChatFormatting.GRAY)); return; }
        (accept ? accepts : ignores).add(p.getUUID());
        (accept ? ignores : accepts).remove(p.getUUID());
        broadcast(Component.literal(p.getName().getString() + (accept ? " accepted." : " ignored.")).withStyle(accept ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        broadcast(voteLine());
        resolveVote(false);
    }

    private void resolveVote(boolean timeout) {
        int total = eligible.size(), a = accepts.size(), i = ignores.size();
        if (a * 2 > total) { beginEvent(); return; }
        boolean acceptImpossible = (total - i) * 2 <= total;
        if (acceptImpossible || (timeout && a <= i)) {
            broadcast(Component.literal("The nightmare passes... for now.").withStyle(ChatFormatting.GRAY));
            phase = Phase.IDLE; lastEndedAt = now; eligible.clear(); accepts.clear(); ignores.clear();
        } else if (timeout) beginEvent();
    }

    // =============================================================== start of event
    private List<ServerPlayer> eligiblePlayers() {
        List<ServerPlayer> l = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator() && p.isAlive()) l.add(p);
        return l;
    }

    private void beginEvent() {
        List<ServerPlayer> ps = new ArrayList<>();
        for (UUID id : eligible) { ServerPlayer p = server.getPlayerList().getPlayer(id); if (p != null && !p.isSpectator()) ps.add(p); }
        if (ps.isEmpty()) { phase = Phase.IDLE; return; }
        Collections.shuffle(ps, new Random(rnd.nextLong()));

        special = wantSpecial || rnd.nextDouble() < cfg.specialWaveChance;
        parts.clear(); mobRoles.clear(); aliveMobs.clear(); cooldownUntil.clear(); wheelStart.clear();

        int nightmarePlayers, total;
        if (special) {
            Participant s = new Participant(ps.get(0).getUUID()); s.team = Team.SAVIOUR; parts.put(s.id, s);
            for (int i = 1; i < ps.size(); i++) { Participant a = new Participant(ps.get(i).getUUID()); a.team = Team.SAVIOUR; a.ally = true; parts.put(a.id, a); }
            nightmarePlayers = 0; total = cfg.specialNightmareCount;
        } else {
            int n = ps.size();
            int sav = Math.max(1, (int) Math.round(n * cfg.saviourPlayerFraction));
            if (!cfg.fillWithMobs) sav = Math.min(sav, n - 1);
            nightmarePlayers = n - sav;
            for (int i = 0; i < n; i++) {
                Participant pt = new Participant(ps.get(i).getUUID());
                pt.team = i < sav ? Team.SAVIOUR : Team.NIGHTMARE;
                parts.put(pt.id, pt);
            }
            total = Math.max(cfg.normalNightmareCount, nightmarePlayers);
        }
        aiCount = cfg.fillWithMobs ? total - nightmarePlayers : 0;

        // roles
        Deque<Role> sRoles = shuffledRoles(Team.SAVIOUR), nRoles = shuffledRoles(Team.NIGHTMARE);
        for (Participant pt : parts.values()) {
            if (pt.ally) continue;
            if (pt.team == Team.SAVIOUR) {
                if (sRoles.isEmpty()) sRoles = shuffledRoles(Team.SAVIOUR);
                pt.role = sRoles.pop();
            } else {
                if (nRoles.isEmpty()) nRoles = shuffledRoles(Team.NIGHTMARE);
                pt.role = nRoles.pop();
            }
        }
        // AI roles drawn after players so players get first pick of unique roles.
        pendingAiRoles.clear();
        for (int i = 0; i < aiCount; i++) { if (nRoles.isEmpty()) nRoles = shuffledRoles(Team.NIGHTMARE); pendingAiRoles.add(nRoles.pop()); }

        // world
        ServerLevel ow = server.overworld();
        if (cfg.forceFullMoon) McCompat.setFullMoonMidnight(server, ow);
        McCompat.setDaylightCycle(server, false);
        store.daylightFrozenByUs = true; store.save();

        BlockPos centre = ps.get(0).blockPosition();
        int needFar = nightmarePlayers + aiCount;
        search = new SpotSearch(ow, cfg, centre, needFar, p -> parts.containsKey(p.getUUID()));

        // wheel schedule: flips slow down like a real wheel
        wheelTotal = cfg.wheelSeconds * 20; wheelTicks = 0; nextFlip = 0; flipTicks.clear();
        for (int t = 0, i = 0; t < wheelTotal - 20; i++) { flipTicks.add(t); t += 2 + (i * i) / 5; }
        for (Participant pt : parts.values()) if (!pt.ally) {
            List<Role> pool = rolesOf(pt.team);
            int c = pool.indexOf(pt.role);
            int start = Math.floorMod(c - (flipTicks.size() - 1), pool.size());
            wheelStart.put(pt.id, start);
        }
        searchWait = 0;
        phase = Phase.WHEEL;

        broadcast(Component.literal(special
                ? "THE NIGHT IS UNSKIPPABLE. Ten nightmares hunt a single saviour..."
                : "The night is unskippable. The wheels are turning...").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        for (UUID id : parts.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 12, 4));
            McCompat.soundTo(server, p, "nightmare_night:wheel.spin", 1f, 1f);
        }
    }

    private final List<Role> pendingAiRoles = new ArrayList<>();

    private Deque<Role> shuffledRoles(Team t) {
        List<Role> l = new ArrayList<>(rolesOf(t));
        Collections.shuffle(l, new Random(rnd.nextLong()));
        return new ArrayDeque<>(l);
    }
    static List<Role> rolesOf(Team t) {
        List<Role> l = new ArrayList<>();
        for (Role r : Role.values()) if (r.team == t) l.add(r);
        return l;
    }

    // =============================================================== main tick
    public void tick() {
        now++;
        switch (phase) {
            case IDLE -> idleTick();
            case VOTING -> {
                if (--voteTicks <= 0) resolveVote(true);
                else if (voteTicks % 20 == 0) for (UUID id : eligible) {
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p != null) p.displayClientMessage(Component.literal("Nightmare vote  " + accepts.size() + "/" + eligible.size() + " accepted  (" + voteTicks / 20 + "s)").withStyle(ChatFormatting.RED), true);
                }
            }
            case WHEEL -> wheelTick();
            case RUNNING -> runTick();
            case ENDING -> { if (--endTicks <= 0) endEvent(); }
        }
    }

    private void idleTick() {
        if (!cfg.randomNightEnabled || now % 20 != 0) return;
        ServerLevel ow = server.overworld();
        long dt = McCompat.dayTime(ow);
        long day = dt / 24000L, tod = dt % 24000L;
        if (tod >= 13000 && tod < 13200 && day != lastRolledDay) {
            lastRolledDay = day;
            if (rnd.nextDouble() < cfg.randomNightChancePerNight) startVote(false, false);
        }
    }

    private void wheelTick() {
        wheelTicks++;
        if (search != null && !search.done()) search.tick();

        // flips
        while (nextFlip < flipTicks.size() && flipTicks.get(nextFlip) <= wheelTicks) {
            int k = nextFlip++;
            boolean last = k == flipTicks.size() - 1;
            for (Participant pt : parts.values()) {
                ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
                if (p == null) continue;
                if (pt.ally) { p.displayClientMessage(Component.literal("Something is about to hunt a single saviour...").withStyle(ChatFormatting.DARK_RED), true); continue; }
                List<Role> pool = rolesOf(pt.team);
                Role shown = pool.get((wheelStart.get(pt.id) + k) % pool.size());
                boolean blue = pt.team == Team.SAVIOUR;
                Component title = Component.literal("\u25C0 " + shown.display.toUpperCase(Locale.ROOT) + " \u25B6").withStyle(shown.color, ChatFormatting.BOLD);
                Component sub = Component.literal((blue ? "THE BLUE WHEEL \u00B7 SAVIOUR  " : "THE RED WHEEL \u00B7 NIGHTMARE  ") + shown.stars())
                        .withStyle(blue ? ChatFormatting.AQUA : ChatFormatting.RED);
                p.connection.send(new ClientboundSetTitleTextPacket(title));
                p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
                McCompat.soundTo(server, p, last ? "nightmare_night:wheel.reveal" : "nightmare_night:wheel.tick", 1f, last ? 1f : 0.8f + 0.04f * k);
            }
        }

        if (wheelTicks < wheelTotal) return;
        if (search == null || !search.done()) {
            if (++searchWait % 20 == 0) actionbarAll("The nightmare is finding its way...");
            if (searchWait > 20 * 40) { abort("Could not find safe nightmare grounds."); }
            return;
        }
        if (search.failed) { abort("Could not find safe nightmare grounds. Try again later."); return; }
        deploy();
    }

    private void abort(String why) {
        broadcast(Component.literal("Nightmare Night cancelled: " + why).withStyle(ChatFormatting.RED));
        endEvent();
    }

    // =============================================================== teleport + spawn
    private void deploy() {
        ServerLevel ow = server.overworld();
        // 1) persist return points BEFORE moving anyone
        for (Participant pt : parts.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
            if (p == null) continue;
            ReturnStore.Entry e = new ReturnStore.Entry();
            e.dim = McCompat.dimName((ServerLevel) p.level());
            e.x = p.getX(); e.y = p.getY(); e.z = p.getZ(); e.yaw = p.getYRot(); e.pitch = p.getXRot();
            e.gameMode = p.gameMode.getGameModeForPlayer().getName();
            store.players.put(pt.id.toString(), e);
        }
        store.save();

        bar = new ServerBossEvent(Component.literal("NIGHTMARES LEFT"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

        // 2) place everyone
        int farIdx = 0;
        for (Participant pt : parts.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
            if (p == null) { pt.eliminated = true; continue; }
            BlockPos spot = (pt.team == Team.NIGHTMARE) ? search.far.get(farIdx++) : search.scatterNear(search.base, 6);
            p.stopRiding();
            p.setGameMode(GameType.SURVIVAL);
            McCompat.tp(p, ow, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
            p.setHealth(p.getMaxHealth()); p.getFoodData().setFoodLevel(20);
            equip(p, pt);
            bar.addPlayer(p);
            roleCard(p, pt);
        }
        // 3) AI nightmares
        for (int i = 0; i < aiCount && farIdx < search.far.size(); i++) {
            Role r = pendingAiRoles.get(i);
            spawnMob(ow, search.far.get(farIdx++), r);
        }
        phase = Phase.RUNNING; runTicks = 0;
        broadcast(Component.literal("Nightmare Night has begun. Survive until dawn (" + cfg.eventDurationSeconds / 60 + " min)... or hunt them down.").withStyle(ChatFormatting.DARK_RED));
        updateBar();
    }

    private void equip(ServerPlayer p, Participant pt) {
        if (pt.ally) { Abilities.allyBuffs(p, cfg.allyBuffSeconds, pt.applied); return; }
        Abilities.passives(p, pt.role, special && pt.team == Team.SAVIOUR, pt.applied);
        p.getInventory().add(makeAbilityItem(pt.role));
        if (p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) p.setItemSlot(EquipmentSlot.HEAD, makeMask(pt.role));
    }

    private void roleCard(ServerPlayer p, Participant pt) {
        if (pt.ally) {
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("ALLY").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Help the lone saviour. Temporary buffs granted.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        Role r = pt.role;
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(r.display.toUpperCase(Locale.ROOT)).withStyle(r.color, ChatFormatting.BOLD)));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(pt.team == Team.SAVIOUR ? "You are a SAVIOUR. Survive." : "You are a NIGHTMARE. Hunt them.")
                .withStyle(pt.team == Team.SAVIOUR ? ChatFormatting.AQUA : ChatFormatting.RED)));
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.sendSystemMessage(Component.literal(r.display + " " + r.stars() + " - " + r.blurb).withStyle(r.color));
        p.sendSystemMessage(Component.literal("Right-click the Nether Star: " + r.abilityName + " (" + r.cooldownSeconds + "s cooldown)").withStyle(ChatFormatting.YELLOW));
    }

    // =============================================================== items
    private ItemStack makeAbilityItem(Role r) {
        ItemStack s = new ItemStack(Items.NETHER_STAR);
        CompoundTag t = new CompoundTag(); t.putBoolean("nn_item", true); t.putBoolean("nn_ability", true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.CUSTOM_NAME, Component.literal(r.abilityName + " [Right-click]").withStyle(r.color, ChatFormatting.BOLD));
        return s;
    }
    private ItemStack makeMask(Role r) {
        ItemStack s = new ItemStack(Items.PAPER);
        CompoundTag t = new CompoundTag(); t.putBoolean("nn_item", true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of("mask_" + r.id), List.of()));
        s.set(DataComponents.CUSTOM_NAME, Component.literal(r.display + " Mask").withStyle(r.color));
        return s;
    }
    static boolean isEventItem(ItemStack s) {
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.copyTag().contains("nn_item");
    }
    static boolean isAbilityItem(ItemStack s) {
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.copyTag().contains("nn_ability");
    }
    private void stripItems(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isEventItem(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        if (isEventItem(p.getItemBySlot(EquipmentSlot.HEAD))) p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
    }

    public void useAbilityItem(ServerPlayer p) {
        if (phase != Phase.RUNNING) return;
        Participant pt = parts.get(p.getUUID());
        if (pt == null || pt.eliminated || pt.role == null) return;
        Long cd = cooldownUntil.get(p.getUUID());
        if (cd != null && now < cd) {
            p.displayClientMessage(Component.literal(pt.role.abilityName + " recharging: " + ((cd - now) / 20 + 1) + "s").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (Abilities.use(this, (ServerLevel) p.level(), p, pt.role)) {
            cooldownUntil.put(p.getUUID(), now + pt.role.cooldownSeconds * 20L);
            p.displayClientMessage(Component.literal(pt.role.abilityName + "!").withStyle(pt.role.color), true);
        } else p.displayClientMessage(Component.literal("No target in range.").withStyle(ChatFormatting.GRAY), true);
    }

    // =============================================================== AI mobs
    private void spawnMob(ServerLevel lvl, BlockPos pos, Role r) {
        EntityType<? extends Mob> type = switch (r.mobKind) {
            case HUSK -> EntityType.HUSK;
            case VEX -> EntityType.VEX;
            default -> EntityType.ZOMBIE;
        };
        Mob m = type.spawn(lvl, pos, EntitySpawnReason.EVENT);
        if (m == null) { NightmareNight.LOG.warn("Could not spawn {}", r); return; }
        if (m instanceof Zombie z) { z.setBaby(false); }
        m.setCustomName(Component.literal(r.display).withStyle(r.color));
        m.setCustomNameVisible(true);
        m.setPersistenceRequired();
        m.setCanPickUpLoot(false);
        m.addTag("nn_mob");
        attr(m, Attributes.MAX_HEALTH, cfg.aiHealth);
        attr(m, Attributes.ATTACK_DAMAGE, cfg.aiDamage);
        attr(m, Attributes.MOVEMENT_SPEED, cfg.aiSpeed);
        attr(m, Attributes.FOLLOW_RANGE, 64);
        m.setHealth(m.getMaxHealth());
        m.setItemSlot(EquipmentSlot.HEAD, makeMask(r));
        m.setDropChance(EquipmentSlot.HEAD, 0f);
        m.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false, false));
        Abilities.passives(m, r, false, new HashSet<>());
        mobRoles.put(m.getUUID(), r);
        aliveMobs.add(m.getUUID());
    }
    private static void attr(Mob m, Holder<Attribute> a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    private void mobAi() {
        for (UUID id : new ArrayList<>(aliveMobs)) {
            Entity e = findEntity(id);
            if (!(e instanceof Mob m) || !m.isAlive()) continue;
            ServerPlayer best = null; double bd = Double.MAX_VALUE;
            for (Participant pt : parts.values()) {
                if (pt.team != Team.SAVIOUR || pt.eliminated) continue;
                ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
                if (p == null || p.level() != m.level()) continue;
                double d = p.distanceToSqr(m);
                if (d < bd) { bd = d; best = p; }
            }
            if (best != null) m.setTarget(best);
            Role r = mobRoles.get(id);
            Long cd = cooldownUntil.get(id);
            if (r != null && best != null && bd < 14 * 14 && (cd == null || now >= cd)) {
                if (Abilities.use(this, (ServerLevel) m.level(), m, r)) cooldownUntil.put(id, now + r.cooldownSeconds * 20L);
            }
        }
    }

    private Entity findEntity(UUID id) {
        for (ServerLevel l : server.getAllLevels()) { Entity e = l.getEntity(id); if (e != null) return e; }
        return null;
    }

    // =============================================================== running
    private void runTick() {
        runTicks++;
        if (runTicks % 20 != 0) return;
        mobAi();
        ambience();
        updateBar();
        int left = cfg.eventDurationSeconds - runTicks / 20;
        if (saviousLeft() == 0) finish("The nightmares have won. Nobody saw the dawn.");
        else if (nightmaresLeft() == 0) finish("Every nightmare is gone. The saviours win!");
        else if (left <= 0) finish("Dawn breaks. The saviours survived the night!");
    }

    private void updateBar() {
        if (bar == null) return;
        int n = nightmaresLeft();
        int left = Math.max(0, cfg.eventDurationSeconds - runTicks / 20);
        bar.setName(Component.literal("NIGHTMARES LEFT  " + n + "   \u00B7   dawn in " + left / 60 + ":" + String.format("%02d", left % 60)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        bar.setProgress(Math.max(0f, Math.min(1f, (float) left / Math.max(1, cfg.eventDurationSeconds))));
    }

    private void ambience() {
        for (Participant pt : parts.values()) {
            if (pt.team != Team.SAVIOUR || pt.eliminated) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
            if (p == null) continue;
            double nearest = Double.MAX_VALUE;
            for (LivingEntity e : enemiesNear(p, 32)) nearest = Math.min(nearest, e.distanceTo(p));
            if (nearest < 32 && runTicks % 40 == 0) McCompat.soundTo(server, p, "nightmare_night:ambient.heartbeat", 1f, (float) (1.6 - nearest / 32.0));
            else if (runTicks % 300 == 0 && rnd.nextInt(2) == 0) McCompat.soundTo(server, p, "nightmare_night:ambient.whisper", 0.8f, 0.8f + rnd.nextFloat() * 0.4f);
        }
    }

    // =============================================================== deaths / disconnects
    /** @return false to cancel the death (participants become spectators instead). */
    public boolean allowDeath(LivingEntity e) {
        if (!(e instanceof ServerPlayer p)) return true;
        Participant pt = parts.get(p.getUUID());
        if (pt == null || pt.eliminated || phase != Phase.RUNNING) return true;
        eliminate(p, pt, p.getName().getString() + " (" + (pt.ally ? "ally" : pt.role.display) + ") has fallen.");
        return false;
    }

    private void eliminate(ServerPlayer p, Participant pt, String msg) {
        pt.eliminated = true;
        p.setHealth(p.getMaxHealth());
        p.setGameMode(GameType.SPECTATOR);
        broadcast(Component.literal(msg).withStyle(ChatFormatting.DARK_RED));
        updateBar();
    }

    public void onMobDeath(LivingEntity e) {
        if (aliveMobs.remove(e.getUUID())) {
            Role r = mobRoles.get(e.getUUID());
            broadcast(Component.literal((r != null ? r.display : "A nightmare") + " has been banished. " + nightmaresLeft() + " left.").withStyle(ChatFormatting.AQUA));
            updateBar();
        }
    }
    public void onEntityRemoved(Entity e) {
        if (aliveMobs.contains(e.getUUID()) && e.isRemoved() && e.getRemovalReason() != null && e.getRemovalReason().shouldDestroy()) {
            aliveMobs.remove(e.getUUID());
        }
    }

    public void onDisconnect(ServerPlayer p) {
        if (phase == Phase.VOTING && eligible.remove(p.getUUID())) { accepts.remove(p.getUUID()); ignores.remove(p.getUUID()); resolveVote(false); return; }
        Participant pt = parts.get(p.getUUID());
        if (pt == null || pt.eliminated) return;
        if (phase == Phase.WHEEL) { parts.remove(p.getUUID()); return; }
        pt.eliminated = true;
        broadcast(Component.literal(p.getName().getString() + " fled the nightmare (disconnected).").withStyle(ChatFormatting.DARK_GRAY));
        // their return point stays in the state file; handleJoin() will send them home.
    }

    public void onJoin(ServerPlayer p) {
        Participant pt = parts.get(p.getUUID());
        if (store.players.containsKey(p.getUUID().toString())) {
            // Either we crashed/restarted, or they dropped mid-event. Either way: home they go.
            if (pt != null) pt.eliminated = true;
            server.execute(() -> restore(p));
        }
    }

    // =============================================================== end / cleanup
    private void finish(String line) {
        winnerLine = line;
        broadcast(Component.literal(line).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (Participant pt : parts.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
            if (p == null) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(line).withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Returning you home...").withStyle(ChatFormatting.GRAY)));
        }
        phase = Phase.ENDING; endTicks = 100;
    }

    public void forceStop() { if (phase != Phase.IDLE) { broadcast(Component.literal("Nightmare Night was stopped by an admin.").withStyle(ChatFormatting.RED)); endEvent(); } }

    /** Server stopping: same as endEvent but never defers. */
    public void shutdown() { if (phase != Phase.IDLE) endEvent(); }

    private void endEvent() {
        // players
        for (Participant pt : new ArrayList<>(parts.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(pt.id);
            if (p != null) restore(p);
        }
        // mobs
        for (UUID id : mobRoles.keySet()) { Entity e = findEntity(id); if (e != null) e.discard(); }
        if (bar != null) { bar.removeAllPlayers(); bar = null; }

        McCompat.setDaylightCycle(server, true);
        store.daylightFrozenByUs = false; store.save();

        parts.clear(); mobRoles.clear(); aliveMobs.clear(); cooldownUntil.clear(); eligible.clear(); accepts.clear(); ignores.clear();
        search = null; special = false; phase = Phase.IDLE; lastEndedAt = now;
    }

    /** Sends one player home from the state file (safe-position checked) and strips event items/effects. */
    public void restore(ServerPlayer p) {
        Participant pt = parts.get(p.getUUID());
        stripItems(p);
        if (pt != null) for (Holder<MobEffect> e : pt.applied) p.removeEffect(e);
        ReturnStore.Entry e = store.players.remove(p.getUUID().toString());
        if (e == null) { store.save(); return; }

        ServerLevel lvl = McCompat.levelByName(server, e.dim);
        BlockPos want = BlockPos.containing(e.x, e.y, e.z);
        BlockPos safe = findSafeReturn(lvl, want);
        boolean exact = safe.equals(want);
        p.stopRiding();
        McCompat.tp(p, lvl, exact ? e.x : safe.getX() + 0.5, safe.getY(), exact ? e.z : safe.getZ() + 0.5, e.yaw, e.pitch);
        p.setGameMode(GameType.byName(e.gameMode, GameType.SURVIVAL));
        p.fallDistance = 0;
        if (!exact) {
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4));
            p.sendSystemMessage(Component.literal("Your original spot was no longer safe, so you were moved a little.").withStyle(ChatFormatting.GRAY));
        }
        store.save();
    }

    private BlockPos findSafeReturn(ServerLevel lvl, BlockPos want) {
        if (SpotSearch.isSafeStanding(lvl, want)) return want;
        for (int dy = 1; dy <= 24; dy++) {
            if (SpotSearch.isSafeStanding(lvl, want.above(dy))) return want.above(dy);
            if (dy <= 12 && SpotSearch.isSafeStanding(lvl, want.below(dy))) return want.below(dy);
        }
        for (int r = 1; r <= 8; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int x = want.getX() + dx, z = want.getZ() + dz;
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos c = new BlockPos(x, y, z);
            if (lvl.dimension() == net.minecraft.world.level.Level.OVERWORLD && SpotSearch.isSafeStanding(lvl, c)) return c;
        }
        ServerLevel ow = server.overworld();
        int y = ow.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, want.getX(), want.getZ());
        return new BlockPos(want.getX(), y, want.getZ());
    }

    /** Server start: if a previous run died mid-event, undo global side effects. Players are fixed in onJoin. */
    public void recoverAfterCrash() {
        if (store.daylightFrozenByUs) {
            McCompat.setDaylightCycle(server, true);
            store.daylightFrozenByUs = false; store.save();
            NightmareNight.LOG.warn("Recovered from an unclean shutdown: re-enabled the daylight cycle.");
        }
        if (!store.players.isEmpty())
            NightmareNight.LOG.warn("{} player(s) still need returning; they will be sent home when they next join.", store.players.size());
    }

    // =============================================================== helpers
    private void broadcast(Component c) { server.getPlayerList().broadcastSystemMessage(c, false); }
    private void actionbarAll(String s) {
        for (UUID id : parts.keySet()) { ServerPlayer p = server.getPlayerList().getPlayer(id); if (p != null) p.displayClientMessage(Component.literal(s).withStyle(ChatFormatting.DARK_RED), true); }
    }
}
