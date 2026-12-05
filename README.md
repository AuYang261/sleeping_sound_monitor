# 夜声记录

面向 Huawei Mate 70 / HarmonyOS 4.3.0 个人使用的 Android APK。应用锁屏持续录音，每 10 分钟保存一个音频分块；录音结束后在手机本地分析声音阈值，列出有声片段，供回听附件判断打呼噜或说梦话。完整原始录音默认保留。

## 功能

- 锁屏前台录音：AAC-LC、16 kHz、单声道、48 kbps；不支持 16 kHz 时回退 44.1 kHz。
- 每 10 分钟落盘一个 M4A 分块，已完成的录音不依赖数据库事务才能保留。
- 可缩放、可平移的整夜音量波形，可直接上下拖动水平阈值线。
- 支持按钮切换横屏大波形视图。
- 音量阈值 `0–100`，对应 `-70` 至 `-15 dBFS`，默认 `50 = -45 dBFS`。
- 连续声音间隔阈值 `0–30 秒`，默认 `5 秒`；连续事件不设最大时长。
- 分析开始 300 ms、前导 2 秒、尾音 1.5 秒；两个检测参数使用同一个“应用并重新分析”按钮。
- 按当前阈值连续播放有声事件，自动跳过静音，并支持单段导出 M4A。
- “打呼噜 / 说梦话 / 其他”手动标记。
- 15 秒环境试听，音频临时保存，离开首页后删除。
- 低空间或低电量安全停止，录音中断会写入会话备注。
- 未声明 `INTERNET` 权限，不能联网上传录音。

## 构建

需要 JDK 17 或更高版本、Android SDK Platform 35、Build Tools 35.0.0。首次构建需要网络下载 Gradle 和 Android 依赖。

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"

.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

如项目不是从本机当前目录构建，可在未提交的 `local.properties` 中设置：

```properties
sdk.dir=C\:\\path\\to\\Android\\Sdk
```

生成文件：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 安装

开启 Mate 70 的开发者选项和 USB 调试，连接后执行：

```powershell
adb devices -l
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

也可以把 APK 发送到手机后，通过文件管理器打开安装。当前 APK 使用 Android 调试签名，仅用于个人测试，不是应用市场发布包。

## 华为手机设置

首次打开应用时允许“麦克风”和“通知”。为保证锁屏后持续录音：

1. 在系统应用设置中允许“自启动”和“后台活动”。
2. 电池优化中把“夜声记录”设为“不允许优化”或等效选项。
3. 多任务界面中不要手动划掉正在录音的应用。
4. 始终保留系统前台录音通知；这是 Android 对麦克风后台访问的要求。

不同 HarmonyOS 版本的菜单名称可能略有差异。若系统仍终止录音，请在“应用启动管理”中改为手动管理并允许后台运行。

## 使用

1. 睡前打开应用，确认电量和可用空间。
2. 点击“开始记录”，允许系统通知保持显示，然后锁屏。
3. 起床后打开通知或应用，点击“停止并分析”。
4. 进入会话详情，调整阈值并查看有声片段。
5. 回听片段并标记声音类型；需要留档时导出 M4A。

预计空间约 22 MB/小时、176 MB/8 小时，实际值受编码器和文件系统影响。完整录音不会自动删除，需在会话详情中手动删除。

## 隐私

- 应用未声明 `INTERNET` 权限。WorkManager 依赖会合并网络状态和开机调度权限，但这些权限不能用于联网传输录音。
- 录音保存在应用专属内部目录，卸载应用会删除全部录音。
- 阈值分析、声道混合和重采样全部在手机上完成。
- Android 系统备份和设备迁移规则排除了应用数据。
- 这是个人观察工具，不用于诊断睡眠呼吸暂停或其他疾病。

## 已知限制

- 首版不自动判断“打呼噜”或“说梦话”，由用户回听标记。
- 华为系统可能对长时间后台录音施加厂商策略；实机整夜验证是最终验收项。
- 来电、通话或其他应用抢占麦克风时会留下录音缺口，之后自动尝试续录。
- 如果两个分块的音频编码参数不一致，单段导出会拒绝合并且不修改原始录音。
- 当前没有自动清理、云同步或自动上传。

详细验收记录见 [设备验证记录](docs/verification/2026-12-04-device-verification.md)。

带 Mate 70 实机按钮标注的完整教程见 [夜声记录使用说明](docs/guides/user-guide.md)。
