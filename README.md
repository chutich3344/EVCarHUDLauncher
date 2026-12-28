# EV Glass 3.9 cho Android Box

Bản thử nghiệm được sửa từ dự án EVLauncherV38 (Glass UI, Kotlin) trong EVLauncher-v3.8-GlassUI-Android.zip. Giữ namespace com.lane.dualtest và dùng applicationId com.lane.dualtest.glass39 để cài song song. Cài đặt, quyền và dữ liệu lưu của bản 3.8 không được chuyển tự động.

## Thử trên Carlinkit khi xe đang đỗ

1. Giữ launcher mặc định của box. Mở EV Glass 3.9 như một ứng dụng từ màn hình toàn phần.
2. Chọn widget giao thông hoặc phần Cài đặt nguồn dữ liệu. Chọn Cấp phép Waze Mod. Nếu có hai bản Waze, chọn đúng bản hỗ trợ chia sẻ. Sau khi API báo LIVE, EV yêu cầu mở Waze và hẹn quay về sau 3 giây. Không đợi biển tốc độ hoặc GPS. Bấm Back nếu firmware chặn chuyển cửa sổ. Nếu quay lại bằng tay trước hạn, EV hủy hẹn giờ.
3. Home → Đổi App → chọn một app native đã cài. EV yêu cầu Android mở app ở bên cạnh. Nếu app đã được chọn trước đó, chạm biểu tượng hoặc Mở cạnh Widget. Chọn Mở toàn màn hình để kiểm tra riêng việc mở app. Khi chia thành công, phần EV chỉ giữ widget và điều khiển. Kéo vạch chia hệ thống về phía app kia để mở rộng EV.
4. Trong Phím nổi & Trợ năng, dùng Quyền Overlay để cho phép hiển thị trên ứng dụng khác nếu muốn có menu nổi. Không bắt buộc cho việc yêu cầu chia đôi. Chạm gờ mép để mở, kéo dọc để đổi vị trí. Menu tự thu sau 4,5 giây khi không tương tác.
5. Mở biểu tượng hai ô → Dual Native → chọn hai app khác nhau → Mở cặp. Thử một cặp đơn giản trước, sau đó thử VIETMAP LIVE và Spotify. Nếu box từ chối chia, dùng chia đôi của hệ thống và mở lại EV ở một bên. Với Android dưới 12L, dùng chia đôi của hệ thống trước.
6. Nếu gặp lỗi, quay về EV → Phím nổi & Trợ năng → Copy Log trước khi tắt ứng dụng. Các mục WAZE, WM và SPLIT ghi lại thời điểm yêu cầu và kết quả nhận được. Kiểm tra thông tin riêng tư trước khi chia sẻ.

## Phạm vi

- Android quyết định vị trí, tỷ lệ cửa sổ, cách xử lý ứng dụng đã chạy và việc cho phép khởi chạy từ nền. Cửa sổ cạnh EV và Dual Native đều dùng chia đôi hệ thống. Android báo multi-window chưa đủ để xác nhận chính xác ứng dụng đang hiển thị ở cửa sổ kia.
- Khung Home chứa WebView hoặc thẻ mở ứng dụng. Muốn giữ nội dung trong khung EV thì dùng web, widget hoặc triển khai API do ứng dụng đối tác hỗ trợ. Bản này không nhúng tuỳ ý app khác, không dùng quyền hệ thống hay Shizuku.
- Waze Mod cần hỗ trợ giao thức chia sẻ tương thích. Nếu EV không được đưa lên trước, log ghi nhận thiếu onResume. Nếu nguồn đang là GPS hoặc GOFA, nút cấp phép Waze sẽ chọn nguồn Waze.
- Menu nổi dùng dịch vụ của bản Glass. Firmware có thể ngắt dịch vụ nền. Quyền hiện nổi không cấp quyền điều khiển cửa sổ hệ thống.
- Thông tin kỹ thuật Android được đối chiếu tại [multi-window](https://developer.android.com/develop/adaptive-apps/guides/support-multi-window-mode) và [activity embedding](https://developer.android.com/develop/adaptive-apps/guides/activity-embedding).

## Mã nguồn và build

Dùng JDK 17, Android SDK 34, Android Gradle Plugin 8.5.2, Kotlin 1.9.24 và Gradle 8.7. Chạy lệnh sau trong PowerShell từ thư mục dự án sau khi đặt ANDROID_HOME hoặc mở bằng Android Studio.

```powershell
.\gradlew.bat :app:assembleDebug
```

Đầu ra ở app/build/outputs/apk/debug/app-debug.apk. Thư mục này không chứa khóa ký. Nếu tự build lại bằng khóa khác, dùng một applicationId thử khác để giữ dữ liệu bản đang cài.

Các phần sửa tập trung ở MainActivity.kt, TrafficDataHub.kt, HybridAnchorActivity.kt, OverlayDockService.kt, LauncherPrefs.kt, activity_main.xml, AndroidManifest.xml và cấu hình bản thử. Không đưa APK, ảnh người dùng hoặc dữ liệu test vào source.

## Kiểm thử

Chạy `./gradlew :app:testDebugUnitTest` hoặc `.\gradlew.bat :app:testDebugUnitTest`. Các bài trong FlowTest dùng Robolectric API 34, gói giả lập, Binder thử và đồng hồ ảo. Chúng kiểm tra lệnh mở cạnh app, mở riêng, điều kiện xác nhận nhiều cửa sổ, chuyển đúng hai yêu cầu mở app, phục hồi bố cục, phản hồi từ chối hoặc cho phép và bộ hẹn giờ. Chỉ bài thử trên thiết bị mới xác nhận ROM thực hiện các lệnh đó. Không có dịch vụ giả lập trong APK.
