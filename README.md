# BraviaRemote · BRAVIA 遥控

一个给 Android 手机用的 SONY BRAVIA 电视遥控器 App，UI 参考 [Nemo TV Remote](https://nemoapps.com/zh-Hans/tvremote/) 的布局重新自绘；纯 Java + 原生 Canvas，不依赖 Gradle 和任何第三方库。

An Android remote control for SONY BRAVIA TVs. The UI is hand-drawn on a single `Canvas` (layout inspired by [Nemo TV Remote](https://nemoapps.com/zh-Hans/tvremote/)), written in plain Java with no Gradle and no third-party dependencies.

![version](https://img.shields.io/badge/version-0.0.2-blue) ![platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-green) ![build](https://img.shields.io/badge/build-aapt2%20%2B%20javac%20%2B%20d8-lightgrey)

---

## 中文

### 功能简介

- **SONY BRAVIA IP 控制**：JSON-RPC REST（`/sony/system`、`/sony/audio`、`/sony/appControl`、`/sony/avContent`，`X-Auth-PSK` 认证）+ IRCC SOAP（`POST /sony/IRCC`）发送按键。
- **自绘遥控面板**
  - 顶部：蓝色指示灯、设置（齿轮）、模式（方向键 ⇄ 触摸板）、电源
  - 左侧音量摇杆、右侧频道摇杆，摇杆中间显示实时状态（音量为 0 或静音时切换为「喇叭 + 叉」静音图标）
  - 方向键 + 中心 OK，五枚圆键：静音、选项（＊）、重播、返回、主页
  - 播放控制栏（快退 / 播放暂停 / 快进）、底部工具栏（应用列表、键盘、语音、输入源、菜单）
- **多台电视标签**：标签栏收起在顶部，向下拉出抽屉即可切换设备，右侧「＋」添加新电视。
- **触摸板模式**：顶部「模式」键把方向键区切换为触摸板，适合用电视浏览器或输入文字。
- **快捷应用瓦片**：从电视拉取已安装应用列表与图标（最多 4 个瓦片），图标自动去掉白底、背景跟随主题材质。
- **5 套外观主题**：深空灰、曜石黑、银色、金色、玫瑰金；可关闭底部工具栏和播放控制栏（关闭后顶部出现齿轮入口），可关闭震动反馈。
- **状态反馈**：连接中 / 断线横幅（点按重试），音量、静音、电源状态实时同步。
- **内置演示客户端**：`DemoClient` 提供离线假数据，方便不接电视调试界面。

### 安装方式

1. 从 [GitHub Releases](https://github.com/macintel-cloud/BraviaRemote/releases) 下载 `BraviaRemote-0.0.2.apk` 并传到手机；
2. 在手机上允许「安装未知应用」，点击 APK 安装；
3. 或使用 adb：

```bash
adb install -r dist/BraviaRemote-0.0.2.apk
```

要求 **Android 8.0（API 26）及以上**，无原生库，所有架构通用。安装包使用 `keystore/bravia.jks` 签名（该私钥未提交到仓库，自行构建的 APK 签名不同，覆盖安装前需先卸载旧版）。

### 连接电视的步骤

#### 1. 网络前提

手机和电视连接在**同一个局域网 / Wi-Fi**。跨网段（例如手机接二级路由、电视在上级路由）时，只要路由允许出站访问电视的 80 端口，HTTP 控制通常仍可用，但 SSDP 自动发现和远程开机广播不通，需要**手动填写电视 IP**。

#### 2. 找到电视 IP

电视 → **设置 → 网络 → 网络设置 / 当前连接**（或 **设置 → 关于 → 状态**）查看 IP 地址，例如 `192.168.2.222`。

#### 3. 开启「IP 控制」并设置预共享密钥（PSK）

在电视上进入（不同固件文案略有差异）：

- Android TV 机型（如 KD-55X7000D）：**设置 → 网络 → 家庭网络设置 → IP 控制**
- 部分机型：**设置 → 网络和互联网 → 家庭网络设置 → IP 控制**

在「IP 控制」页面：

1. 「验证」方式选择 **普通和预共享密钥**（或同时打开「简单 IP 控制」）；
2. 打开 **预共享密钥** 开关，设置一个密钥（建议 8 位左右字母数字，例如 `sony`，不要含空格或特殊字符），记下它，稍后填进 App；
3. 确认 **简单 IP 控制** 处于 ON。

> 如果点进「家庭网络设置」闪退，见下方「常见问题」第 3 条。

#### 4. 开启「远程启动」（用于关机状态下唤醒电视）

电视 → **设置 → 网络和互联网 → 远程启动 → 打开**。开启后，电视处于待机时 App 的电源键才能把它唤醒；否则只能在电视已开机时控制。

#### 5. 在 App 里添加电视

1. 打开 App，从屏幕**顶部向下拉**展开设备标签栏，点右侧的 **＋**；
2. 在「添加电视」页面填写：
   - **名称**：随意，例如「客厅电视」
   - **IP 地址**：上一步查到的电视 IP
   - **预共享密钥（PSK）**：电视上设置的密钥
   - （同网段时也可以先点「扫描局域网中的电视」自动发现）
3. 保存后 App 会自动连接，顶部指示灯变亮、摇杆/方向键即可控制电视。

### 常见问题

1. **提示「预共享密钥不正确，或电视未开启 IP 控制」/ 电视返回 403**
   PSK 与电视上不一致，或没开「IP 控制」。重新核对电视「IP 控制」页的预共享密钥，注意大小写。
2. **无法连接电视**
   确认手机和电视在同一网络、IP 正确、电视已开机（或已开启远程启动）。可先用手机浏览器访问 `http://<电视IP>/sony/system`，能打开说明网络可达。
3. **电视上「家庭网络设置」打不开 / 闪退**
   部分固件里该页面依赖的 provider 包 `com.sony.dtv.b2b.hotelmode` 被停用/卸载了。开启电视的 ADB 调试后执行：
   ```bash
   adb connect <电视IP>:5555
   adb shell cmd package install-existing com.sony.dtv.b2b.hotelmode
   ```
   如果 `cmd package` 不可用（Android 7 及更早），改用 `pm install-existing` 或 `pm enable`。执行后再进「家庭网络设置 → IP 控制」即可。
4. **搜不到电视 / 开机键没反应**
   跨网段或路由器开启了 AP 隔离时，SSDP 多播和 WoL 广播不可达，请手动填 IP；开机键需要电视已开启「远程启动」并处于待机。
5. **切换主题后标签栏或瓦片颜色怪**
   瓦片底色、标签栏底色都由当前主题的 `btn*` / `card*` 颜色推导，正常现象；截图问题可提 Issue。

### 自行构建

**环境要求**

- JDK 17（`JAVA_HOME`）
- Android SDK（`ANDROID_HOME`），需包含 `platforms/android-34` 与 `build-tools/34.0.0`

**构建 APK**（当前脚本调用 `.exe/.bat`，面向 Windows + Git Bash；macOS/Linux 请把脚本里的 `aapt2.exe`、`d8.bat`、`apksigner.bat`、`javac.exe` 等改成无后缀版本）

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
bash tools/build.sh
# 产物：dist/BraviaRemote-0.0.2.apk
```

构建流程：`aapt2 compile → aapt2 link → javac --release 8 → d8 → zipalign → apksigner`。若 `keystore/bravia.jks` 不存在，脚本会用 `keytool` 自动生成（alias `bravia`，默认口令 `bravia123`，发布前请自行替换）。

**运行协议单测**（55 项断言，和本地 Mock / 真实电视均可跑）

```bash
mkdir -p build_test/ptest
javac -encoding UTF-8 -cp "tools/test/lib/json-20240303.jar" -d build_test/ptest \
  app/src/main/java/com/will/tvremote/core/*.java tools/test/ProtocolTest.java
java -cp "build_test/ptest;tools/test/lib/json-20240303.jar" com.will.tvremote.core.ProtocolTest
# 期望输出：RESULT passed=55 failed=0   （macOS/Linux 把 classpath 分隔符 ; 换成 :）
```

**本地模拟电视**（在电脑 80 端口起一个假 BRAVIA，PSK=`secret`，用于真机联调）

```bash
javac -encoding UTF-8 -cp "tools/test/lib/json-20240303.jar" -d build_test/ptest tools/test/MockBravia.java
java -cp "build_test/ptest;tools/test/lib/json-20240303.jar" MockBravia
```

### 目录结构

```
app/src/main/                 应用源码与资源
  java/com/will/tvremote/
    MainActivity.java         主界面：面板、设置、主题弹窗、按键分发
    RemoteController.java     连接状态机、状态轮询、应用图标下载与去白底
    DeviceEditActivity.java   添加 / 编辑电视（扫描、IP、PSK）
    core/                     协议层：SonyBraviaClient、Key(IRCC 码表)、DemoClient、SsdpDiscovery 等
    ui/                       RemoteView（核心自绘控件）、Theme、IconBank、Ui
    data/ model/              设备持久化与数据模型
  res/                        矢量图标、颜色、主题、清单
dist/                         已签名 APK
tools/build.sh                无 Gradle 构建脚本
tools/test/                   协议单测 ProtocolTest/MockBravia
tools/tvshim/                 电视端替身 provider（方案 B，最终未使用，保留备查）
```

### 说明

本项目为个人自用工具，与 Sony 无关；SONY、BRAVIA 等为其各自权利人的商标。仓库未附带 License，默认保留所有权利，如需引用请先联系作者。

---

## English

### Features

- **SONY BRAVIA IP control**: JSON-RPC REST (`/sony/system`, `/sony/audio`, `/sony/appControl`, `/sony/avContent`, authenticated with `X-Auth-PSK`) plus IRCC SOAP (`POST /sony/IRCC`) for key presses.
- **Hand-drawn remote panel**
  - Top: status LED, Settings (gear), Mode (D-pad ⇄ touchpad), Power
  - Volume rocker (left) and channel rocker (right); the rocker centre shows live state and switches to a "speaker + cross" mute glyph at volume 0 / muted
  - D-pad with a centre OK, five round keys: Mute, Options (＊), Replay, Back, Home
  - Media bar (rewind / play-pause / fast-forward) and a bottom toolbar (app list, keyboard, voice, inputs, menu)
- **Multi-TV tabs**: hidden above the screen; swipe/pull down to open the drawer, tap **＋** to add a TV.
- **Touchpad mode**: the Mode button turns the D-pad area into a touchpad (handy for TV browsers / text input).
- **Quick app tiles**: fetches the installed app list and icons from the TV (up to 4 tiles); icons are downloaded, white backgrounds are flood-filled transparent, and tiles use the theme's button material.
- **5 skins**: Space Grey, Obsidian, Silver, Gold, Rose Gold; the bottom toolbar and media bar can be hidden (a gear shortcut appears in the top row), haptic feedback can be disabled.
- **Live feedback**: connecting/offline banner (tap to retry), volume/mute/power state sync.
- **Demo client**: `DemoClient` serves fake data so the UI can be developed without a TV.

### Installation

1. Download `BraviaRemote-0.0.2.apk` from [GitHub Releases](https://github.com/macintel-cloud/BraviaRemote/releases) and copy it to your phone;
2. Allow "Install unknown apps" and open the APK;
3. Or with adb:

```bash
adb install -r dist/BraviaRemote-0.0.2.apk
```

Requires **Android 8.0 (API 26) or newer**. No native libraries — works on every ABI. The shipped APK is signed with `keystore/bravia.jks`, which is *not* committed; a self-built APK uses a different key, so uninstall the existing app before installing your own build.

### Connecting to your TV

#### 1. Network

Phone and TV must be on the **same LAN / Wi-Fi**. Across subnets (e.g. phone on a secondary router, TV on the main router) HTTP control still works as long as the TV's port 80 is reachable outbound, but SSDP discovery and wake-on-LAN broadcasts will not — **enter the TV IP manually**.

#### 2. Find the TV's IP

On the TV: **Settings → Network → Network Setup / Current connection** (or **Settings → About → Status**), e.g. `192.168.2.222`.

#### 3. Enable "IP Control" and set a Pre-Shared Key (PSK)

On the TV (wording varies slightly by firmware):

- Android TV models (e.g. KD-55X7000D): **Settings → Network → Home Network Setup → IP Control**
- Some models: **Settings → Network & Internet → Home Network Setup → IP Control**

On that page:

1. Set **Authentication** to *Normal and Pre-Shared Key* (or also turn on *Simple IP Control*);
2. Turn on **Pre-Shared Key** and set a key (8-ish alphanumeric characters, e.g. `sony`; avoid spaces/symbols). Remember it for the app;
3. Make sure **Simple IP Control** is ON.

> If "Home Network Setup" crashes when opened, see Troubleshooting #3.

#### 4. Enable "Remote Start" (to wake the TV from standby)

On the TV: **Settings → Network & Internet → Remote start → On**. Without it, the Power key can only control a TV that is already on.

#### 5. Add the TV in the app

1. Open the app, **pull down from the top** to reveal the device tabs, then tap **＋** on the right;
2. In "Add TV" fill in:
   - **Name**: anything, e.g. "Living room TV"
   - **IP address**: the TV IP from step 2
   - **Pre-shared key (PSK)**: the key set on the TV
   - On the same subnet you can alternatively tap **Scan LAN for TVs**;
3. Save — the app connects automatically; the status LED lights up and the remote starts working.

### Troubleshooting

1. **"Wrong pre-shared key, or IP control is disabled" / HTTP 403**
   PSK mismatch or IP Control off. Re-check the key on the TV's IP Control page (case-sensitive).
2. **Cannot connect**
   Check same network, correct IP, TV powered on (or Remote start enabled). Open `http://<TV_IP>/sony/system` in the phone browser — if it responds, the network path is fine.
3. **"Home Network Setup" crashes on the TV**
   On some firmware the page depends on provider package `com.sony.dtv.b2b.hotelmode`, which may be disabled/missing. With ADB debugging enabled on the TV:
   ```bash
   adb connect <TV_IP>:5555
   adb shell cmd package install-existing com.sony.dtv.b2b.hotelmode
   ```
   (On Android 7 or older use `pm install-existing` / `pm enable` instead.) Then reopen Home Network Setup → IP Control.
4. **TV not discovered / Power key does nothing**
   Across subnets or with AP isolation, SSDP multicast and WoL broadcasts are dropped — enter the IP manually. The Power key needs *Remote start* enabled and the TV in standby.
5. **Odd colours on tabs or tiles after switching skins**
   Tab strip and tile backgrounds are derived from the active theme's `btn*` / `card*` colours; expected behaviour. Open an issue with a screenshot if something looks broken.

### Building from source

**Requirements**

- JDK 17 (`JAVA_HOME`)
- Android SDK (`ANDROID_HOME`) with `platforms/android-34` and `build-tools/34.0.0`

**Build the APK** (the script currently invokes Windows `.exe`/`.bat` tools; on macOS/Linux drop those suffixes)

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
bash tools/build.sh
# output: dist/BraviaRemote-0.0.2.apk
```

Pipeline: `aapt2 compile → aapt2 link → javac --release 8 → d8 → zipalign → apksigner`. If `keystore/bravia.jks` is missing, build.sh creates it via `keytool` (alias `bravia`, default password `bravia123` — replace it for your own builds).

**Run the protocol tests** (55 assertions, against the bundled mock server)

```bash
mkdir -p build_test/ptest
javac -encoding UTF-8 -cp "tools/test/lib/json-20240303.jar" -d build_test/ptest \
  app/src/main/java/com/will/tvremote/core/*.java tools/test/ProtocolTest.java
java -cp "build_test/ptest;tools/test/lib/json-20240303.jar" com.will.tvremote.core.ProtocolTest
# expected: RESULT passed=55 failed=0   (use ':' as classpath separator on macOS/Linux)
```

**Run the mock BRAVIA** (listens on port 80, PSK=`secret`, for on-device testing)

```bash
javac -encoding UTF-8 -cp "tools/test/lib/json-20240303.jar" -d build_test/ptest tools/test/MockBravia.java
java -cp "build_test/ptest;tools/test/lib/json-20240303.jar" MockBravia
```

### Project layout

```
app/src/main/                 app sources and resources
  java/com/will/tvremote/
    MainActivity.java         main screen: panel, settings, theme dialog, key dispatch
    RemoteController.java     connection state machine, polling, icon download + backdrop removal
    DeviceEditActivity.java   add / edit a TV (scan, IP, PSK)
    core/                     protocol layer: SonyBraviaClient, Key (IRCC codes), DemoClient, SsdpDiscovery
    ui/                       RemoteView (main custom view), Theme, IconBank, Ui
    data/ model/              device storage and models
  res/                        vector icons, colours, themes, manifest
dist/                         signed APK
tools/build.sh                Gradle-free build script
tools/test/                   protocol tests: ProtocolTest, MockBravia
tools/tvshim/                 stand-in TV-side provider (plan B, unused, kept for reference)
```

### Notes

Personal hobby project, not affiliated with Sony. SONY and BRAVIA are trademarks of their respective owners. No license is attached; all rights reserved by default — please contact the author before reusing.
