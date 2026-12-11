# AndroidHumanClicker（拟人化连点器）

一个基于 Android **无障碍手势（AccessibilityService）** 的连点工具。它不依赖 root，也不需要 ADB 常驻；核心思路是把“机械式定时点击”改造成多维随机过程，让每次点击在时间、位置、时长、轨迹和目标顺序上都不重复。

> 使用边界：请仅用于自有 App 的自动化测试、演示或无障碍辅助。不要用于违反目标平台条款、破坏公平性或危害他人的场景。任何客户端工具都无法保证绕过所有检测（传感器、触控压力、账号行为模型等），本项目的目标是提供可解释、可调的拟人化参数，而不是“绝对不可识别”的承诺。

## 随机化设计

| 维度 | 实现方式 |
| --- | --- |
| 时间间隔 | Log-normal 分布 + 慢漂移（OU 过程）+ 正弦疲劳项 + 小概率长尾停顿 |
| 落点位置 | 高斯抖动 + 有界慢漂移，坐标越界自动钳制 |
| 按压时长 | 独立 log-normal 抖动，偶发“按住了”长按压 |
| 按压轨迹 | 按下后带微颤的折线路径，而非绝对静止的单点 |
| 目标顺序 | 多点 shuffle-bag 轮转，偶尔回看/跳过，避免固定周期 |

## 构建

本机已具备 JDK 21、Android SDK（platform 36、build-tools 36.1.0）与 Gradle 8.13。构建时会自动使用阿里云镜像解析 AGP：

```bash
cd AndroidHumanClicker
./gradlew assembleDebug
```

产物（已用 debug 密钥签名，可直接安装）：

```text
app/build/outputs/apk/debug/app-debug.apk
```

如需 release（未签名，安装前需自行签名）：

```bash
./gradlew assembleRelease
```

## 安装与使用

1. 将 `app-debug.apk` 安装到 Android 7.0（API 24）及以上设备。
2. 打开应用，点击「开启权限」，在系统无障碍设置中找到 **Human Clicker** 并打开。
3. 回到应用，设置坐标和随机化参数，点击「开始」，然后切换到目标应用。
4. 启动后会有 0.6～1.1 秒的随机延迟，留出切换时间；点击「停止」结束。

## 参数说明

- **坐标**：以 dp 为单位，格式 `x,y; x,y`。可用系统开发者选项的“指针位置”读出像素坐标后除以屏幕 density。
- **基础间隔**：点击节奏的基准值（毫秒）。
- **时间抖动强度**：log-normal 的 sigma。0 表示严格周期，0.3～0.6 比较接近真人节奏，过大容易被判为“乱点”。
- **落点抖动半径**：位置高斯分布的标准差，建议 4～12 dp。
- **按压时长 / 微颤幅度**：控制单次触摸的持续时间和按下后的细微移动。
- **随机长停顿概率**：模拟走神、读屏、确认；建议 0.03～0.12。

## 主要文件

- `app/src/main/java/com/example/humanclicker/HumanClickerService.java`：拟人化点击引擎。
- `app/src/main/java/com/example/humanclicker/ClickConfig.java`：参数模型与本地持久化。
- `app/src/main/java/com/example/humanclicker/MainActivity.java`：配置界面与权限引导。
