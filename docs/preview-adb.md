# Điều khiển xe giả của bản Preview qua adb

Chỉ có ở bản **Preview** (`com.geely.drivemem.preview`, build `:app:assemblePreview`). Bản release không có bộ nhận lệnh này.

Bản Preview giả lập VHAL của xe. Ngoài bảng DEMO trong app, bạn có thể đổi giá trị xe từ máy tính bằng `adb shell am broadcast`. App coi các giá trị này như dữ liệu xe thật: engine ghi chuyến đi, phiên sạc và thống kê như trên xe.

**Mở app Preview trước** (bộ nhận chỉ chạy khi app đang chạy). Mỗi lệnh sẽ hiện một Toast và trả lại trạng thái xe ở dòng `data=` trong kết quả của adb.

## Lệnh mẫu

Gõ nguyên lệnh như dưới đây, chạy được cả trong PowerShell, cmd và Git Bash. `-p com.geely.drivemem.preview` gửi thẳng tới app Preview.

```sh
# Vào số D và chạy 60 km/h (số phải ra khỏi P thì mới chạy được)
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es gear D --ef speed 60

# Giảm tốc rồi về P (về P thì tốc độ tự về 0)
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef speed 20
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es gear P

# Lùi
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es gear R --ef speed 8

# Pin 15% (thẻ pin chuyển đỏ), quãng đường 60 km
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef soc 15 --ef range 60

# Cắm sạc AC 7 kW / DC 60 kW / công suất tuỳ ý / rút sạc
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es charge ac
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es charge dc
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef chargeKw 120
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es charge off

# Điều hoà, nhiệt độ ngoài trời, ODO
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es ac off --ef outside 36.5 --ef odo 20000

# Điện áp ắc quy 12V: 11.6 V (đỏ), 0 = ẩn ô, auto = giá trị giả lập
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef volts 11.6
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es volts auto

# Lốp (TPMS): cả 4 bánh 2.5 bar; số < 10 là bar, còn lại là kPa
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef tire 2.5
# Lốp trước trái non 1.8 bar (thẻ báo đỏ), sau phải 230 kPa
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef tireFL 1.8 --ef tireRR 230
# Nhiệt độ lốp 45 °C (cả 4 bánh)
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ef tireTemp 45
# Xe không có TPMS (thẻ chỉ còn nhắc bảo dưỡng) / bật lại
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es tires off
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --es tires on

# Đặt một property bất kỳ theo id (HAL Inspector sẽ thấy)
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ei prop 356517121 --es value 5

# Xem toàn bộ giá trị đang giả lập
adb shell am broadcast -a com.geely.drivemem.DEMO_CAR -p com.geely.drivemem.preview --ez dump true
```

## Các tham số

| Extra | Giá trị | Ghi chú |
|---|---|---|
| `gear` | `P` `R` `N` `D` | P/N đưa tốc độ về 0; ra khỏi P khi đang cắm sạc thì tự rút sạc |
| `speed` | km/h | cần số D hoặc R |
| `soc` | 0–100 | đồng thời đặt quãng đường = soc × 4 km |
| `range` | km | |
| `odo` | km | |
| `charge` | `off` `ac` `dc` | cắm sạc sẽ chuyển về P |
| `chargeKw` | kW | ≤ 11 kW là AC, lớn hơn là DC; 0 = rút sạc |
| `ac` | `on` `off` | điều hoà |
| `outside` | °C | nhiệt độ ngoài trời |
| `volts` | V, `0`, `auto` | ắc quy 12V |
| `tire` | bar hoặc kPa | cả 4 lốp; < 10 hiểu là bar |
| `tireFL` `tireFR` `tireRL` `tireRR` | bar hoặc kPa | một lốp; 0 = bánh đó không có số |
| `tireTemp` | °C | nhiệt độ cả 4 lốp |
| `tires` | `off` `on` | `off` = xe không có TPMS, `on` = về 2.5 bar |
| `prop` + `value` | id, số hoặc `true`/`false` | property bất kỳ |
| `dump` | bất kỳ | in mọi giá trị |

Kiểu extra nào cũng được (`--es`, `--ei`, `--ef`, `--ez`). Nhiều extra trong một lệnh được áp theo thứ tự: sạc, số, tốc độ, rồi phần còn lại.

Xe giả vẫn tự chạy mỗi giây: đang chạy thì ODO tăng và pin giảm, đang sạc thì pin tăng nhanh gấp 20 lần.

Log: `adb logcat -s DA-DemoAdb`
