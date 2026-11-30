package com.astraxbox.relic;

import com.astraxbox.relic.Model.Stat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class AstraxRelic extends JavaPlugin {
    private static AstraxRelic instance;
    private DataStore store;
    private RelicManager manager;
    private RelicGui gui;
    private RelicSkills skills;
    private long serverTicks;
    private volatile double orbitMs;
    private volatile int orbitInterval = 3;
    private int seconds;

    public static AstraxRelic get() { return instance; }

    public DataStore store() { return store; }

    public RelicManager manager() { return manager; }

    public RelicGui gui() { return gui; }

    public RelicSkills skills() { return skills; }

    public double orbitMs() { return orbitMs; }

    public int orbitInterval() { return orbitInterval; }

    /** Chuyển chuỗi có mã màu & thành Component (không in nghiêng). */
    public static Component c(String legacy) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(legacy)
                .decoration(TextDecoration.ITALIC, false);
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        try {
            ConfigUpdater.update(this, false);
        } catch (Exception e) {
            getLogger().warning("Không cập nhật được config: " + e.getMessage());
        }
        reloadConfig();
        try {
            store = new DataStore(this);
        } catch (Exception e) {
            getLogger().severe("Không thể mở SQLite: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        manager = new RelicManager(this);
        manager.reload();
        gui = new RelicGui(this);
        skills = new RelicSkills(this);

        getServer().getPluginManager().registerEvents(new RelicListener(this), this);
        getServer().getPluginManager().registerEvents(gui, this);

        RelicCommand cmd = new RelicCommand(this);
        for (String name : new String[]{"relic", "relicadmin"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            manager.data(p);
            manager.refresh(p);
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new RelicExpansion(this).register();
            getLogger().info("Đã kết nối PlaceholderAPI.");
        }

        // Vật phẩm mini bay quanh người. Tự giảm tần suất cập nhật khi TPS tụt để không làm server nặng thêm.
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            serverTicks++;
            int base = manager.orbitUpdateTicks;
            double tps = Bukkit.getTPS()[0];
            int interval = tps < 15.0 ? base * 4 : (tps < 18.0 ? base * 2 : base);
            orbitInterval = interval;
            if (serverTicks % interval != 0) return;
            long t0 = System.nanoTime();
            for (Player p : Bukkit.getOnlinePlayers()) manager.orbitTick(p, serverTicks);
            double ms = (System.nanoTime() - t0) / 1_000_000.0;
            orbitMs = orbitMs * 0.9 + ms * 0.1;
        }, 20L, 1L);
        // Nội tại theo giây (Haste, Hồi Phục)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            seconds++;
            manager.rushTick();
            for (Player p : Bukkit.getOnlinePlayers()) manager.secondTick(p, seconds);
        }, 20L, 20L);
        // Tự động lưu mỗi 5 phút
        long saveTicks = manager.autosaveMinutes * 1200L;
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> manager.saveAll(), saveTicks, saveTicks);

        getLogger().info("AstraxRelic đã bật với " + manager.relics.size() + " Di Vật.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            for (Player p : Bukkit.getOnlinePlayers()) manager.clear(p);
            manager.clearAllOrbits();
            if (skills != null) skills.shutdown();
            manager.hideRushBar();
            manager.saveAll();
        }
        if (store != null) store.close();
    }

    // ===================== API cho plugin khác =====================

    /** Tổng bonus của một chỉ số (Máu/Giáp là điểm, Sát thương/Tốc độ là %). */
    public double getBonus(Player p, Stat stat) {
        return manager.bonus(manager.data(p), stat);
    }
}
