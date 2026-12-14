<div align="center">

<img src="docs/images/LOGO.png" width="120" alt="AnyGo"/>

# AnyGo

**An open-source fake location tool for Android, built on the Mock Location API and AMap SDK**

[![Build](https://img.shields.io/github/actions/workflow/status/fejxc/GoGoGo/build-check.yml?branch=master&label=CI)](https://github.com/fejxc/GoGoGo/actions)
[![Release](https://img.shields.io/github/v/release/fejxc/GoGoGo)](https://github.com/fejxc/GoGoGo/releases)
[![License](https://img.shields.io/github/license/fejxc/GoGoGo)](LICENSE)

</div>

---

AnyGo supports map-based location picking, address search, coordinate input, route simulation with a floating joystick, favorites, history, and GPX import/export. Simulated data follows real GPS characteristics: smooth movement, displacement-based speed, and randomized accuracy/satellite counts.

> Forked from [ZCShou/GoGoGo](https://github.com/ZCShou/GoGoGo) (GPL-3.0) with the map SDK migrated from Baidu to AMap. Credits to the original author [ZCShou](https://github.com/ZCShou). This repository is likewise released under **GPL-3.0**.

See the [Chinese README](README.md) for full documentation, build instructions, and the disclaimer.

### Signing & upgrades

Releases since v1.0.0 are signed with this repository's own private keystore, which differs from earlier test builds and from upstream GoGoGo. Android refuses to install an APK signed differently from the installed one, so:

- Upgrading from an old-signature build requires **uninstalling** first;
- Before uninstalling, export your favorites on the Favorites screen and import them after installing the new version.

Users who only ever installed builds from this repository's Releases can upgrade in place.
