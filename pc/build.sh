#!/bin/bash
# 五中装备牌 PC 版构建脚本（需 JDK 17 编译，--release 8 保证 XP 时代 JRE 可运行）
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"
JAVAC=/home/user/jdk-17.0.10+7/bin/javac
JAR=/home/user/jdk-17.0.10+7/bin/jar

cd "$ROOT"
rm -rf build && mkdir build
$JAVAC -encoding UTF-8 --release 8 -d build src/wz/card/com/*.java src/org/json/*.java
cp -r assets build
printf 'Manifest-Version: 1.0\nMain-Class: wz.card.com.Main\n' > MANIFEST.MF
$JAR cfm wuzhong.jar MANIFEST.MF -C build wz -C build org -C build assets
cp wuzhong.jar installer/root/

# 安装包（NSIS，JRE 已在 installer/root/jre）
cd installer && /home/user/Doubao/chats/38449319190660098/nsis-3.08-src/build/urelease/makensis/makensis -DDATADIR=/home/user/Doubao/chats/38449319190660098/nsis-data setup.nsi
echo "完成：$ROOT/installer/五中装备牌_Setup_2.1.5.exe"
