# AndroidHumanClicker（拟人化连点器）

一个基于 Android **无障碍手势（AccessibilityService）** 的连点工具。它不依赖 root；核心思路是把“机械式定时点击”改造成多维随机过程，让每次点击在时间、位置、时长、轨迹和目标顺序上都不重复。

> 使用边界：请仅用于自有 App 的自动化测试、演示或无障碍辅助。不要用于违反目标平台条款、破坏公平性或危害他人的场景。任何客户端工具都无法保证绕过所有检测（传感器、触控压力、账号行为模型等），本项目提供的是可解释、可调的拟人化参数，而不是“绝对不可识别”的承诺。

## 功能

- **悬浮轮盘选点**：在任意应用上拖动轮盘中心即可设定点击坐标；拖动外环可调整落点半径。轮盘中心显示坐标，绿色表示运行中。
- **点击不误触悬浮窗**：每次注入手势期间轮盘会自动临时变为不可触摸并半透明，手势结束后恢复，避免点击被悬浮窗吃掉或误弹设置面板。
- **点击波纹特效**：每次点击在对应位置绘制短暂扩散的圆圈与十字准星，类似鼠标点击提示（可关闭）。
- **悬浮快捷面板**：点击轮盘中心的“设”展开，可在目标应用上直接调整间隔、抖动、半径、按压时长、长停顿概率，并启动/停止。
- **多维拟人化**：时间间隔、落点、按压时长、轨迹与目标顺序都带独立随机过程。

## 随机化设计

| 维度 | 实现方式 |
| --- | --- |
| 时间间隔 | Log-normal 分布 + 慢漂移（OU 过程）+ 正弦疲劳项 + 小概率长尾停顿 |
| 落点位置 | 高斯抖动 + 有界慢漂移，坐标越界自动钳制 |
| 按压时长 | 独立 log-normal 抖动，偶发长时间按压 |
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

1. 安装 APK，打开应用。
2. 点「无障碍」，在系统设置中启用 **Human Clicker**。
3. 点「悬浮权限」，允许本应用显示悬浮窗。
4. 回到应用，点「开始」，然后切换到目标应用。
5. 在目标应用上：
   - 拖动轮盘中心 → 设定点击坐标；
   - 拖动轮盘外环 → 调整落点抖动半径；
   - 点击轮盘中心“设” → 打开快捷面板调整参数或启动/停止。
6. 点击主界面「停止」或快捷面板「停止」结束。

启动后有 0.6～1.1 秒随机延迟，留出切换应用的时间。

## 参数说明

- **坐标**：以 dp 为单位；现在推荐直接在目标界面用悬浮轮盘拖动设定，主界面的坐标框会自动同步。
- **基础间隔**：点击节奏的基准值（毫秒）。主界面会实时显示“≈ X 次/秒”以及抖动下的波动范围；悬浮面板也会显示约每秒次数。
- **时间抖动强度**：log-normal 的 sigma。0 表示严格周期，0.3～0.6 比较接近真人节奏，过大容易被判为“乱点”。
- **落点抖动半径**：位置高斯分布的标准差，默认 3 dp。小按钮（如直播间点赞）建议调到 1～2 dp，避免随机偏移错过目标。
- **按压时长 / 微颤幅度**：控制单次触摸的持续时间和按下后的细微移动。
- **随机长停顿概率**：模拟走神、读屏、确认；建议 0.03～0.12。

## 主要文件

- `app/src/main/java/com/example/humanclicker/HumanClickerService.java`：拟人化点击引擎与悬浮层生命周期。
- `app/src/main/java/com/example/humanclicker/FloatingController.java`：悬浮轮盘与快捷设置面板。
- `app/src/main/java/com/example/humanclicker/ClickEffectOverlay.java`：全屏透明层与点击波纹绘制。
- `app/src/main/java/com/example/humanclicker/ClickConfig.java`：参数模型与本地持久化。
- `app/src/main/java/com/example/humanclicker/MainActivity.java`：主配置界面与权限引导。
- `app/src/main/java/com/example/humanclicker/OverlayHelper.java`：悬浮窗权限与窗口类型兼容。
