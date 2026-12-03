# RuVi Lingvo Android

Từ điển Nga–Việt ngoại tuyến cho Android. Nhập tệp từ điển ABBYY Lingvo rồi tra từ ở dạng gốc hoặc dạng biến đổi. Ứng dụng có giao diện tiếng Việt và một bộ mục từ Nga–Việt nhỏ để dùng thử.

[![Android APK](https://github.com/dinhnhanmta/ruvi-lingvo-android/actions/workflows/android.yml/badge.svg)](https://github.com/dinhnhanmta/ruvi-lingvo-android/actions/workflows/android.yml)

## Cách dùng

1. Cài APK thử nghiệm trên Android 7.0 trở lên, thiết bị `arm64-v8a` hoặc `x86_64`.
2. Chạm **Nhập từ điển** và chọn tệp `.lsd`, `.dsl` hoặc `.dsl.dz` qua trình chọn tệp Android.
3. Nhập `читаю` để tra mục từ `читать`. Khi từ có nhiều cách phân tích như `шли`, ứng dụng tìm những từ gốc có trong các từ điển đã nhập, ví dụ `идти` và `слать`.
4. Chạm **Dạng chia** để xem các dạng của từ đang tra. Ví dụ, `играю` mở bảng của `играть`, gồm `играешь`, `играл`, `буду играть` và `играй`. Với danh từ, tính từ, đại từ và số từ, bảng ghi cách, số hoặc giống tương ứng. Từ có nhiều cách phân tích hiện các bảng riêng. Bảng hoạt động ngoại tuyến kể cả khi chưa nhập bộ từ điển chứa nghĩa của từ.
5. Trong **Từ điển**, bạn có thể xem các bộ từ điển đã nhập hoặc gỡ một bộ khỏi ứng dụng.

Ứng dụng lưu chỉ mục trên điện thoại và có thể hoạt động ở chế độ máy bay. Tệp từ điển gốc do người dùng cung cấp. Bộ minh họa đi kèm có 10 mục từ Nga–Việt.

## Định dạng

| Tệp | Mức hỗ trợ |
| --- | --- |
| `.dsl` | Nhập trực tiếp văn bản, nhóm bí danh, biến thể trong ngoặc, mục con và thẻ trình bày phổ biến. Đọc UTF-8, UTF-16 có BOM hoặc bắt đầu bằng tiêu đề DSL, Windows-1251 và một số bảng mã có khai báo. |
| `.dsl.dz` | Nhập trực tiếp DSL nén gzip hoặc dictzip. Bộ kiểm thử có mẫu dictzip hai khối tạo bằng trình nén dictzip 1.13.0. |
| `.lsd` | Bộ đọc nhị phân có các biến thể Lingvo 11, 12, X3, X5 và X6 được liệt kê trong `DECODERS`. Đã kiểm tra với mẫu Lingvo 12, X3 và X5 cùng một bộ X5 cỡ lớn. X6 và các biến thể hệ thống chưa có tệp kiểm chứng trong bộ kiểm thử. |
| Nội dung đa phương tiện | Phiên bản này đọc nội dung văn bản và liên kết mục từ. Chưa phát tệp âm thanh `.lsa`, chưa đọc ảnh hoặc tệp đính kèm nhúng. |

Bộ phân tích hình thái sử dụng OpenCorpora qua pymorphy3. Kết quả trùng chính tả xuất hiện trước. Với mỗi dạng chưa khớp chính tả, ứng dụng thử đối chiếu `е` và `ё` riêng. Từ gốc được dò trong các bộ từ điển đã nhập, vì vậy bản dịch phụ thuộc vào ngôn ngữ và phạm vi của từng bộ. Bộ phân tích xử lý một từ tại một thời điểm. Kết quả cho từ đa nghĩa có thể chứa nhiều mục.

## Cấu trúc mã nguồn

| Thư mục hoặc tệp | Vai trò |
| --- | --- |
| [app/src/main/java](app/src/main/java) | Giao diện tra cứu, bộ đọc DSL, kết nối Python và lưu chỉ mục SQLite. |
| [ruvi_engine.py](app/src/main/python/ruvi_engine.py) và [lingvoreader](app/src/main/python/lingvoreader) | Đọc tiêu đề và mục từ LSD, chuyển nội dung văn bản sang đầu vào cho bộ đọc DSL. |
| [ruvi_morphology.py](app/src/main/python/ruvi_morphology.py) | Tìm từ gốc và tạo bảng chia, biến cách tiếng Nga. |
| [app/src/test](app/src/test), [app/src/androidTest](app/src/androidTest) và [tests](tests) | Kiểm thử JVM, kiểm thử trên Android và kiểm thử Python. |
| [scripts](scripts) và [.github/workflows](.github/workflows) | Build, kiểm thử tự động và ký bản phát hành. |

Cập nhật về khả năng tương thích và phạm vi kiểm thử nằm trong [PROJECT_STATUS.md](PROJECT_STATUS.md).

## Build

Cần JDK 17, Python 3.12 trên `PATH` và Android SDK Platform 35. Bạn có thể build trong Android Studio hoặc chạy lệnh Gradle Wrapper dưới đây.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Lệnh dưới đây chạy kiểm thử trên điện thoại hoặc máy ảo Android đã kết nối.

```sh
./gradlew :app:connectedDebugAndroidTest
```

Có thể build bản thử nghiệm cài song song bằng `./gradlew -PruviPreview :app:assembleDebug`. Bản này có mã gói `io.github.ruvi.dictionary.preview` và tên **Từ điển Nga–Việt (thử nghiệm)**. Các bộ từ điển của mỗi bản được lưu riêng. Hãy nhập tệp vào bản thử nghiệm khi cần tra nghĩa từ dữ liệu của bạn.

Bộ kiểm thử Android gồm bài kiểm tra giao diện trực tiếp trên Activity. Bài kiểm tra bấm nút mẫu `читаю`, kiểm tra mục `чита́ть` và nghĩa `đọc` trên màn hình, rồi xóa truy vấn để trở về màn hình đầu.

Một bài kiểm thử khác mô phỏng việc chọn tệp bằng cách trả URI từ trình chọn tài liệu. Ứng dụng đọc dữ liệu Nga–Việt tự tạo qua `ContentResolver`, lập chỉ mục và hiển thị nghĩa từ bộ vừa nhập. Bài kiểm thử dọn bộ từ điển mẫu của nó để có thể chạy lại trên cùng máy ảo.

Các lệnh sau chạy kiểm thử độc lập của bộ đọc LSD và bộ phân tích hình thái.

```sh
python -m pip install -r tests/requirements.txt
PYTHONPATH=app/src/main/python python -m unittest discover -s tests -v
```

## Kiểm thử và phát hành trên GitHub

GitHub Actions build APK debug, chạy kiểm thử bộ đọc và chạy các bài kiểm thử tích hợp trên máy ảo Android 15. Có thể tải APK debug ở mục **Actions**, trong tệp `ruvi-dictionary-debug-apk`.

Khi đẩy thẻ phiên bản như `v0.1.2`, quy trình build APK release sau các bài kiểm thử và kiểm tra mã phiên bản trước khi phát hành. Cấu hình trong **Settings → Secrets and variables → Actions** của kho GitHub.

| Tên | Loại | Giá trị |
| --- | --- | --- |
| `RUVI_KEYSTORE_BASE64` | Secret | Tệp keystore của chủ dự án, mã hóa Base64. |
| `RUVI_KEYSTORE_PASSWORD` | Secret | Mật khẩu keystore. |
| `RUVI_KEY_ALIAS` | Secret | Bí danh của khóa ký. |
| `RUVI_KEY_PASSWORD` | Secret | Mật khẩu của khóa ký. |
| `RUVI_CERT_SHA256` | Variable | SHA-256 của chứng chỉ đã chọn. Có thể lấy bằng `keytool -list -v -keystore <keystore> -alias <alias>`. |

Dùng cùng khóa ký và mã gói cho các bản cập nhật trên cùng thiết bị. Hai bản debug 0.1.0 và 0.1.1 trước đây có chứng chỉ riêng. APK release ký bằng khóa mới sẽ cần cài mới trên thiết bị đang dùng các bản debug đó.

## Nguồn dữ liệu

Từ điển minh họa được viết riêng cho dự án. Kho chứa các mẫu kiểm thử được dẫn nguồn và hướng dẫn tái tạo mẫu dictzip. Hãy lưu từ điển cá nhân bên ngoài kho và dùng mẫu tự tạo khi báo lỗi. Thông tin thành phần bên thứ ba và giấy phép nằm trong [third_party/NOTICE.txt](third_party/NOTICE.txt).
