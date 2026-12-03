# Trạng thái dự án

## Phiên bản 0.1.2

- Ứng dụng chạy ngoại tuyến trên Android 7.0 trở lên, hỗ trợ `arm64-v8a` và `x86_64`.
- Nhập trực tiếp phần văn bản từ `.lsd`, `.dsl` và `.dsl.dz`. SQLite lập chỉ mục theo giao dịch, phát hiện tệp trùng và cho phép gỡ từng bộ.
- Tra dạng chia với nhiều ứng viên từ gốc. Mục **Dạng chia** hiển thị bảng động từ và biến cách, kể cả khi từ đang tra chưa có bản dịch trong từ điển đã nhập.
- APK thử nghiệm dùng mã gói `io.github.ruvi.dictionary.preview` để cài song song. Bản phát hành dùng mã gói `io.github.ruvi.dictionary`.

## Kiểm chứng

- Năm bài kiểm thử Python và ba bài JVM đã qua. Các mẫu LSD công khai trong repo gồm Lingvo 12, X3 và X5.
- Trên máy ảo Android 9 đã tắt mạng, các bài tích hợp với bộ mẫu đã qua. Kiểm thử giao diện xác nhận `читаю → читать` với nghĩa `đọc` từ bộ mẫu Nga–Việt và bảng `играть` có dạng `играешь`.
- Quy trình Android kiểm tra nhập qua URI tài liệu, tra lại sau khi mở SQLite, nhập LSD X5 và dictzip, phân biệt chính tả `е/ё` và xử lý từ có nhiều từ gốc.
- APK thử nghiệm đã build và kiểm tra chữ ký. APK release chưa ký cũng build thành công.

## Phạm vi tương thích

- Đã kiểm tra một bộ X5 ngoài bộ mẫu trên Android. Các bộ ngoài repo được dùng riêng cho kiểm thử.
- Bộ đọc có nhánh X6 chưa được đối chiếu với tệp X6 thực tế. Ứng dụng hiện hỗ trợ văn bản và liên kết mục từ.
- Bản phát hành cập nhật tại chỗ cần một khóa ký được quản lý riêng. [Quy trình ký APK](README.md#kiểm-thử-và-phát-hành-trên-github).
