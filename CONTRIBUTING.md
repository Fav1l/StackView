# 贡献指南

感谢关注。这是一个**未完成的实验性项目**，全部代码与文档由 AI 生成、按里程碑人工验收；
上游仓库已在 V2 落定后归档，**不再接受 issue / PR**。
本文件保留给 fork 之后继续开发的人使用。已知缺口见 README「已知问题」与
[docs/v2/roadmap.md](docs/v2/roadmap.md) 各阶段的「未完成」条目。

## 开始之前

1. 读 [README.md](README.md)。[AGENTS.md](AGENTS.md) 是 AI 开发期间使用的协作说明，可选读，不是贡献的前置要求。
2. 看 [docs/v2/roadmap.md](docs/v2/roadmap.md) 了解 V2 各阶段已完成项、实测门禁数字与未完成清单。
3. 大改动先开 Issue 说清楚要改什么，避免重复劳动。

## 开发环境

- Rust 1.100.1（`rust-toolchain.toml`）；`cargo test --workspace` 即可。
- Android 需要 JDK 17 + Android SDK(API 36) + NDK 30.0.16248370；`cd apps/android && ./gradlew :app:assembleDebug`。
- Windows 仅 `cargo build -p stackview-windows` 需要 Windows 10/11。
- 详细环境与命令见 README「快速开始」。

## 提交之前（CI 门禁）

本地必须跑过：

    cargo fmt --all -- --check
    cargo clippy --workspace --all-targets --offline -- -D warnings
    cargo test --workspace

Android 另需 `:app:assembleDebug` 通过。

## Pull Request 要求

- 说明「改了什么、为什么、关联哪个里程碑 / issue」。
- 附上验证方式（跑了什么命令 / 截图 / 复现步骤）。**没验证的别写已验证**。
- 纯文档改动也要过链接检查：`python tools/check_docs_links.py`。
- 小步提交，一次只做一件事；提交信息写清楚动机。

## 不建议的改动

- 不要提交第三方书源 / 图源清单（`docs/samples/*.json` 已在 .gitignore）。
- 不要提交任何真实用户数据、账号、Cookie 或个人路径。
- 不要以「效率」为由跳过验证；这个项目反复栽在「看起来做完」上（见 AGENTS.md）。

## 报告问题

用仓库 Issue 模板（Bug report / Feature request）。安全问题请按 [SECURITY.md](SECURITY.md) 私下报告。
