@echo off
rem 五中装备牌 低配启动脚本（快捷方式失效时可直接双击本文件）
start "" "%~dp0jre\bin\javaw.exe" -client -Xms16m -Xmx256m -XX:MaxMetaspaceSize=128m -Dfile.encoding=UTF-8 -Dsun.java2d.d3d=false -Dsun.java2d.opengl=false -Dsun.java2d.noddraw=true -Dsun.java2d.ddscale=false -jar "%~dp0wuzhong.jar"
exit
