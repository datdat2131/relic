package com.astraxbox.relic;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Tự cập nhật config.yml khi plugin lên bản mới: thêm các mục còn thiếu từ config mặc định,
 * GIỮ NGUYÊN mọi giá trị và chú thích server đã chỉnh. Có sao lưu trước khi sửa và tự kiểm tra
 * kết quả; nếu có gì bất thường thì hủy và giữ nguyên file cũ.
 */
public final class ConfigUpdater {
    private static final Pattern KEY = Pattern.compile("^(\\s*)([^\\s#\\-][^:#]*?)\\s*:(\\s.*|$)");
    private static final Pattern VERSION_LINE = Pattern.compile("(?m)^config-version:\\s*\\d+");

    private static final class Node {
        final String path;
        final int indent;
        final int start;
        final int key;
        int end;

        Node(String path, int indent, int start, int key) {
            this.path = path;
            this.indent = indent;
            this.start = start;
            this.key = key;
            this.end = key;
        }
    }

    private ConfigUpdater() {}

    /**
     * @param force true = bỏ qua kiểm tra config-version (dùng cho lệnh /relicadmin config)
     * @return danh sách đường dẫn mục đã được thêm (rỗng nếu không có gì)
     */
    public static List<String> update(AstraxRelic plugin, boolean force) throws IOException {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.exists()) return List.of();

        String defText;
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) return List.of();
            defText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String userText = Files.readString(file.toPath(), StandardCharsets.UTF_8);

        YamlConfiguration def = new YamlConfiguration();
        YamlConfiguration user = new YamlConfiguration();
        try {
            def.loadFromString(defText);
            user.loadFromString(userText);
        } catch (Exception e) {
            throw new IOException("Không đọc được config: " + e.getMessage());
        }

        int jarVer = def.getInt("config-version", 1);
        int userVer = user.getInt("config-version", 0);
        if (!force) {
            if (!user.getBoolean("settings.auto-update-config", true)) return List.of();
            if (userVer >= jarVer) return List.of();
        }

        List<String> defLines = lines(defText);
        List<String> userLines = lines(userText);
        List<Node> defNodes = parse(defLines);
        List<String> added = new ArrayList<>();

        for (Node n : defNodes) {
            Map<String, Node> have = index(parse(userLines));
            if (have.containsKey(n.path)) continue;
            boolean covered = false;
            for (String a : added) {
                if (n.path.startsWith(a + ".")) { covered = true; break; }
            }
            if (covered) continue;

            List<String> block = new ArrayList<>(defLines.subList(n.start, n.end + 1));
            int dot = n.path.lastIndexOf('.');
            if (dot < 0) {
                while (!userLines.isEmpty() && userLines.get(userLines.size() - 1).trim().isEmpty()) {
                    userLines.remove(userLines.size() - 1);
                }
                userLines.add("");
                userLines.addAll(block);
                userLines.add("");
            } else {
                String parent = n.path.substring(0, dot);
                Node pu = have.get(parent);
                Node pd = null;
                for (Node x : defNodes) if (x.path.equals(parent)) { pd = x; break; }
                if (pu == null || pd == null) continue;
                int delta = pu.indent - pd.indent;
                if (delta != 0) block = shift(block, delta);
                userLines.addAll(pu.end + 1, block);
            }
            added.add(n.path);
        }

        String newText = String.join("\n", userLines);
        Matcher vm = VERSION_LINE.matcher(newText);
        if (vm.find()) newText = vm.replaceFirst("config-version: " + jarVer);
        else newText = newText.replaceFirst("\\s*$", "") + "\nconfig-version: " + jarVer + "\n";

        if (added.isEmpty() && userVer >= jarVer) return List.of();

        // Kiểm tra an toàn: file mới phải đọc được và mọi giá trị cũ phải giữ nguyên
        YamlConfiguration test = new YamlConfiguration();
        try {
            test.loadFromString(newText);
        } catch (Exception e) {
            plugin.getLogger().warning("Cập nhật config bị hủy (kết quả không hợp lệ): " + e.getMessage());
            return List.of();
        }
        for (String k : user.getKeys(true)) {
            if (user.isConfigurationSection(k) || "config-version".equals(k)) continue;
            if (!Objects.equals(test.get(k), user.get(k))) {
                plugin.getLogger().warning("Cập nhật config bị hủy (giá trị '" + k + "' sẽ bị đổi).");
                return List.of();
            }
        }

        backup(plugin, file);
        Files.writeString(file.toPath(), newText, StandardCharsets.UTF_8);
        if (!added.isEmpty()) {
            plugin.getLogger().info("Đã cập nhật config.yml: thêm " + added.size() + " mục mới (đã sao lưu bản cũ).");
        }
        return added;
    }

    // ===================== Phân tích YAML theo dòng =====================

    private static List<String> lines(String text) {
        return new ArrayList<>(Arrays.asList(text.replace("\r\n", "\n").split("\n", -1)));
    }

    private static Map<String, Node> index(List<Node> nodes) {
        Map<String, Node> m = new HashMap<>();
        for (Node n : nodes) m.putIfAbsent(n.path, n);
        return m;
    }

    private static List<Node> parse(List<String> lines) {
        List<Node> nodes = new ArrayList<>();
        List<Node> stack = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            Matcher m = KEY.matcher(line);
            if (!m.matches()) continue;
            int indent = m.group(1).length();
            String key = m.group(2).trim();
            while (!stack.isEmpty() && stack.get(stack.size() - 1).indent >= indent) stack.remove(stack.size() - 1);
            String path = stack.isEmpty() ? key : stack.get(stack.size() - 1).path + "." + key;
            int start = i;
            while (start > 0 && lines.get(start - 1).trim().startsWith("#")) start--;
            Node n = new Node(path, indent, start, i);
            nodes.add(n);
            stack.add(n);
        }
        for (int k = 0; k < nodes.size(); k++) {
            Node n = nodes.get(k);
            int end = lines.size() - 1;
            for (int j = k + 1; j < nodes.size(); j++) {
                if (nodes.get(j).indent <= n.indent) { end = nodes.get(j).start - 1; break; }
            }
            while (end > n.key && lines.get(end).trim().isEmpty()) end--;
            n.end = end;
        }
        return nodes;
    }

    private static List<String> shift(List<String> block, int delta) {
        List<String> out = new ArrayList<>();
        for (String b : block) {
            if (b.trim().isEmpty()) { out.add(b); continue; }
            if (delta > 0) {
                out.add(" ".repeat(delta) + b);
            } else {
                int lead = b.length() - b.stripLeading().length();
                out.add(b.substring(Math.min(-delta, lead)));
            }
        }
        return out;
    }

    private static void backup(AstraxRelic plugin, File file) throws IOException {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File bak = new File(file.getParentFile(), "config.yml.bak-" + stamp);
        Files.copy(file.toPath(), bak.toPath());
        File[] old = file.getParentFile().listFiles((d, name) -> name.startsWith("config.yml.bak-"));
        if (old != null && old.length > 5) {
            Arrays.sort(old);
            for (int i = 0; i < old.length - 5; i++) old[i].delete();
        }
    }
}
