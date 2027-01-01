# NoStorageRestrict

解锁 Android 11+ DocumentsUI 文件选择器对 `Android/data`、`Android/obb`、`Android/sandbox` 的选择与显示限制的 Xposed / LSPosed 模块。

> Unlock the SAF restriction on `Android/data`, `Android/obb` and `Android/sandbox` in Android 11+ DocumentsUI. Xposed / LSPosed module.

## 功能

- 在系统文件选择器中可以进入并选择 `Android/data`、`Android/obb`、`Android/sandbox`
- 目录内容不再显示为“无任何文件”
- 底部“使用此文件夹”按钮恢复可用，不再弹出“无法使用此文件夹”

## 原理

AOSP（Android 11+）的限制分两处：

1. **DocumentsUI 进程**（`com.google.android.documentsui` / `com.android.documentsui`）
   - `Shared.shouldRestrictStorageAccessFramework(Activity)` 在 Android 12+ 恒返回 `true`，
     使 `State.restrictScopeStorage = true`。
   - `PickFragment` 与 `Message.HeaderMessage` 据此禁用“使用此文件夹”按钮并显示限制横幅；
     `ActionHandler` 还会拦截指向受限目录的初始 URI。
2. **ExternalStorageProvider 进程**（`com.android.externalstorage`）
   - `ExternalStorageProvider.shouldHideDocument(String)` 把
     `Android/data|obb|sandbox` 及其子目录隐藏。
   - `ExternalStorageProvider.shouldBlockDirectoryFromTree(String)` 给目录加上
     `FLAG_DIR_BLOCKS_OPEN_DOCUMENT_TREE` 标志。

模块 hook 点：

| 进程 | 类 | 方法 | 结果 |
|---|---|---|---|
| DocumentsUI | `com.android.documentsui.base.Shared` | `shouldRestrictStorageAccessFramework(Activity)` | 返回 `false` |
| DocumentsUI | `com.android.documentsui.base.DocumentInfo` | `isBlockedFromTree()` | 返回 `false` |
| DocumentsUI | `BaseActivity` / `PickActivity` | `includeState(State)` | `restrictScopeStorage = false` |
| ExternalStorageProvider | `com.android.externalstorage.ExternalStorageProvider` | `shouldHideDocument(String)` | 返回 `false` |
| ExternalStorageProvider | 同上 | `shouldBlockDirectoryFromTree(String)` | 返回 `false` |

## 兼容性

- Android 11 – 15（AOSP DocumentsUI，含 Google 版 `com.google.android.documentsui`）
- 需要 LSPosed（或兼容 Xposed API 82 的框架）
- 已按 AOSP `android15-release` 分支源码核对 hook 点

## 安装

1. 安装 `NoStorageRestrict.apk`（可从 Releases 下载）。
2. 在 LSPosed 管理器中启用模块。
3. 作用域勾选：
   - `com.google.android.documentsui`
   - `com.android.documentsui`（如存在）
   - `com.android.externalstorage`
4. 强制停止 DocumentsUI 和外部存储提供者（或重启），再打开文件选择器。

## 验证

- 进入 `Android/data`：文件应正常列出，“使用此文件夹”按钮可用。
- 若仍显示限制：查看 LSPosed 日志中 `NoStorageRestrict` 的 `hooked` / `FAILED`
  行，确认对应进程是否加载了模块、类名是否被 ROM 修改。

## 构建

需要 JDK 17 与 Android SDK（build-tools 34+、platform android-35）。Xposed API 82
会在构建时自动下载到 `libs/`。

```bash
export ANDROID_HOME=/path/to/android-sdk
bash build.sh
# 产物：build/NoStorageRestrict.apk
```

也可以直接使用 GitHub Actions：推送 `v*` 标签会自动构建并创建 Release。

## 目录结构

```
AndroidManifest.xml        模块清单（xposedmodule / xposedscope 元数据）
assets/xposed_init         入口类
src/.../Main.java          hook 逻辑
res/values/strings.xml     应用名与默认作用域
build.sh                   本地构建脚本
.github/workflows/build.yml  CI 构建与发布
```

## 许可

[MIT](LICENSE)

## English

NoStorageRestrict is an Xposed/LSPosed module that removes the Android 11+ SAF
restriction preventing DocumentsUI from opening and selecting `Android/data`,
`Android/obb` and `Android/sandbox`. Enable the module for both DocumentsUI
(`com.google.android.documentsui` / `com.android.documentsui`) and
`com.android.externalstorage`, then force-stop and reopen the picker.
