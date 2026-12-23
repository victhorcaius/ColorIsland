# ColorIsland

*[English](README.md)*

Đảo thông báo quanh camera trước dành cho **ColorOS 15**, nhìn và chuyển động giống đảo gốc của ColorOS nhưng dùng được với
thông báo của mọi app. Cần root và LSPosed, hoạt động như một module: thiết lập một lần là luôn chạy.

> **Đây là bản fork của [Smart Island](https://github.com/agupta07505/SmartIsland) (tác giả Animesh Gupta), được vibe code
> lại.** Phần thay đổi do trợ lý AI viết, tôi là người định hướng và thử trên một chiếc máy. Đây là dự án làm cho vui, không
> có bảo hành, không liên quan tới OPPO hay tác giả của Smart Island. Lỗi của bản fork này xin đừng báo cho tác giả gốc.

![Đảo: viên nhỏ, thẻ mở, nhiều thẻ](docs/island.webp)

<sub>Ảnh do chính app vẽ trên hình nền mẫu.</sub>

## Có gì

- Viên nhỏ ở camera cho tin nhắn, nhạc từ mọi app, cuộc gọi, hẹn giờ, ghi âm, chỉ đường, tải xuống, sạc pin và nhiều thứ
  khác. Chạm vào là mở thành thẻ kính với các nút của app
- Việc thứ hai cùng chạy tách ra như giọt nước thành bong bóng tròn bên phải, việc thêm nữa ở bên trái. Chạm bong bóng để nó
  đổi chỗ với cái ở giữa (tắt được, ảnh bìa xoay khi phát nhạc cũng tắt được)
- Vuốt trái hoặc phải để lần lượt xem tất cả thông báo, vuốt ngược lại để về đúng cái cũ: bong bóng hai bên cho thấy cái kế
  tiếp ở mỗi phía. Vuốt quá cái cuối cùng thì đảo chui hẳn ra sau camera, không để lại gì nên không ám màn
- Khi mở, các việc khác xếp bên dưới thẻ đầu, vừa màn hình bao nhiêu hiện bấy nhiêu; dòng cuối cho biết còn mấy cái nữa và
  chạm vào là xem tiếp
- Tắt đảo gốc và Live Alerts của ColorOS khi đang chạy, ẩn icon thanh trạng thái nằm sau đảo
- Khi xoay ngang, đảo hiện và ẩn cùng thanh trạng thái, thanh này được giữ lại khi bạn đang dùng đảo. Lúc ẩn đảo là một vòng
  tròn nhỏ có ảnh ở giữa thanh
- Animation mở khoá bằng khuôn mặt và vân tay, tia sáng trắng chạy một vòng quanh camera khi có app mở camera trước
- Không hiện trên màn hình luôn bật, tự ẩn khi xem video hoặc chơi game toàn màn hình
- Tự ẩn sau thời gian bạn chọn, hoặc không bao giờ
- Tiếng Anh và tiếng Việt

## Cần gì

| | |
|---|---|
| Hệ thống | ColorOS 15 (Android 15). Máy khác thì màn thiết lập sẽ dừng lại |
| Root | KernelSU; app cũng tìm Magisk và APatch |
| Module | LSPosed hoặc bản fork như Vector |

Làm cho và đã thử trên OPPO Find X8 (PKB110, ROM Trung Quốc). Máy khác chạy ColorOS 15 có thể dùng được nhưng chưa ai thử.

## Cài đặt

1. Tải APK ở [Releases](https://github.com/victhorcaius/ColorIsland/releases), cài rồi mở app.
2. Chọn ngôn ngữ, rồi cấp quyền root cho ColorIsland trong KernelSU.
3. Bật module trong LSPosed/Vector với cả hai phạm vi **Khung hệ thống (系统框架)** và **Giao diện hệ thống (系统界面)**, rồi khởi
   động lại máy.
4. Mở lại app. App tự cấp hết quyền và dùng được ngay.

Không bật module thì đảo vẫn chạy, nhưng đảo gốc của ColorOS và các icon phía sau vẫn hiện.

**Khi gỡ cài đặt**, hãy vào *Hệ thống → Gỡ ColorIsland* trong app để mọi thứ được dọn dẹp sạch sẽ.

**Cập nhật và nhật ký thay đổi** nằm trong tab Hệ thống. App không tự kiểm tra ngầm, chỉ khi bạn bấm nút. Bản mới chỉ được cài
nếu ký cùng khoá với app đang dùng.

![Thiết lập, ghi chú và cài đặt](docs/app.webp)

## Tự build

Cần JDK 21 và Android SDK 36.

    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

Bảng các thư mục mã nguồn có trong [README tiếng Anh](README.md#building-it-yourself).

## Giấy phép

GNU General Public License v3 như bản gốc, xem [LICENSE](LICENSE). Smart Island © 2026 Animesh Gupta, các dòng ghi chú ở đầu
file là của tác giả. [NOTICE.md](NOTICE.md) ghi những gì đã thay đổi.

ColorOS, OPPO và Android là nhãn hiệu của chủ sở hữu tương ứng. Dự án không chứa mã hay hình ảnh của ColorOS.
