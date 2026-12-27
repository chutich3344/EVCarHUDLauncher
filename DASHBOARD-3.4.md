# EVLauncher Dashboard 3.4 cho Android Box

Gói cài thử `com.evcar.launcher.dashboard34` dùng Android 9 trở lên và Android System WebView. Có thể cài cạnh LANE Dual Test 3.1 và EVLauncher V40. Bản debug ký bằng khóa của máy build. Nếu lần sau Android báo chữ ký khác, gỡ riêng EVLauncher 3.4 rồi cài lại sẽ mất thiết lập của bản này.

## Kiểm tra khi xe đang đỗ

1. Mở EVLauncher 3.4 từ danh sách ứng dụng. Giữ launcher gốc trong lúc thử. Nếu muốn đổi sau, vào Cài đặt → Chọn launcher.
2. Cài đặt → Vị trí GPS. Khi chấp nhận, ứng dụng dùng GPS để đo tốc độ. Tọa độ làm tròn khoảng 5 km được gửi đến Open-Meteo để lấy thời tiết và chất lượng không khí. Google Maps Web hỏi riêng trước khi nhận vị trí.
3. Mở Waze Mod có API trên cùng box. Trong EVLauncher chọn Cài đặt → Kết nối Waze Mod và xác nhận chia sẻ bên Waze. Vào Widget & Nguồn WZ/GF để chọn cách hiện. GOFA cần ứng dụng GF tương thích. Tự động ưu tiên API Waze Mod nếu có cài đặt, rồi tới trợ giúp GF. Thiếu dữ liệu thì hiện GPS và bỏ trống số chưa có. Chỉ dùng biển báo trên đường làm căn cứ lái xe.
4. Để hiện bóng khi mở ứng dụng khác, chọn Quyền hiện nổi. Bóng mặc định 50%. Mục Phím nổi có nút Tự ẩn khi trùng, dùng để tránh hiện hai lần trên Waze. Mở ứng dụng từ EVLauncher để gọi bóng.
5. Nút thứ hai ở thanh trái → Dual Web. Kéo vạch giữa hoặc đảo hai bên. Maps và YouTube phụ thuộc mạng, WebView và khả năng phục vụ của từng trang. Google Earth có thể cần WebGL. Nội dung video chỉ dùng khi xe đỗ.
6. Dual Native → Đổi App ở mỗi bên → Mở cặp. Android quyết định có cho chia hay không, vị trí và tỷ lệ. Nếu box chỉ mở một app, dùng chức năng chia đôi sẵn trên box. Trên Home, ứng dụng native được mở bằng nút toàn màn hình.
7. Nhạc → USB / Bộ nhớ để chọn một hoặc nhiều tệp âm thanh. Ứng dụng tạm dừng âm thanh cục bộ khi đóng màn hình. Với nguồn bên ngoài, EVLauncher gửi phím media hệ thống. Phím vô lăng chỉ hoạt động khi firmware chuyển sự kiện tới ứng dụng. Trong Cài đặt → Phím vô lăng, thử một hoặc hai lần nhấn và xem dòng ghi nhận.
8. Cài đặt → EVLauncher V40 · Nâng cao mở màn hình tương thích cũ cho các tùy chọn LANE, widget Android và bóng nổi.

## Build

Chạy `gradle :app:assembleDebug` với JDK 17, Gradle 8.7 và SDK Android 34. Tệp kết quả nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Kịch bản `tools/SmokeDashboard.py` dùng Chrome và Playwright với dữ liệu kiểm thử tách khỏi APK.
