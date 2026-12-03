# Trạng thái dự án

## Phiên bản 0.1.3

- Ứng dụng chạy ngoại tuyến trên Android 7.0 trở lên, hỗ trợ `arm64-v8a` và `x86_64`.
- Nhập trực tiếp phần văn bản từ `.lsd`, `.dsl` và `.dsl.dz`. SQLite lập chỉ mục theo giao dịch, phát hiện tệp trùng và cho phép gỡ từng bộ.
- Tra dạng chia với nhiều ứng viên từ gốc. Mục **Dạng chia** hiển thị bảng động từ và biến cách, kể cả khi từ đang tra chưa có bản dịch trong từ điển đã nhập.
- APK thử nghiệm dùng mã gói `io.github.ruvi.dictionary.preview` để cài song song. Bản phát hành dùng mã gói `io.github.ruvi.dictionary`.
- Bộ đọc LSD tra trước tối đa 8 bit khi giải mã Huffman và tiếp tục đọc từng bit ở mã dài hoặc gần cuối một khối. Bộ đọc DSL dùng lại các biểu thức nhận dạng thẻ căn lề.

## Kiểm chứng

- Sáu bài kiểm thử Python và ba bài JVM đã qua. Các mẫu LSD công khai trong repo gồm Lingvo 12, X3 và X5. Bài kiểm thử Huffman bao phủ mã ngắn, mã dài và trường hợp thiếu bit cuối khối.
- Với một bộ X5 lớn do người dùng cung cấp, trung vị của ba lần giải mã trên máy build giảm từ 6,9 xuống 3,3 giây. Tệp DSL sinh ra giống từng byte ở cả ba phép so sánh. Đây là thời gian giải mã trên máy build, còn thời gian nhập trên Android gồm cả lập chỉ mục SQLite.
- Trên máy ảo Android 9 đã tắt mạng, các bài tích hợp với bộ mẫu đã qua. Kiểm thử giao diện xác nhận `читаю → читать` với nghĩa `đọc` từ bộ mẫu Nga–Việt và bảng `играть` có dạng `играешь`.
- Trên cùng máy ảo, lượt kiểm thử tệp X5 riêng nhập đủ 64.204 mục từ và xác nhận `играю → играть` trả nghĩa `chơi` từ đúng bộ vừa nhập. Bài nhập và tra cứu mất khoảng 3 phút 40 giây trên máy ảo x86_64 chạy bằng phần mềm.
- Quy trình Android kiểm tra nhập qua URI tài liệu, tra lại sau khi mở SQLite, nhập LSD X5 và dictzip, phân biệt chính tả `е/ё` và xử lý từ có nhiều từ gốc.
- APK thử nghiệm đã build và kiểm tra chữ ký. [GitHub Actions](https://github.com/dinhnhanmta/ruvi-lingvo-android/actions/runs/47212909702) đã build và kiểm thử bản 0.1.3 trên Android 15, đồng thời lưu APK debug và kết quả kiểm thử.

## Phạm vi tương thích

- Đã kiểm tra một bộ X5 ngoài bộ mẫu trên Android. Các bộ ngoài repo được dùng riêng cho kiểm thử.
- Bộ đọc có nhánh X6 chưa được đối chiếu với tệp X6 thực tế. Ứng dụng hiện hỗ trợ văn bản và liên kết mục từ.
- Bản phát hành cập nhật tại chỗ cần một khóa ký được quản lý riêng. [Quy trình ký APK](README.md#kiểm-thử-và-phát-hành-trên-github).
