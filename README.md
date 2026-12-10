# DailyFlow（日记清单）

一款基于 **Kotlin + Jetpack Compose + Material 3 + Room** 的离线优先个人效率与生活记录 Android 应用，集成 **每日任务清单、锁屏任务浮窗、智能记账本、成长日历、随心加密日记** 以及 **单文件 JSON 备份迁移中心**。

> 当前版本：**v2.9**（`versionCode = 16` · `Room DB v10` · `Backup Schema v8`）

---

## 核心特性

- **课程大计划与每日任务清单**：顶部支持切换**「大计划」视图**（按课程或长期目标归类，点开即可按**有截止日待办 / 无截止日待定 / 已完成**三组总览）、支持**一次性 / 每天打卡（跨天自动重置）/ 每周循环**三种周期并记录连续打卡天数（🔥 连击数）、**固定每日/每周星期提醒**、卡片内直接展开勾选子任务、**临近截止自动高亮与可选自动推送锁屏浮窗**、预设学习科目标签与可增删自定义标签及草稿自动保存。
- **锁屏任务浮窗**：支持常驻通知条与亮屏自动浮窗（隔离日记与账本隐私），展示手动勾选及开启「临期自动推送」的临近截止待办，支持在锁屏快速新增待办及完成二次确认。
- **随手记账本**：内置专属计算键盘（支持 `10+20(午餐)+30.5` 分项备注拆账）、**AA 拼单模式**（支持精确对半/多人分摊/手动实收并同步更新双账户余额）、补账模式（计入统计但不扣减现有余额）、多账户校准、分类预算预警与资产隐藏。
- **成长日历与随心日记**：每日状态打卡、心情与天气记录、持久草稿自动恢复、单篇加密锁定与 4~16 位加盐 SHA-256 应用锁。
- **单文件全局备份与版本进化史**：一键导出/导入单一 `.json` 文件并自动同步到 `Download/DailyFlow/`（完整保留大计划与任务关联关系）；设置页内置版本进化史记录。

---

## 目录说明

- `app/`：Android 应用源码、资源与单元测试（`src/test/` 下含 Robolectric 测试）
- `DEVELOPMENT_DOCS.md`：详细的模块说明与代码目录架构
- `.env.example`：环境变量模板（本地私密配置可复制为 `.env`，勿提交 `.env`）
- `.github/workflows/android-ci.yml`：GitHub Actions 自动构建与单测检查
- `.github/workflows/release-apk.yml`：GitHub Releases 一键自动打包发布工作流

---

## 本地构建与测试

### 1. 运行单元测试
```bash
./gradlew :app:testDebugUnitTest
```

### 2. 打 Debug 安装包
若本地仓库根目录尚无 `debug.keystore`，先生成一把调试密钥：
```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
./gradlew :app:assembleDebug
```
输出路径：`app/build/outputs/apk/debug/app-debug.apk`

### 3. 打 Release 正式签名包
请将自己的正式签名文件（例如 `my-upload-key.jks`）妥善保管在本地或 CI Secrets 中（**不要提交进 Git**），然后执行：
```bash
export KEYSTORE_PATH="$PWD/my-upload-key.jks"
export STORE_PASSWORD="你的密码"
export KEY_PASSWORD="你的密码"
./gradlew :app:assembleRelease
```
输出路径：`app/build/outputs/apk/release/app-release.apk`

---

## GitHub 自动发版（自动发布 Releases）

仓库已内置 `.github/workflows/release-apk.yml`：
1. **推送代码自动发布**：每次将代码推送或同步到 `main` / `master` 分支（或推送 `v*` 标签、或在 GitHub **Actions -> Release DailyFlow APK -> Run workflow** 手动触发）时，都会自动读取 `app/build.gradle.kts` 中的版本号、运行单元测试、打包 APK 并发布/更新到 GitHub **Releases**（标记为 Latest）。
2. **可选正式签名**：在仓库 **Settings -> Secrets and variables -> Actions** 中添加以下 3 个 Secret，即可自动产出正式签名版 APK（未配置时默认产出 Debug 测试包）：
   - `KEYSTORE_BASE64`：`base64 -w 0 my-upload-key.jks` 的输出内容
   - `STORE_PASSWORD`：密钥库密码
   - `KEY_PASSWORD`：密钥别名密码
