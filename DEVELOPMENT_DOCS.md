# DailyFlow (日记清单) · 项目结构与功能说明 (v2.6)

## 一、 核心功能模块

1. **每日任务清单 (`TasksScreen`)**
   - 支持待办标题、详细备注、截止时间、定时通知提醒（`AlarmManager` + 锁屏强提醒 `ReminderAlertActivity`）、高/中/低优先级与持久化自定义标签（`TagPrefs`）。
   - 支持按任务开关是否展示在锁屏任务浮窗（`showOnLockScreen`），顶部面板实时展示「浮窗任务未完成数 / 非浮窗任务未完成数」。
   - 全页统一滚动列表与删除二次确认防误触；编辑弹窗支持持久草稿自动保存与恢复（`DraftStorage`）。
2. **锁屏任务浮现 (`lockscreen/`)**
   - `LockScreenTaskManager` + `LockScreenTaskService`（`specialUse` 前台服务）+ `LockScreenBootReceiver` 提供锁屏常驻通知条与亮屏自动浮窗。
   - 仅展示明确勾选「显示在锁屏浮窗」的未完成待办任务（隔离日记和记账数据），完成任务前需二次确认；在锁屏快捷新增的任务默认加入浮窗。
3. **随手记账 (`AccountingScreen`)**
   - 支持支出/收入/内部转账、多账户资产余额校准、总资产隐私隐藏、分类月度预算与超支预警。
   - 记账弹窗配备专属自定义数字键盘（`0-9`、`.`、`+`、`-`、`(备注)`），支持 `10+20(午餐)+30.5` 多笔分项备注自动拆账，以及不影响当前账户余额的「补账模式（`isBackfill`）」。
   - 删除账目前弹窗二次确认，并说明对账户余额/统计的影响。
4. **成长日历 (`GrowthCalendarScreen`)**
   - 月历打卡视图与每日努力评分、学习/产出/锻炼及复盘记录。
5. **随心日记 (`DiaryScreen`) & 隐私密码锁 (`SecurityManager`)**
   - 纯文字随笔日记，支持心情、天气、持久化自定义标签、删除二次确认、单篇隐私加密与持久化草稿自动保存恢复。
   - 支持 4~16 位数字或字符隐私密码（SHA-256 加盐哈希），支持整机锁定或仅锁加密日记模式。
6. **可扩展模块与单文件备份迁移 (`ModuleRegistry` + `FileHelper`)**
   - 所有业务模块接入统一 `ModuleRegistry` 与 JSON 序列化迁移格式（`schemaVersion = 5`，Room `DB v7`，兼容导入 v1~v4 历史备份）。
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
│   ├── db/                          # Room 数据库 (v7) 与各模块 DAO / Migrations
│   ├── model/                       # TaskItem, AccountingRecord, GrowthLog, DiaryEntry, ModuleRecordEntity
│   ├── repository/                  # 仓库层与 ModuleDataHandlers
│   └── security/SecurityManager.kt  # 4~16 位加盐 SHA-256 隐私锁
├── lockscreen/                      # 锁屏常驻通知条、亮屏服务、开机自启与浮窗界面
├── receiver/TaskReminderReceiver.kt # 定时任务提醒接收器
├── ui/
│   ├── activity/ReminderAlertActivity.kt
│   ├── components/                  # 专属记账键盘弹窗、任务/日记草稿编辑器、LockScreen 等
│   ├── screens/                     # Tasks, Accounting, GrowthCalendar, Diary, SyncSettings (含版本进化史)
│   ├── theme/                       # Material 3 主题与配色
│   └── viewmodel/MainViewModel.kt   # 统一状态管理与单文件导入导出
└── util/
    ├── AmountExpressionParser.kt    # 10+20(午餐)+30.5 分项备注拆账解析器
    ├── DraftStorage.kt              # 任务/日记持久化自动草稿存储
    ├── FileHelper.kt                # JSON 备份编解码 (schema v5)、Download/DailyFlow 存储与自动快照同步
    ├── ReminderScheduler.kt         # AlarmManager 定时提醒调度
    └── TagPrefs.kt                  # 持久化自定义标签管理
```
