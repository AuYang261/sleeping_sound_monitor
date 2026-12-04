# 睡眠声音记录器 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 HarmonyOS 4.3.0 的 Mate 70 上构建原生 Android APK，整夜分块录音、保留完整音频，并在事后以可调阈值找出和回听有声片段。

**Architecture:** 单 Activity 的 Jetpack Compose 应用；前台服务负责 10 分钟 AAC 分块录音，Room 保存会话/分块/事件，WorkManager 运行离线音量分析，Media3 按会话时间线播放分块。纯 Kotlin 分析核心与 Android 录音层分离，使阈值与事件边界可以单元测试。

**Tech Stack:** Kotlin 2.0.21、AGP 8.7.3、Gradle 8.9、JDK 17+、Jetpack Compose、Room/KSP、WorkManager、Media3、MediaExtractor/MediaCodec。

**Spec:** `docs/superpowers/specs/2026-12-04-sleep-sound-monitor-design.md`

## Global Constraints

- 目标为 Huawei Mate 70，HarmonyOS 4.3.0，兼容 Android APK。
- Kotlin/Compose 原生 Android；包名 `com.auyang.sleepsounds`；`minSdk 29`、`targetSdk 35`。
- AAC-LC、16 kHz、单声道、48 kbps；实机不支持 16 kHz 时回退 44.1 kHz。
- 每 10 分钟结束并持久化一个 M4A 分块；完整录音默认保留且永不被阈值分析改写。
- 分析帧 30 ms；起音 300 ms；合并间隔 1.5 秒；前导 2 秒；尾音 1.5 秒；长事件按 60 秒拆分。
- 阈值滑块 0–100；0=-70 dBFS、50=-45 dBFS、100=-15 dBFS；默认 50。
- 开始录音最低空间 1 GB；录制中最低 500 MB；电量低于 5% 安全停止。
- 不声明 `INTERNET` 权限；不自动清理原始录音。

## Review Focus

- 应用被强制结束后，已完成的十分钟分块仍可发现、播放并恢复会话。
- 声音事件跨越两个分块边界时仍合并为一个事件，并能连续播放。
- 修改阈值只替换派生事件，完整录音文件内容不发生改变。
- 来电、麦克风被占用、空间不足或电量过低时安全停止或续录，并在会话中留下缺口标记。
- 八小时时间轴使用 `Long` 毫秒值，不丢精度，且事件计算不把整夜 PCM 同时载入内存。

---

## File Structure

- `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`：构建、依赖与插件版本。
- `app/src/main/AndroidManifest.xml`：单 Activity、录音前台服务和媒体权限。
- `app/src/main/java/com/auyang/sleepsounds/SleepSoundsApplication.kt`：创建数据库、仓库和通知渠道。
- `app/src/main/java/com/auyang/sleepsounds/MainActivity.kt`：Compose 入口和权限请求。
- `audio/ThresholdScale.kt`, `audio/EventDetector.kt`：无 Android 依赖的阈值与事件算法。
- `audio/AudioLevelDecoder.kt`, `audio/AmplitudeEnvelopeStore.kt`：AAC 解码为 30 ms 音量帧及包络持久化。
- `data/AppDatabase.kt`, `data/Entities.kt`, `data/SleepDao.kt`, `data/SleepRepository.kt`：Room 与会话存储。
- `recording/SleepRecorderService.kt`, `recording/RecorderController.kt`：前台录音、分块、恢复与停止。
- `analysis/AnalysisWorker.kt`：可恢复的后台分析和重新分析。
- `playback/SessionPlayback.kt`, `playback/ClipExporter.kt`：跨分块播放和 M4A 片段导出。
- `ui/HomeScreen.kt`, `ui/RecordingScreen.kt`, `ui/SessionScreen.kt`, `ui/SleepSoundsViewModel.kt`：用户流程。
- `app/src/test/...`：阈值、事件、时间轴纯单元测试。
- `app/src/androidTest/...`：Room、录音文件与恢复集成测试。
- `README.md`：构建、安装和 Mate 70 实机验证步骤。

### Task 1: Git 仓库与可构建工程

**Files:**
- Create: `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`
- Create: `gradle/wrapper/gradle-wrapper.properties`, `gradlew`, `gradlew.bat`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/auyang/sleepsounds/SleepSoundsApplication.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/MainActivity.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/theme/Theme.kt`
- Create: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: none.
- Produces: Android application ID `com.auyang.sleepsounds`; launchable `MainActivity`; `SleepSoundsApplication` used by all runtime wiring.

- [ ] **Step 1: 初始化仓库，提交已批准的设计与计划**

Run: `git init -b main && git add docs && git commit -m "docs: define sleep sound monitor design and plan"`
Expected: commit succeeds on branch `main`.

- [ ] **Step 2: 创建 Gradle/Compose 工程骨架**

Use the exact versions from Tech Stack and Global Constraints; add Compose, Activity, Lifecycle, Room/KSP, WorkManager, Media3, JUnit and coroutines-test dependencies. Manifest declares `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `WAKE_LOCK`, and the recorder service with `foregroundServiceType="microphone"`; it must not declare `INTERNET`.

- [ ] **Step 3: 安装或定位 JDK 17+ 与 Android SDK 35**

Use `sdkmanager` to ensure platforms 35, build-tools 35.0.0 and platform-tools are installed. If network or installer approval is required, request it before downloading.

- [ ] **Step 4: 验证工程可构建**

Run: `.\gradlew.bat :app:assembleDebug --stacktrace`
Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/debug/app-debug.apk` exists.

- [ ] **Step 5: 提交可构建骨架**

Run: `git add . && git commit -m "build: scaffold native Android application"`
Expected: clean worktree after commit.

### Task 2: 阈值换算与事件检测核心

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/audio/EventDetector.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/audio/ThresholdScaleTest.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/audio/EventDetectorTest.kt`

**Interfaces:**
- Consumes: none.
- Produces:
  - `object ThresholdScale { fun toDbfs(level: Int): Float; fun fromDbfs(dbfs: Float): Int }`
  - `data class LevelFrame(val timeMs: Long, val rmsDbfs: Float)`
  - `data class SoundEvent(val startMs: Long, val endMs: Long, val peakDbfs: Float)`
  - `data class DetectionConfig(val frameMs: Long = 30, val onsetFrames: Int = 10, val mergeGapMs: Long = 1_500, val leadMs: Long = 2_000, val tailMs: Long = 1_500, val maxEventMs: Long = 60_000)`
  - `class EventDetector(private val config: DetectionConfig = DetectionConfig()) { fun detect(frames: List<LevelFrame>, thresholdDbfs: Float): List<SoundEvent> }`

- [ ] **Step 1: 写失败测试，固定阈值分段映射**

Tests assert `ThresholdScale.toDbfs(0) == -70f`, `toDbfs(50) == -45f`, `toDbfs(100) == -15f`; round-trip values at endpoints and midpoint are exact.

- [ ] **Step 2: 运行测试并确认因类型不存在而失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*ThresholdScaleTest"`
Expected: FAIL with unresolved `ThresholdScale`.

- [ ] **Step 3: 实现分段线性阈值换算**

Use a piecewise linear mapping so the three pinned points are exact; clamp slider values to `0..100`.

- [ ] **Step 4: 编写事件边界、起音、合并、拆分与跨分块测试**

Tests must cover a 290 ms blip that is rejected, a 300 ms blip that becomes an event with 2 s lead and 1.5 s tail, a 1.4 s gap that merges, a 1.6 s gap that does not merge, a 130 s loud region that becomes 60 s events, and an event spanning frame indices around 20 minutes.

- [ ] **Step 5: 运行测试并确认事件测试失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*EventDetectorTest"`
Expected: FAIL because `EventDetector` behavior is not implemented.

- [ ] **Step 6: 实现 `EventDetector.detect`**

Stream frames in index order, detect sustained threshold crossings, merge by gap, pad boundaries within the session, split by `maxEventMs`, and keep the maximum `rmsDbfs` in each returned event.

- [ ] **Step 7: 运行分析与阈值测试**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*audio.*"`
Expected: all selected tests PASS.

- [ ] **Step 8: 提交分析核心**

Run: `git add app/src/main app/src/test && git commit -m "feat: detect sound events with configurable threshold"`
Expected: commit succeeds.

### Task 3: Room 会话存储与录音目录

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/data/Entities.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/data/SleepDao.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/data/AppDatabase.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/data/SleepRepository.kt`
- Create: `app/src/androidTest/java/com/auyang/sleepsounds/data/SleepDaoTest.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/SleepSoundsApplication.kt`

**Interfaces:**
- Consumes: `SoundEvent`.
- Produces:
  - `enum class SessionState { RECORDING, RECORDED, ANALYZING, READY, INTERRUPTED, FAILED }`
  - `SleepSessionEntity(id, startedAtEpochMs, stoppedAtEpochMs, state, thresholdLevel, totalDurationMs, gapSummary)`
  - `AudioChunkEntity(id, sessionId, chunkIndex, fileName, startMs, durationMs)`
  - `SoundEventEntity(id, sessionId, startMs, endMs, peakDbfs, analysisVersion, userLabel)`
  - `SleepRepository` methods to create/resume/stop sessions, append/recover chunks, write events in one transaction, set an event's `userLabel` to `SNORE`, `SLEEP_TALK` or `OTHER`, observe sessions/events, and delete session files with its database rows.

- [ ] **Step 1: 编写 Room 事务与级联删除失败测试**

Assert a session with chunks/events survives round-trip, event replacement is atomic, `startMs` above 8 hours round-trips exactly, and deleting a session cascades chunks/events.

- [ ] **Step 2: 运行测试并确认 DAO/Entity 未定义**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.auyang.sleepsounds.data.SleepDaoTest`
Expected if no device is connected: record the blocker; test must compile and be run once the Mate 70 or emulator is attached.

- [ ] **Step 3: 实现 entities、DAO、数据库与仓库**

Use foreign keys with `ON DELETE CASCADE`, unique `(sessionId, chunkIndex)`, `StateFlow` queries, and a suspend `replaceEvents(sessionId, events, thresholdLevel)` transaction. Use app-specific external `filesDir/sleep_sessions/<id>/full`.

- [ ] **Step 4: 编译并运行可执行的单元构建检查**

Run: `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest`
Expected: both tasks PASS.

- [ ] **Step 5: 提交数据层**

Run: `git add app/src && git commit -m "feat: persist recording sessions chunks and events"`
Expected: commit succeeds.

### Task 4: 前台分块录音与中断恢复

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/recording/SleepRecorderService.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/recording/RecorderController.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/recording/BatteryAndStorageGuard.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/recording/BatteryAndStorageGuardTest.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/com/auyang/sleepsounds/SleepSoundsApplication.kt`

**Interfaces:**
- Consumes: `SleepRepository`, session/chunk entities.
- Produces:
  - `RecorderController.start(): StartResult`, `stopAndAnalyze()`, `observeState(): StateFlow<RecorderUiState>`.
  - `RecorderUiState(sessionId, elapsedMs, inputLevel, freeBytes, batteryPercent, chunkState, message)`.
  - `BatteryAndStorageGuard.canStart(freeBytes, batteryPercent): GuardResult` and `mustStop(freeBytes, batteryPercent): StopReason?`.

- [ ] **Step 1: 写电量与空间边界单元测试**

Assert start is blocked under 1 GB or 5%, recording continues at exactly 1 GB and 5%, and stops below 500 MB or 5%; include null/unknown battery behavior as continue with warning.

- [ ] **Step 2: 运行测试并确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*BatteryAndStorageGuardTest"`
Expected: FAIL with unresolved guard types.

- [ ] **Step 3: 实现 guard 并让测试通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*BatteryAndStorageGuardTest"`
Expected: PASS for every specified boundary.

- [ ] **Step 4: 实现 MediaRecorder 分块服务**

Request audio focus, use a partial wake lock, start microphone foreground service, encode AAC-LC as specified, rotate every 10 minutes, insert chunk rows only after `release()` succeeds, and stop safely on the guard condition. Use a recursive format-compatibility probe to retry 44.1 kHz when 16 kHz fails. On unexpected mic loss, persist a gap and retry after a short backoff while service remains active.

- [ ] **Step 5: 实现会话恢复**

On service restart, load the newest `RECORDING` session, validate completed chunk files, continue chunk numbering, and expose the recovered state. Do not synthesize missing audio.

- [ ] **Step 6: 编译录音层**

Run: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
Expected: build and all non-device tests PASS.

- [ ] **Step 7: 提交录音层**

Run: `git add app/src && git commit -m "feat: record resilient ten-minute audio chunks"`
Expected: commit succeeds.

### Task 5: AAC 解码、音量包络与可恢复分析

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/audio/AudioLevelDecoder.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/audio/AmplitudeEnvelopeStore.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/analysis/AnalysisWorker.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/audio/AmplitudeEnvelopeStoreTest.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/SleepSoundsApplication.kt`

**Interfaces:**
- Consumes: `LevelFrame`, `EventDetector`, `SleepRepository`.
- Produces:
  - `fun interface PcmLevelSource { fun decode(file: File): Sequence<LevelFrame> }`
  - `class AudioLevelDecoder : PcmLevelSource` returns session-relative frames.
  - `AmplitudeEnvelopeStore.write(sessionDir, chunkIndex, frames)` and `read(sessionDir, chunkIndex): List<LevelFrame>`.
  - `AnalysisWorker.enqueue(context, sessionId)` and `AnalysisWorker.REANALYZE`.

- [ ] **Step 1: 写 30 ms 聚合与包络二进制往返测试**

Assert 480 PCM samples at 16 kHz produce one 30 ms frame, 479 samples produce no complete frame, dBFS of a full-scale square wave is approximately 0, silent input is `-96f`, and an 8-hour-offset frame retains its exact `Long` timestamp.

- [ ] **Step 2: 运行测试并确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*AmplitudeEnvelopeStoreTest"`
Expected: FAIL with unresolved envelope types.

- [ ] **Step 3: 实现包络存储并在测试中通过**

Use a versioned little-endian binary format with one `Long` timestamp and one `Float` dBFS per frame. Reject truncated files with a precise `IOException`.

- [ ] **Step 4: 实现 `AudioLevelDecoder`**

Use `MediaExtractor`/`MediaCodec`, process one chunk at a time, downmix channels, resample to 16 kHz if required, and yield 30 ms frames without retaining full-night PCM. Add each chunk's `startMs` to frame times.

- [ ] **Step 5: 实现 WorkManager 分析流程**

Set session `ANALYZING`, reuse valid envelopes, decode only missing chunks sequentially, aggregate frames, run `EventDetector`, call `replaceEvents`, then set `READY`. Catch codec/file failures, set `FAILED` with a readable message, and support retry without deleting originals.

- [ ] **Step 6: 编译分析流程**

Run: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
Expected: build and all non-device tests PASS.

- [ ] **Step 7: 提交分析流程**

Run: `git add app/src && git commit -m "feat: analyze complete recordings into sound events"`
Expected: commit succeeds.

### Task 6: 跨分块播放与片段导出

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/playback/SessionPlayback.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/playback/ClipExporter.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/playback/TimelineMapper.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/playback/TimelineMapperTest.kt`

**Interfaces:**
- Consumes: ordered `AudioChunkEntity`, `SoundEvent`.
- Produces:
  - `data class PlaybackTarget(val chunkIndex: Int, val seekMs: Long)`
  - `object TimelineMapper { fun locate(chunks, sessionMs): PlaybackTarget?; fun chunksForEvent(chunks, event): List<AudioChunkEntity> }`
  - `class SessionPlayback(context) { playFromSessionMs(chunks, sessionMs); playEvent(...); release() }`
  - `class ClipExporter { suspend fun export(sessionDir, chunks, event, destinationFile) }`.

- [ ] **Step 1: 写时间轴边界测试**

Assert exact chunk start maps to that chunk at 0 ms, one ms before maps to the previous chunk end, the first chunk boundary at 10 minutes does not skip audio, and an event crossing 20 minutes returns both chunks.

- [ ] **Step 2: 运行测试并确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*TimelineMapperTest"`
Expected: FAIL with unresolved mapper.

- [ ] **Step 3: 实现时间轴映射与 Media3 播放列表**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*TimelineMapperTest"`
Expected: PASS.

- [ ] **Step 4: 实现 M4A 事件导出**

Decode only the event interval and encode mono AAC-LC at 48 kbps into a temporary M4A; copy the result to the user-selected SAF URI. Trim PTS to event start and never modify source files. If encoding cannot start, report `ExportException` and keep the source session intact.

- [ ] **Step 5: 编译播放与导出**

Run: `.\gradlew.bat :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: 提交播放与导出**

Run: `git add app/src && git commit -m "feat: play and export events across audio chunks"`
Expected: commit succeeds.

### Task 7: 首页、录音页与会话详情

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/SleepSoundsViewModel.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/AppNavigation.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/HomeScreen.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/RecordingScreen.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/SessionScreen.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/SessionListItem.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/MainActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: repository flows, `RecorderController`, `SessionPlayback`, `ClipExporter`, `ThresholdScale`.
- Produces: complete single-activity navigation and a `SleepUiState` that exposes permission readiness, guard state, active recording, sessions, selected session, chunks, events, threshold slider value, analysis progress and one-time messages.

- [ ] **Step 1: 编写 UI 格式化边界测试**

Create `ui/UiFormattersTest.kt`; assert 59 seconds formats as `00:00:59`, 1 hour 2 minutes 3 seconds as `01:02:03`, 8-hour timestamps do not overflow, and storage uses MB/GB without negative values.

- [ ] **Step 2: 运行格式化测试并确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*UiFormattersTest"`
Expected: FAIL with unresolved formatter.

- [ ] **Step 3: 实现格式化与 ViewModel**

Request runtime permissions from the Activity, keep recorder state collected from `RecorderController`, expose session/event flows, and call repository/worker/playback only from ViewModel actions. Threshold preview recomputes from stored envelopes without decoding.

- [ ] **Step 4: 实现三个页面**

Home shows storage, battery, last session, an optional 15-second environment audition and start; permission and battery-optimization guidance is actionable. Recording shows elapsed time, input level, free storage and stop-and-analyze. Session shows full player controls, chronological event rows, threshold slider with dBFS label and live event-count preview, apply/reanalyze, export, mark `打呼噜/说梦话/其他`, and delete session actions. Include explicit empty/error/analyzing states. The environment audition is temporary and is deleted when the page closes; it is never part of a sleep session.

- [ ] **Step 5: 编译并运行全部本地测试**

Run: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL` and all tests PASS.

- [ ] **Step 6: 提交用户界面**

Run: `git add app/src && git commit -m "feat: add recording sessions and threshold review UI"`
Expected: commit succeeds.

### Task 8: 实机验证与交付说明

**Files:**
- Create: `README.md`
- Create: `docs/verification/2026-12-04-device-verification.md`
- Modify: any defects found by tests or real-device verification.

**Interfaces:**
- Consumes: complete APK.
- Produces: documented install, permission, battery-optimization and overnight validation procedure; signed debug APK path; known limitations.

- [ ] **Step 1: 运行完整自动验证**

Run: `.\gradlew.bat clean :app:assembleDebug :app:testDebugUnitTest`
Expected: clean build succeeds and every JVM test passes.

- [ ] **Step 2: 连接 Mate 70 并安装**

Run: `adb devices -l` then `adb install -r app\build\outputs\apk\debug\app-debug.apk`
Expected: device listed as `device`, install returns `Success`.

- [ ] **Step 3: 验证权限、短录音和分析**

Record a controlled 12-minute test with silence, speech and a 1.4-second pause across the 10-minute boundary. Stop, wait for `READY`, verify complete files, event count, boundary playback, threshold changes, original file hash, and paragraph export.

- [ ] **Step 4: 验证中断条件**

Simulate microphone loss and low-space guard where practical. Force-stop during a completed chunk, reopen, and verify the completed chunk is recovered and playable.

- [ ] **Step 5: 进行八小时夜间验证**

Record at least 8 hours locked, then screenshot or record battery delta, storage used, event count, analysis duration, and any gaps. Expected storage is approximately 176 MB. If the system kills recording, capture the notification and logcat reason before changing code.

- [ ] **Step 6: 写交付说明并提交**

README must state lock-screen setup, Huawei background settings, privacy behavior, storage estimate, current limitations and exact build/install commands. Commit with `git commit -m "docs: document build installation and overnight verification"`.

---

## Plan Self-Review

- **Spec coverage:** Tasks 1–8 cover build, permissions, complete chunked recording, recovery, storage/retention, adjustable threshold, event analysis, playback, export, privacy, deletion, and overnight verification.
- **Type consistency:** `LevelFrame`, `SoundEvent`, `SoundEventEntity.userLabel`, `AudioChunkEntity`, `TimelineMapper`, `RecorderController` and `AnalysisWorker` signatures are defined where first produced and referenced consistently later.
- **Review focus coverage:** Task 2 tests cross-chunk event timing; Task 3 tests 8-hour precision and cascading deletion; Task 4 tests interruption recovery and guard boundaries; Task 5 tests envelope precision; Task 6 tests chunk-boundary playback mapping; Task 8 exercises real-device failure paths.
