package com.astraxbox.relic;

import com.astraxbox.relic.Model.PlayerData;
import com.astraxbox.relic.Model.RelicDef;
import com.astraxbox.relic.Model.SkillDef;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Relic Burst: kỹ năng chủ động (Shift + F). Chỉ 1 Relic có kỹ năng được trang bị cùng lúc.
 * Bốn kỹ năng: Thiên Lôi Giáng, Núi Lửa Phun Trào, Hố Đen Hư Không, Astrax Nova.
 */
public final class RelicSkills {
    private final AstraxRelic plugin;
    private final Set<Entity> temp = ConcurrentHashMap.newKeySet();

    public RelicSkills(AstraxRelic plugin) {
        this.plugin = plugin;
    }

    private RelicManager mgr() { return plugin.manager(); }

    private static ThreadLocalRandom rnd() { return ThreadLocalRandom.current(); }

    // ===================== API =====================

    public RelicDef activeSkillRelic(PlayerData d) {
        for (RelicDef r : mgr().equippedDefs(d)) if (r.skill != null) return r;
        return null;
    }

    public boolean hasSkillEquipped(Player p) {
        return mgr().skillsEnabled && activeSkillRelic(mgr().data(p)) != null;
    }

    public long cooldownLeftSec(Player p) {
        PlayerData d = mgr().data(p);
        RelicDef r = activeSkillRelic(d);
        if (r == null) return 0;
        Long ready = d.cooldowns.get("skill:" + r.id);
        if (ready == null) return 0;
        return Math.max(0L, (ready - System.currentTimeMillis() + 999L) / 1000L);
    }

    public void shutdown() {
        for (Entity e : temp) if (e.isValid()) e.remove();
        temp.clear();
    }

    public void cast(Player p) {
        RelicManager m = mgr();
        if (!m.skillsEnabled) return;
        PlayerData d = m.data(p);
        RelicDef r = activeSkillRelic(d);
        if (r == null) return;
        SkillDef sk = r.skill;
        long now = System.currentTimeMillis();
        String key = "skill:" + r.id;
        Long ready = d.cooldowns.get(key);
        if (ready != null && ready > now) {
            long left = (ready - now + 999L) / 1000L;
            p.sendActionBar(AstraxRelic.c(sk.name + " &chồi chiêu: &f" + left + "s"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
            return;
        }
        d.cooldowns.put(key, now + sk.cooldown * 1000L);
        double dmg = m.statValue(sk.damage, d.level(r.id)) * m.skillDamageMult;
        p.showTitle(Title.title(Component.empty(), AstraxRelic.c(sk.name),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(900), Duration.ofMillis(300))));
        switch (sk.type) {
            case "LIGHTNING_STORM" -> lightning(p, sk, dmg);
            case "VOLCANO" -> volcano(p, sk, dmg);
            case "BLACK_HOLE" -> blackHole(p, sk, dmg);
            case "ASTRAL_NOVA" -> nova(p, sk, dmg);
            default -> { }
        }
    }

    // ===================== Khung chạy kỹ năng =====================

    private abstract class Skill extends BukkitRunnable {
        final Player p;
        final SkillDef sk;
        final double dmg;
        int t = 0;
        final List<Entity> mine = new ArrayList<>();

        Skill(Player p, SkillDef sk, double dmg) {
            this.p = p;
            this.sk = sk;
            this.dmg = dmg;
        }

        /** Trả true khi kỹ năng kết thúc. */
        abstract boolean tick();

        Entity track(Entity e) {
            if (e != null) {
                mine.add(e);
                temp.add(e);
            }
            return e;
        }

        void drop(Entity e) {
            if (e == null) return;
            mine.remove(e);
            temp.remove(e);
            if (e.isValid()) e.remove();
        }

        void end() {
            for (Entity e : new ArrayList<>(mine)) drop(e);
            cancel();
        }

        @Override
        public final void run() {
            if (!p.isOnline() || p.isDead()) { end(); return; }
            try {
                if (tick()) { end(); return; }
            } catch (Throwable ex) {
                plugin.getLogger().warning("Lỗi kỹ năng " + sk.type + ": " + ex);
                end();
                return;
            }
            t++;
        }
    }

    // ===================== Công cụ hiệu ứng =====================

    private void part(World w, Particle pt, Location l, int n, double dx, double dy, double dz, double sp) {
        try { w.spawnParticle(pt, l, n, dx, dy, dz, sp); } catch (IllegalArgumentException ignored) { }
    }

    /** Bắn hạt theo hướng (count = 0 thì offset là vector vận tốc). */
    private void shoot(World w, Particle pt, Location l, double vx, double vy, double vz, double sp) {
        part(w, pt, l, 0, vx, vy, vz, sp);
    }

    private void dust(World w, Location l, Color c, float size, int n, double spread) {
        try {
            w.spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0, new Particle.DustOptions(c, size));
        } catch (IllegalArgumentException ignored) { }
    }

    private void ring(World w, Particle pt, Location c, double r, int pts, double yOff, double rot) {
        for (int i = 0; i < pts; i++) {
            double a = rot + i * 2 * Math.PI / pts;
            part(w, pt, c.clone().add(Math.cos(a) * r, yOff, Math.sin(a) * r), 1, 0, 0, 0, 0);
        }
    }

    private void ringDust(World w, Color col, Location c, double r, int pts, double yOff, double rot, float size) {
        for (int i = 0; i < pts; i++) {
            double a = rot + i * 2 * Math.PI / pts;
            dust(w, c.clone().add(Math.cos(a) * r, yOff, Math.sin(a) * r), col, size, 1, 0);
        }
    }

    private void sphere(World w, Particle pt, Location c, double r, int n) {
        double ga = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < n; i++) {
            double y = 1 - (i / (double) (n - 1)) * 2;
            double rad = Math.sqrt(Math.max(0, 1 - y * y));
            double th = ga * i;
            part(w, pt, c.clone().add(Math.cos(th) * rad * r, y * r, Math.sin(th) * rad * r), 1, 0, 0, 0, 0);
        }
    }

    private void line(World w, Particle pt, Location a, Location b, double step) {
        Vector v = b.toVector().subtract(a.toVector());
        double len = v.length();
        if (len < 0.01) return;
        v.normalize().multiply(step);
        Location cur = a.clone();
        for (double d = 0; d < len; d += step) {
            part(w, pt, cur, 1, 0, 0, 0, 0);
            cur.add(v);
        }
    }

    private void lineDust(World w, Color c, Location a, Location b, double step, float size) {
        Vector v = b.toVector().subtract(a.toVector());
        double len = v.length();
        if (len < 0.01) return;
        v.normalize().multiply(step);
        Location cur = a.clone();
        for (double d = 0; d < len; d += step) {
            dust(w, cur, c, size, 1, 0);
            cur.add(v);
        }
    }

    private boolean valid(Player p, Entity e) {
        if (e == p || !(e instanceof LivingEntity)) return false;
        LivingEntity le = (LivingEntity) e;
        if (le instanceof ArmorStand || le.isDead()) return false;
        if (le instanceof Player) {
            Player tp = (Player) le;
            return mgr().skillHitPlayers && tp.getGameMode() != GameMode.CREATIVE && tp.getGameMode() != GameMode.SPECTATOR;
        }
        if (le instanceof Tameable && ((Tameable) le).isTamed()) return false;
        return le instanceof Enemy || mgr().isBoss(le) || mgr().isDungeonMob(le);
    }

    private List<LivingEntity> enemies(Player p, Location c, double r) {
        List<LivingEntity> out = new ArrayList<>();
        World w = c.getWorld();
        if (w == null) return out;
        Collection<Entity> near = w.getNearbyEntities(c, r, r, r);
        double r2 = r * r;
        for (Entity e : near) {
            if (valid(p, e) && e.getLocation().distanceSquared(c) <= r2) out.add((LivingEntity) e);
        }
        return out;
    }

    private void hit(Player p, LivingEntity e, double dmg) {
        RelicManager m = mgr();
        m.skillDamage = true;
        try {
            e.setNoDamageTicks(0);
            e.damage(dmg, p);
        } finally {
            m.skillDamage = false;
        }
    }

    private void knock(LivingEntity e, Location from, double hs, double vy) {
        Vector v = e.getLocation().toVector().subtract(from.toVector());
        v.setY(0);
        if (v.lengthSquared() < 0.01) v = new Vector(rnd().nextDouble() - 0.5, 0, rnd().nextDouble() - 0.5);
        v.normalize().multiply(hs);
        v.setY(vy);
        e.setVelocity(v);
    }

    private static Transformation scaleOf(float s) {
        return new Transformation(new Vector3f(-s / 2f, -s / 2f, -s / 2f), new AxisAngle4f(0f, 0f, 0f, 1f),
                new Vector3f(s, s, s), new AxisAngle4f(0f, 0f, 0f, 1f));
    }

    private BlockDisplay blockDisplay(Location at, Material mat, float scale) {
        World w = at.getWorld();
        if (w == null) return null;
        return w.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(mat.createBlockData());
            d.setTransformation(scaleOf(scale));
            d.setBillboard(Display.Billboard.FIXED);
            d.setViewRange(2.0f);
            d.setPersistent(false);
            try {
                Display.class.getMethod("setTeleportDuration", int.class).invoke(d, 1);
            } catch (ReflectiveOperationException ignored) { }
        });
    }

    // =====================================================================
    //  1) THIÊN LÔI GIÁNG: bão sét
    // =====================================================================

    private void lightning(Player player, SkillDef skill, double damage) {
        final double radius = skill.radius;
        final int charge = 24;
        final int strikeEnd = charge + (int) (skill.duration * 20);
        new Skill(player, skill, damage) {
            @Override
            boolean tick() {
                World w = p.getWorld();
                Location c = p.getLocation();
                if (t == 0) {
                    w.playSound(c, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 0.5f);
                    w.playSound(c, Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 0.5f);
                }
                if (t < charge) {
                    double k = t / (double) charge;
                    for (int i = 0; i < 3; i++) {
                        double ang = t * 0.5 + i * 2.094;
                        double rr = 2.6 * (1 - k) + 0.4;
                        part(w, Particle.ELECTRIC_SPARK, c.clone().add(Math.cos(ang) * rr, k * 3.0, Math.sin(ang) * rr), 2, 0.05, 0.05, 0.05, 0.02);
                    }
                    ring(w, Particle.CLOUD, c.clone().add(0, 10, 0), radius * 0.75 * k, 18, 0, t * 0.1);
                    ring(w, Particle.ELECTRIC_SPARK, c, radius * k, 26, 0.2, 0);
                    return false;
                }
                if (t < strikeEnd) {
                    ring(w, Particle.CLOUD, c.clone().add(0, 10, 0), radius * 0.75, 20, 0, t * 0.05);
                    ring(w, Particle.SMOKE, c.clone().add(0, 9.5, 0), radius * 0.6, 12, 0, -t * 0.07);
                    if (t % 3 == 0) {
                        part(w, Particle.ELECTRIC_SPARK, c.clone().add((rnd().nextDouble() - 0.5) * radius * 1.4, 9.6,
                                (rnd().nextDouble() - 0.5) * radius * 1.4), 6, 0.6, 0.2, 0.6, 0.1);
                    }
                    if ((t - charge) % 5 == 0) {
                        List<LivingEntity> en = enemies(p, c, radius);
                        int n = en.size() > 3 ? 2 : 1;
                        for (int i = 0; i < n; i++) {
                            Location target;
                            if (!en.isEmpty() && rnd().nextDouble() < 0.7) {
                                target = en.get(rnd().nextInt(en.size())).getLocation();
                            } else {
                                double a = rnd().nextDouble() * Math.PI * 2;
                                double rr = Math.sqrt(rnd().nextDouble()) * radius;
                                target = c.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                            }
                            strike(p, w, target, dmg);
                        }
                    }
                    return false;
                }
                // Kết thúc: sóng sét lan rộng
                w.playSound(c, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.5f, 0.8f);
                part(w, Particle.EXPLOSION_EMITTER, c.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
                for (int k = 1; k <= 3; k++) {
                    ring(w, Particle.ELECTRIC_SPARK, c, radius * k / 3.0, 40 + k * 10, 0.3, 0);
                }
                ring(w, Particle.CLOUD, c, radius * 0.5, 30, 0.4, 0);
                for (LivingEntity e : enemies(p, c, radius)) {
                    hit(p, e, dmg * 0.8);
                    knock(e, c, 0.9, 0.5);
                }
                return true;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void strike(Player p, World w, Location loc, double dmg) {
        w.strikeLightningEffect(loc);
        Location top = loc.clone().add(0, 14, 0);
        Location cur = top;
        for (int i = 1; i <= 7; i++) {
            double f = i / 7.0;
            Location nxt = new Location(w, loc.getX() + (rnd().nextDouble() - 0.5) * 2.2 * (1 - f),
                    top.getY() - 14 * f, loc.getZ() + (rnd().nextDouble() - 0.5) * 2.2 * (1 - f));
            line(w, Particle.ELECTRIC_SPARK, cur, nxt, 0.35);
            cur = nxt;
        }
        part(w, Particle.EXPLOSION, loc.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
        part(w, Particle.ELECTRIC_SPARK, loc.clone().add(0, 0.6, 0), 45, 0.9, 0.6, 0.9, 0.35);
        ring(w, Particle.ELECTRIC_SPARK, loc, 2.8, 26, 0.15, 0);
        List<LivingEntity> pool = enemies(p, loc, 9.5);
        List<LivingEntity> struck = new ArrayList<>();
        double r2 = 3.2 * 3.2;
        for (LivingEntity e : pool) {
            if (struck.size() >= 8) break;
            if (e.getLocation().distanceSquared(loc) <= r2) struck.add(e);
        }
        for (LivingEntity e : struck) {
            hit(p, e, dmg);
            knock(e, loc, 0.35, 0.3);
        }
        int chains = 0;
        for (LivingEntity e : struck) {
            if (chains >= 4) break;
            LivingEntity best = null;
            double bd = 36;
            Location el = e.getLocation();
            for (LivingEntity o : pool) {
                if (o == e || struck.contains(o)) continue;
                double d2 = o.getLocation().distanceSquared(el);
                if (d2 < bd) { bd = d2; best = o; }
            }
            if (best != null) {
                line(w, Particle.ELECTRIC_SPARK, el.clone().add(0, 1, 0), best.getLocation().add(0, 1, 0), 0.3);
                hit(p, best, dmg * 0.5);
                chains++;
            }
        }
    }

    // =====================================================================
    //  2) NÚI LỬA PHUN TRÀO: thiên thạch dung nham
    // =====================================================================

    private static final class Meteor {
        BlockDisplay e;
        Location land;
        double y;
    }

    private void volcano(Player player, SkillDef skill, double damage) {
        final double radius = skill.radius;
        final int erupt = 30;
        final int end = erupt + (int) (skill.duration * 20);
        final Location center = player.getLocation().clone();
        new Skill(player, skill, damage) {
            final List<Meteor> meteors = new ArrayList<>();

            @Override
            boolean tick() {
                World w = center.getWorld();
                if (w == null) return true;
                if (t == 0) {
                    w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.5f);
                    w.playSound(center, Sound.BLOCK_LAVA_AMBIENT, 2.0f, 0.6f);
                }
                if (t < erupt) {
                    double k = t / (double) erupt;
                    double rad = radius * k;
                    ring(w, Particle.FLAME, center, rad, 36, 0.1, 0);
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4 + 0.2;
                        for (double s = 1; s < rad; s += 1.6) {
                            part(w, Particle.FLAME, center.clone().add(Math.cos(ang) * s, 0.1, Math.sin(ang) * s), 1, 0.05, 0.05, 0.05, 0.01);
                        }
                    }
                    part(w, Particle.SMOKE, center, 6, rad * 0.4, 0.2, rad * 0.4, 0.02);
                    if (t % 6 == 0) w.playSound(center, Sound.BLOCK_LAVA_POP, 1.5f, 0.7f);
                    return false;
                }
                if (t < end) {
                    for (int i = 0; i < 4; i++) {
                        shoot(w, Particle.FLAME, center.clone().add((rnd().nextDouble() - 0.5) * 1.2, 0.2, (rnd().nextDouble() - 0.5) * 1.2),
                                (rnd().nextDouble() - 0.5) * 0.1, 1.0, (rnd().nextDouble() - 0.5) * 0.1, 0.55);
                    }
                    part(w, Particle.LAVA, center.clone().add(0, 1.5, 0), 3, 0.5, 0.5, 0.5, 0);
                    shoot(w, Particle.LARGE_SMOKE, center.clone().add(0, 1, 0), 0, 1, 0, 0.35);
                    ring(w, Particle.FLAME, center, radius, 40, 0.1, t * 0.1);
                    if (t % 5 == 0) w.playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.5f);
                    if ((t - erupt) % 4 == 0) {
                        double a = rnd().nextDouble() * Math.PI * 2;
                        double rr = Math.sqrt(rnd().nextDouble()) * radius;
                        Meteor m = new Meteor();
                        m.land = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                        m.y = center.getY() + 16;
                        m.e = (BlockDisplay) track(blockDisplay(m.land.clone().add(0, 16, 0), Material.MAGMA_BLOCK, 1.3f));
                        meteors.add(m);
                    }
                }
                Iterator<Meteor> it = meteors.iterator();
                while (it.hasNext()) {
                    Meteor m = it.next();
                    m.y -= 1.3;
                    Location cur = new Location(w, m.land.getX(), m.y, m.land.getZ());
                    cur.setYaw((float) (t * 20));
                    if (m.e != null && m.e.isValid()) m.e.teleport(cur);
                    part(w, Particle.FLAME, cur, 6, 0.3, 0.3, 0.3, 0.02);
                    part(w, Particle.LARGE_SMOKE, cur, 2, 0.2, 0.2, 0.2, 0.01);
                    if (t % 2 == 0) ringDust(w, Color.fromRGB(255, 80, 0), m.land, 3.3, 14, 0.15, t * 0.2, 1.2f);
                    if (m.y <= m.land.getY() + 0.5) {
                        impact(p, w, m.land, dmg);
                        drop(m.e);
                        it.remove();
                    }
                }
                if (t >= end && (meteors.isEmpty() || t >= end + 25)) {
                    w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.5f);
                    w.playSound(center, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 2.0f, 0.6f);
                    part(w, Particle.EXPLOSION_EMITTER, center.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
                    part(w, Particle.LAVA, center.clone().add(0, 1, 0), 80, radius * 0.4, 1.0, radius * 0.4, 0);
                    for (int k = 1; k <= 3; k++) {
                        ring(w, Particle.FLAME, center, radius * k / 3.0, 40 + k * 12, 0.3, 0);
                    }
                    for (LivingEntity e : enemies(p, center, radius)) {
                        hit(p, e, dmg * 1.2);
                        e.setFireTicks(100);
                        knock(e, center, 1.0, 0.6);
                    }
                    for (Meteor m : meteors) drop(m.e);
                    return true;
                }
                return false;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void impact(Player p, World w, Location land, double dmg) {
        w.playSound(land, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.7f);
        part(w, Particle.EXPLOSION, land.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
        part(w, Particle.FLAME, land.clone().add(0, 0.5, 0), 70, 1.4, 0.3, 1.4, 0.3);
        part(w, Particle.LAVA, land.clone().add(0, 0.5, 0), 30, 1.2, 0.3, 1.2, 0);
        part(w, Particle.LARGE_SMOKE, land.clone().add(0, 0.8, 0), 25, 1.0, 0.5, 1.0, 0.05);
        ring(w, Particle.FLAME, land, 3.5, 30, 0.2, 0);
        for (LivingEntity e : enemies(p, land, 3.6)) {
            hit(p, e, dmg);
            e.setFireTicks(80);
            knock(e, land, 0.6, 0.45);
        }
    }

    // =====================================================================
    //  3) HỐ ĐEN HƯ KHÔNG: hút, nghiền, nổ
    // =====================================================================

    private void blackHole(Player player, SkillDef skill, double damage) {
        final double radius = skill.radius;
        Vector dir = player.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) dir = new Vector(0, 0, 1);
        dir.normalize();
        final Location center = player.getLocation().clone().add(dir.multiply(6.5)).add(0, 2.2, 0);
        final int grow = 24;
        final int end = grow + (int) (skill.duration * 20);
        final int collapse = 14;
        final double tickDmg = damage / Math.max(1.0, (skill.duration * 20) / 8.0);
        new Skill(player, skill, damage) {
            BlockDisplay core;

            @Override
            boolean tick() {
                World w = center.getWorld();
                if (w == null) return true;
                if (t == 0) {
                    w.playSound(center, Sound.BLOCK_END_PORTAL_SPAWN, 1.0f, 0.6f);
                    w.playSound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 0.5f);
                    core = (BlockDisplay) track(blockDisplay(center, Material.BLACK_CONCRETE, 0.3f));
                }
                double coreScale;
                double reach;
                if (t < grow) {
                    coreScale = 0.3 + 1.7 * (t / (double) grow);
                    reach = radius * (t / (double) grow);
                } else if (t < end) {
                    coreScale = 2.0 + 0.15 * Math.sin(t * 0.6);
                    reach = radius;
                } else {
                    double f = Math.max(0.0, 1 - (t - end) / (double) collapse);
                    coreScale = 2.0 * f;
                    reach = radius * f;
                }
                if (core != null && core.isValid() && t % 2 == 0) {
                    core.setInterpolationDelay(0);
                    core.setInterpolationDuration(2);
                    core.setTransformation(scaleOf((float) Math.max(0.05, coreScale)));
                }
                // Cánh tay xoắn ốc của đĩa bồi tụ
                double base = t * 0.35;
                if (reach > 1.3) {
                    for (int k = 0; k < 4; k++) {
                        for (int s = 0; s < 14; s++) {
                            double rr = 1.2 + s * (reach - 1.2) / 14.0;
                            double ang = base - rr * 0.55 + k * Math.PI / 2;
                            Location pl = center.clone().add(Math.cos(ang) * rr, Math.sin(ang) * rr * 0.12, Math.sin(ang) * rr);
                            part(w, s % 3 == 0 ? Particle.PORTAL : Particle.SQUID_INK, pl, 1, 0.05, 0.05, 0.05, 0.0);
                            if (s % 4 == 0) part(w, Particle.REVERSE_PORTAL, pl, 1, 0, 0, 0, 0.02);
                        }
                    }
                }
                sphere(w, Particle.SQUID_INK, center, Math.max(0.2, coreScale * 0.55), 18);
                part(w, Particle.REVERSE_PORTAL, center, 6, 0.3, 0.3, 0.3, 0.05);

                if (t >= grow && t < end) {
                    for (LivingEntity e : enemies(p, center, radius)) {
                        Vector to = center.toVector().subtract(e.getLocation().add(0, 0.5, 0).toVector());
                        double dist = to.length();
                        if (dist < 0.5) continue;
                        double strength = mgr().isBoss(e) ? 0.08 : Math.min(0.4, 0.12 + 0.3 * (1 - dist / radius));
                        e.setVelocity(e.getVelocity().multiply(0.4).add(to.normalize().multiply(strength)));
                        if (t % 8 == 0) {
                            line(w, Particle.PORTAL, center, e.getLocation().add(0, 1, 0), 0.5);
                            hit(p, e, tickDmg);
                        }
                    }
                    if (t % 20 == 0) w.playSound(center, Sound.BLOCK_PORTAL_AMBIENT, 1.5f, 0.5f);
                }
                if (t == end) w.playSound(center, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.5f, 0.8f);
                if (t >= end + collapse) {
                    w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.5f);
                    w.playSound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.5f, 0.6f);
                    part(w, Particle.SONIC_BOOM, center, 1, 0, 0, 0, 0);
                    part(w, Particle.EXPLOSION_EMITTER, center, 1, 0, 0, 0, 0);
                    for (int k = 1; k <= 3; k++) {
                        sphere(w, Particle.REVERSE_PORTAL, center, radius * k / 3.0, 60);
                        ring(w, Particle.SQUID_INK, center, radius * k / 3.0, 36, 0, 0);
                    }
                    for (LivingEntity e : enemies(p, center, radius * 1.1)) {
                        hit(p, e, dmg * 0.5);
                        knock(e, center, 1.4, 0.7);
                    }
                    return true;
                }
                return false;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =====================================================================
    //  4) ASTRAX NOVA: đôi cánh, pentagram, vụ nổ sao
    // =====================================================================

    private void nova(Player player, SkillDef skill, double damage) {
        final double radius = skill.radius;
        final int charge = 40;
        final int novaAt = charge + (int) (skill.duration * 20);
        final int novaLen = 14;
        final int end = novaAt + novaLen + 30;
        new Skill(player, skill, damage) {
            @Override
            boolean tick() {
                World w = p.getWorld();
                Location base = p.getLocation();
                if (t == 0) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, novaAt + 20, 4, true, false, false));
                    w.playSound(base, Sound.BLOCK_BEACON_ACTIVATE, 1.5f, 0.8f);
                    w.playSound(base, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.2f, 1.2f);
                }
                if (t < novaAt) {
                    double k = Math.min(1.0, t / (double) charge);
                    double rr = 3.5 + 2.0 * k;
                    ring(w, Particle.END_ROD, base, rr, 40, 0.1, t * 0.04);
                    ring(w, Particle.END_ROD, base, rr * 0.6, 24, 0.1, -t * 0.06);
                    if (t % 2 == 0) star(w, base, rr * 0.95, t * 0.03);
                    for (int i = 0; i < 3; i++) {
                        shoot(w, Particle.END_ROD, base.clone().add((rnd().nextDouble() - 0.5) * 0.8, 0.1, (rnd().nextDouble() - 0.5) * 0.8),
                                0, 1, 0, 0.5);
                    }
                    part(w, Particle.ENCHANT, base.clone().add(0, 1, 0), 8, 1.5, 1.5, 1.5, 0.5);
                    for (int i = 0; i < 2; i++) {
                        double ang = t * 0.4 + i * Math.PI;
                        part(w, Particle.END_ROD, base.clone().add(Math.cos(ang) * 1.3, (t * 0.08) % 3.0, Math.sin(ang) * 1.3), 1, 0, 0, 0, 0);
                    }
                    if (t >= 16 && t % 2 == 0) wings(w, base, t);
                    if (t % 10 == 0) w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5f, (float) (0.6 + k));
                    return false;
                }
                if (t < novaAt + novaLen) {
                    if (t % 2 == 0) wings(w, base, t);
                    if (t == novaAt) {
                        w.playSound(base, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 2.0f, 0.8f);
                        w.playSound(base, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 2.0f, 1.0f);
                        w.playSound(base, Sound.ENTITY_PLAYER_LEVELUP, 1.5f, 0.5f);
                        part(w, Particle.EXPLOSION_EMITTER, base.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
                        for (LivingEntity e : enemies(p, base, radius)) {
                            hit(p, e, dmg);
                            knock(e, base, 1.3, 0.6);
                        }
                        mgr().heal(p, mgr().maxHealth(p) * sk.heal / 100.0);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1, true, true, true));
                    }
                    double f = (t - novaAt + 1) / (double) novaLen;
                    Location mid = base.clone().add(0, 1, 0);
                    sphere(w, Particle.END_ROD, mid, radius * f, 70);
                    sphere(w, Particle.FIREWORK, mid, radius * f * 0.85, 30);
                    ring(w, Particle.END_ROD, base, radius * f, 60, 0.2, 0);
                    ring(w, Particle.WAX_ON, base, radius * f * 0.7, 40, 0.25, 0);
                    return false;
                }
                if (t < end) {
                    // Mưa sao
                    for (int i = 0; i < 6; i++) {
                        double a = rnd().nextDouble() * Math.PI * 2;
                        double rr = Math.sqrt(rnd().nextDouble()) * radius * 0.6;
                        Location s = base.clone().add(Math.cos(a) * rr, 9, Math.sin(a) * rr);
                        shoot(w, Particle.END_ROD, s, 0, -1, 0, 0.7);
                    }
                    if (t % 6 == 0) w.playSound(base, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.2f, 1.4f);
                    return false;
                }
                return true;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** Pentagram phát sáng trên mặt đất. */
    private void star(World w, Location c, double r, double rot) {
        Location[] pts = new Location[5];
        for (int i = 0; i < 5; i++) {
            double a = rot + i * 2 * Math.PI / 5;
            pts[i] = c.clone().add(Math.cos(a) * r, 0.15, Math.sin(a) * r);
        }
        for (int i = 0; i < 5; i++) {
            lineDust(w, Color.fromRGB(255, 230, 120), pts[i], pts[(i + 2) % 5], 0.5, 1.1f);
        }
    }

    /** Đôi cánh bằng hạt sau lưng người chơi, vỗ nhẹ. */
    private void wings(World w, Location base, int t) {
        double yaw = Math.toRadians(base.getYaw());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -fz;
        double rz = fx;
        double flap = 1.0 + 0.18 * Math.sin(t * 0.3);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i <= 14; i++) {
                double u = i / 14.0;
                double lat = (0.35 + 3.0 * u) * flap;
                double h = 1.2 + 1.8 * Math.sin(u * Math.PI * 0.85) - 0.5 * u;
                double back = -0.35 - 0.7 * u;
                Location o = base.clone().add(rx * side * lat + fx * back, h, rz * side * lat + fz * back);
                part(w, Particle.END_ROD, o, 1, 0, 0, 0, 0);
                if (i >= 2 && i % 2 == 0) {
                    Location tip = o.clone().add(rx * side * 0.3, -0.9 - 0.5 * u, rz * side * 0.3);
                    lineDust(w, Color.fromRGB(255, 255, 255), o, tip, 0.4, 0.9f);
                }
            }
        }
    }
}
