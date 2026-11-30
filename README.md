# AstraxRelic

Hệ thống **Di Vật** độc quyền cho AstraxBox / BoxMine. Paper 1.21.x (build với 1.21.1, đổi `paper-api` trong `pom.xml` nếu cần), Java 21.

## Ý tưởng
- **3 slot** trang bị + **slot thứ 4 đặc biệt**, buff chỉ gồm **Máu, Sát thương, Giáp, Tốc độ**.
- **Slot thứ 4** mở bằng *Thử Thách Tối Thượng* (hạ Boss, hạ quái, đào block, sở hữu Di Vật, Relic cấp tối đa, có Relic Thần Thoại) hoặc **Admin cấp**: `/relicadmin slot <người> unlock`. Chỉ tiêu chỉnh trong `ultimate-quest` của `config.yml`.
- Mỗi Relic có **nội tại ẩn** (hiện ra khi đạt cấp mở khóa), ví dụ Hút Máu, Chí Mạng, Né Tránh, Kết Liễu, Sát Thủ Boss, Ý Chí Cuối Cùng (thoát chết), Phản Đòn...
- Mỗi Relic hiện thành **vật phẩm mini bay quanh người** (bay vòng ngực, xoay trên đầu, xoay quanh chân, lơ lửng sau lưng như cánh). Người khác nhìn là biết bạn đang build gì.
- Trang bị 2/3/4 món cùng **bộ Set** nhận bonus; từ 3 món, các vật phẩm bay phát sáng theo màu của bộ.
- **Cộng hưởng cặp:** 8 cặp Relic đi cùng nhau mở thêm chỉ số và nội tại (xem `/relic synergy`, chỉnh trong `synergies`).
- **Relic Rush:** sự kiện nhân tỉ lệ rơi nguyên liệu toàn server, có bossbar đếm ngược. Bật tay `/relicadmin rush start [phút]` hoặc tự động theo chu kỳ (`relic-rush`).
- **Nội tại mới:** Bão Đòn (đánh liên tiếp cộng dồn sát thương), Khiên Năng Lượng (chặn một đòn theo chu kỳ), Cuồng Nộ (máu càng thấp càng mạnh), Cướp Đoạt (cơ hội rơi thêm nguyên liệu).
- **Relic Burst (Shift + F):** 4 Relic có kỹ năng chủ động, mỗi chiêu là một chuỗi hiệu ứng nhiều giai đoạn. **Chỉ trang bị được 1 Relic có kỹ năng** cùng lúc.
  - Lôi Hạch → *Thiên Lôi Giáng*: bão sét giáng xuống, sét lan truyền giữa quái.
  - Trái Tim Núi Lửa → *Núi Lửa Phun Trào*: vết nứt dung nham, cột lửa, thiên thạch rơi.
  - Mắt Hư Không → *Hố Đen Hư Không*: hố đen hút quái, nghiền nát rồi nổ tung.
  - Trái Tim Astrax → *Astrax Nova*: pentagram, đôi cánh ánh sáng, vụ nổ sao, hồi máu.
- Chế tạo Relic từ Huyền Thoại trở lên sẽ báo cả server.
- **Relic bí ẩn & Discovery:** vài Relic hiện `???` trong Codex kèm gợi ý, tự mở khi đạt điều kiện bí mật (đào sâu, hạ Boss, hoàn thiện bộ...). Người khám phá **đầu tiên trên server** được ghi vào *Astrax Archive* và báo cả server. Xem `/relic archive`.
- **Ký ức & Hồ sơ Relic:** mỗi Relic ghi ngày thức tỉnh, số block/Boss/quái đã cùng trải qua và các cột mốc (cấp 10, tối đa, nội tại ẩn, 1K/10K/100K block, 1/10/50 Boss). Mở bằng phím Q ở Codex.
- **Lời nguyền:** vài Relic mạnh bị trừ một chỉ số cố định (có sàn tối thiểu trong `floors`), buộc người chơi cân nhắc build.
- **Socket & Gem:** Relic có 1–3 ổ khảm theo độ hiếm. Chế tạo Gem bằng Dust/Core rồi khảm vào Relic để đổi hướng build, tháo ra khảm lại không mất.
- 23 Relic (3 Relic bí ẩn), 6 độ hiếm, Level 1–30, nguyên liệu Shard / Dust / Core rơi từ đào mỏ, quái, Boss.
- GUI `/relic`, lưu SQLite, PlaceholderAPI, mọi thứ chỉnh trong `config.yml`.

## Build bằng GitHub
1. Upload toàn bộ file lên repo (đều ở thư mục gốc).
2. Tạo file `.github/workflows/build.yml` (chép từ `build.yml`).
3. Tab **Actions** → tải artifact **AstraxRelic** (file `.jar`) bỏ vào `plugins/`.

## Lệnh
| Lệnh | Mô tả |
|---|---|
| `/relic` | Mở menu |
| `Shift + F` | Tung kỹ năng của Relic đang trang bị |
| `/relic codex` `sets` `synergy` `archive` `quest` `top` | Codex, Bộ, Cộng hưởng, Astrax Archive, Thử Thách, Xếp hạng |
| `/relic equip\|unequip\|upgrade\|recycle <id>` | Thao tác nhanh |
| `/relicadmin give <người> <relic> [cấp]` | Cấp Di Vật |
| `/relicadmin remove <người> <relic>` | Xóa Di Vật |
| `/relicadmin material <người> <shard\|dust\|core> <số>` | Chỉnh nguyên liệu |
| `/relicadmin slot <người> <unlock\|lock>` | Mở/khóa slot thứ 4 |
| `/relicadmin discover <người> <relic>` | Cho khám phá Relic ẩn (dùng cho sự kiện) |
| `/relicadmin gem <người> <gem> <số>` | Cấp Gem |
| `/relicadmin rush <start [phút]\|stop>` | Bật/tắt Relic Rush |
| `/relicadmin reload` | Reload config |

Quyền: `astraxrelic.use` (mặc định), `astraxrelic.admin` (op).

## Placeholder
`shard`, `dust`, `core`, `slot_1..4`, `bonus_health|damage|armor|speed`, `level_<id>`, `set_<id>`, `skill_cooldown`, `rush_active`, `rush_left`, `equipped_count`, `owned_count`, `total_levels`.

## Cân bằng
`caps` trong config giới hạn tổng Máu/Sát thương/Giáp/Tốc độ. Sát thương Relic tính qua event, nên cộng được cả với vũ khí/skill gây sát thương Bukkit thông thường.

## Vật phẩm bay
Dùng thực thể `ItemDisplay` (không lưu vào world, tự xóa khi người chơi thoát/chết). Nếu server nặng, tăng `orbit.update-ticks` hoặc đặt `orbit.enabled: false`.

## Tích hợp AstraXDungeon
Plugin tự nhận diện Boss/quái do AstraXDungeon sinh ra (qua PDC) và chạy cùng nhau mà không cần sửa code Dungeon:
- Sát thương Relic áp **trước** khi Dungeon đọc sát thương, nên cộng đúng vào máu ảo của Boss. Kỹ năng Shift + F tính vào đóng góp Boss.
- Phần thưởng Relic chia qua file `rewards/*.yml` của Dungeon (kiểu `COMMAND`): nguyên liệu, tiến độ hạ Boss và Relic theo từng Boss. Dùng gói `AstraXDungeon-rewards-relic.zip`.
- Quái Dungeon rơi nguyên liệu với tỉ lệ nhân `integration.dungeon.mob-drop-multiplier` (mặc định 0.5) để chống cày wave.
- Lệnh dành cho phần thưởng: `relicadmin material <người> <shard|dust|core> <số>`, `relicadmin bosskill <người> [số]`, `relicadmin drop <người> <relic>` (đã có thì đổi thành Shard), `relicadmin discover <người> <relic>`.

## Tự cập nhật config
Khi thay jar bản mới, plugin so sánh `config-version` và **tự thêm các mục còn thiếu** (Relic mới, kỹ năng, Gem, tùy chọn mới...) vào `config.yml` của server:
- Giữ nguyên mọi giá trị và chú thích bạn đã chỉnh, không ghi đè gì đã có.
- Sao lưu `config.yml.bak-<thời gian>` trước khi sửa (giữ 5 bản gần nhất) và tự kiểm tra kết quả, nếu bất thường thì hủy.
- Chạy tay bất cứ lúc nào: `/relicadmin config`. Tắt tự động: `settings.auto-update-config: false`.
- Không đổi các giá trị đã có. Muốn lấy giá trị mặc định mới thì xóa mục đó rồi chạy `/relicadmin config`.

## Hiệu năng
- Mọi thao tác ghi SQLite chạy ở luồng nền riêng (không bao giờ chặn luồng chính), bật WAL, tự lưu gộp một giao dịch.
- Vật phẩm bay tự giảm tần suất cập nhật khi TPS tụt (dưới 18 thì chậm gấp đôi, dưới 15 thì gấp bốn).
- `/relicadmin perf`: xem TPS, số thực thể vật phẩm bay, thời gian mỗi lần cập nhật, hàng đợi database.
- Nếu vẫn thấy nặng: tăng `orbit.update-ticks` lên 4–5, hoặc đặt `orbit.enabled: false`.
