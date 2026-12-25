## 改动说明

<!-- 说清楚改了什么、为什么、涉及哪个 M 子项。50/50 各推进了什么？ -->

## 验证（必填）

- [ ] 已在本地运行 `cargo fmt --all -- --check`
- [ ] 已在本地运行 `cargo clippy --workspace --all-targets --locked -- -D warnings`
- [ ] 已在本地运行 `cargo test -p stackview-core --locked`
- [ ] 已在本地运行 `cargo test -p stackview-windows --locked`
- [ ] 涉及公共 API 的改动已触发 workspace 全量 `cargo check --workspace --all-targets --locked`

### 运行时冒烟（窗口 / 对话框 / 列表虚拟化改动必填）

- 可重复命令：
- 观察到的结果 / 日志 / 截图路径：
- 若涉及 WinUI / Reactor / COM / WinRT 生命周期：是否实际运行并验证过？（**禁止只读代码判断**）
- 未做/未过的项目与原因：

## 风险与回滚

<!-- 新增已知缺陷、证据缺口、回滚方式。 -->
