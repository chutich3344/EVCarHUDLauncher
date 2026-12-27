# EVLauncher 0.6.20
Launcher nhiều khung cho Android box trên xe. Mỗi khung trống hoặc chứa YouTube (web). App thường, không cần root, Android 9 trở lên.

- Android Studio: mở thư mục này (phần Gradle chưa được chạy thử).
- Dòng lệnh: `ANDROID_JAR=... KEYSTORE=... KSPASS=... ./build.sh`. APK phát hành đã được build bằng cách này.
- Tệp chính: `MainActivity` (cột điều khiển, các bảng), `PaneMap` (sơ đồ các ô), `PaneLayout` (xếp khung, kéo chia), `PaneView` (khung và YouTube), `LayoutMath` (tính bố cục).
- App khác chạy trong ô: `PaneHostService` (chạy bằng quyền ADB qua Shizuku, mỗi ô một màn hình ảo), `PaneHost` (nối Shizuku), `HostedView` (hình và chạm). Cách gọi API ẩn học theo scrcpy (Apache 2.0). Thư viện Shizuku API 13.1.5 (MIT) ở `app/libs`, đã đổi lambda thành lớp thường bằng `tools/Delambda.java` vì dalvik-exchange không tự đổi (để nguyên thì app văng ngay khi mở).
- Bong bóng: `Bubbles` (chung), `BubbleLayer` (trong EVLauncher), `BubbleService` (nổi trên app khác), `SlotMath` (lưới ô), `Drive` (GPS, Open-Meteo), `WazeLink` (Waze Mod). Nút vô lăng cho ô YouTube: `MediaKeys` và `res/raw/keys.js`. Open-Meteo miễn phí cho dùng phi thương mại.
- Nguồn dữ liệu (mỗi loại một nguồn, chọn trong Bong bóng): `WazeLink` hoặc `GofaLink`; `LaneLink` hoặc `XadasLink`. Phần xADAS viết theo giao thức đọc được, chưa thử với xADAS thật.
- `Say`: hiểu câu nói hoặc gõ (bài hát, nơi, dẫn đường). `MapsView.go` vẽ đường, `WazeWake.guide` giao cho Waze dẫn rồi tự quay về.
- `WheelPage` (hình vô lăng, gán nút), `SearchBoard` với `Telex` và `Hints` (bàn phím và gợi ý; gợi ý trên mạng gửi chữ đang gõ tới YouTube).
- `gf/`: app phụ EVLauncher GF, đọc thông báo và chữ trên màn của riêng GOFA, không có quyền mạng. Build bằng `build-gf.sh`, phải ký cùng khoá với app chính. Tách riêng vì hai quyền này dễ bị Google Play Protect chặn cài.
- Muốn làm màn hình chính: thêm category HOME và DEFAULT vào manifest. Nên có danh sách ứng dụng trước, nếu không sẽ khó mở app khác.
- `robo/`: kiểm thử Robolectric (`src`) và kiểm thử nối LANE (`lane`, cần mã LANE đã biên dịch). Thư viện và script chạy chưa kèm trong repo.
- Khoá ký và mật khẩu không nằm trong repo. Mọi bản cập nhật phải ký cùng một khoá.

## EVLauncher Auto (bản thử, thư mục `auto/`)

App riêng chạy trên **điện thoại**, vẽ hai ô lên màn xe qua Android Auto: Google Maps thật và YouTube thật. Không đụng tới bản trên box (`app/`).

- Màn xe là một màn hình ảo, mỗi ô là một màn hình ảo nữa do Shizuku mở (quyền ADB). Gốc: `PaneHost*.java` của `app/`.
- Android Auto chỉ báo điểm chạm, quãng kéo, vuốt và hệ số chụm. `Fingers.java` dựng lại ngón tay từ đó; kéo luôn bắt đầu từ giữa ô.
- GitHub Actions build APK chưa ký vào Release `auto-thu`; khoá ký không có trong repo.

Hai kiểu cài: `play` (Car App Library, phải cài từ Google Play, dùng được khi xe chạy) và `tay` (activity `CAR_LAUNCHER`, cài bằng file, cần Android 15 và "Nguồn không xác định" trong Android Auto, chỉ dùng lúc đỗ xe, nhận chạm thật).
