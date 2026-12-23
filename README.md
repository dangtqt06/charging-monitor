# Charge Monitor

App Android xem thông số khi cắm sạc, làm cho Oppo Find X9 Pro (ColorOS), chạy được trên Android 8 trở lên.

Màn hình gồm:

- **Công suất hiện tại:** số W, kèm điện áp (V) và dòng điện (A), trên đồng hồ 0 đến 100 W. Chấm cam là công suất đỉnh.
- **Thời gian sạc, thời gian còn lại đến 100%, công suất đỉnh, nhiệt độ pin.**
- **Biểu đồ công suất cả phiên sạc:** đổi giữa W, A, V. Trục có số, trục ngang ghi giờ mỗi 5 phút, chạm vào đường để xem giá trị và thời điểm, vuốt ngang khi phiên dài.
- **Biểu đồ nhiệt độ pin cả phiên:** có vạch đỏ ở 42 °C.
- **Độ chai pin:** dung lượng đầy ước tính so với dung lượng thiết kế, số chu kỳ sạc, số lần đo.

## Cài lên điện thoại

1. Trên điện thoại, mở link tải bản mới nhất: https://github.com/dangtqt06/charging-monitor/releases/latest/download/ChargeMonitor.apk
2. Mở file vừa tải. ColorOS sẽ hỏi có cho phép cài app từ nguồn này không: chọn cho phép.
3. Mở app, cho phép thông báo nếu muốn app ghi liên tục cả khi tắt màn hình.
4. Trên ColorOS nên làm thêm: **Cài đặt > Ứng dụng > Charge Monitor > Mức sử dụng pin**, bật **Cho phép hoạt động nền** (và **Tự khởi chạy** nếu có). Không bật thì ColorOS có thể tắt app giữa chừng.

Bản cập nhật sau cài đè lên bản cũ được, vì mọi bản đều ký cùng một khoá.

## Khoá ký app

Khoá ký không nằm trong kho. Nó được cất trong **Settings > Secrets and variables > Actions** của kho, tên `KEYSTORE_BASE64` (file keystore mã hoá base64). Giữ một bản sao khoá này ở chỗ an toàn: mất khoá thì bản build sau không cài đè được lên bản cũ, phải gỡ app rồi cài lại.

## App chạy khi nào

- **Đang sạc:** app ghi thông số mỗi 2 giây (khi tắt màn hình) hoặc mỗi giây (khi đang mở app).
- **Rút sạc:** app dừng hẳn. Lúc không sạc, chỉ có một lời hẹn nằm chờ trong Android, không có gì chạy nền.
- Android 14 trở lên hạn chế app tự bật khi cắm sạc. App nhờ Android báo khi máy bắt đầu sạc, nhưng Android có thể báo chậm vài phút hoặc ColorOS có thể chặn. Muốn chắc chắn ghi từ đầu, mở app một lần sau khi cắm sạc, rồi tắt màn hình bình thường.

## Đọc số liệu cho đúng

- Mọi con số do chip quản lý pin của máy báo lên, app không tự đo.
- **Công suất là phần thực sự nạp vào pin** (dòng vào pin nhân điện áp pin). Màn hình trên củ sạc (ví dụ Ugreen) đo ở đầu ra củ sạc, nên luôn cao hơn: phần chênh gồm hao hụt trên dây, hao hụt ở mạch sạc trong máy và điện máy đang dùng (màn hình sáng, app chạy). Chênh 15 đến 25% là bình thường, ví dụ củ báo 47 W thì vào pin khoảng 36 đến 40 W.
- Nếu máy cho đọc số ở cổng sạc, app hiện thêm dòng "Từ cổng sạc" dưới đồng hồ để so trực tiếp với củ sạc. Nhiều máy chặn số này với app thường.
- **Nhiệt độ là nhiệt độ pin**, không phải nhiệt độ CPU. Android không cho app thường đọc nhiệt độ CPU.
- **Độ chai pin là số ước tính.** App cộng dồn dòng điện nạp vào trong một lần sạc liền từ 15% pin trở lên, rồi suy ra dung lượng đầy. Càng nhiều lần đo, số càng ổn định. Nếu máy không báo dung lượng thiết kế, nhập con số này trong Cài đặt (nút bánh răng).
- **Số chu kỳ sạc** chỉ có trên Android 14 trở lên, và chỉ khi máy chịu báo.
- **Thời gian còn lại** là ước tính của Android. Nếu máy không ước tính, ô này hiện dấu gạch.

## Build lại (không cần Android Studio)

Mỗi lần đẩy mã lên nhánh `main`, GitHub Actions tự build và đăng file APK mới trong mục Releases. Cũng có thể chạy tay ở tab **Actions > Build APK > Run workflow**.

Build trên máy Mac thì cần JDK 17 và Android SDK (cài Android command-line tools, đặt `ANDROID_HOME`), rồi chạy:

```
./gradlew assembleRelease
```

File APK nằm ở `app/build/outputs/apk/release/app-release.apk`.

## Mã nguồn

- `data/BatteryReader.kt`: đọc pin qua `BatteryManager` và `ACTION_BATTERY_CHANGED`, xử lý đơn vị dòng điện khác nhau giữa các máy.
- `data/SessionStore.kt`: giữ phiên sạc, lưu vào bộ nhớ máy để không mất khi Android tắt app, tính độ chai.
- `service/`: dịch vụ có thông báo và tác vụ hệ thống chỉ chạy khi sạc.
- `ui/`: giao diện Jetpack Compose (đồng hồ, biểu đồ, thẻ).

Phông chữ Inter dùng theo giấy phép SIL Open Font License (xem `FONT-LICENSE-Inter.txt`).
