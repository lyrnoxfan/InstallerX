# InstallerX

面向 Android 系统安装流程的 Xposed 模块（libxposed API 102）。

部分系统会把安装入口和实际安装界面拆分成不同的应用，安装入口只负责校验与跳转，
真正的安装页面由另一个组件提供。本模块同时覆盖系统框架、安装入口和安装界面三个层面：

- `system_server`：安装校验绕过（签名校验、降级安装、resources.arsc、共享 UID、验证代理等）
- `com.android.packageinstaller`：跳过定制安装界面跳转、后台静默安装、保留源 APK
- `com.oplus.appdetail`：跳过扫描、自动点击安装/卸载、移除推荐内容、显示包信息、阻断联网

## 功能

### 核心破解（system_server）

参考 CorePatch 的实现，提供以下安装校验绕过：

- 允许降级安装应用
- 禁用软件包管理器签名验证
- 绕过 `resources.arsc` 对齐限制
- 禁用 APK 签名验证（同包名不同签名覆盖安装）
- 禁用唯一签名匹配
- 安装时始终使用已装应用的签名
- 允许系统应用使用隐藏 API
- 绕过共享用户签名验证
- 禁用安装包验证代理
- 绕过黑名单
- 绕过最低 SDK 版本限制
- 禁用 Android 开发者验证

### 安装器扩展（`com.android.packageinstaller` / `com.oplus.appdetail`）

- 跳过定制安装界面：不走定制安装界面的扫描流程，直接使用系统安装器界面
- 跳过 APK 扫描：强制使用无扫描引导页
- 移除安装完成页推荐内容：跳过推荐卡片加载并隐藏相关视图
- 自动点击安装按钮
- 自动点击卸载按钮
- 显示更多安装包信息：在安装页面顶部浮层显示应用名、包名、版本、来源、APK 路径
- 移除 ADB 安装确认：自动确认 ADB 安装流程
- 后台静默安装：拦截安装 Intent，在后台创建 PackageInstaller 会话完成安装
- 安装成功后不删除安装包：阻止安装器删除外部存储中的源 APK
- 禁用安装器联网：在安装入口与安装界面进程内拦截 Socket / DNS / URL / WebView 网络访问

### 设置界面

原生设置页跟随系统深浅色，按「显示与文件」「安装与卸载」「系统兼容性与校验」分组。
服务卡片显示的是配置连接状态，并不表示每项功能都已在目标进程中生效。

- **升级注意**：仅「保留安装包」「显示安装包信息」「隐藏推荐内容」默认开启。远程偏好中
  明确保存的布尔值不变；以前依赖默认值、从未保存的项目采用新默认值。
- 服务未连接或读取失败时，只读预览默认值，不写入本地副本。旧版本断线期间保存的
  本地值不会自动同步。连接后原地刷新，不重建页面。
- 修改会在后台提交，等待服务确认后才更新开关。提交失败时保留上次确认的显示值并
  暂停写入，重新连接后请核对。格式异常的单项单独禁用。

## 目录结构

```
src/main/kotlin/com/yg/installerx/
  XposedMain.kt              # libxposed 102 入口
  Config.kt                  # 远程偏好与默认值
  MainActivity.kt            # 设置界面与连接提示
  SettingsStore.kt           # 设置页读写状态和服务生命周期
  XposedHelper.kt            # hook / 日志 / Unsafe 工具
  UiAutomation.kt            # 通用自动点击、浮层、广告隐藏
  appdetail/                 # 安装器界面与静默安装
  hook/                      # system_server 核心破解与静默安装拦截
src/main/resources/META-INF/xposed/
  java_init.list
  module.prop
  scope.list
```

## 构建

依赖：

- JDK 17
- Android SDK（编译用平台 jar 与链接用平台 jar、`aapt2`、`zipalign`、`apksigner`）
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

### 设置页回归测试

测试位于 `src/test/kotlin`，不打进 APK。使用 JDK 17、JUnit 4.13.2 和 Robolectric
4.14.1（模拟 Android 14）。`TEST_CP` 为测试依赖及其传递依赖的 JVM 类路径，包括
AndroidX Test Monitor、Espresso Idling Resource 两个 AAR 中的 `classes.jar`。
在已有 `build/classes` 的环境中执行：

```bash
CP="build/classes:$ANDROID_JAR:$LIBXPOSED_SERVICE:$LIBXPOSED_INTERFACE:$KOTLIN_STDLIB:$TEST_CP"
"$KOTLINC" -cp "$CP" -Xfriend-paths=build/classes -d build/settings-tests \
  src/test/kotlin/com/yg/installerx/*.kt
java -cp "build/settings-tests:$CP" org.junit.runner.JUnitCore \
  com.yg.installerx.SettingsStoreTest com.yg.installerx.SettingsUiTest
```

测试使用模拟存储，不依赖实际框架连接，也不执行安装或卸载。

## 安装与使用

1. 安装 `InstallerX.apk`。
2. 在 Xposed 管理器中启用模块。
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
- 32 位支持尚未实现，设置页只展示说明，不再提供无效开关。
- 安装结果通知只接受具备 `android.permission.INSTALL_PACKAGES` 的发送方；部分定制系统
  若未给发送方授予此权限，可能不显示通知。通知缺失不表示安装成功或失败。
- 静默安装通过 `ActivityTaskManagerService` 拦截安装 Intent，不启动安装器 Activity：
  system_server 使用原始调用方的 uid 为安装入口进程补充 content URI 读授权，再通过
  显式广播把安装请求交给安装入口进程内的 hook，由该进程创建 PackageInstaller 会话
  完成安装。这样可以避开 system_server 无法读取外部存储以及部分定制安装器对包名做
  小写化处理导致安装失败的问题。
- 静默安装使用宿主 ClassLoader 访问系统服务内部类；如果授权或派发失败，会自动放行
  给正常安装器界面，避免安装请求被吞掉。
- 安装成功后不删除 APK 通过拦截安装器进程内的 `File.delete()`（外部存储 `.apk`）
  以及跳过定制安装界面的清理逻辑实现。

## 致谢

- 核心破解 hook 移植自 [LSPosed/CorePatch](https://github.com/LSPosed/CorePatch)
  （GNU GPL v2.0）。
- 使用 [libxposed](https://github.com/libxposed) API 102。

## License

GNU General Public License v2.0（见 [LICENSE](LICENSE)）。
