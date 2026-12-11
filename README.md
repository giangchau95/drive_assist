# Drive Assist — Stats-only

Bản **Drive Assist rút gọn** cho Geely EX2 (đầu xe IHU629G, Android 9), chỉ giữ hai màn hình thống kê và có **cập nhật OTA ngay trong app** qua repo này.

| | |
|---|---|
| Package | `com.geely.drivemem` (+ `com.geely.modehelper` bản lite để cài đặt im lặng) |
| Giao diện | Tiếng Anh |
| Đơn vị tiền | **VND** (`45,000 ₫`) |
| Cập nhật | OTA qua GitHub — bấm **Check for updates → Update now** |

---

## 1. Tổng quan

### Tính năng
1. **Daily Statistics** — thống kê theo ngày/tuần/tháng: quãng đường, pin & sạc, thời gian, danh sách chuyến đi/phiên sạc. (Đã bỏ thẻ Consumption & Efficiency, Elevation và biểu đồ quãng đường theo ngày vì không có dữ liệu / dư thừa.)
2. **Charging history & energy balance** — lịch sử các phiên sạc (AC/DC, kWh, SoC, công suất), biểu đồ SoC theo thời gian, biểu đồ **Energy Balance** (Spent / Regen), đường cong công suất sạc, chi phí từng phiên (VND): phiên **AC tự động tính** = kWh × giá AC (mặc định 5.500 đ/kWh, đổi trong màn Trends); phiên **DC** nhập tay theo giá/kWh hoặc tổng tiền (có nút dùng lại giá lần trước).

3. **Trends (so sánh tiêu thụ)** — biểu đồ cột so sánh **quãng đường** và **tiền sạc (VND)** theo Ngày (14 ngày) / Tuần (8 tuần) / Tháng (6 tháng), kèm % thay đổi so với kỳ trước. Cột cuối là kỳ hiện tại (chưa kết thúc). Điện năng ước tính theo SoC nên chỉ mang tính tham khảo.
4. **Nhắc sạc đầy 100% (pin LFP)** — khi mở app (và xe đang đỗ), nếu đã quá 30 ngày (đổi được sang 15 ngày trong màn Trends) chưa sạc đầy 100% thì hiện nhắc nhở; có nút "Remind me tomorrow". Ngày sạc 100% gần nhất được tự phát hiện từ lịch sử sạc; nếu chưa có, đếm từ lần chạy đầu tiên và có thể nhập ngày thủ công ("I charged to 100% on…"). App không cảnh báo SoC thấp vì xe đã có sẵn.

5. **Thẻ đang sạc** — khi xe đang sạc, đầu mỗi màn hình hiện SoC, kWh đã nạp và thời gian ước tính đến 80% / 100% (ước tính theo tốc độ sạc gần nhất, mang tính tham khảo).

6. **Tổng kết tháng** — đầu mỗi tháng, khi mở app và xe đang đỗ, hiện một thẻ tóm tắt tháng trước: quãng đường, tiền sạc (đ/km), số phiên sạc và số lần sạc 100%, kèm so sánh với tháng trước đó. Xem lại bất cứ lúc nào ở Trends → "Last month summary".

### Đã gỡ bỏ
Điều khiển Clima, Gate, Turbo, Music/Spotify, panel Home Assistant, MQTT, ABRP, dashcam, overlay & icon thanh trạng thái, màn Cài đặt, xuất dữ liệu ra USB, nền skyline/Noturno.

> Lưu ý: không hỗ trợ OBD2, nên điện năng được ước tính theo SoC (không đo trực tiếp từ BMS) và các biểu đồ cần OBD2 (tiêu thụ theo tốc độ, quãng đường theo giờ & tốc độ) đã được lược bỏ khỏi giao diện.


### Bố cục màn hình (sơ đồ minh họa)
```
┌────┬───────────────────────────────────────────────┐
│ ▮  │                                               │
│ 📊 │   Daily Statistics  /  Charging history       │
│ ⚡ │   (nội dung đổi theo nút bên trái)            │
│    │                                               │
│ ⬇  │                                               │
└────┴───────────────────────────────────────────────┘
 thanh bên:  📊 Daily Statistics   ⚡ Charging history   ⬇ Update (OTA)
```

### Kiến trúc
```mermaid
flowchart LR
    subgraph Car["Đầu xe"]
      V[(VHAL / CarService)] --> A
      subgraph DA["Drive Assist (com.geely.drivemem)"]
        A[CarActor + TripSession<br/>ChargeSession + EnergyIntegrator] --> DB[(SQLite)]
        GPS[TelemetryService<br/>GPS + giữ tiến trình] --> A
        DB --> UI1[Daily Statistics<br/>& Altimetry]
        DB --> UI2[Charging history<br/>& Energy balance]
        OTA[Nút Update / OtaUpdater]
      end
      MH["ModeHelper-lite (com.geely.modehelper)<br/>quyền hệ thống, chỉ cài APK"]
    end
    OTA -- "INSTALL_APK (url)" --> MH
```

---

## 2. Cài đặt (làm 1 lần)

Yêu cầu: xe đang bật ADB/USB hoặc có cách chạy file APK trên đầu xe.

1. Lấy file `install/drive_assist_installer.apk`.
2. Cài và chạy nó:
   ```bash
   adb connect <ip-xe>:5555          # nếu dùng ADB qua mạng
   adb install install/drive_assist_installer.apk
   adb shell monkey -p com.geely.installer 1   # hoặc mở "Drive Assist Setup" trên xe
   ```
3. Installer (ký bằng platform key) tự động: cài **ModeHelper-lite** → cài **Drive Assist** → mở app → **tự gỡ chính nó**.
4. Có thể cài đè lên bản Drive Assist cũ (cùng package & chữ ký) — dữ liệu lịch sử được giữ lại.

> ModeHelper-lite thay thế ModeHelper bản đầy đủ nếu có (mất: nhớ drive-mode/regen, dashcam, quản lý ADB/Wi-Fi).

---

## 3. Cập nhật trên xe (OTA)

1. Xe ở số **P** và **không đang sạc**.
2. Mở Drive Assist → bấm nút **⬇** cuối thanh bên trái.
3. **Check for updates** → nếu có bản mới: xem changelog → **Update now**.
4. App tải & cài im lặng rồi tự khởi động lại.

App cũng tự kiểm tra tối đa 6 giờ/lần khi xe ở P và hiện hộp thoại nếu có bản mới.

Cơ chế: app đọc [`update/version.json`](update/version.json) → so `versionCode` → gửi URL APK cho ModeHelper-lite → ModeHelper tải về, kiểm tra **HTTPS + đúng package + đúng chữ ký bản đang cài** → cài bằng `PackageInstaller`.

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant A as Drive Assist
    participant G as GitHub (raw)
    participant M as ModeHelper-lite
    U->>A: Check for updates
    A->>G: GET update/version.json
    G-->>A: versionCode, changelog, apkUrl
    U->>A: Update now (P, không sạc)
    A->>M: INSTALL_APK(url)
    M->>G: GET drive_assist.apk
    M->>M: kiểm tra HTTPS / package / chữ ký
    M-->>A: cài đè → app khởi động lại
```

---

## 4. Phát hành bản cập nhật (cho người phát triển)

Yêu cầu: `java`, `python3`, `git`, `curl`. `apktool` và `uber-apk-signer` được tải tự động lần đầu.

```bash
git clone https://github.com/giangchau95/drive_assist.git && cd drive_assist

# (sửa mã trong src/ nếu cần) rồi:
tools/release.sh "Mô tả thay đổi của bản này"

git add -A
git commit -m "release: <mô tả ngắn>"
git push
```

`tools/release.sh` sẽ:
1. Đặt `versionCode` = số phút kể từ epoch (luôn tăng) và `versionName` = `1.0.0-stats-<versionCode>`.
2. Build `src/` bằng apktool, ký bằng `keystore/debug.ks` (alias `d`, mật khẩu `android`).
3. Ghi `update/drive_assist.apk` và `update/version.json` (kèm changelog).

Ngay sau khi `git push`, bấm **Check for updates** trên xe là thấy bản mới (raw.githubusercontent có thể trễ vài phút do cache).

### Quy tắc quan trọng
- **Luôn ký bằng đúng `keystore/debug.ks`.** Đổi khóa ⇒ không cài đè được, phải gỡ cài lại và mất dữ liệu.
- Repo phải **Public**, nhánh `main` (đường dẫn nằm trong app: `OtaUpdater.REPO_RAW`).
- `versionCode` của bản mới phải **lớn hơn** bản đang cài (script lo việc này).
- Không phát hành khi chưa kiểm tra: một APK lỗi sẽ được đẩy tới xe qua OTA.

---

## 5. Gỡ cài đặt hoàn toàn

Có **2 package** (installer đã tự gỡ sau khi cài xong):

| Package | Vai trò |
|---|---|
| `com.geely.drivemem` | Drive Assist |
| `com.geely.modehelper` | ModeHelper-lite |

> ⚠️ Nếu chỉ gỡ Drive Assist bằng Cài đặt → Ứng dụng thì ModeHelper-lite **vẫn còn** (hai app độc lập). Hãy dùng một trong các cách dưới để gỡ cả hai.

### Cách 1 — Ngay trong app (khuyên dùng)
Xe ở số **P** → nút **⬇** → **Uninstall all** → xác nhận. ModeHelper sẽ gỡ lần lượt Drive Assist, installer (nếu còn) rồi chính nó.

> Cần ModeHelper-lite bản mới (có `UNINSTALL_ALL`). Nếu app báo *"ModeHelper is outdated"*, chạy lại `install/drive_assist_installer.apk` một lần.

### Cách 2 — ADB
```bash
tools/uninstall.sh [<ip-xe>:5555]
# tương đương:
adb uninstall com.geely.drivemem && adb uninstall com.geely.modehelper
```

### Còn lại gì sau khi gỡ?
Gỡ `com.geely.drivemem` xóa **toàn bộ dữ liệu của app** (database thống kê, cài đặt, báo thức watchdog). App không sửa `/system` hay cài đặt hệ thống nào. App không còn chức năng xuất ra USB nên không để lại file nào bên ngoài.

---

## 6. Xử lý sự cố

| Hiện tượng | Cách xử lý |
|---|---|
| "Blocked: vehicle is not in Park / charging" | Về số P, đợi sạc xong rồi thử lại |
| "ModeHelper is not installed" | Chạy lại `install/drive_assist_installer.apk` |
| "Could not check: HTTP 404" | Repo chưa public / chưa có `update/version.json` trên nhánh `main` |
| Báo "Still not updated" sau 90 giây | Cài thất bại — thử lại; xem `adb logcat -s ModeHelper` |
| Cài đè báo lỗi chữ ký | APK không ký bằng `keystore/debug.ks` |
| "ModeHelper is outdated" khi Uninstall all | Chạy lại installer một lần để cập nhật ModeHelper-lite |

---

## 7. Cấu trúc repo

```
update/       version.json + drive_assist.apk   (app đọc từ đây)
install/      drive_assist_installer.apk + modehelper_lite.apk
src/          project apktool của app (smali + res)
java-src/     mã Java của các lớp đã viết lại (tham khảo)
tools/        release.sh, uninstall.sh
keystore/     debug.ks (khóa ký)
```

Giấy phép: dựa trên Drive Assist gốc, theo **GNU GPL v3** (xem [LICENSE](LICENSE)). Bản phân phối đã chỉnh sửa phải giữ mã nguồn mở theo GPLv3 — `src/` và `java-src/` trong repo này là phần mã nguồn tương ứng.

---

## Kho ứng dụng

Tab **Apps** (biểu tượng ô vuông ở thanh bên) hiển thị danh sách ứng dụng dạng thẻ (icon, phiên bản, dung lượng, trạng thái Installed / Update / Not installed) và cho phép **cài, cập nhật, mở, gỡ** ứng dụng trực tuyến, không cần tải APK rồi cài tay.

**Cách hoạt động**
- Danh sách ứng dụng nằm ở `apps/catalog.json` trên repo (nhánh `main`), icon ở `apps/icons/`. File APK nằm ở mục **Releases** (tag `apps`) vì GitHub không nhận file > 100 MB trong git.
- Bấm Install/Update/Uninstall → Drive Assist chỉ gửi *tên package* cho ModeHelper. ModeHelper tự đọc catalog, tải APK qua https (chỉ từ github.com), kiểm tra dung lượng, SHA-256, tên package, số phiên bản và **chứng chỉ ký đã ghim** rồi mới cài im lặng. Chỉ app có trong catalog mới cài/gỡ được; app khác trên xe không thể ép ModeHelper cài file lạ.
- Chỉ thao tác khi xe đang đỗ (P) và không sạc. Cần khoảng 2 lần dung lượng file APK còn trống.
- Hỗ trợ cả `.apk` đơn lẫn **`.xapk`** (gói gồm APK gốc + các bản phụ theo CPU, mật độ màn hình, ngôn ngữ). Với XAPK, ModeHelper tự chọn phần phù hợp với xe (CPU, độ phân giải) và cài tất cả trong một lần. App như VietMap Live **bắt buộc** dùng XAPK vì APK gốc không chứa thư viện native, cài riêng sẽ không khởi động được. XAPK có file OBB chưa được hỗ trợ.

**Thêm / cập nhật một app (làm trên máy tính)**
1. Tải bản **XAPK** mới từ apkpure về máy tính (nếu app chỉ có APK đơn thì dùng APK).
2. Vào GitHub → Releases → mở release có tag `apps` → kéo file APK vào mục assets (tên không dấu cách, ví dụ `vietmap-live-3.4.5.xapk`).
3. Chạy: `python3 tools/add_app.py vietmap-live-3.4.5.xapk --url https://github.com/giangchau95/drive_assist/releases/download/apps/vietmap-live-3.4.5.xapk --name "VietMap Live" --icon icon.png` — script tự đọc package, versionCode, SHA-256 và chứng chỉ, ghi vào `apps/catalog.json` (icon chỉ cần lần đầu).
4. Commit và push `apps/catalog.json` (và `apps/icons/`). Trên xe, mở tab Apps → nút làm mới → Update.

Script từ chối APK có chứng chỉ khác với bản đã có trong catalog (chống file giả). ModeHelper tự cập nhật qua OTA: `update/version.json` có `helperVersionCode` và `helperUrl`; khi mở Drive Assist (xe đang đỗ) mà ModeHelper trên xe cũ hơn thì app hiện hộp thoại **Update ModeHelper / Later** — chỉ cập nhật khi bạn bấm Update (Later hoãn 1 ngày). Khi sửa ModeHelper chỉ cần đẩy `install/modehelper_lite.apk` mới và tăng `helperVersionCode`.

## Giao diện (theme EX2)

- Theme mặc định **EX2**: font Onest, màu nhấn xanh, card bo tròn, nền tối thuần đen (không ánh xanh). Các theme cũ (Default, Noturno, Neon) vẫn chọn được trong Settings.
- Nút ở cuối thanh dock (phía trên nút cập nhật) đổi giao diện theo vòng: **Tự động** (theo hệ thống) → **Sáng** → **Tối**. Chỉ các theme có bảng màu sáng (EX2, Default) đổi được sáng/tối.

## Bản Kotlin + Jetpack Compose (nhánh `next`, đang viết lại)

Project Gradle nằm ở gốc repo, cạnh project smali trong `src/`. Bản smali vẫn là bản xe đang dùng cho tới khi chuyển hẳn.

- Yêu cầu: JDK 17+, Android SDK có `platforms;android-37.1` và `build-tools;36.0.0` (ghi `sdk.dir` vào `local.properties`).
- Build: `./gradlew assembleRelease -Pvc=<versionCode>` → `app/build/outputs/apk/release/app-release.apk`, ký bằng `keystore/debug.ks`, package `com.geely.drivemem`, versionName `1.8.0-<vc>`.
- Test: `./gradlew testDebugUnitTest`. Ảnh giao diện: `./gradlew :feature:update:recordRoborazziDebug`.
- Cấu trúc (MVVM, theo skill `android-development`): `app` (shell, rail trái) → `feature:update` (Screen + ViewModel + UiState) → `core:data` (repository) → `core:network`, `core:prefs`, `core:vehicle`, `core:model`, `core:designsystem`. Convention plugin trong `build-logic/`.
- Engine thống kê (`core:engine`, port 1:1 từ bản 1.7.5): `CarActor` đọc VHAL mỗi 30 s trên một luồng riêng, các phiên sạc / chuyến đi / đỗ xe, ghi `car.db` (`core:database`, schema v25 giữ nguyên), `TelemetryService` + `BootReceiver` (watchdog 10 phút). Lớp `android.car` lấy từ máy xe lúc chạy; `core:car-stubs` chỉ để biên dịch.
- Bản thử cài song song với app thật: `./gradlew :app:assembleDebug -Ppreview` (package `com.geely.drivemem.preview`, dữ liệu riêng).
