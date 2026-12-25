<div align="center">

<img src="docs/images/LOGO.png" width="120" alt="AnyGo"/>

# AnyGo

**An open-source fake location tool for Android, built on the Mock Location API and AMap SDK**

[![Build](https://img.shields.io/github/actions/workflow/status/fejxc/AnyGo/build-check.yml?branch=master&label=CI)](https://github.com/fejxc/AnyGo/actions)
[![Release](https://img.shields.io/github/v/release/fejxc/AnyGo)](https://github.com/fejxc/AnyGo/releases)
[![License](https://img.shields.io/github/license/fejxc/AnyGo)](LICENSE)
[![MinSdk](https://img.shields.io/badge/Android-8.1%2B-3DDC84)](https://developer.android.com)

[简体中文](README.md) | English · [Releases](https://github.com/fejxc/AnyGo/releases/latest) · [Issues](https://github.com/fejxc/AnyGo/issues)

</div>

---

AnyGo supports map-based location picking, address search, coordinate input (with clipboard detection), route simulation with GPX import/export, a floating joystick/mini-map overlay, favorites backup, and history management.

Simulated data follows real GPS characteristics: elapsed-time-based smooth movement, displacement-based speed, randomized accuracy/satellite counts, and instant zero-animation launch directly into the main map with automatic zoom-to-focus on target locations.

> Forked from [ZCShou/GoGoGo](https://github.com/ZCShou/GoGoGo) (GPL-3.0) with the map SDK migrated from Baidu to AMap. Credits to the original author [ZCShou](https://github.com/ZCShou). This repository is likewise released under **GPL-3.0**.

See the [Chinese README](README.md) for full documentation, build instructions, roadmap, and the disclaimer.

### Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/screenshots/home-map.png" width="220" alt="AnyGo main map screen"/><br /><strong>Map</strong></td>
    <td align="center"><img src="docs/images/screenshots/location-detail.png" width="220" alt="AnyGo location details panel"/><br /><strong>Location details</strong></td>
    <td align="center"><img src="docs/images/screenshots/search-suggestions.png" width="220" alt="AnyGo search suggestions"/><br /><strong>Search</strong></td>
    <td align="center"><img src="docs/images/screenshots/favorites.png" width="220" alt="AnyGo favorites screen"/><br /><strong>Favorites</strong></td>
    <td align="center"><img src="docs/images/screenshots/navigation-drawer.png" width="220" alt="AnyGo navigation drawer"/><br /><strong>Menu</strong></td>
  </tr>
</table>

### System Requirements

| Item | Requirement |
|---|---|
| OS | Android 8.1 (API 27) or higher |
| ABI | arm64-v8a |
| Permissions | Mock Location (Developer Options), Display over other apps, Location |

### Signing & Upgrades

Releases since v1.0.0 are signed with this repository's own private keystore, which differs from earlier test builds and from upstream GoGoGo. Android refuses to install an APK signed differently from the installed one, so:

- Upgrading from an old-signature build requires **uninstalling** first;
- Before uninstalling, export your favorites on the Favorites screen and import them after installing the new version.

Users who only ever installed builds from this repository's Releases can upgrade in place.
