<div align="center">
  <img src="docs/banner.png" width="100%" alt="KeyFill Banner" />
  <br />
  <br />
  <p>
    <a href="https://github.com/zrmugua/keyfill/actions/workflows/build.yml"><img src="https://github.com/zrmugua/keyfill/actions/workflows/build.yml/badge.svg" alt="Build" /></a>
    <a href="https://github.com/zrmugua/keyfill/releases/latest"><img src="https://img.shields.io/github/v/release/zrmugua/keyfill?color=1B5EF2&label=Release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/Android-13--17%20(API%2033%2B)-3B82F6" alt="Android 13-17" />
    <img src="https://img.shields.io/badge/Xposed-libxposed%20API%20102-6366F1" alt="libxposed API 102" />
    <a href="https://www.coolapk.com/u/9898174"><img src="https://img.shields.io/badge/Coolapk-%40%E6%9C%A8%E7%93%9C-11B981" alt="Coolapk" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-64748B" alt="License" /></a>
  </p>
</div>

---

## 简介

**KeyFill** 是一个基于现代 **libxposed API 102** 的开源 LSPosed 模块（纯 Java / Kotlin 反射实现，无 DexKit、无 `.so` 原生库），主要解决两个常见痛点：

1. **国产输入法原生内联自动填充**：为默认未开启或未接入 Android Inline Autofill 通道的第三方输入法补齐键盘顶栏建议条，使 **1Password**、**Bitwarden / Vaultwarden**、**KeePassDX**、**Proton Pass**、**Google 密码管理工具** 等可直接融入候选栏点选填充，不再退化为悬浮弹窗。
2. **小米 HyperOS 通行密钥（Passkey）解锁**：针对小米国行 HyperOS（Android 14–17）强行由「小米密码」接管通行密钥的限制，恢复在系统设置中自由切换第三方通行密钥服务并路由至 GMS 原生凭据选择器。

## 赞助支持

<details>
<summary>展开查看</summary>

<br />

| 服务 | 说明 | 入口 |
| :--- | :--- | :--- |
| **木瓜 API** | 稳定的多模型 AI API 聚合与中转服务，为本项目日常开发与测试提供支持 | [api.mugua.link](https://api.mugua.link) |
| **木瓜小店** | 常用海外软件与 AI 会员订阅支持服务 | [wzyp.cn/shop/mugua](https://wzyp.cn/shop/mugua) |

</details>

---

## 输入法内联自动填充

<div align="center">
  <img src="docs/promo-keyboards.png" width="100%" alt="6 大主流输入法实机内联自动填充效果" />
</div>

- 遵循 Android Autofill Inline API，支持 `1:1` 置顶图标与多条横向滑动建议，同步系统深浅色与输入法皮肤明暗自动重绘。
- 打字、联想词、手写或展开工具面板时自动避让，完整保留输入法原生入口图标与皮肤底图。

| 输入法 | 包名 | 适配特性 |
| :--- | :--- | :--- |
| 微信输入法 | `com.tencent.wetype` | 原生候选栏外框复用 · 保留左侧 Logo · `SurfaceControl` 精准裁切 |
| 超级小爱输入法 | `com.xiaomi.type` | 工具栏高度对齐 · 兼容 HyperOS 实时模糊背板融合 |
| 搜狗输入法 / 小米版 | `com.sohu.inputmethod.sogou`<br>`com.sohu.inputmethod.sogou.xiaomi` | 左侧 Logo 边界识别 · 自定义皮肤与双行拼音布局融合 |
| 百度输入法 / 小米版 | `com.baidu.input`<br>`com.baidu.input_mi` | `Canvas` 级皮肤裁切保留原生入口 · 动态明暗对比 |
| 讯飞输入法 / 小米版 | `com.iflytek.inputmethod`<br>`com.iflytek.inputmethod.miui` | 适配 `CandidateNext` / 智慧栏 / 经典顶栏与 `FIGI` / 小米版皮肤主题 |
| 豆包输入法 | `com.bytedance.android.doubaoime` | 保留左侧工具箱入口 · 深浅色与毛玻璃皮肤对齐 · 悬浮键盘联动 |

---

## HyperOS 通行密钥（Passkey）解锁

<div align="center">
  <img src="docs/promo-passkey.png" width="100%" alt="HyperOS 4 通行密钥解锁实拍" />
</div>

已在 **Xiaomi 15 Pro（HyperOS 4.0 / Android 17）** 实机验证，纯反射实现四处解锁：

- **系统设置（`com.android.settings`）**：解除国行凭据服务白名单过滤与强制回滚「小米密码」，修复第三方服务详情点击跳转，可在「密码和账号」中自由切换 1Password、Bitwarden、Microsoft Authenticator、Google 等。
- **系统框架（`system_server`）**：在启用系统「谷歌基础服务」时，自动路由至 GMS 原生 `CredentialChooserActivity` 与跨设备混合服务。
- **手机管家（`com.miui.securitycenter`）**：拦截后台覆写 `credential_service`、`credential_service_primary` 与 `autofill_service`。
- **扫一扫（`com.xiaomi.scanner`）**：放行跨设备 `FIDO` 通行密钥二维码。

---

## 模块管理与状态检测

<div align="center">
  <img src="docs/promo-manager.png" width="100%" alt="KeyFill 模块管理与状态检测" />
</div>

- 接入 `libxposed:service` 实时检测激活状态、作用域与已注入进程，支持一键弹窗申请缺失作用域与跳转应用详情重载进程。
- 在小米 HyperOS（Android 14+）设备首页自动展示 **「HyperOS 通行密钥」** 管理分区，支持一键授权与直达系统「密码和账号」设置页。
- 内置 **自动填充测试** 模拟登录弹窗，支持主题模式、动态取色与隐藏桌面图标。

---

## 安装与配置

### 环境要求

- **系统版本**：Android 13 – 17（API 33+，兼容 HyperOS 1–4 及原生 / 类原生 AOSP）
- **Xposed 框架**：支持 **libxposed API 102** 的现代框架（如新版 LSPosed）
- **密码管理器**：1Password、Bitwarden / Vaultwarden、KeePassDX、Proton Pass、Google 密码管理工具等支持 Android Inline Autofill 的服务

### 配置步骤

1. 前往 [Releases](https://github.com/zrmugua/keyfill/releases/latest) 下载并安装最新 APK（CI 构建使用固定正式签名，后续版本可直接覆盖升级）。
2. 在 **LSPosed 管理器** 中启用 **KeyFill**，勾选作用域：
   - **必选**：**系统框架**（`android`）+ 你正在使用的已适配输入法；
   - **可选（HyperOS 通行密钥解锁）**：**系统设置**（`com.android.settings`）、**手机管家**（`com.miui.securitycenter`）与 **扫一扫**（`com.xiaomi.scanner`）。
   > 也可以先仅启用模块开关，再打开 KeyFill 首页点击对应提示项一键弹窗申请所需作用域。
3. **重启设备**（或重载对应目标进程），在系统设置中确认自动填充服务与默认输入法配置正确。
   - 若启用了 HyperOS 通行密钥解锁，请确保已开启系统 **「谷歌基础服务」**，重启后在系统「密码和账号」中切换首选服务即可。

> [!TIP]
> - 在 HyperOS 等深度定制系统上，建议将密码管理器省电策略设为 **「无限制」** 并允许自启动，避免系统冻结自动填充服务进程。
> - 使用 **Google 密码管理工具** 时，其对未保存过密码的陌生包名（包括 KeyFill 自身的模拟测试框）默认不返回兜底建议，请前往已保存密码的实际应用或网页测试。

---

## 工作原理

1. **`system_server` 能力开启与主题重绘**：
   - `AutofillModule` 拦截 `InputMethodInfo` 构造过程，为 `KeyboardTarget` 中登记的目标输入法开启 `mInlineSuggestionsEnabled`。
   - `InlineThemeRenderer` 在 `RemoteInlineSuggestionRenderService` 侧按系统与皮肤明暗切换 `InlinePresentationSpec` 样式束，并在主题变化时使旧缓存失效以触发实时重绘。
2. **输入法端会话桥接与视图承载**：
   - 在目标输入法 `InputMethodService` 创建时注入 `mInlineSuggestionSessionController` 的请求与响应回调。
   - `KeyboardInlineUi` 与各输入法专属 `ImeToolbar` 适配器（`XiaoAiToolbar`、`SogouToolbar`、`BaiduToolbar`、`IflytekToolbar`、`DoubaoToolbar`）将返回的 `InlineSuggestion` 远程 Surface 挂载至顶栏区域，并通过 `SurfaceControl` 事务与 `Canvas` 裁切处理滑动、避让和模糊透出。
3. **HyperOS 通行密钥解锁**：
   - `HyperPasskeyHooks` 在 `system_server` 拦截 `IntentFactory.getOemOverrideComponentName` 与 `RequestSession` 构造，在 `Settings` 解除 `DefaultCombinedPreferenceController` / `DefaultCombinedPicker` 的国行白名单和回滚逻辑，并在 `SecurityCenter` / `MiuiScanner` 拦截覆写与放行 `FIDO` 二维码。

---

## 本地构建

需本地安装 **JDK 17+**（或 Android Studio 内置 JBR）与 **Android SDK**（`compileSdk = 37.2`）：

```bash
# Linux / macOS
./gradlew assembleDebug lintDebug
./gradlew assembleRelease

# Windows PowerShell
.\gradlew.bat assembleDebug lintDebug
.\gradlew.bat assembleRelease
```

- Debug 产物：`app/build/outputs/apk/debug/app-debug.apk`
- Release（R8 混淆优化）产物：`app/build/outputs/apk/release/app-release.apk`

---

## 开源致谢

- [libxposed / LSPosed](https://github.com/libxposed)：现代 Xposed 模块 API 与服务通信框架
- [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)：HyperOS 风格 Compose Multiplatform UI 与液态玻璃组件库

## 开源许可

本项目基于 [Apache License 2.0](LICENSE) 开源。
