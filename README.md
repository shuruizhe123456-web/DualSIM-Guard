<img src="docs/icon.svg" width="88" alt="DualSIM Guard">

# DualSIM Guard · 双卡流量守卫

[English](README.en.md) · [GPL-3.0](LICENSE) · Android 9+

为双卡手机共享热点设计。按卡估算剩余流量，在当前卡达到安全余量时尝试切换数据卡。两卡均不足或切换失败时，尝试关闭移动数据并通知你。

**测试版风险**　曾出现切换后备用卡余额立即归零、移动数据被误关的情况。新版只比较同一连接的计数，仍需真机复测。首次使用请在旁观察，运营商账单为准。

## 开始使用

1. 停用旧版守护，手动开启热点。新版可与旧版共存，设置独立。
2. 启动 [Shizuku](https://shizuku.rikka.app/)，按提示授予电话、通知、使用情况访问和 Shizuku 权限。重启后检查授权和后台运行状态。
3. 分别输入套餐总量、当前剩余、安全余量（默认 100 MB）、账期日期和周期。周期填 0 表示每月，1 表示每天。流量三项均为 0 表示没有可用流量。仅手动校准，无短信功能。
4. 开启监测，按需开启热点守护。系统可能限制切卡、关闭数据或恢复热点。切卡前后请核对两卡余额和实际联网状态，分享诊断时请遮盖个人信息。

## 构建与发布

使用 JDK 21 或 26、Android SDK 37.2 和 Build Tools 37.0.0。建议使用纯英文路径。运行 `bash gradlew --no-configuration-cache :app:assembleFullDebug`，Windows 用 `gradlew.bat` 替代 `bash gradlew`。APK 位于 `app/build/outputs/apk/full/debug/`。

正式包名为 `dev.dualsimguard.android`，调试包另加 `.debug`。[自动构建](.github/workflows/android.yml) 运行策略测试并生成调试包。仅推送 v 开头的标签才会尝试签名并创建预发布草稿。密钥配置见[英文说明](README.en.md#release)。

## 来源与许可

基于 [Traffic Light](https://github.com/leekleak/traffic-light/tree/bfb551d3ff9c647e0147bb25d3bcaa81f6b32884) 的独立修改版。2026-12-23 修改了桌面入口、图标、应用标识和构建配置，加入双卡守护、手动校准和热点控制。保留原作者版权声明，按 [GNU GPL v3](LICENSE) 分发。发布 APK 时请同时提供对应版本的完整源码及构建脚本。
