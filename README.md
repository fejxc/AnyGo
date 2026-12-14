<div align="center">

<img src="docs/images/LOGO.png" width="120" alt="AnyGo"/>

# AnyGo

**一款基于 Android Mock Location API + 高德地图 SDK 的开源位置模拟工具**

[![Build](https://img.shields.io/github/actions/workflow/status/fejxc/GoGoGo/build-check.yml?branch=master&label=CI)](https://github.com/fejxc/GoGoGo/actions)
[![Release](https://img.shields.io/github/v/release/fejxc/GoGoGo?label=版本)](https://github.com/fejxc/GoGoGo/releases)
[![License](https://img.shields.io/github/license/fejxc/GoGoGo?label=许可)](LICENSE)
[![MinSdk](https://img.shields.io/badge/Android-8.1%2B-3DDC84)](https://developer.android.com)

下载最新版本 → [Releases](https://github.com/fejxc/GoGoGo/releases/latest) · 问题反馈 → [Issues](https://github.com/fejxc/GoGoGo/issues)

</div>

---

## 📖 简介

AnyGo 支持地图选点、地址搜索、坐标输入、路线模拟与悬浮摇杆连续移动，并提供收藏、历史记录与 GPX 导入导出。
模拟数据按真实 GPS 特征生成：平滑移动、速度随实际位移、精度/卫星数随机化。

> 本项目 Fork 自 [ZCShou/GoGoGo](https://github.com/ZCShou/GoGoGo)（GPL-3.0），在其基础上将地图 SDK 由百度整体迁移至高德，并做了大量重构与功能增强。
> 感谢原作者 [ZCShou](https://github.com/ZCShou) 的优秀工作，本仓库同样以 **GPL-3.0** 协议开源。

## ✨ 功能特性

### 位置模拟
- **地图选点**：单击 / 长按地图选点，逆地理编码显示地址，支持普通图 / 卫星图 / 夜间图
- **地址搜索**：基于高德输入提示（Inputtips）的实时建议，长按结果一键收藏
- **坐标输入**：支持高德（GCJ-02）与 GPS（WGS-84）两种坐标系
- **一键回位**：回到上次模拟位置，历史 / 收藏快速调用

### 路线模拟
- **航点路线**：地图点选航点，折线预览，沿路线按设定速度连续移动
- **GPX 导入导出**：复用两步路等应用的轨迹文件
- **路线管理**：保存 / 载入 / 删除常用路线

### 悬浮摇杆
- **双样式**：圆形摇杆 / 按钮摇杆，步行 / 跑步 / 骑行三档速度
- **小地图模式**：悬浮窗内直接选点传送

### 拟真与可控
- **平滑移动**：摇杆位移拆分为 100ms 步进，位置连续变化
- **真实速度**：静止时速度为 0，移动时按实际位移计算
- **数据拟真**：定位精度、卫星数、垂直/速度/方位精度随机化
- **多 Provider**：同步模拟 GPS / 网络 / 融合定位通道
- **可控性**：通知栏一键停止、启动前置条件自检面板、传送防误停

### 数据与体验
- **收藏备份**：收藏导出 / 导入 JSON，换机不丢数据
- **历史记录**：位置与搜索历史，保留天数可配置
- **应用内更新**：启动静默检查 GitHub Release 新版本
- **崩溃日志**：异常自动落盘，可通过"问题反馈"一键分享

## 🚀 快速开始

1. 从 [Releases](https://github.com/fejxc/GoGoGo/releases/latest) 下载 APK（arm64-v8a）并安装
2. 系统 **设置 → 开发者选项 → 模拟位置信息应用**，选择 AnyGo
3. 打开 App，选点 / 搜索目标位置，按 ▶ 开始模拟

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

### 编译

```bash
./gradlew assembleRelease
# 产物: app/build/outputs/apk/release/AnyGo_<version>_arm64-v8a_release.apk
```

要求：JDK 17+、Android SDK（compileSdk 34）。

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
- [x] 应用内更新、崩溃日志采集
- [ ] 界面打磨（主题 / 布局优化）
- [ ] 路线模拟增强（进度展示 / 收藏插入航点）

## 🤝 参与贡献

欢迎通过 [Issues](https://github.com/fejxc/GoGoGo/issues) 反馈问题或提交 Pull Request：

1. Fork 本仓库并创建特性分支
2. 提交遵循 `feat(scope): 描述` 的提交信息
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
