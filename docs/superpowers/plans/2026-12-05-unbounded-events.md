# 连续声音事件实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 移除 60 秒事件上限，增加默认 5 秒、最大 30 秒的连续声音间隔阈值，并把两个分析按钮合并为一个。

**Architecture:** 在现有 Room 会话模型中加入 `continuousSoundGapMs`，Room 从版本 2 迁移到版本 3；事件检测器直接返回无长度上限的合并事件；会话详情根据参数是否修改、分析状态和分析错误动态显示唯一分析按钮。

**Tech Stack:** Kotlin 2.0.21、Compose Material 3、Room/KSP、WorkManager、JUnit/Robolectric、Mate 70 实机。

**Spec:** `docs/superpowers/specs/2026-12-05-unbounded-events-design.md`

## Global Constraints

- 连续声音间隔阈值范围 `0–30 秒`，步进 `0.1 秒`，默认 `5 秒`。
- 事件没有最大时长限制。
- 两个检测参数均按会话保存。
- 只有一个分析按钮；分析中禁用，避免重复提交。
- 原始录音不可因参数调整而改写。
- 旧会话迁移后 `continuousSoundGapMs = 5000`。

## Review Focus

- 连续数小时的高于阈值声音只生成一个事件，且不溢出时间戳。
- 间隔刚好 5.0 秒时合并，5.1 秒时拆分。
- 参数修改后只触发一次分析；分析中再次点击不会创建重复工作。
- 旧版数据库升级后仍能读取已有会话、分块和事件。
- 长事件播放和 M4A 导出不会因时长增加而丢样本。

---

### Task 1: 数据模型与 Room 迁移

**Files:**
- Modify: `app/src/main/java/com/auyang/sleepsounds/data/Entities.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/data/SleepDao.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/data/AppDatabase.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/data/SleepRepository.kt`
- Test: `app/src/test/java/com/auyang/sleepsounds/data/SleepDaoTest.kt`

**Interfaces:**
- Consumes: existing session/event schema.
- Produces: `SleepSessionEntity.continuousSoundGapMs: Long = 5_000`; `SleepDao.updateDetectionSettings(sessionId, thresholdLevel, continuousSoundGapMs)`; `SleepRepository.updateDetectionSettings(...)`.

- [ ] **Step 1: 写失败测试**

Assert a new session defaults to 5,000 ms; assert both detector settings update together and survive a fresh DAO read.

- [ ] **Step 2: 运行并确认失败**

Run: `gradle :app:testDebugUnitTest --tests "*SleepDaoTest"`
Expected: compile failure because `continuousSoundGapMs` and `updateDetectionSettings` do not exist.

- [ ] **Step 3: 实现字段、DAO 更新、Repository 方法和版本 2→3 迁移**

Migration SQL: `ALTER TABLE sleep_sessions ADD COLUMN continuousSoundGapMs INTEGER NOT NULL DEFAULT 5000`.

- [ ] **Step 4: 运行测试**

Run: `gradle :app:testDebugUnitTest --tests "*SleepDaoTest"`
Expected: PASS.

- [ ] **Step 5: 提交**

Run: `git add app/src app/schemas && git commit -m "feat: persist continuous sound gap settings"`

### Task 2: 无长度上限的事件检测

**Files:**
- Modify: `app/src/main/java/com/auyang/sleepsounds/audio/EventDetector.kt`
- Modify: `app/src/test/java/com/auyang/sleepsounds/audio/EventDetectorTest.kt`

**Interfaces:**
- Consumes: `DetectionConfig`.
- Produces: `DetectionConfig(frameMs=30, onsetFrames=10, mergeGapMs=5_000, leadMs=2_000, tailMs=1_500)` with no `maxEventMs`.

- [ ] **Step 1: 写失败测试**

Assert 130 seconds of uninterrupted sound produces one event; 4,900 ms quiet merges; 5,100 ms quiet splits; a multi-hour timestamp stays exact.

- [ ] **Step 2: 运行并确认失败**

Run: `gradle :app:testDebugUnitTest --tests "*EventDetectorTest"`
Expected: current 60-second split and 1.5-second default produce incorrect counts.

- [ ] **Step 3: 删除 `maxEventMs`、`split` 和 60 秒限制**

Return each padded merged event directly. Keep missing-audio discontinuity handling and peak calculation.

- [ ] **Step 4: 运行测试**

Run: `gradle :app:testDebugUnitTest --tests "*EventDetectorTest"`
Expected: PASS.

- [ ] **Step 5: 提交**

Run: `git add app/src/main/java/com/auyang/sleepsounds/audio app/src/test/java/com/auyang/sleepsounds/audio && git commit -m "feat: keep continuous sound as one event"`

### Task 3: 双参数预览与单一分析按钮

**Files:**
- Modify: `app/src/main/java/com/auyang/sleepsounds/analysis/AnalysisWorker.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SleepSoundsViewModel.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/SessionScreen.kt`
- Modify: `app/src/main/java/com/auyang/sleepsounds/ui/AppNavigation.kt`
- Create: `app/src/main/java/com/auyang/sleepsounds/ui/AnalysisButtonPolicy.kt`
- Create: `app/src/test/java/com/auyang/sleepsounds/ui/AnalysisButtonPolicyTest.kt`

**Interfaces:**
- Consumes: persisted `thresholdLevel`, `continuousSoundGapMs`, session state and preview support.
- Produces: `SleepUiState.continuousSoundGapMs: Long`; `SleepUiState.settingsDirty: Boolean`; `SleepSoundsViewModel.setContinuousSoundGapMs(Long)`; `SleepSoundsViewModel.applyDetectionSettingsAndAnalyze()`; `AnalysisButtonPolicy.label(sessionState, settingsDirty): String` and `enabled(sessionState): Boolean`.

- [ ] **Step 1: 写失败测试**

Assert labels: dirty=`应用并重新分析`, failed and clean=`重试分析`, analyzing=`正在分析…`, ready and clean=`重新分析`; button disabled only while analyzing.

- [ ] **Step 2: 运行并确认失败**

Run: `gradle :app:testDebugUnitTest --tests "*AnalysisButtonPolicyTest"`
Expected: unresolved policy.

- [ ] **Step 3: 实现策略、状态和 ViewModel 单一动作**

Preview and analysis use both current parameters. Apply updates both Room columns in one call, then enqueues exactly one `REPLACE` work request.

- [ ] **Step 4: 更新界面**

Rename the gap control to `连续声音间隔阈值`; use slider `0..30000` ms with `steps=299`; remove the second analysis button; show dirty state and dynamic single button.

- [ ] **Step 5: 编译并运行 UI/分析测试**

Run: `gradle :app:assembleDebug :app:testDebugUnitTest --tests "*AnalysisButtonPolicyTest" --tests "*SessionSelectionPolicyTest"`
Expected: PASS.

- [ ] **Step 6: 提交**

Run: `git add app/src && git commit -m "feat: unify sound detection controls"`

### Task 4: 文档、自动验证与 Mate 70 回归

**Files:**
- Modify: `README.md`
- Modify: `docs/guides/user-guide.md`
- Modify: `docs/guides/images/session.png`
- Modify: `docs/verification/2026-12-04-device-verification.md`

**Interfaces:**
- Consumes: final APK and UI.
- Produces: updated user instructions and device evidence.

- [ ] **Step 1: 更新文档和标注截图**

Replace 60-second explanations with no-limit behavior; document 0–30 second gap control and single dynamic button.

- [ ] **Step 2: 完整自动验证**

Run: `gradle clean :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`
Expected: build success, all tests pass, lint 0 errors.

- [ ] **Step 3: 安装到 Mate 70 并回归**

Verify continuous >60 second event, 5.0/5.1 second gap behavior, both slider persistence, single-button labels, playback and export.

- [ ] **Step 4: 提交**

Run: `git add README.md docs && git commit -m "docs: document continuous event detection"`
