# 坦克大战 5.0 (TankGame5)

基于 Java Swing + Graphics2D 开发的桌面端坦克大战游戏，包含地形掩体、道具系统、连续碰撞检测、程序化音效合成及完整读档/战绩系统。

## 核心特性
- **2D 装甲渲染与多套壁纸**：`Graphics2D` 仿射变换绘制四向坦克，内置夜间雷达、钢铁基地、荒漠战场、草地丛林、经典黑夜 5 套程序化壁纸，并支持自定义图片壁纸。
- **流畅操控与防穿模转向**：支持多方向键按压栈回退、开火冷却节流，以及转向（40×60 / 60×40）自动微调位置防卡墙穿模。
- **连续碰撞检测（CCD）**：基于 Slab 射线-AABB 求交（`segmentHitBoxT`）防止高速子弹穿透障碍物与坦克，并支持子弹间相对位移线段碰撞（大子弹击碎小子弹、同尺寸抵消）。
- **地形与道具系统**：砖墙（可破坏、带受损裂纹）、钢墙（不可破坏）、河流（阻挡坦克、子弹可飞越），以及护盾、加速、连发、维修 4 种随机掉落道具与受击无敌帧。
- **音频系统**：WAV 背景音乐循环与分贝级音量控制，结合纯代码 DSP 实时合成（扫频、低通滤波白噪声爆炸、琶音）与线程池异步播放 9 种音效。
- **完整存档与战绩**：支持简单/普通/困难/自定义难度参数、中途存档与续玩、击毁坐标记录及最近 30 局历史成绩持久化（UTF-8）。

## 操作说明
- `W / A / S / D` 或 **方向键**：移动坦克
- `J` 或 **空格**：发射子弹
- `P`：暂停 / 继续游戏

## 下载与运行（GitHub Releases）
前往本仓库 **Releases** 页面下载对应版本：
- **`TankGame5-win64.zip`**（推荐，Windows 免装 Java 便携版）：内置 Windows x64 Temurin 21 JRE。解压后双击 `TankGame5.exe` 即可运行；若被 Windows 11「智能应用控制」拦截，直接双击压缩包内的 **`StartTankGame.bat`** 即可正常运行。
- **`TankGame5.exe`**：Windows 单文件启动版（需本机已安装 Java 11 及以上版本）。
- **`TankGame5.jar`**：跨平台可执行 JAR（macOS / Linux / Windows 通用，执行 `java -jar TankGame5.jar`）。

## 从源码编译运行（JDK 11+）
```bash
javac --release 11 -encoding UTF-8 -d out src/com/wyz/tankgame5/*.java
cp src/111.wav src/bomb_*.gif out/
java -cp out com.wyz.tankgame5.TankGame05
```
