# MiBand 9 Active Maps Bridge (Giữ nguyên Mi Fitness)

Ứng dụng Android nhẹ đọc thông báo dẫn đường từ **Google Maps**, lọc thông minh chống spam rung (chỉ rung khi đổi ngã rẽ hoặc đến mốc 500m / 200m / 50m) rồi đẩy thông báo gọn đẹp sang **Mi Fitness** → **Xiaomi Smart Band 9 Active**.

## Tính năng chính
- **Giữ nguyên Mi Fitness**, không cần root, không cần lấy Auth Key.
- **Tự động đọc chỉ đường Google Maps** (hỗ trợ tiếng Việt & tiếng Anh, hỗ trợ cả `RemoteViews`).
- **Lọc chống spam rung:** Chỉ báo khi đổi ngã rẽ hoặc đi qua mốc `500m`, `200m`, `50m`.
- **Tùy biến cho Mi Band 9 Active:** Chọn hiển thị mũi tên (`← → ↑`) hoặc chữ (`[RE TRAI] [RE PHAI]`), tùy chọn bỏ dấu tiếng Việt nếu đồng hồ bị lỗi font.
- **Nút gửi thử (Test):** Kiểm tra ngay hiển thị trên Mi Band mà không cần ra đường.
- **Live Log:** Xem trực tiếp dữ liệu app đọc được từ Google Maps.

## Cách build ra file `.apk`

### Cách 1: Không cần cài Android Studio (Dùng GitHub Actions miễn phí)
1. Tạo một repository mới trên GitHub (public hoặc private đều được).
2. Upload toàn bộ thư mục `MiBandMapsBridge` này lên nhánh `main`.
3. Mở tab **Actions** trên GitHub → chọn workflow **Build Android APK** → chờ khoảng 2 phút build xong.
4. Tải file **MiBandMapsBridge-debug-apk** về điện thoại Android, giải nén và cài file `app-debug.apk`.

### Cách 2: Mở bằng Android Studio trên máy tính
1. Mở Android Studio → **Open** → chọn thư mục `MiBandMapsBridge`.
2. Đợi Gradle sync xong → vào menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. Copy file `app/build/outputs/apk/debug/app-debug.apk` sang điện thoại để cài.

## Cách cài đặt trên điện thoại sau khi cài APK
1. Mở app **MiBand Maps** vừa cài và cấp đủ 3 quyền:
   - **Truy cập thông báo (Notification Access)** → bật cho **MiBand Maps**.
   - **Gửi thông báo (Android 13+)**.
   - **Tắt tối ưu hóa pin** để Android không tắt ngầm app khi đi đường.
2. Mở ứng dụng **Mi Fitness**:
   - Vào **Thiết bị → Thông báo ứng dụng**.
   - **BẬT** thông báo cho **MiBand Maps**.
   - **TẮT** thông báo cho **Google Maps** gốc (để tránh bị rung trùng).
3. Trong điện thoại Android (nếu dùng Android 14/15/16):
   - Vào `Cài đặt → Ứng dụng → Maps → Thông báo` → **TẮT mục Live Updates (Cập nhật trực tiếp)** nếu có.
4. Quay lại app **MiBand Maps**, bấm **Gửi thông báo thử lên Mi Band 9 Active** để kiểm tra rung và hiển thị font chữ trên đồng hồ!
