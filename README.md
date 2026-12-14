# 归仓 · Guicang

![归仓](assets/banner.png)

> 把分享来的文件，稳稳收进下载目录。

一个极轻量的 Android 工具：在任意应用里分享或打开文件，选择「归仓」，文件就会按来源应用的包名保存到系统下载目录。零权限、不联网、无后台驻留。

## 简介

Android 的分享面板通常只提供「发送到某个应用」，很少提供「直接保存到下载目录」。归仓补上这一步：在任意应用里分享或打开文件，选择「归仓」，文件就会按来源应用的包名归档。

它只做这一件事，因此可以保持得很小：约 64 KB，没有权限申请，没有网络请求，也没有常驻组件。

## 功能

- 注册为系统分享目标（`ACTION_SEND`、`ACTION_SEND_MULTIPLE`）和打开方式（`ACTION_VIEW`），支持任意 MIME 类型。
- 按来源应用的包名自动建立下载子文件夹；识别失败时归入 `Download/SharedUnknown/`，不会因此保存失败。
- 文件名沿用原始名称；同目录重名时追加 ` (1)`、` (2)`，不覆盖已有文件。
- 保存过程与结果共用一个界面：逐文件原地更新状态，最后给出成功/失败汇总。
- 关闭或返回后退出，不保留后台组件。

## 安装

从 [Releases](https://github.com/WTL2035/guicang/releases) 下载最新 APK，或使用 adb：

```bash
adb install -r guicang-1.0.0.apk
```

需要 Android 10（API 29）及以上。首次侧载安装时，系统会要求允许「安装未知应用」。

## 使用

1. 在任意应用里点「分享」或「打开方式」。
2. 在列表中选择「归仓」。
3. 保存完成后，文件位于：

```text
Download/
├─ com.tencent.mm/
│  └─ 会议纪要.pdf
├─ com.android.chrome/
│  └─ 季度报告 (1).pdf
└─ SharedUnknown/
   └─ 未知来源.zip
```

保存过程中按返回会取消当前复制，并清理未完成的临时文件。

## 来源识别

按可靠性从高到低尝试：

1. API 34+：`Activity.getLaunchedFromPackage()`
2. `Activity.getCallingPackage()`
3. Intent Referrer：`EXTRA_REFERRER`、`EXTRA_REFERRER_NAME`、`getReferrer()`
4. `Intent.getPackage()` / 组件包名
5. 兜底：`SharedUnknown`

包名只保留 `[A-Za-z0-9._-]`，并要求以字母开头、至少包含一个点，避免产生非法目录。

### 已知局限

- 部分 ROM 的系统分享面板会把调用者替换为系统组件，此时无法识别真实来源，只能落到 `SharedUnknown`。
- Android 13 及以下没有 `getLaunchedFromPackage()`，识别率低于 Android 14+。
- 通过中转 Activity 分享文件的应用，识别到的可能是中转 Activity 的包名。
- 零权限约束下，重名检测只能看到归仓自己写入的 MediaStore 记录；不同应用写入的同名文件会各自存在，但不会互相覆盖。

## 隐私与权限

| 项 | 状态 |
|---|---|
| 权限 | 无：Manifest 中没有任何 `<uses-permission>` |
| 网络 | 无 `INTERNET` 权限，也没有网络代码 |
| 后台 | 无 Service、BroadcastReceiver、Provider 或开机自启 |
| 统计与上传 | 无 |
| 第三方库 | 无：仅 Android SDK 与 Kotlin 标准库，不使用 AndroidX |
| 备份 | `android:allowBackup="false"` |

写入系统下载目录使用 `MediaStore.Downloads` + `RELATIVE_PATH` + `IS_PENDING`，文件由系统管理，不需要存储权限。

## 兼容性

| 项 | 值 |
|---|---|
| 应用 ID | `io.github.wtl2035.guicang` |
| 版本 | 1.0.0 |
| 最低系统 | Android 10（API 29） |
| 目标 SDK | 36（Android 16） |
| 安装包体积 | 约 64 KB |
| 界面语言 | 简体中文 |

## 构建

需要 JDK 17、Android SDK Platform 36 与 Build-Tools 36.0.0。

```bash
git clone https://github.com/WTL2035/guicang.git
cd guicang
bash tooling/build.sh assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`。

- 构建脚本会优先使用项目外的 `../tools` 便携工具链（如果存在），否则回退到系统的 `JAVA_HOME` / `ANDROID_HOME`。
- 使用 Android Studio 打开项目时，JDK 选择 17，并让 `local.properties` 指向 SDK（IDE 会自动生成）。
- `tooling/verify.sh` 可检查产物的权限、组件、版本与签名。

构建工具链：Gradle 8.14.3、AGP 8.13.2、Kotlin 2.2.21。构建脚本使用 `--no-daemon`，结束后不残留 Gradle 守护进程。

## 项目结构

```text
guicang/
├─ app/src/main/
│  ├─ AndroidManifest.xml
│  ├─ java/io/github/wtl2035/guicang/
│  │  ├─ AboutActivity.kt       # 桌面入口与关于页
│  │  ├─ SaveActivity.kt        # 单页保存界面
│  │  ├─ SaveEngine.kt          # MediaStore 保存、重名处理、错误映射
│  │  ├─ SharedFiles.kt         # 解析 SEND / SEND_MULTIPLE / VIEW
│  │  ├─ SourceResolver.kt      # 来源包名识别
│  │  └─ Ui.kt                  # 边到边与系统栏明暗
│  └─ res/                      # 布局、主题、颜色、自适应图标
├─ assets/banner.png
├─ LICENSE
├─ tooling/
│  ├─ build.sh                  # 一键构建
│  └─ verify.sh                 # 产物核验
├─ key.properties.example       # 签名配置模板
├─ gradle/                      # Gradle wrapper
├─ build.gradle.kts
├─ settings.gradle.kts
├─ gradle.properties
└─ README.md
```

## 许可证

本项目采用 [MIT License](LICENSE)。

## 作者

WTL2035 · [github.com/WTL2035](https://github.com/WTL2035)
