# ColorIsland

*[English](README.md)*

**Bản không cần root, cho Android 11 trở lên.** Đảo thông báo quanh camera trước, nhìn và chuyển động giống đảo của ColorOS,
dùng được với thông báo của mọi app. App kết nối một lần với Gỡ lỗi không dây của chính máy, cùng cách với Shizuku nhưng không cần
cài Shizuku, rồi tự cấp những quyền cần thiết. Máy ColorOS 14, 15 đã root thì dùng
[nhánh `main`](https://github.com/victhorcaius/ColorIsland/tree/main), làm được nhiều hơn.

> **Đây là bản fork của [Smart Island](https://github.com/agupta07505/SmartIsland) (tác giả Animesh Gupta), được vibe code
> lại.** Phần thay đổi do trợ lý AI viết, tôi là người định hướng và thử trên một chiếc máy. Đây là dự án làm cho vui, không
> có bảo hành, không liên quan tới OPPO hay tác giả của Smart Island. Lỗi của bản fork này xin đừng báo cho tác giả gốc.

![Đảo: viên nhỏ, thẻ mở, nhiều thẻ](docs/island.webp)

<sub>Ảnh do chính app vẽ trên hình nền mẫu.</sub>

## Có gì

- Viên nhỏ ở camera cho tin nhắn, nhạc từ mọi app, cuộc gọi, hẹn giờ, ghi âm, chỉ đường, tải xuống, sạc pin và nhiều thứ
  khác. Chạm vào là mở thành thẻ kính với các nút của app
- Nhạc luôn đứng giữa, các việc ít quan trọng hơn tách ra như giọt nước thành bong bóng tròn hai bên. Bạn tự sắp thứ tự ưu
  tiên và chọn hai, một hay không có bong bóng
- Chạm bong bóng để nó đổi chỗ với cái ở giữa, bạn tự đưa cái nào vào giữa thì cái đó ở lại
- Vuốt trái hoặc phải để lần lượt xem tất cả thông báo, vuốt ngược lại để về đúng cái cũ: bong bóng hai bên cho thấy cái kế
  tiếp ở mỗi phía. Vuốt quá cái cuối cùng thì đảo chui hẳn ra sau camera, không để lại gì nên không ám màn
- Khi mở, các việc khác xếp bên dưới thẻ đầu, vừa màn hình bao nhiêu hiện bấy nhiêu; dòng cuối cho biết còn mấy cái nữa và
  chạm vào là xem tiếp
- Khay tạm trên đảo: kéo ảnh, sticker, video, văn bản, liên kết hay tệp từ app nào cho kéo rồi thả lên đảo, tối đa 5 mục cùng
  lúc. Chạm để chép, giữ để kéo ra app khác. App nào không cho kéo thì bấm chia sẻ rồi chọn *Khay trên đảo*
- Tin nhắn mới tự mở thành thẻ (tắt được). Cùng một app nhắn liên tiếp thì từ tin thứ hai thẻ gọn hơn; khi bật Không làm phiền
  thì tin chỉ hiện nhỏ, hoặc tắt hẳn đảo
- Ẩn icon thông báo, giờ hoặc pin trên thanh trạng thái khi đảo chạm tới, và chặn thông báo nổi của máy
- Khi xoay ngang, đảo hiện và ẩn cùng thanh trạng thái. Lúc ẩn đảo là một vòng tròn nhỏ có ảnh ở giữa thanh
- Tia sáng trắng chạy một vòng quanh camera khi có app mở camera trước
- Không hiện trên màn hình luôn bật, tự ẩn khi xem video hoặc chơi game toàn màn hình
- Lời bài hát trong một giọt kính ngay dưới đảo, luôn hiện khi nhạc phát, từng chữ sáng lên như karaoke theo màu ảnh bìa; một
  dòng hoặc kèm dòng sau. Lúc nhạc dạo là ba chấm đầy dần. Dùng được với mọi trình phát, cả YouTube, cho bài tìm được lời.
  Lời của bản thu khác được dời cho khớp với video; nếu vẫn lệch, nút cạnh câu hát trên thẻ mở cho bạn chỉ chỗ câu bắt đầu
- Tự ẩn sau thời gian bạn chọn, hoặc không bao giờ. Khi tắt tự ẩn, bạn có thể cho đảo hiện cả lúc không có thông báo: một thanh đen
  quanh camera, vuốt ẩn được như thông báo bình thường
- Tắt được kính mờ, phát sáng và làm nhoè: đảo về nền đen tuyền, nhẹ hơn cho máy yếu
- Ở camera đảo giữ một kích thước dù đang hiện gì; bạn chỉnh riêng chiều rộng và chiều cao
- Điện thoại thu nhỏ ngay trong app, dựng theo đúng máy bạn và chạy đúng đảo thật: chạm, vuốt, xoay ngang, kéo đảo và gửi đủ
  loại thông báo lên đó. Đổi cài đặt là thấy ngay, bấm *Áp dụng* thì đảo thật mới đổi theo
- Player nào chỉ đưa địa chỉ ảnh bìa, như SoundCloud, thì ảnh được tải từ máy chủ ảnh của chính SoundCloud qua HTTPS, không từ nơi nào khác. Ảnh bìa được giữ tạm một lúc để cùng một bài không tải lại
- Tiếng Anh và tiếng Việt

## Cần gì

- Android 11 trở lên. Không cần root, máy tính hay app nào khác
- Wi-Fi lúc ghép nối, mạng nào cũng được

| So với bản dùng root | |
|---|---|
| Icon phía sau đảo | ẩn theo cả nhóm, không ẩn được từng cái |
| Thông báo nổi của máy | chặn cho tất cả app, hoặc không chặn |
| Animation mở khoá khuôn mặt, vân tay | không làm được khi không có root |
| Đảo gốc của ColorOS | tắt được trong app, làm cho ColorOS 15 |
| Đảo có sẵn của hãng khác | vẫn còn, bạn tắt trong cài đặt của máy nếu máy cho tắt |

Hợp nhất với máy có camera đục lỗ gần giữa màn hình. Máy không có lỗ hoặc lỗ ở góc thì đảo nằm giữa thanh trạng thái; vị trí và
kích thước chỉnh được trong app. Phần kết nối với máy mới được thử trên Android 11 trong máy ảo, các máy và phiên bản khác còn
phải chờ người dùng thử.

## Cài đặt

1. Tải APK có chữ *noroot* ở [Releases](https://github.com/victhorcaius/ColorIsland/releases), cài, mở app và chọn ngôn ngữ.
2. Bấm *Bắt đầu ghép nối*. Trong phần cài đặt vừa mở, bật **Gỡ lỗi không dây** và chọn *Luôn cho phép trên mạng này*, rồi chạm vào
   tên của nó và chọn **Ghép nối thiết bị bằng mã ghép nối**.
3. Giữ nguyên cửa sổ đó, kéo thanh thông báo xuống và nhập 6 số vào thông báo của ColorIsland. App kết nối, tự cấp hết quyền rồi
   mở lại.
4. *Giữ kết nối* sẽ bật Gỡ lỗi USB và bỏ hạn 7 ngày của quyền gỡ lỗi, để không bị ngắt khi mất Wi-Fi. Một số app ngân hàng không
   chạy khi Gỡ lỗi USB đang bật; nếu vướng thì bỏ qua bước này.

Sau khi khởi động lại máy, app tự kết nối lại khi có Wi-Fi. Riêng Android 11 và 12 quên ghép nối sau mỗi lần khởi động lại nên phải
ghép nối lại. Trước lúc đó đảo vẫn chạy, chỉ là icon và thông báo nổi của máy cũng hiện. Bạn cũng có thể tự bật từng quyền mà không cần ghép nối.

Máy Xiaomi cần bật thêm *Gỡ lỗi USB (Cài đặt bảo mật)*, máy OPPO, OnePlus, realme bật *Tắt giám sát quyền*, đều trong Tuỳ chọn nhà
phát triển.

**Máy báo "Ứng dụng bị chặn để bảo vệ thiết bị"?** Ở một số nước, Google Play Protect chặn mọi app cài từ trình duyệt, app nhắn tin
hay trình quản lý file mà có dùng Trợ năng và đọc thông báo, còn đảo thì không thể thiếu hai quyền này. Cài từ máy tính thì không bị:
`adb install ColorIsland-noroot-2.0.2.apk`. Nếu máy báo "Chưa cài đặt ứng dụng" thì Android trên máy quá cũ, xem [Cần gì](#cần-gì).

**Khi gỡ cài đặt**, hãy vào *Hệ thống → Gỡ ColorIsland* trong app. Icon, thông báo nổi, các cài đặt
gỡ lỗi và đảo gốc của ColorOS sẽ trở lại như cũ.

**Gỡ xong mà đảo gốc vẫn mất?** Vào *Cài đặt → Ứng dụng → Ứng dụng đã tắt*, chọn **SystemUIPlugin**, bấm *Bật* rồi khởi động lại máy.
Hoặc dùng máy tính: `adb shell pm enable com.oplus.systemui.plugins`.

**Cập nhật và nhật ký thay đổi** nằm trong tab Hệ thống. App không tự kiểm tra ngầm, chỉ khi bạn bấm nút. Bản mới chỉ được cài
nếu ký cùng khoá với app đang dùng.

![Điện thoại thu nhỏ, kéo đảo và thứ tự ưu tiên ở giữa](docs/app.webp)

## Tự build

Cần JDK 21 và Android SDK 36.

    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

Bảng các thư mục mã nguồn có trong [README tiếng Anh](README.md#building-it-yourself).

## Giấy phép

GNU General Public License v3 như bản gốc, xem [LICENSE](LICENSE). Smart Island © 2026 Animesh Gupta, các dòng ghi chú ở đầu
file là của tác giả. [NOTICE.md](NOTICE.md) ghi những gì đã thay đổi.

Lời bài hát lấy từ [LRCLIB](https://lrclib.net) và [lrcmux](https://github.com/f1nniboy/lrcmux); chỉ gửi tên bài, ca sĩ và độ dài, và
chỉ khi đang bật lời. Cách trình bày học theo [Color Lyric](https://github.com/Luckyumimi/Color-lyric) và
[Color Lyric 16](https://github.com/HungNoPro/Color-Lyric-16), không lấy mã nguồn của họ.

Cách một app tự ghép nối với chính máy của nó là ý tưởng của [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache License 2.0); cách làm
học từ mã nguồn của Shizuku, Android và BoringSSL rồi viết lại.

ColorOS, OPPO và Android là nhãn hiệu của chủ sở hữu tương ứng. Dự án không chứa mã hay hình ảnh của ColorOS.
