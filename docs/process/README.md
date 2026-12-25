# 工程流程总览（StackView · 企业级）

> **效力**：本目录细化 [AGENTS.md](../../AGENTS.md) §5（证据与交付纪律）与 §6（文件与工程安全纪律），**低于 AGENTS、高于 README**；冲突以 AGENTS 为准，并回头修订本目录。
> **定位**：把「怎么改代码、怎么证明改对了、怎么发出去、出错怎么复盘」写成可复用流程，不靠会话记忆。

## 1. 五个阶段

| 阶段 | 入口 | 产物 | 出口（硬门） |
|---|---|---|---|
| D0 发现 | 用户原话 / 缺陷 / 审计缺口 | 任务卡（1 页，模板见 playbook §2） | 目标、验收标准、影响面、是否触发 ADR 全部写明 |
| D1 决策 | 涉及架构 / 选型 / 红线 / 部署形态 | 新 ADR 或修订现行 ADR | 证据可核验；替代方案与淘汰理由写明；置信度标注 |
| D2 实现 | 任务卡 + ADR | 代码 + 测试 | 本地门禁按矩阵全绿（playbook §7） |
| D3 验证 | 代码完成 | 运行时证据（trace / 截图 / JSON） | 二元 Gate 全过；未过项在原文件明写，不许口头记录 |
| D4 交付 | Gate 通过 | 提交 / 发布物 / 归档 | CI `ci-gate` 绿；文档同步；证据归档进 `docs/audit/` |

**任何阶段不得跳过 D3 宣布完成。**「编译通过」「本地跑了一下」都不算 D3。

## 2. 横切机制

- **证据分级**：每条结论标 [实测] / [官方文档] / [社区报告] / [推断]；[实测] 必须给可重复命令与产物路径。
- **ADR 不可静默改写**：架构、选型、红线、部署形态变更必须写 ADR；旧 ADR 只能标注「被谁修订」，不能凭空重写。
- **CI 门禁**：`fmt` / `core-linux` / `windows` / `android` / `ci-gate`，详见 [ci-gate.md](../ci-gate.md)。
- **归档**：审计与事故证据存 `docs/audit/<YYYY-MM-DD>-<主题>/`，只追加不改写。
- **复盘**：事故与 Gate 失败按 [incident-and-retro.md](incident-and-retro.md) 转成流程 / CI / 文档改动。

## 3. 文档索引

| 文档 | 用途 |
|---|---|
| [engineering-playbook.md](engineering-playbook.md) | 任务卡、分支、提交、评审、Definition of Done、门禁矩阵、AI 失败模式库 |
| [release.md](release.md) | 版本号、渠道、Windows 安装版/便携版、Android 发布、回滚与热修 |
| [incident-and-retro.md](incident-and-retro.md) | 事故分级、停线规则、时间线模板、自我优化回路 |
| [android-emulator-policy.md](android-emulator-policy.md) | 安卓验证环境分级（AVD 主环境 / 第三方仅辅助）、第三方风险清单、结论标注规则 |
| [../ci-gate.md](../ci-gate.md) | CI 门禁组成与运行时冒烟清单 |
| [../roadmap.md](../roadmap.md) | 里程碑与 Gate 的现行状态 |
| [../audit/2026-12-25-stack/README.md](../audit/2026-12-25-stack/README.md) | 双端技术栈审计证据存档 |
| [../adr/0005-windows-desktop-stack-audit.md](../adr/0005-windows-desktop-stack-audit.md) | Windows 技术栈决策 |
| [../adr/0006-android-stack-audit.md](../adr/0006-android-stack-audit.md) | Android 技术栈决策 |

## 4. 角色

本项目由**维护 AI** 承担全部角色，但角色必须显式切换、不得自评放水：

1. **提出者**：写任务卡、定义验收标准（不写实现）。
2. **实现者**：只按任务卡与 ADR 写代码。
3. **反方**：独立找缺陷（重大决策另起子代理，双方互不可见）。
4. **验证者**：只认运行证据与 CI，不认「我读过代码了」。

**同一人格不得同时当实现者与验证者并给出「通过」。** 验证结论必须绑定命令与产物路径。

## 5. 与既有文件的分工

- 理念、红线、长期约束 → [AGENTS.md](../../AGENTS.md)
- 架构与选型 → `docs/adr/`
- 里程碑状态与验收证据 → [docs/roadmap.md](../roadmap.md)
- 「现在能跑什么、还没做什么」→ [README.md](../../README.md)
- 怎么改、怎么验、怎么发、怎么复盘 → **本目录**
