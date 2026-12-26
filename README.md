# ZeroTermux

ZeroTermux 是基于 Termux 的 Android 终端应用，集成文件浏览器、FTP、QEMU、VNC、代码编辑器、工作站与 AI 调试等能力。本仓库为 Android 17 全面现代化版本：

- compileSdk 37.2 / targetSdk 37，minSdk 24，仅 arm64-v8a
- Gradle 9.9.4、AGP 9.5.3、Kotlin 2.5.0、JDK 21、NDK r30，依赖统一走 Version Catalog 并保持最新稳定版
- targetSdk 37 下的 W^X exec 统一解析（Java 初始命令与 native 子进程拦截同一规范），终端、脚本、shebang、解释器带参全链可用
- 权限全量现代声明与就地申请，终端命令 `zt-permissions` 直达系统应用管理与各特殊权限页
- 局域网能力（code-server、ttyd、zt socket、FTP）默认仅本机，开启需用户开关并强制鉴权
- GitHub Actions 自动编译：push 到 `main` 即跑单元测试并构建 debug + release（未签名）APK，artifact 可下载

## 下载

- 本仓库 **Releases** 页面提供历史加固版源码包：`ZeroTermux-jiaguyuan-src-0.118.3.66.zip`（198 MB，SHA256 `080193aa0cd91b2d3cc4a10b785c1cb595654dadc34213610e80bb532fa93968`）
- 最新 APK 见 Actions 构建 artifact；正式签名包由维护者本地签名发布

## 构建

需要 JDK 21 与 Android SDK 37.2 / NDK 30.0.16248370：

```bash
./gradlew :app:testDebugUnitTest :termux-shared:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleRelease
```

bootstrap（aarch64）会在构建时按校验和自动下载。release 默认未签名；正式签名通过环境变量注入，keystore 与口令不进仓库：

```bash
export ZEROTERMUX_KEYSTORE=/path/to/release.jks
export ZEROTERMUX_STORE_PASSWORD=...
export ZEROTERMUX_KEY_ALIAS=...
export ZEROTERMUX_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

## 模块

- `app`：应用主体与 ZeroTermux 扩展能力
- `terminal-emulator` / `terminal-view`：终端模拟与视图
- `termux-shared`：共享库（环境、权限、文件、通知等）
- `smart-swipe`：滑动返回

## 许可证

GPLv3 only，例外见 [LICENSE.md](LICENSE.md)。
