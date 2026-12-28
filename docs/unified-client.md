# GooseTools 1.19.4 双玩法客户端

适用于 Minecraft Java 26.4.1、Java 25、Fabric Loader 0.20.1。这个压缩包包含客户端模组和校验清单，游戏本体和加载器需另行安装。

## 安装

1. 确认鹅鸭杀服已经配套升级到 GooseTools 1.19.4。1.19.0 服务端会拒绝 1.19.4 客户端，二者使用相同的协议号 52，但仍校验版本号。
2. 关闭游戏，备份原实例。移出旧的 GooseTools、独立的 GooseManhuntCatalog 和同名依赖的旧版本，避免重复加载。
3. 将压缩包中的 `mods` 文件夹合并到该游戏实例。原有的个人设置、地图存档和资源包可以保留。仅玩鹅鸭杀的玩家可只更新已有客户端中的 GooseTools。
4. 启动一次游戏，通过原来的群组服入口切服即可。语音和音效沿用群组服要求。语音设备及音量按个人设置使用。

## 切服时的表现

| 场景 | JEI | Jade | 地图 |
| --- | --- | --- | --- |
| 群组大厅 | 自动关闭 | 自动关闭 | 保持大厅规则 |
| 大逃杀子服的备战主城、经典追杀、职业追杀和大逃杀 | 按服务器下发的范围显示配方 | 保留方块和实体名称等提示，隐藏全部实体的血量 | 沿用当前玩法原有规则 |
| 鹅鸭杀 | 关闭侧栏、书签和查询入口 | 关闭提示和快捷键 | 沿用 GooseTools 的鹅鸭杀规则 |

JEI 和 Jade 分别可选，缺少任意一项时跳过相应功能。原版生命栏不受影响。大逃杀切换队伍、职业或旁观身份时，用服务端的最新配方列表替换旧列表。切换后端时清除对应的临时标记和目录，不删除用户的地图文件。

AppleSkin 3.0.10+mc26.4 为额外可选模组，勿使用 mc26.3 的旧版。鹅鸭杀中关闭其食物 HUD、物品提示和调试数据，切出后恢复个人显示设置。服主需在客户端模组例外名单中添加 `+appleskin`。

## 服主与维护者

- 鹅鸭杀的 Fabric 服务端和客户端使用同一版 GooseTools。保持原有准入校验。开启模组白名单时，核对 `jei`、`mezz_config`、`jade` 和现有地图、语音依赖的准入情况。不要把整个客户端模组目录复制到服务端。
- 大逃杀的 Paper 服保留 GooseManhunt 和 JEIPaperBridge。合并来自 GooseManhunt Catalog 1.9.0 的客户端源码和资源。服务器继续校验每次合成权限。
- 大厅以现有 `ggdserver` 命令识别，鹅鸭杀以 GooseTools 握手识别，大逃杀以 `goosemanhunt:catalog_v1` 识别。保留大厅命令对普通玩家的可见性。空目录仍表示已进入大逃杀子服，地图另用原有 `atlas_v1`、`atlas_v2` 和 `surface_v1` 数据。
- 验收时用同一个客户端依次进入大厅、大逃杀、鹅鸭杀、大逃杀、大厅。检查快捷键、实体提示、可见配方和地图标记。断开重连后再次检查。仅安装 JEI 时保留 MezzConfig。
- 需要回退时，客户端和鹅鸭杀后端一起恢复到匹配的旧版。恢复原先独立 Catalog 的客户端只用于与其匹配的环境。

## 构建

在仓库根目录用 Java 25 运行 `gradlew.bat build`。将下列九个依赖放在同一目录，运行 `python scripts/unified_client.py <依赖目录>`。脚本按模组 ID 和版本选取依赖，从 `build/libs` 加入本次构建的 GooseTools，输出到 `build/distributions`。

- Fabric API 0.170.1+26.4.1、Xaero's Minimap 26.6.4、Xaero's World Map 1.47.5
- JEI 32.5.0.18、MezzConfig 0.7.6、Jade 26.4.3+fabric
- Simple Voice Chat 2.6.28+26.4.1、Sound Physics Remastered 1.5.5+26.4.1、Cloth Config 26.4.173

整合包内的 `SHA256SUMS.txt` 逐个列出 JAR 校验值。升级 JEI 或 Jade 时需重新检查界面、输入、加载时机和血量提供器的兼容性。
