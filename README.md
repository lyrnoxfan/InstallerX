# InstallerX

针对 ColorOS / Realme UI 应用安装器的独立 LSPosed / Vector 模块。

ColorOS 17 上 `com.android.packageinstaller` 只是安装入口壳，实际安装界面由
`com.oplus.appdetail`（应用安装器，KeKeAppDetail）提供。LuckyTool 等模块只勾选了
`com.android.packageinstaller`，所以安装器界面上的 hook 不会生效。本项目直接面向：

- `system_server`：核心破解（签名校验、降级安装、resources.arsc、共享 UID、验证代理等）
- `com.android.packageinstaller`：跳过 AppDetail 跳转、后台静默安装、保留源 APK
- `com.oplus.appdetail`：跳过扫描、自动点击安装/卸载、移除推荐广告、显示包信息、阻断联网

## 功能

### 核心破解（system_server，参考 CorePatch）

- 允许降级安装应用
- 禁用软件包管理器签名验证
- 绕过 `resources.arsc` 对齐限制
- 禁用 APK 签名验证（同包名不同签名覆盖安装）
- 禁用唯一签名匹配
- 安装时始终使用已装 APP 的签名
- 允许系统应用使用隐藏 API
- 绕过共享用户签名验证
- 禁用安装包验证代理
- 绕过黑名单
- 绕过最低 SDK 版本限制
- 禁用 Android 开发者验证

### 应用安装器（`com.android.packageinstaller` / `com.oplus.appdetail`）

- 禁用启动 AppDetail：跳过定制安装器 AppDetail 扫描，走系统安装器界面
- 跳过 APK 扫描：强制使用无扫描引导页
- 移除安装完成广告：跳过推荐卡片加载并隐藏推荐视图
- 自动点击安装按钮
- 自动点击卸载按钮
- 显示更多安装包信息：在安装页面顶部浮层显示应用名、包名、版本、来源、APK 路径
- 移除 ADB 安装确认：自动确认 ADB 安装流程
- 后台静默安装：拦截安装 Intent，在后台创建 PackageInstaller 会话完成安装
- 安装成功后不删除安装包：阻止安装器删除外部存储中的源 APK
- 禁用应用安装器联网：在 `com.oplus.appdetail` 与 `com.android.packageinstaller`
  进程内拦截 Socket / DNS / URL / WebView 网络访问

### 设置界面

模块自带一个简单的原生设置页，所有开关默认开启（“安装时始终使用已装 APP 的签名”
和“强制启用 32 位支持”默认关闭）。设置通过 libxposed Service 写入框架的远程偏好，
模块进程内实时读取。

## 目录结构

```
src/main/kotlin/com/yg/installerx/
  XposedMain.kt              # libxposed 102 入口
  Config.kt                  # 远程偏好与默认值
  XposedHelper.kt            # hook / 日志 / Unsafe 工具
  UiAutomation.kt            # 通用自动点击、浮层、广告隐藏
  appdetail/                 # 安装器 UI 与静默安装
  hook/                      # system_server 核心破解与静默安装拦截
src/main/resources/META-INF/xposed/
  java_init.list
  module.prop
  scope.list
```

## 构建

依赖：

- JDK 17
- Android SDK（`android-36` 与 `android-34` 平台 jar、`aapt2`、`zipalign`、`apksigner`）
- Kotlin 编译器 2.x（`kotlinc`）
- R8 / D8（`r8.jar`，用于把 Kotlin 与 libxposed 依赖转换为 dex）
- libxposed 依赖：
  - `io.github.libxposed:api:102.0.0`（compileOnly）
  - `io.github.libxposed:service:102.0.0`（运行时）
  - `io.github.libxposed:interface:102.0.0`（运行时）
  - `kotlin-stdlib.jar`

所有路径都可通过环境变量覆盖：

```bash
export ANDROID_JAR=/path/to/android-36/android.jar
export ANDROID_JAR_LINK=/path/to/android-34/android.jar
export LIBXPOSED_API=/path/to/api-102.0.0.jar
export LIBXPOSED_SERVICE=/path/to/service-102.0.0.jar
export LIBXPOSED_INTERFACE=/path/to/interface-102.0.0.jar
export KOTLIN_STDLIB=/path/to/kotlin-stdlib.jar
export R8_JAR=/path/to/r8.jar
export KOTLINC=/path/to/kotlinc
export AAPT2=/path/to/aapt2
export ZIPALIGN=/path/to/zipalign
export APKSIGNER=/path/to/apksigner
./build.sh
```

产物：`build/InstallerX.apk`。

## 安装与使用

1. 安装 `InstallerX.apk`。
2. 在 LSPosed / Vector 管理器中启用模块。
3. 作用域勾选：
   - `system`（System Framework / system_server）
   - `android`
   - `com.android.packageinstaller`
   - `com.oplus.appdetail`
4. **重启设备**：`system_server` 相关 hook（核心破解、系统级静默安装拦截）只在
   system_server 启动时加载。
5. 打开 InstallerX 设置页按需开关功能。

## 说明与限制

- 联网禁用是模块级 Java 网络层拦截。`INTERNET` 是安装期普通权限，`pm revoke` 无法
  撤销；模块在安装器进程内拦截 `Socket.connect`、`SocketChannel`、DNS、`URL` 与
  `WebView` 加载。
- “强制启用 32 位支持”在纯 64 位设备（无 32 位 zygote）上需要 ROM / 内核支持，
  当前仅保留开关，未实现属性伪造。
- 静默安装通过 `ActivityTaskManagerService` 拦截安装 Intent，不启动安装器 Activity：
  system_server 用原始调用方的 uid 给 `com.android.packageinstaller` 补上 content URI
  读授权，再通过显式广播把安装请求交给 packageinstaller 进程内的
  `OppoPackageInstallerReceiver` hook，由该进程创建 PackageInstaller 会话完成安装。
  这样可以避开 system_server 无 `/sdcard` 读权限以及 ColorOS v2 安装器对混合大小写
  包名做小写化导致 `ApkLite specified package ... inconsistent with ...` 的问题。
- 安装成功后不删除 APK 通过拦截安装器进程内的 `File.delete()`（外部存储 `.apk`）
  以及跳过 AppDetail 的 `runClearCacheAndSourceApk` 实现。

## 致谢

- 核心破解 hook 移植自 [LSPosed/CorePatch](https://github.com/LSPosed/CorePatch)
  （GNU GPL v2.0）。
- 使用 [libxposed](https://github.com/libxposed) API 102。

## License

GNU General Public License v2.0（见 [LICENSE](LICENSE)）。
