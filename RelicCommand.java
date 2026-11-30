package com.astraxbox.relic;

import com.astraxbox.relic.Model.GemDef;
import com.astraxbox.relic.Model.PlayerData;
import com.astraxbox.relic.Model.RelicDef;
import com.astraxbox.relic.Model.Synergy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class RelicCommand implements CommandExecutor, TabCompleter {
    private final AstraxRelic plugin;

    public RelicCommand(AstraxRelic plugin) {
        this.plugin = plugin;
    }

    private RelicManager mgr() { return plugin.manager(); }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("relicadmin")) return admin(sender, args);
        return player(sender, args);
    }

    // ===================== /relic =====================

    private boolean player(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("top")) { top(sender); return true; }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Lệnh này dành cho người chơi.");
            return true;
        }
        switch (sub) {
            case "" -> plugin.gui().openMain(p);
            case "codex" -> plugin.gui().openCodex(p, 0);
            case "sets" -> plugin.gui().openSets(p);
            case "quest" -> mgr().sendQuest(p);
            case "synergy" -> synergy(p);
            case "archive" -> archive(p);
            case "equip", "unequip", "upgrade", "recycle" -> {
                if (args.length < 2) { mgr().msg(p, "&cDùng: /relic " + sub + " <id>"); return true; }
                RelicDef r = mgr().relics.get(args[1].toLowerCase(Locale.ROOT));
                if (r == null) { mgr().msg(p, "&cKhông tìm thấy Di Vật &f" + args[1]); return true; }
                switch (sub) {
                    case "equip" -> mgr().equip(p, r);
                    case "unequip" -> mgr().unequip(p, r);
                    case "upgrade" -> mgr().upgrade(p, r);
                    default -> mgr().recycle(p, r);
                }
            }
            default -> mgr().msg(p, "&7Dùng: &f/relic &8[codex|sets|synergy|archive|quest|top|equip|unequip|upgrade|recycle <id>]");
        }
        return true;
    }

    private void archive(Player p) {
        PlayerData d = mgr().data(p);
        p.sendMessage(AstraxRelic.c("&8&m      &r &b✦ Astrax Archive &8&m      "));
        int n = 0;
        for (RelicDef r : mgr().relics.values()) {
            if (!r.hidden) continue;
            n++;
            boolean known = d.isDiscovered(r.id);
            String name = known ? mgr().rarities.get(r.rarity).color + r.name : "&8???";
            String[] sf = mgr().serverFirst(r.id);
            String status = sf == null ? "&8chưa ai khám phá"
                    : "&7khám phá đầu tiên bởi &f" + sf[1] + " &8("
                    + new java.text.SimpleDateFormat("dd/MM/yyyy").format(new java.util.Date(Long.parseLong(sf[2]))) + ")";
            p.sendMessage(AstraxRelic.c((known ? "&a✔ " : "&8○ ") + name + " &8- " + status));
            if (!known && !r.hint.isEmpty()) p.sendMessage(AstraxRelic.c("   &8\"" + r.hint + "\""));
        }
        if (n == 0) p.sendMessage(AstraxRelic.c("&7Chưa có Di Vật bí ẩn nào."));
    }

    private void synergy(Player p) {
        PlayerData d = mgr().data(p);
        List<Synergy> active = mgr().activeSynergies(d);
        p.sendMessage(AstraxRelic.c("&8&m      &r &b✦ Cộng hưởng cặp &8&m      "));
        for (Synergy g : mgr().synergies) {
            StringBuilder names = new StringBuilder();
            for (String id : g.relics) {
                RelicDef r = mgr().relics.get(id);
                if (names.length() > 0) names.append(" &7+ ");
                names.append(r == null ? id : mgr().rarities.get(r.rarity).color + r.name);
            }
            boolean on = active.contains(g);
            p.sendMessage(AstraxRelic.c((on ? "&a✔ " : "&8○ ") + g.name + " &8: " + names));
            p.sendMessage(AstraxRelic.c("   &7" + mgr().describeSynergy(g)));
        }
    }

    private void top(CommandSender sender) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            mgr().saveAll();
            plugin.store().flush();
            List<String[]> rows = plugin.store().top(10);
            Bukkit.getScheduler().runTask(plugin, () -> {
                sender.sendMessage(AstraxRelic.c("&8&m      &r &b✦ Top Di Vật &8&m      "));
                if (rows.isEmpty()) sender.sendMessage(AstraxRelic.c("&7Chưa có dữ liệu."));
                int i = 1;
                for (String[] r : rows) {
                    sender.sendMessage(AstraxRelic.c("&e#" + i++ + " &f" + r[0] + " &8- &7Tổng cấp &a" + r[1] + " &8| &7Sưu tầm &d" + r[2]));
                }
            });
        });
    }

    // ===================== /relicadmin =====================

    private boolean admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("astraxrelic.admin")) {
            mgr().msg(sender, "&cBạn không có quyền.");
            return true;
        }
        if (args.length == 0) { usage(sender); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            mgr().reload();
            mgr().msg(sender, "&aĐã reload config. &7(" + mgr().relics.size() + " Di Vật)");
            return true;
        }
        if (sub.equals("perf")) {
            double[] tps = Bukkit.getTPS();
            mgr().msg(sender, "&bHiệu năng AstraxRelic");
            sender.sendMessage(AstraxRelic.c("&7 TPS (1 phút): &f" + String.format(Locale.ROOT, "%.1f", Math.min(20.0, tps[0]))));
            sender.sendMessage(AstraxRelic.c("&7 Vật phẩm bay: &f" + mgr().orbitEntityCount() + " &7thực thể, tốn &f"
                    + String.format(Locale.ROOT, "%.2f", plugin.orbitMs()) + "ms &7mỗi lần, cập nhật mỗi &f" + plugin.orbitInterval() + " &7tick"));
            sender.sendMessage(AstraxRelic.c("&7 Database: &f" + plugin.store().pendingCount() + " &7bản ghi đang chờ, lần ghi gần nhất &f"
                    + plugin.store().lastBatchMs() + "ms &7cho &f" + plugin.store().lastBatchSize() + " &7người (chạy nền)"));
            return true;
        }
        if (sub.equals("config")) {
            try {
                List<String> added = ConfigUpdater.update(plugin, true);
                mgr().reload();
                if (added.isEmpty()) {
                    mgr().msg(sender, "&aConfig đã đầy đủ, không có mục nào cần thêm.");
                } else {
                    mgr().msg(sender, "&aĐã thêm &f" + added.size() + " &amục cấu hình mới (có sao lưu config.yml.bak-...).");
                    int show = Math.min(8, added.size());
                    for (int i = 0; i < show; i++) mgr().msg(sender, "&8 + &7" + added.get(i));
                    if (added.size() > show) mgr().msg(sender, "&8 ... và " + (added.size() - show) + " mục khác");
                }
            } catch (Exception e) {
                mgr().msg(sender, "&cLỗi cập nhật config: " + e.getMessage());
            }
            return true;
        }
        if (sub.equals("rush")) {
            if (args.length >= 2 && args[1].equalsIgnoreCase("stop")) {
                if (mgr().isRush()) mgr().stopRush();
                else mgr().msg(sender, "&eHiện không có Relic Rush.");
            } else {
                int min = args.length >= 3 ? parse(args[2], mgr().rushDurationMin) : mgr().rushDurationMin;
                mgr().startRush(Math.max(1, min));
            }
            return true;
        }
        if (args.length < 2) { usage(sender); return true; }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { mgr().msg(sender, "&cNgười chơi không online."); return true; }
        PlayerData d = mgr().data(target);

        switch (sub) {
            case "give" -> {
                if (args.length < 3) { usage(sender); return true; }
                RelicDef r = mgr().relics.get(args[2].toLowerCase(Locale.ROOT));
                if (r == null) { mgr().msg(sender, "&cKhông có Di Vật &f" + args[2]); return true; }
                int lv = args.length > 3 ? parse(args[3], 1) : 1;
                mgr().grant(target, r, lv);
                mgr().msg(sender, "&aĐã cấp &f" + r.id + " &acho &f" + target.getName() + ".");
                mgr().msg(target, "&aBạn nhận được Di Vật " + mgr().rarities.get(r.rarity).color + r.name + "&a!");
            }
            case "remove" -> {
                if (args.length < 3) { usage(sender); return true; }
                RelicDef r = mgr().relics.get(args[2].toLowerCase(Locale.ROOT));
                if (r == null) { mgr().msg(sender, "&cKhông có Di Vật &f" + args[2]); return true; }
                d.removeRelic(r.id);
                mgr().refresh(target);
                mgr().msg(sender, "&aĐã xóa &f" + r.id + " &akhỏi &f" + target.getName() + ".");
            }
            case "drop" -> {
                if (args.length < 3) { usage(sender); return true; }
                RelicDef r = mgr().relics.get(args[2].toLowerCase(Locale.ROOT));
                if (r == null) { mgr().msg(sender, "&cKhông có Di Vật &f" + args[2]); return true; }
                mgr().dropRelic(target, r);
            }
            case "bosskill" -> {
                int n = args.length > 2 ? Math.max(1, Math.min(100, parse(args[2], 1))) : 1;
                for (int i = 0; i < n; i++) mgr().countKill(target, true);
            }
            case "discover" -> {
                if (args.length < 3) { usage(sender); return true; }
                RelicDef r = mgr().relics.get(args[2].toLowerCase(Locale.ROOT));
                if (r == null) { mgr().msg(sender, "&cKhông có Di Vật &f" + args[2]); return true; }
                mgr().discover(target, r);
                mgr().msg(sender, "&aĐã cho &f" + target.getName() + " &akhám phá &f" + r.id + ".");
            }
            case "gem" -> {
                if (args.length < 4) { usage(sender); return true; }
                GemDef g = mgr().gems.get(args[2].toLowerCase(Locale.ROOT));
                if (g == null) { mgr().msg(sender, "&cKhông có gem &f" + args[2]); return true; }
                int amt = parse(args[3], 1);
                d.addGem(g.id, amt);
                mgr().msg(sender, "&aĐã chỉnh gem &f" + g.id + " &a" + (amt >= 0 ? "+" : "") + amt + " cho &f" + target.getName() + ".");
            }
            case "slot" -> {
                if (args.length < 3) { usage(sender); return true; }
                if (args[2].equalsIgnoreCase("unlock")) {
                    mgr().unlockSlot4(target, true);
                    mgr().msg(sender, "&aĐã mở slot thứ 4 cho &f" + target.getName() + ".");
                } else if (args[2].equalsIgnoreCase("lock")) {
                    mgr().lockSlot4(target);
                    mgr().msg(sender, "&aĐã khóa slot thứ 4 của &f" + target.getName() + ".");
                } else {
                    usage(sender);
                }
            }
            case "material" -> {
                if (args.length < 4) { usage(sender); return true; }
                String mat = args[2].toLowerCase(Locale.ROOT);
                if (!mat.equals("shard") && !mat.equals("dust") && !mat.equals("core")) {
                    mgr().msg(sender, "&cLoại nguyên liệu: shard | dust | core");
                    return true;
                }
                int amt = parse(args[3], 0);
                d.add(mat, amt);
                mgr().msg(sender, "&aĐã chỉnh &f" + mat + " &a" + (amt >= 0 ? "+" : "") + amt + " cho &f" + target.getName() + ".");
            }
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender s) {
        mgr().msg(s, "&7/relicadmin give <người chơi> <relic> [cấp]");
        mgr().msg(s, "&7/relicadmin remove <người chơi> <relic>");
        mgr().msg(s, "&7/relicadmin material <người chơi> <shard|dust|core> <số>");
        mgr().msg(s, "&7/relicadmin slot <người chơi> <unlock|lock>");
        mgr().msg(s, "&7/relicadmin drop <người chơi> <relic> &8(nhận mới, trùng thì đổi Shard)");
        mgr().msg(s, "&7/relicadmin bosskill <người chơi> [số] &8(cộng tiến độ hạ Boss)");
        mgr().msg(s, "&7/relicadmin discover <người chơi> <relic>");
        mgr().msg(s, "&7/relicadmin gem <người chơi> <gem> <số>");
        mgr().msg(s, "&7/relicadmin rush <start [phút]|stop>");
        mgr().msg(s, "&7/relicadmin perf &8(xem hiệu năng plugin)");
        mgr().msg(s, "&7/relicadmin config &8(thêm mục config còn thiếu, giữ nguyên giá trị đã chỉnh)");
        mgr().msg(s, "&7/relicadmin reload");
    }

    private static int parse(String s, int def) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return def; }
    }

    // ===================== Tab =====================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("relicadmin")) {
            if (!sender.hasPermission("astraxrelic.admin")) return List.of();
            if (args.length == 1) return filter(List.of("give", "remove", "drop", "bosskill", "discover", "gem", "slot", "material", "rush", "config", "perf", "reload"), args[0]);
            if (args.length == 2 && args[0].equalsIgnoreCase("rush")) return filter(List.of("start", "stop"), args[1]);
            if (args.length == 2 && (args[0].equalsIgnoreCase("reload") || args[0].equalsIgnoreCase("config") || args[0].equalsIgnoreCase("perf"))) return List.of();
            if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                return filter(names, args[1]);
            }
            if (args.length == 3) {
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "give", "remove", "drop", "discover" -> { return filter(mgr().relics.keySet(), args[2]); }
                    case "gem" -> { return filter(mgr().gems.keySet(), args[2]); }
                    case "material" -> { return filter(List.of("shard", "dust", "core"), args[2]); }
                    case "slot" -> { return filter(List.of("unlock", "lock"), args[2]); }
                    default -> { return List.of(); }
                }
            }
            return List.of();
        }
        if (args.length == 1) return filter(List.of("codex", "sets", "synergy", "archive", "quest", "top", "equip", "unequip", "upgrade", "recycle"), args[0]);
        if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "equip", "unequip", "upgrade", "recycle" -> { return filter(mgr().relics.keySet(), args[1]); }
                default -> { return List.of(); }
            }
        }
        return List.of();
    }

    private static List<String> filter(Collection<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(p)) out.add(o);
        return out;
    }
}
