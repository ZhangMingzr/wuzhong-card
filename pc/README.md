# 五中装备牌 PC 版（Windows XP 及以上）

原生 Java Swing + Java2D 桌面版，非网页套壳。PC 版版本号 1.0，功能与安卓 1.8.4 版对齐，图标与安卓原生版同一套（洋红底 + 黄色边框与卡牌轮廓）。

## 技术栈

- Java 8 字节码（`javac --release 8`），Swing 手写界面，无任何 HTML/浏览器组件
- 构建机：JDK 17；运行时：捆绑 32 位 Azul Zulu JRE 8u212（VC2010 构建，XP 兼容）
- 安装包：NSIS（开始菜单 + 桌面快捷方式、卸载器、注册表卸载项）
- 存档：`%USERPROFILE%\.wuzhong\save.properties`（五中币、仓库、昵称、模式）

## 目录

- `src/wz/card/com/`：游戏逻辑（与安卓同源）+ Swing 界面
- `src/org/json/JSONObject.java`：最小 JSON 桩（仅满足联机分支编译，PC 版不启用联机）
- `assets/`：92 张牌图、11 个 WAV 音效、背景与五中币贴图
- `installer/setup.nsi`：NSIS 安装脚本
- `installer/root/`：安装暂存（wuzhong.jar + jre + 图标）
- `zulu-jre-full-xp.zip`：捆绑 JRE 原始压缩包

## 构建

```bash
bash build.sh
```

产物：`installer/五中装备牌_Setup_1.0.exe`

## 兼容性与低配策略

- 一个安装包覆盖 XP SP3 至 Win11：32 位系统直接运行，64 位系统经 WOW64 运行 32 位 JRE
- 快捷方式内置低配参数：`-client` 客户端虚拟机、`-Xmx256m` 堆上限、Metaspace 上限 128m
- 关闭 D3D/OpenGL/DirectDraw 硬件加速，强制纯 GDI 软渲染，烂显卡/老驱动不崩
- 特效层无粒子时自动停转；飘雪降为 25fps、减少雪花数量，降低 CPU 占用
- 另附 `启动游戏.bat`，快捷方式异常时可直接双击启动（参数相同）

## 已验证

- 9 组合（3 模式 × 2/3/4 人）无头仿真全部正常结束，无卡死
- 大风吹飞、足球真伤、飘雪、棉手套等场地事件均触发
- Xvfb 截图验收：主菜单、经典对局、草坪、极寒、市场界面
- 捆绑 JRE 全部 PE 导入表无 Vista 专属 API，msvcr100/freetype 随包附带

Windows/XP 实机运行验收需在真实系统上进行。
