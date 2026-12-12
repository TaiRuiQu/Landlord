# Landlord · 河谷争矿

[![CI](https://github.com/TaiRuiQu/Landlord/actions/workflows/ci.yml/badge.svg)](https://github.com/TaiRuiQu/Landlord/actions/workflows/ci.yml)

**Minecraft Java 26.3 · Fabric 双端模组 · 第一赛季 0.2.0**

在松风渡立一座国碑，用水车带动工坊，把面包装箱，拿去换邻国的构件。再约朋友带队出征，争取一座矿场的三天开采权。单人可以经营领地和研究科技，交易、结盟与交战需要同一世界里的另一位领主。

**[下载完整试玩包](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/Landlord-26.3.zip)**　·　[安装与开服](docs/安装与验收.md)　·　[玩家手册](docs/玩家手册.md)　·　[参与共建](CONTRIBUTING.md)　·　[Agent 接手](AGENTS.md)　·　[更新记录](CHANGELOG.md)

[![松风渡与五座公共矿场的舆图预览](docs/preview/songfeng-atlas-854.png)](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/Songfeng-Atlas.png)

[高清世界地图](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/Songfeng-Atlas.png)　·　[试听交互音效](docs/preview/foley.mp3)　·　[全部发布文件](https://github.com/TaiRuiQu/Landlord/releases/latest)　·　[SHA-256](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/SHA256SUMS.txt)

## 第一次玩

想和朋友尽快开一局，导入整合包，选「松风渡 · 双人试营」。两个人在同一台服务器各接手一座庄园。想先看看界面和配方，解压完整试玩包，在本地打开 `开始试玩.html`。GitHub 的 **Code → Download ZIP** 提供开发用的源码。

| 下载或文件 | 用法 |
|---|---|
| [Landlord-26.3.mrpack](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/Landlord-26.3.mrpack) | 用支持 Modrinth 格式的启动器导入新实例。包含模组和下方两张单人存档，启动器按清单下载 Fabric API |
| [Landlord 模组](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/landlord-0.2.0%2Bmc26.3.jar) | 手动安装。客户端与服务端都放入此 JAR 和 [Fabric API 0.169.0+26.3](https://modrinth.com/mod/fabric-api/version/0.169.0%2B26.3)。本次构建使用 Java 25、Fabric Loader 0.20.1 |
| [松风渡 · 双人试营](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/RiverTrial-26.3.zip) | 解压得到 `RiverTrial`。单人允许命令，按 K 接手青穗庄或赤枫庄，直接试玩。两人联机要进同一个世界 |
| [河谷争矿 · 松风渡](https://github.com/TaiRuiQu/Landlord/releases/download/v0.2.0/RiverValley-26.3.zip) | 解压得到 `RiverValley`。正式生存、关闭作弊、零起步，有渡口和五座带矿道的公共矿场 |
| 自己新建世界 | 也可以从普通主世界开始，五座公共矿场按种子和实际地势选址，地形图随探索绘制 |

单人存档放在实例的 `saves`，确认 `saves/RiverTrial/level.dat` 直接存在。多人服只在服务端放一份世界。备份旧档，给新地图独立目录。完整发布包解压后，所需的模组、地图和整合包都在 `dist`。

## 十分钟上手

1. 想先试听和看布局，打开完整包中的离线手册。进游戏后推荐先选「松风渡 · 双人试营」，按 **K**，接手东岸青穗庄。
2. 按 **M** 打开河谷舆图。左键按住图标或空地拖动，右键青溪矿设路标。回到国情，选「工坊 → 调度 → 地图定位」查看工位和线路，原路标仍会保留。
3. 看东面的耕作台和面包炉。每五个有效分钟完成一批。用 `/ll start` 查看开工清单，用 `/ll report` 查停工和产量。试玩档可以用 `/lladmin advance 1800` 推进全服半小时。
4. 邀请一位朋友在同一世界接手赤枫庄。到各自国碑西边的贸易站，青穗庄发起默认订单，双方确认本批。再到西南集结营，选择同一座矿，分别报名和应战、确认出场。战斗中按 **G** 开指挥轮盘。
5. 想从零开始，选择正式存档。先去下界，再按 **K** 查看国碑配方。立国后跟随「开工清单」逐项搭出第一条线。

| 国情与工坊 | 科技树 |
|---|---|
| ![工坊调度](docs/preview/trial-works.png) | ![科技树](docs/preview/trial-research.png) |
| **庄园近景** | **指挥轮盘** |
| ![工坊与线路](docs/preview/trial-atlas.png) | ![战时指令](docs/preview/tactics.png) |

预览采用实际界面布局和离线绘制的示意图。试玩页数据由独立 Fabric 测试服采集。字体、原版物品图标和游戏里的光照以客户端为准。

## 0.2.0 的领地与矿场

| 青穗庄 · 5×5 区块外缘 | 赤铜矿 · 石阶和地下矿道 |
|---|---|
| ![按国界几何和存档绘制的光点示意](docs/preview/frontier.png) | ![按赤铜矿铁轨中心线剖开的存档方块](docs/preview/gallery.png) |

- 立国获得 **5×5 个区块**（80×80 格），预留到 7×7。T02 后可在国碑扩建。靠近国界能看到持续的亮绿、天蓝或橙色光点。按 **M → 国界** 可同时隐藏地图边线与地表光点。
- 五座公共矿都有界桩、石阶、铁轨和亮灯的矿道。按 **K → 公共矿场** 查位置和借用科技。松风渡另有两座新矿，可看[松岭矿](docs/preview/songling.png)与[赤铜矿](docs/preview/chitong.png)。
- 从旧版升级时，退出游戏、备份存档，双端同步换用 0.2.0。新地图单独导入。旧世界的冲突处理与矿权保留规则见[升级说明](docs/安装与验收.md)。

## 一起开发

用 **JDK 25** 和仓库自带的 Gradle Wrapper 构建。首次需要联网获取依赖。基础检查无需地图 ZIP、游戏客户端、音效账号或额外的绘图工具。

```sh
git clone https://github.com/TaiRuiQu/Landlord.git
cd Landlord
./gradlew build runGameTest -PverifyJar
```

在 Windows PowerShell 把最后一行换成 `.\gradlew.bat build runGameTest -PverifyJar`。可安装的 JAR 在 `build/libs/`，文件名不含 `-sources`。

| 我想做什么 | 从这里开始 |
|---|---|
| 提交问题、参与开发 | [Issues](https://github.com/TaiRuiQu/Landlord/issues) · [贡献指南](CONTRIBUTING.md) |
| 交给自己的 Agent | [AGENTS.md](AGENTS.md) · [模块、存档和测试](docs/开发与接手.md) |
| 调整玩法或数值 | [首季规则](GAME_DESIGN.md) · [20 种方块、36 项科技与 5 种部队](CATALOG.md) · [试玩算例](PLAYTEST.md) |
| 验证存档、制作发布包 | [地图与发布](docs/地图与发布.md) · [真人验收单](docs/安装与验收.md) |

目前实现第一赛季与跨季资格交接。下一季的新玩法与新科技尚未定稿，运营者可以先用已有课题演练交接。

## 授权

原创源码使用 [MIT 许可证](LICENSE)。地图、美术和音效单独管理，使用范围见 [素材说明](ASSETS.md)。
