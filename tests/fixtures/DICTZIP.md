# Mẫu dictzip

`ruvi-dictzip.dsl.dz` chứa hai mục từ Nga–Việt được viết riêng cho dự án. Trình nén dictzip 1.13.0 tạo hai khối với trường mở rộng `RA`. Chú thích DSL nằm giữa hai mục từ để mục thứ hai vượt qua ranh giới khối.

Có thể tái tạo tệp bằng Python và lệnh dictzip sau.

```sh
python3 - <<'PY'
from pathlib import Path

Path("ruvi-dictzip.dsl").write_bytes(
    (
        '#NAME "RuVi test DZ"\nчитать\n\tđọc mục từ nén\n{{'
        + "x" * 70_000
        + '}}\nпрочитать\n\tđọc xong qua ranh giới khối\n'
    ).encode("utf-8")
)
PY
dictzip -nk ruvi-dictzip.dsl
dictzip -t ruvi-dictzip.dsl.dz
```
