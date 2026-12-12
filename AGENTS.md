# Landlord · Agent 接手指南

这是面向小型朋友服的 Minecraft Java 26.3 **Fabric 双端模组**。当前开发基线为第一赛季 0.2.0。玩家使用中文，修改可见行为时一并维护中文手册。Minecraft 客户端由玩家负责实机验收，常规开发只需无界面检查。

## 开始工作

1. 先看 `git status --short --branch` 和 `git log -5 --oneline`。保留已有改动，明确本次改动影响的玩法和存档范围。
2. 先读 [开发与接手](docs/开发与接手.md) 中对应模块。规则看 [GAME_DESIGN.md](GAME_DESIGN.md)，编号与成本看 [CATALOG.md](CATALOG.md)，可重复算例看 [PLAYTEST.md](PLAYTEST.md)。`docs/history/` 只保留旧讨论。
3. 依赖版本在 `gradle.properties`。使用 JDK 25 和仓库内的 Wrapper。标准构建无需地图 ZIP、客户端安装或音效密钥。首次要联网，勿默认传 `--offline`。
4. Run GitHub CLI (gh) commands outside the sandbox by default. Sandbox execution can incorrectly report invalid authentication even when the host GitHub login is valid.

## 修改位置

Java 根包为 `dev.rivervalley.landlord`。下列路径相对于各自的 Java 根包。

| 任务 | 先查 | 覆盖测试 |
|---|---|---|
| 人口、生产、动力、时间 | `src/main` 的 `core/Engine`、`Industry`、`Power`、`Population` | `ProductionTest`、`PowerTest`、`EnduranceTest` |
| 领土、矿场、保护 | `core/Land`、`core/MineSites`、`MinecraftWorld`、`QuarryQueue`、`Quarry`、`Protection` | `MineSitesTest`、`PersistenceTest`、普通世界地形测试 |
| 交易、征战、赛季存档 | `core/Order`、`core/Combat`、`core/Archive`、`Game`、`BattleSave` | `EconomyTest`、`CombatTest`、`MultiplayerTest` 和重载验证 |
| 账本、地图和指挥轮盘 | `Menu`、`Page`、`Network`、`ui/` 与 `src/client` 的 `client/` | `AtlasTest`、`PreviewTest`、`FrontiersTest`、`checkPanels` |
| 内容、资源、手册 | `core/Kind`、`Tech`、`Unit`、`Content`、`src/main/resources`、`tools/` | `ResourceTest`、目录与链接检查 |

## 易损行为

- 服务端拥有并修改世界状态。客户端只请求动作。保留页面版本、动作索引、交互距离和权限复核。不要让 `src/main` 引用客户端类。
- 存档现用 `schema = 2`，支持从 1 升级。旧领地、矿权、在途交割和参战玩家物品都要能恢复。损坏的赛季文件必须明确报错。不要在玩家世界上试迁移。
- 普通世界按种子与地形选址。松风渡由存档标记及地标清单识别。国都初始 5×5 区块，预留 7×7。施工要经过占用和地形检查。
- 26.3 鼠标事件使用 `InputConstants` 与 `Pointer`。地图左键从图标或文字也能拖动，右键设路标，× 可关闭。显示与命中区域共用布局。

## 验证与交付

- 代码改动运行 `./gradlew build runGameTest -PverifyJar`，Windows PowerShell 用 `.\gradlew.bat`。单测报告在 `build/reports/tests/test/index.html`。
- 文档或图鉴改动运行 `python tools/release.py --check-docs` 与 `node tools/check-guide.cjs`。修改目录后先执行 `python tools/release.py --catalog`，不要手改生成的 `docs/catalog.js`。
- 试营、地图、跨进程恢复与发布走 [地图与发布](docs/地图与发布.md)。这些检查所需的 ZIP 从 Releases 取得，单独放在 `dist/`。
- 修改规则、命令、输入、数值或存档时按 [贡献指南](CONTRIBUTING.md) 同步相关资料。在 PR 或交接消息中写清实际执行的测试、未验证的实机行为、升级风险与下一步。
- 仅提交相关源码、资源与审核过的预览。排除 `.dev/`、缓存、原始音频、真实世界和日志。代码按 [MIT](LICENSE) 授权，地图、美术、音效范围见 [ASSETS.md](ASSETS.md)。
