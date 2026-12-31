# Changelog

## [Unreleased]

### Added
- 创造模式独立全知识：玩家处于创造模式时，知识系统进入"冻结 + 全可见"状态
  - 服务端按 UUID 记录进入创造模式瞬间的知识快照，期间拒绝一切解锁请求、不发全量/增量同步（`KnowledgeFreeze` / `KnowledgeModeWatcher`）
  - 客户端检测本地游戏模式，旁路 `RecipeGate`（所有条目视为已解锁、写入一律拒绝），`VisibilityManager` / `KnowledgeClient` 对物品、配方、分类全部放行
  - `TriggerHandler` 在创造模式下停止容器/光标/背包扫描，`ServerTriggerHandler` 停止下发提示包
  - 退出创造模式：服务端比对并回滚到快照、补发一次全量同步；客户端暂存的全量快照落地，并做"静默重基线"（记录背包内容但不学习，避免创造期间获得的物品变成知识）
  - 离线/停服时清理冻结状态；多玩家场景下每个玩家按自己的游戏模式独立判定

### Tests
- 新增 `RecipeGateBypassTest`：旁路下全部可见、写操作冻结、开关推进版本号

## [1.0.0] - 2023-09-15

### Added
- This is a default template changelog that follows the [KeepAChangelog Convention](https://keepachangelog.com/en/1.1.0/)
