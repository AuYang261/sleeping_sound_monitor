# 睡眠波形编辑器 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在会话详情中加入可缩放、可平移、可拖动音量阈值线的波形视图，只播放当前阈值命中的连续声音事件，自动保存参数，并支持按钮切换横屏。

**Architecture:** ViewModel 从现有 30 ms 包络文件加载压缩时间线数组，Compose Canvas 按当前视口降采样绘制从底部向上的单侧包络；事件预览由同一阈值检测器实时生成，Media3 播放器把命中事件的片段拼成连续播放列表。横屏切换由 Activity orientation API 控制，竖屏和横屏使用不同布局密度。

**Tech Stack:** Kotlin、Jetpack Compose Canvas/gesture APIs、Media3、Room、JUnit、Android Lint。

**Spec:** `docs/superpowers/specs/2026-12-05-waveform-editor-design.md`

## Global Constraints

- 波形数据来自现有 `AmplitudeEnvelopeStore`，不重新编码或改写原始 M4A。
- 显示 30 ms RMS/dBFS 包络的单侧波形，不显示有符号 PCM。
- 不提供“播放完整原声”。
- 播放按时间顺序播放所有命中事件，自动跳过事件之间的静音。
- 连续声音间隔阈值保持 `0–30 秒`、步进 `0.1 秒`、默认 `5 秒`。
- 缩放下限窗口为 30 秒，最大范围为整个会话。
- 横屏按钮进入/退出横屏；横屏必须同时显示大波形和主要控制。
- 停止拖动约 600 ms 后自动保存检测参数，不显示“应用并重新分析”按钮。
- 播放和暂停使用同一个切换按钮。
- 播放时每 100 ms 更新波形播放头，并按原始会话时间映射跨分块位置。
- 播放头支持横向拖动；拖动后使用同一段映射把会话时间定位到过滤播放队列。

## Review Focus

- 8 小时包络下绘制只处理可见时间范围，手势仍保持流畅。
- 极限缩放和边界平移不会产生负时间、零宽窗口或索引越界。
- 阈值线在拖动时与波形 dBFS 坐标一致，预览事件和播放使用同一参数。
- 多个命中事件播放时无静音停顿，也不会跳错分块。
- 横屏切换后选中会话、阈值草稿和音频播放器状态不会丢失。

---

### Task 1: 波形数据与视口数学

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/waveform/WaveformData.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/waveform/WaveformViewport.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/waveform/WaveformViewportTest.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/waveform/WaveformDataTest.kt`

**Interfaces:**
- Consumes: `LevelFrame`.
- Produces:
  - `class WaveformData(val timesMs: LongArray, val levelsDbfs: FloatArray)` with sorted-time validation.
  - `data class WaveformViewport(val startMs: Long, val endMs: Long)`.
  - `WaveformViewport.full(durationMs)`, `zoom(totalDurationMs, scale, focusFraction, minWindowMs=30_000)`, `pan(totalDurationMs, deltaMs)`.
  - `WaveformData.visibleIndexRange(startMs, endMs): IntRange`.

- [ ] **Step 1: 写失败测试**

Assert full view starts at zero, 30-second minimum zoom clamps at both ends, focal-point zoom keeps the touched timestamp stable, panning clamps to recording bounds, and binary search returns the first/last visible sample for an 8-hour long timeline.

- [ ] **Step 2: Run tests and confirm failure**

Run: `gradle :app:testDebugUnitTest --tests "*Waveform*"`
Expected: compile failure because waveform types do not exist.

- [ ] **Step 3: Implement waveform arrays and viewport math**

Use `Long` millis, validate equal array lengths and ascending timestamps, and use binary search for visible ranges.

- [ ] **Step 4: Run tests**

Run: `gradle :app:testDebugUnitTest --tests "*Waveform*"`
Expected: PASS.

- [ ] **Step 5: Commit**

Run: `git add app/src/main/java/com/auyang/sleepsounds/waveform app/src/test/java/com/auyang/sleepsounds/waveform && git commit -m "feat: add waveform timeline math"`

### Task 2: 波形加载与实时事件预览

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/waveform/WaveformLoader.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SleepSoundsViewModel.kt`
- Test: `app/src/test/java/com/auyang/sleepsounds/waveform/WaveformLoaderTest.kt`

**Interfaces:**
- Consumes: `SleepRepository.sessionDirectory`, `AmplitudeEnvelopeStore`, `AudioChunkEntity`, `EventDetector`.
- Produces:
  - `class WaveformLoader { suspend fun load(sessionDir, chunks): WaveformData }`.
  - `SleepUiState.waveform: WaveformData?`
  - `SleepUiState.waveformLoading: Boolean`
  - `SleepUiState.previewEvents: List<SoundEvent>`

- [ ] **Step 1: Write failing loader test**

Build three envelope files with non-contiguous session times and assert the merged arrays retain exact timestamps, sorted order and expected levels.

- [ ] **Step 2: Run and confirm failure**

Run: `gradle :app:testDebugUnitTest --tests "*WaveformLoaderTest"`
Expected: unresolved `WaveformLoader`/`WaveformData`.

- [ ] **Step 3: Implement loader and ViewModel loading**

Load one envelope file at a time on `Dispatchers.IO`, cancel stale loads when switching sessions, and keep preview recomputation on the same envelope data.

- [ ] **Step 4: Expose preview events**

Change preview detection to store `previewEvents: List<SoundEvent>` as well as its count. Threshold and continuous-gap changes recompute both.

- [ ] **Step 5: Run tests**

Run: `gradle :app:testDebugUnitTest --tests "*Waveform*"`
Expected: PASS.

- [ ] **Step 6: Commit**

Run: `git add app/src && git commit -m "feat: load waveform envelopes for session review"`

### Task 3: 可缩放波形 Canvas 与阈值线

**Files:**
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/WaveformEditor.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SessionScreen.kt`
- Test: `app/src/test/java/com/auyang/sleepsounds/ui/WaveformScaleTest.kt`

**Interfaces:**
- Consumes: `WaveformData`, `WaveformViewport`, `SoundEvent`, `thresholdDb`.
- Produces:
  - `object WaveformScale { fun dbfsToY(dbfs, heightPx): Float; fun yToDbfs(y, heightPx): Float }`
  - `@Composable WaveformEditor(...)` with pan, pinch zoom, threshold drag, event highlighting and time labels.
  - `SessionScreen` replaces the volume slider with the waveform threshold line while retaining the continuous interval slider.

- [ ] **Step 1: Write failing scale tests**

Assert `0 dBFS` maps to top, `-70 dBFS` maps to bottom, and Y→dBFS→Y round-trips for the waveform height.

- [ ] **Step 2: Run and confirm failure**

Run: `gradle :app:testDebugUnitTest --tests "*WaveformScaleTest"`
Expected: unresolved `WaveformScale`.

- [ ] **Step 3: Implement waveform scale and Canvas**

Downsample the visible time range into pixel columns using peak magnitude. Draw mirrored bars, event highlight regions, time ticks and a draggable threshold line.

- [ ] **Step 4: Implement gestures**

Pinch changes window width around the gesture focal time; horizontal drag pans; vertical drag on the threshold-line handle changes threshold. Clamp viewport to session bounds.

- [ ] **Step 5: Integrate into SessionScreen**

Place the waveform at the top of the detection section. Remove the old volume slider. Keep preview count and dirty state below the waveform.

- [ ] **Step 6: Compile and run tests**

Run: `gradle :app:assembleDebug :app:testDebugUnitTest --tests "*Waveform*"`
Expected: PASS.

- [ ] **Step 7: Commit**

Run: `git add app/src && git commit -m "feat: add interactive waveform editor"`

### Task 4: 按阈值连续播放、移除完整原声与横屏布局

**Files:**
- Modify: `app/src/main/java/com/auyang/sleepsounds/playback/SessionPlayback.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SleepSoundsViewModel.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SessionScreen.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/AppNavigation.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/MainActivity.kt`
- Test: `app/src/test/java/com/auyang/sleepsounds/ui/AnalysisButtonPolicyTest.kt`

**Interfaces:**
- Consumes: current `previewEvents`, ordered chunks.
- Produces:
  - `SessionPlayback.playEvents(chunks, events)`.
  - `SleepSoundsViewModel.playFilteredEvents()`.
  - `SleepSoundsViewModel.pausePlayback()`.
  - `onToggleOrientation` callback from Activity.
  - No full-recording playback method or button.
  - `SleepUiState.playheadMs: Long?` and `SessionPlayback.currentSessionTimeMs()`.

- [ ] **Step 1: Write failing playback ordering test**

Extract event-to-media-item range mapping into a pure helper. Assert two events with a silent gap produce clips in chronological order and omit the gap, and that a 1,000 ms player position inside a clip starting at chunk 600,000 + local 5,000 maps to session time 606,000.

- [ ] **Step 2: Run and confirm failure**

Run: `gradle :app:testDebugUnitTest --tests "*FilteredPlayback*"`
Expected: unresolved helper.

- [ ] **Step 3: Implement filtered playback queue**

Create clipped media items for every event and call `player.setMediaItems(items)` so ExoPlayer advances automatically after each event.

- [ ] **Step 4: Remove full-recording playback**

Delete `playFullRecording`, the full playback button and unused controller methods while retaining complete files on disk.

- [ ] **Step 5: Implement landscape toggle**

Add a header icon in SessionScreen. The Activity toggles between sensor-landscape and sensor-portrait. In landscape use a row layout: waveform fills the left side; interval slider, preview and apply button fill the right side.

- [ ] **Step 6: Add the playback head**

Pass `playheadMs` into the portrait and landscape waveform editors, draw a high-contrast vertical line, and recenter the viewport when the playhead moves outside a zoomed view.

- [ ] **Step 7: Run full verification**

Run: `gradle clean :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`
Expected: build success, all tests pass, lint 0 errors.

- [ ] **Step 8: Commit**

Run: `git add app/src && git commit -m "feat: add filtered waveform playback and landscape mode"`

### Task 5: 文档与交付

**Files:**
- Modify: `README.md`
- Modify: `docs/guides/user-guide.md`
- Modify: `docs/verification/2026-12-04-device-verification.md`

**Interfaces:**
- Consumes: final APK.
- Produces: updated screenshots and usage instructions.

- [ ] **Step 1: Update documentation**

Document waveform gestures, draggable threshold line, filtered auto-advance playback, interval slider and landscape toggle. Remove full-recording playback instructions.

- [ ] **Step 2: Run final build and tests**

Run: `gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`
Expected: PASS.

- [ ] **Step 3: Commit**

Run: `git add README.md docs && git commit -m "docs: document waveform editor"`
