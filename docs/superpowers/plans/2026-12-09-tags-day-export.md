# 录音标签与按天导出 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 支持录音时间点命名标签、标签跳转与主页筛选，并按日期把每次录音导出为独立 M4A。

**Architecture:** Room v5 新增 `recording_tags`；ViewModel 合并会话标签和全局已标记会话 ID；波形顶部渲染标签覆盖层并复用播放定位；导出通过 SAF 目录树和现有 MediaExtractor/MediaMuxer 全分块封装。

**Tech Stack:** Kotlin、Jetpack Compose、Room、Media3、MediaExtractor/MediaMuxer、DocumentFile、JUnit/Robolectric。

**Spec:** `docs/superpowers/specs/2026-12-09-tags-day-export-design.md`

## Global Constraints

- 不修改原始录音文件。
- 每次录音导出为一个 M4A，不把同一天多次录音拼成单文件。
- 日期按录音开始时间的本地日期归属。
- 标签名默认“标签N”，用户可编辑；删除会话级联删除标签。
- 保持已有睡眠分期 v4 数据与界面。

## Review Focus

- 删除会话时标签不残留。
- 标签定位发生在尚未播放、暂停和已播完三种状态。
- 同一秒多个标签不导致崩溃，至少可分别点击。
- 导出目录不可写、分块缺失或格式不一致时报告失败，不破坏原文件。
- 筛选含标签录音时标签最后一条被删除会立即隐藏会话。

---

### Task 1: Room v5 标签数据层

**Files:** `data/Entities.kt`, `data/AppDatabase.kt`, `data/SleepDao.kt`, `data/SleepRepository.kt`, `app/schemas/.../5.json`

**Interfaces:** `RecordingTagEntity`, `observeTags(sessionId)`, `observeTaggedSessionIds()`, `insertTag()`, `deleteTag()`, `renameTag()`

- [ ] 写 DAO/Robolectric 测试验证标签读写、过滤 ID 和会话级联删除。
- [ ] 运行测试确认失败。
- [ ] 实现实体、v4→v5 迁移和 Repository 包装。
- [ ] 跑测试并提交。

### Task 2: 标签状态与命名策略

**Files:** `ui/SleepSoundsViewModel.kt`, `ui/TagNaming.kt`, tests

**Interfaces:** `addTagAtPlayhead(name)`, `jumpToTag(timeMs)`, `toggleTaggedFilter()`, `SleepUiState.tags`, `taggedSessionIds`, `onlyTaggedSessions`

- [ ] 测试默认名称取最小可用“标签N”，自定义名称去除空白。
- [ ] 失败后实现命名和 ViewModel 标签流。
- [ ] 验证尚未开始播放时先定位再播放，暂停/播完状态可定位。
- [ ] 跑测试并提交。

### Task 3: 回听界面标签交互

**Files:** `ui/WaveformEditor.kt`, `ui/SessionScreen.kt`, `ui/WaveformLandscapeScreen.kt`, `ui/AppNavigation.kt`

**Interfaces:** `WaveformTag(id, timeMs, name)`, `onTagClick(timeMs)`, “打标签”按钮与命名对话框

- [ ] 先写标签投影数学测试，验证缩放/平移后标签命中点和点击时间。
- [ ] 实现波形顶部标签覆盖层、点击跳转、当前播放时间创建标签和改名对话框。
- [ ] 跑测试并提交。

### Task 4: 每次录音完整 M4A 导出

**Files:** `playback/ClipExporter.kt`, `playback/DayExportPlanner.kt`, tests

**Interfaces:** `ClipExporter.exportSession(sessionDir,chunks,fileName,destinationFile)`, `DayExportPlanner.sessionsForDate(...)`, `dayExportFileName(...)`

- [ ] 测试按本地日期选择会话、文件名和空日期拒绝。
- [ ] 测试全部分块时间戳映射及格式不兼容错误。
- [ ] 实现日期筛选、全录音封装和 SAF 多文件写入器。
- [ ] 跑测试并提交。

### Task 5: 主页筛选与导出入口

**Files:** `ui/HomeScreen.kt`, `ui/AppNavigation.kt`, `ui/SleepSoundsViewModel.kt`, docs

- [ ] 实现“仅看有标签”筛选和空结果提示。
- [ ] 实现日期选择器、目录选择器及逐会话导出，成功后提示文件数和失败数。
- [ ] 更新使用文档并运行全量构建、测试、Lint。
- [ ] 提交、打标签、推送，并安装到可用设备。
