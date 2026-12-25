<div align="center">

<img src="docs/images/LOGO.png" width="120" alt="AnyGo"/>

# AnyGo

**一款基于 Android Mock Location API + 高德地图 SDK 的开源位置模拟工具**

[![Build](https://img.shields.io/github/actions/workflow/status/fejxc/AnyGo/build-check.yml?branch=master&label=CI)](https://github.com/fejxc/AnyGo/actions)
[![Release](https://img.shields.io/github/v/release/fejxc/AnyGo?label=版本)](https://github.com/fejxc/AnyGo/releases)
[![License](https://img.shields.io/github/license/fejxc/AnyGo?label=许可)](LICENSE)
[![MinSdk](https://img.shields.io/badge/Android-8.1%2B-3DDC84)](https://developer.android.com)

简体中文 | [English](README.en.md) · 下载最新版本 → [Releases](https://github.com/fejxc/AnyGo/releases/latest) · 问题反馈 → [Issues](https://github.com/fejxc/AnyGo/issues)

</div>

---

## 📖 简介

AnyGo 支持地图选点、地址搜索、坐标输入、路线模拟与悬浮摇杆连续移动，并提供收藏、历史记录与 GPX 导入导出。
模拟数据按真实 GPS 特征生成：平滑移动、速度随实际位移、精度/卫星数随机化，冷启动零动画直达地图主界面。

> 本项目 Fork 自 [ZCShou/GoGoGo](https://github.com/ZCShou/GoGoGo)（GPL-3.0），在其基础上将地图 SDK 由百度整体迁移至高德，并做了大量重构与功能增强。
> 感谢原作者 [ZCShou](https://github.com/ZCShou) 的优秀工作，本仓库同样以 **GPL-3.0** 协议开源。

## 🖼 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/images/screenshots/home-map.png" width="220" alt="AnyGo 地图主界面"/><br /><strong>地图主界面</strong></td>
    <td align="center"><img src="docs/images/screenshots/location-detail.png" width="220" alt="AnyGo 位置详情面板"/><br /><strong>位置详情</strong></td>
    <td align="center"><img src="docs/images/screenshots/search-suggestions.png" width="220" alt="AnyGo 地址搜索建议"/><br /><strong>地址搜索</strong></td>
    <td align="center"><img src="docs/images/screenshots/favorites.png" width="220" alt="AnyGo 位置收藏页"/><br /><strong>位置收藏</strong></td>
    <td align="center"><img src="docs/images/screenshots/navigation-drawer.png" width="220" alt="AnyGo 侧边导航菜单"/><br /><strong>侧边菜单</strong></td>
  </tr>
</table>

## ✨ 功能特性

### 位置模拟
- **地图选点**：单击 / 长按地图选点，逆地理编码显示地址，支持普通图 / 卫星图 / 夜间图
- **地址搜索**：基于高德输入提示（Inputtips）的实时建议，长按结果一键收藏
- **坐标输入**：支持高德（GCJ-02）与 GPS（WGS-84）两种坐标系，支持一键识别粘贴剪贴板坐标
- **自动聚焦放大**：搜索选点、坐标输入、历史/收藏选点及启动传送后自动居中并放大至清晰视野
- **一键回位**：回到上次模拟位置，历史 / 收藏快速调用

### 路线模拟
- **航点路线**：地图点选航点，折线预览，支持步/跑/骑三档（读取设置页自定义速度）沿路线连续移动
- **GPX 导入导出**：复用两步路等应用的轨迹文件
- **路线管理**：保存 / 载入 / 重命名 / 删除常用路线，支持点击移除单个航点、旋转保留航点与后台被杀重启后自动续跑

### 悬浮摇杆
- **双样式与热更新**：圆形摇杆 / 按钮摇杆，步行 / 跑步 / 骑行三档速度，设置修改实时热更新，支持一键收起为边缘小浮标与拖动边界保护
- **小地图与历史面板**：悬浮窗内直接选点传送，历史记录与主界面实时同步

### 拟真与可控
- **平滑移动**：摇杆位移拆分为 100ms 步进，基于真实时间差推进，位置连续变化
- **真实速度**：静止时速度为 0，移动时按实际位移与耗时计算，跳转/卡顿自动防尖峰
- **数据拟真**：定位精度、卫星数、垂直/速度/方位精度随机化
- **多 Provider**：同步模拟 GPS / 网络 / 融合定位通道
- **可控性**：通知栏一键显示/隐藏摇杆与停止模拟（前台实时同步状态）、启动前置条件自检面板、长按防误停

### 数据与体验
- **直达启动**：极简蓝白风 UI，跳过引导后冷启动直接进入主地图并恢复上次视野，消除启动转场与飞行动画
- **收藏管理与备份**：支持搜索过滤、编辑名称与导出 / 导入 JSON，换机不丢数据
- **自定义高德 Key**：设置页支持填写个人高德 Key，并展示当前安装包名与签名 SHA1（一键复制）方便控制台绑定
- **历史记录**：位置与搜索历史，保留天数与随机偏移可配置
- **应用内更新**：启动检查 GitHub Release 新版本，自动匹配 `.apk` 产物下载安装
- **崩溃日志与开关**：异常自动落盘便于反馈分享，设置页支持一键关闭日志，Release 默认仅记录警告及以上日志

## 🚀 快速开始

1. 从 [Releases](https://github.com/fejxc/AnyGo/releases/latest) 下载 APK（arm64-v8a）并安装
2. 系统 **设置 → 开发者选项 → 模拟位置信息应用**，选择 AnyGo
3. 打开 App，选点 / 搜索目标位置，按 ▶ 开始模拟（模拟中长按 ▶ 确认停止，或通过通知栏“停止模拟”）

> 应用内置启动自检面板：定位、模拟授权、悬浮窗、后台运行未就绪时会引导你逐项开启。

### 签名与升级说明

本仓库自 v1.0.0 起使用私有 keystore 签名，与更早的测试包 / 上游 GoGoGo 的签名**不同**。Android 不允许不同签名的安装包覆盖安装，因此：

- 从旧签名版本升级时需先**卸载**再安装 v1.0.0 及以后的版本；
- 卸载前请在「收藏」页使用**导出**备份收藏，安装新版后**导入**恢复。

仅从本仓库 Releases 安装的用户在各版本间可直接覆盖升级。

## 🛠 自行构建

### 准备高德 Key

1. 到 [高德开放平台控制台](https://console.amap.com) 创建「**Android 平台**」Key，绑定：
   - PackageName：`com.sunyun.gogogo`
   - 发布版 SHA1：`keytool -list -v -keystore 你的签名文件` 查看
2. 在 `local.properties` 中填写：

```properties
sdk.dir=<Android SDK 路径>
MAPS_API_KEY=<你的高德 Key>

# 签名（可选；不配置时 release 产出未签名包）
KEYSTORE_FILE=<签名文件路径>
KEYSTORE_PASSWORD=<keystore 密码>
KEY_ALIAS=<别名>
KEY_PASSWORD=<key 密码>
```

### 编译与测试

```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 Release APK
./gradlew assembleRelease
# 产物: app/build/outputs/apk/release/AnyGo_<version>_arm64-v8a_release.apk
```

要求：JDK 17+、Android SDK（`compileSdk 34`）。

### CI 自动发版

推送 `v*` 标签即触发 GitHub Actions 自动构建签名并发布 Release；`MAPS_API_KEY` 与签名密钥从仓库 Secrets 注入。

## 📱 系统要求

| 项目 | 要求 |
|---|---|
| 系统 | Android 8.1（API 27）及以上 |
| 架构 | arm64-v8a |
| 权限 | 模拟位置（开发者选项授权）、悬浮窗、定位 |

## 🗺 路线图

- [x] 地图 SDK 迁移至高德，搜索 / 逆地理全链路
- [x] 路线模拟与 GPX 导入导出
- [x] 收藏备份与历史坐标全兼容
- [x] 应用内更新、崩溃日志采集与日志开关
- [x] 极简蓝白风 UI 焕新与冷启动零动画直达体验
- [ ] 路线模拟增强（进度展示 / 收藏插入航点）
- [ ] 适配更高 targetSdk（Android 13/14+ 通知权限与定位服务类型）

## 🤝 参与贡献

欢迎通过 [Issues](https://github.com/fejxc/AnyGo/issues) 反馈问题或提交 Pull Request：

1. Fork 本仓库并创建特性分支
2. 提交遵循 `feat(scope): 描述` / `fix: 描述` 的提交信息
3. 发起 PR 并说明改动点

## ⚠️ 免责声明

1. 本软件专为学习 Android 开发使用，不会收集任何用户数据。
2. 严禁利用本软件侵犯他人隐私或从事任何违法违规活动，由此产生的一切后果由使用者自行承担。
3. 使用本软件前请阅读并同意[高德地图开放平台服务协议与隐私政策](https://lbs.amap.com/pages/privacy/)。

## 📄 许可证

本项目基于 [GPL-3.0](LICENSE) 协议发布。

- 原项目版权归 [ZCShou](https://github.com/ZCShou) 所有；
- 本仓库的修改与新增代码同样以 GPL-3.0 协议开源，使用本仓库代码请遵守同一协议并保留相应声明。

## 🙏 致谢

- [ZCShou/GoGoGo](https://github.com/ZCShou/GoGoGo) — 项目起点与核心思路
- [高德开放平台](https://lbs.amap.com/) — 地图 / 定位 / 搜索服务
