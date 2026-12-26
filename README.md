# EVLauncher 0.6.37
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
