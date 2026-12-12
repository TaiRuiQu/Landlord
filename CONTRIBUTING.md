# 参与河谷争矿

欢迎和朋友一起测服、完善手册、调整数值或直接写代码。中文描述即可。要把任务交给 Agent，请让它先读 [AGENTS.md](AGENTS.md) 和 [开发与接手](docs/开发与接手.md)，再给出复现步骤与验收结果。

## 从哪里开始

- **发现问题**　先查 [已有 Issues](https://github.com/TaiRuiQu/Landlord/issues)，再用[问题模板](https://github.com/TaiRuiQu/Landlord/issues/new?template=bug_report.md)记录版本、世界类型、操作和实际结果。地图问题最好注明新世界或旧档、地形和坐标。只贴脱敏片段，避开玩家身份、私人聊天、服务器地址和本机路径。
- **提玩法建议**　用[建议模板](https://github.com/TaiRuiQu/Landlord/issues/new?template=feature_request.md)描述想改善的那一步、预期收益和一个可验证的算例。多人规则要写清双方会发生什么。
- **认领任务**　在相关 Issue 留下准备处理的范围，减少重复开发。修正错字等小改动可以直接提 PR。提交素材时请附来源和允许使用的范围，详见 [ASSETS.md](ASSETS.md)。

## 拉取和运行

有仓库写入权限的朋友可在新分支协作。其他人先 Fork，再把下方的克隆地址换成自己的 Fork。使用 JDK 25，确认 `java -version` 和 `javac -version` 均为 25。

```sh
git clone https://github.com/TaiRuiQu/Landlord.git
cd Landlord
git switch -c fix/atlas-pan
./gradlew build runGameTest -PverifyJar
```

Windows PowerShell 将最后一行换为 `.\gradlew.bat build runGameTest -PverifyJar`。依赖由 Gradle Wrapper 下载。初次构建需要网络和数 GB 可用磁盘。出现 `BUILD SUCCESSFUL` 后在 `build/libs/` 找到安装用 JAR。不要安装 `-sources.jar`。有中文字体的机器更适合导出手册图片。

| 这次改了什么 | 如何自查 | 应同步的文档 |
|---|---|---|
| 玩法、经济、时间或数值 | 增加可重复的单测，再跑标准构建和服务端测试 | [规则](GAME_DESIGN.md)、[目录](CATALOG.md)、[算例](PLAYTEST.md) |
| 按键、GUI、地图 | 检查小窗口、缩放、点击和取消。试营过程用 `checkPanels` 回放 | [玩家手册](docs/玩家手册.md)、[离线图鉴](开始试玩.html)、[验收单](docs/安装与验收.md) |
| 存档、联机或地标 | 包含旧档升级、重进、战中重载和异常数据场景 | [开发与接手](docs/开发与接手.md)、[升级说明](docs/安装与验收.md)、[地图与发布](docs/地图与发布.md) |
| 手册、图片或内容条目 | 按下节查目录、示例、静态链接与音效引用 | 受影响的手册与示例 |
| 玩家能感知的变动 | 在 PR 说明行为差异 | [CHANGELOG.md](CHANGELOG.md) 的「未发布」部分 |

## 只改文档也能验证

用 Python 3.10+ 和 Node.js 22 运行下面两条命令。只需标准库，无需安装 npm 包或启动游戏。

```sh
python tools/release.py --check-docs
node tools/check-guide.cjs
```

改了 `CATALOG.md` 的条目时，先用 `python tools/release.py --catalog` 更新 `docs/catalog.js`，并核对 Java 中的配方、前置和数值。网页逻辑在 `docs/guide.js`，直接在本地打开 `开始试玩.html` 即可查看。完整包内的手册和下载链接由发布脚本转成本地路径。

## 提交和评审

[CI](https://github.com/TaiRuiQu/Landlord/actions/workflows/ci.yml) 在提交 PR、更新 PR 或推送到 main 时运行。手册检查与 JDK 25 构建并行执行，失败可在对应任务查看日志与测试报告。

1. 每个分支尽量完成一个能独立验证的变化。保留作者已有改动，避免全库格式化。
2. 用 `git diff` 查看修改，按文件 `git add`，再运行 `git diff --cached --check` 和 `git diff --cached --stat`。不要提交实际玩家存档、密钥、录音原件、日志、游戏本体或构建产物。
3. 提交后用 `git push -u origin HEAD` 推送当前分支，向 `TaiRuiQu/Landlord` 的 `main` 提交 Pull Request。说明动机、改后效果、核验命令、存档风险及尚待真人确认的部分。界面调整请附前后对照，并标注离线示意或实机画面。
4. 合并前按反馈修正。正式版本由维护者按[地图与发布](docs/地图与发布.md)发到 Releases。提交源码按本项目的 [MIT](LICENSE) 许可参与共建，素材请单独说明。
