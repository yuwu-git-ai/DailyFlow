# DailyFlow (日记清单) · 项目结构与功能说明 (v2.9)

## 一、 核心功能模块

1. **课程大计划与每日任务清单 (`TasksScreen` + `PlanComponents`)**
   - **课程 / 长期大计划 (`TaskPlanEntity`)**：顶部支持切换「每日待办 / 大计划」视图；点开某个大计划进入总览详情页，自动将下属任务分组为**「有截止日待办」「无截止日待定」「已完成」**三组，方便在学期初提前录入小组作业、课程报告与考试节点。
   - **三类重复周期 (`TaskRepeatType`: 一次性 / 每天打卡 / 每周循环)**：
     - **每天打卡 (`DAILY`)**：适合每日运动、阅读、背单词等习惯；跨天零点自动重置任务与子任务为未完成，并累计连续打卡天数（`streakCount`，断签自动清零）。
     - **每周循环 (`WEEKLY`)**：适合每周作业；支持按科目标签一键全选「布置新一周」（换周自动重置主/子任务、顺延 7 天、可顺手改本周备注与截止日），同时记录连续完成周数。
   - **固定周期提醒与临期高亮**：支持设置每天固定时刻或每周固定星期几循环提醒（`AlarmManager` 自动续订下一周期，已打卡则跳过）；临近 72 小时或已逾期自动高亮倒计时徽章，并支持开启 `autoPinOnDue` 临期自动推上锁屏浮窗。
   - 支持**任务内多子任务拆分（卡片可直接展开勾选并展示进度条）**、高/中/低优先级与**预设学习科目标签**+ 可增删持久化自定义标签（`TagPrefs`），以及持久化自动草稿（`DraftStorage`）。
2. **锁屏任务浮现 (`lockscreen/`)**
   - `LockScreenTaskManager` + `LockScreenTaskService`（`specialUse` 前台服务）+ `LockScreenBootReceiver` 提供锁屏常驻通知条、亮屏自动浮窗及开机自启闹钟恢复。
   - 通过 `TaskItem.shouldDisplayOnLockScreen()` 统一筛选：展示手动勾选「显示在锁屏浮窗」或开启「临期自动推上锁屏」且已临近截止/逾期的未完成待办（隔离日记和记账数据）。
3. **随手记账 (`AccountingScreen`)**
   - 支持支出/收入/内部转账、多账户资产余额校准、总资产隐私隐藏、分类月度预算与超支预警。
   - 记账弹窗配备专属自定义数字键盘（`0-9`、`.`、`+`、`−`、`(备注)`），支持 `10+20(午餐)+30.5` 多笔分项备注自动拆账、**AA 拼单模式**（`isAaMode`：一账户垫付、另一账户收他人转回，支持精确对半/多人分摊或手动实收，计为一笔净支出并同步更新双账户余额）以及不影响当前账户余额的「补账模式（`isBackfill`）」。
   - 删除账目前弹窗二次确认，并说明对账户余额/统计的影响。
4. **成长日历 (`GrowthCalendarScreen`)**
   - 月历打卡视图与每日努力评分、学习/产出/锻炼及复盘记录（仅联动成长记录、当日日记与收支，不展示待办完成列表）。
5. **随心日记 (`DiaryScreen`) & 隐私密码锁 (`SecurityManager`)**
   - 纯文字随笔日记，支持心情、天气、可增删持久化自定义标签、删除二次确认、单篇隐私加密与持久化草稿自动保存恢复。
   - 支持 4~16 位数字或字符隐私密码（SHA-256 加盐哈希），支持整机锁定或仅锁加密日记模式。
6. **可扩展模块与单文件备份迁移 (`ModuleRegistry` + `FileHelper`)**
   - 所有业务模块接入统一 `ModuleRegistry` 与 JSON 序列化迁移格式（`schemaVersion = 8`，Room `DB v10`，兼容导入 v1~v7 历史备份，并在导入时自动重映射 `planId`）。
   - 支持导出单个 `.json` 文件至 `Download/DailyFlow/` 或 SAF 另存为，并支持预览后合并导入或覆盖恢复。
   - 数据变动时自动维护沙盒快照 `daily_flow_autobackup.json` 与外部同步备份 `Download/DailyFlow/DailyFlow_AutoLatest.json`。
   - 设置页底部提供「版本进化史」卡片，记录各版本迭代内容。

---

## 二、 代码目录结构

```text
app/src/main/java/com/example/
├── DailyFlowApplication.kt          # 应用入口、模块注册、通知渠道与冷启动灾备恢复
├── MainActivity.kt                  # 主容器、导航、导入导出与编辑弹窗协调
├── core/module/ModuleFramework.kt   # 可扩展模块注册表与统一数据迁移接口
├── data/
│   ├── db/                          # Room 数据库 (v10) 与各模块 DAO / Migrations
│   ├── model/                       # TaskItem (+TaskSubtask), TaskPlanEntity, AccountingRecord, GrowthLog, DiaryEntry, ModuleRecordEntity
│   ├── repository/                  # 仓库层与 ModuleDataHandlers
│   └── security/SecurityManager.kt  # 4~16 位加盐 SHA-256 隐私锁
├── lockscreen/                      # 锁屏常驻通知条、亮屏服务、开机自启与浮窗界面
├── receiver/TaskReminderReceiver.kt # 定时与固定周期循环任务提醒接收器
├── ui/
│   ├── activity/ReminderAlertActivity.kt
│   ├── components/                  # PlanComponents, 专属记账键盘弹窗, 任务/日记草稿编辑器, LockScreen 等
│   ├── screens/                     # Tasks, TaskItemCard, Accounting, GrowthCalendar, Diary, SyncSettings (含版本进化史)
│   ├── theme/                       # Material 3 主题与配色
│   └── viewmodel/MainViewModel.kt   # 统一状态管理与单文件导入导出
└── util/
    ├── AmountExpressionParser.kt    # 10+20(午餐)+30.5 分项备注拆账解析器
    ├── DraftStorage.kt              # 任务/日记持久化自动草稿存储
    ├── FileHelper.kt                # JSON 备份编解码 (schema v8)、Download/DailyFlow 存储与自动快照同步
    ├── ReminderScheduler.kt         # AlarmManager 定时与每日/每周固定周期提醒调度
    └── TagPrefs.kt                  # 持久化自定义标签管理
```

