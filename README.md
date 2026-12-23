# ColorIsland 1.2

Đảo thông báo cho ColorOS 15 (Android 15), cần root (KernelSU) và LSPosed/Vector. Bản fork của Smart Island, giấy phép GNU GPL v3
(xem `NOTICE.md` và `LICENSE`).

## Build

    sh app/src/main/native/build.sh        # chỉ khi sửa ciroot.c, cần clang và lld
    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

## Các phần chính

- `island/IslandBrain.kt`: đảo hiện gì, lúc nào; `Hole.kt`: vị trí camera và kích thước; `IslandView.kt`: hình, chuyển động, cử chỉ
- `island/CapsuleFace.kt`, `CardFace.kt`, `UnlockFace.kt`: viên nhỏ, thẻ, hiệu ứng khuôn mặt và vân tay
- `service/ColorIslandOverlayService.kt`, `IslandWindow.kt`: cửa sổ của đảo; `MusicFeed.kt`: nhạc từ mọi app
- `service/ListenerCare.kt`: giữ cho thông báo luôn tới, kể cả khi ColorOS không nối dịch vụ đọc thông báo
- `ui/app`: màn hình thiết lập và 3 thẻ cài đặt
- `util/RootShell.kt`, `RootLauncher.kt`, `RootProbe.kt`, `native/ciroot.c`: tìm quyền root; `util/IslandGrants.kt`: cấp quyền
- `xposed/`: phần chạy trong System UI và system_server
