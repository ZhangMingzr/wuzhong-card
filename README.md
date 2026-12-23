# 五中装备牌（WuZhong Equipment Cards）

学生自制的校园题材卡牌对战游戏，原生开发，非网页套壳。仓库包含 **安卓（Java 原生）**、**Windows / PC（Java Swing 原生）** 两端源码与官方官网静态页。

- 仓库：https://github.com/ZhangMingzr/wuzhong-card
- 官网备用站（GitHub Pages）：https://zhangmingzr.github.io/wzcard-site/
- 安卓端：Android SDK 原生 Java，手写 View / Canvas 界面
- PC 端：Java 8 字节码 + Swing / Java2D，无浏览器组件
- 官网：纯静态 HTML（`site/`）

## 目录结构

```
wuzhong-card/
├── android/        # 安卓原生工程（Gradle）
│   ├── app/src/main/java/wz/card/com/   # 引擎、牌库、界面
│   └── app/src/main/res/                # 贴图、音效、布局
├── pc/             # Windows / PC 原生工程
│   ├── src/wz/card/com/                 # 与安卓同源的游戏逻辑 + Swing 界面
│   ├── assets/                          # 牌图、音效、背景
│   └── installer/setup.nsi              # NSIS 安装脚本
└── site/           # 官方官网静态页（GitHub Pages 备用站）
```

## 玩法模式

经典对决、极寒、操场草坪、排球场、狂轰乱炸、大秦、河流战争、三国等模式；含装备/防御/控制/攻击牌、市场买卖、仓库、账号备份与本地兑换码等机制。

## 构建

### 安卓

1. 用 Android Studio 打开 `android/` 目录；
2. 构建变体：
   - `normalRelease`：正式版（包名 `wz.card.com`）
   - `betaRelease`：测试版（包名 `wz.card.beta`，与正式版共存）
3. Gradle 命令：

```bash
./gradlew :app:assembleNormalRelease :app:assembleBetaRelease
```

> 开源仓库未附带发布密钥，release 包默认沿用本机 `~/.android/debug.keystore`；需要正式签名时自行生成 keystore，在 `android/app/build.gradle` 的 `signingConfigs.release` 中替换。

### PC（Windows / Linux）

需要 JDK 17（编译目标 `--release 8`）。

```bash
cd pc
javac -encoding UTF-8 --release 8 -d build src/wz/card/com/*.java src/org/json/*.java
jar cfm wuzhong.jar MANIFEST.MF -C build wz -C build org -C build assets
```

Windows 安装包由 `installer/setup.nsi`（NSIS）生成；运行时 JRE 需自备，未随仓库打包。

## 存档位置

- 安卓：应用私有目录（账号数据可导出 / 导入，跨端通用）
- PC：`%USERPROFILE%\.wuzhong\save.properties`

## 许可

MIT License —— 见 [LICENSE](LICENSE)。

## 关键词

五中装备牌 · 五中战旗 · 校园卡牌对战 · 安卓卡牌游戏 · Java Swing 卡牌游戏 · 开源卡牌游戏 · 学生自制游戏
