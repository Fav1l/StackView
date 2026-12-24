# docs/samples — 本地测试样本

这个目录保存源生态研究用的样本说明。**原始第三方源清单不提交到 git**（体积、来源与内容时效性；异次元清单中含成人/灰产条目），只保留哈希、统计与说明。

## 文件

| 文件 | 是否入库 | 说明 |
|---|---|---|
| `yuedu-shuyuan.json` | 否（本地） | 开源阅读书源 22 条，163,824 B；用户给的 bitbucket 演示地址。 |
| `yiciyuan-74.json` | 否（本地） | 异次元图源下载物 1,673,244 B，纯 Base64 文本。 |
| `yiciyuan-74.decoded.json` | 否（本地） | Base64→zlib 解压后的 JSON 数组，848 条，5,027,463 B。 |
| `import-sample.txt` | 是 | 我们写的 528 B 原创导入样章（3 章），用于 Android 真机文件选择器验证；不是第三方内容。 |

## 哈希

- `yuedu-shuyuan.json` — SHA-256 `00644eda44f0fcabcfc015a024480376638d5e7a381a2010aeedfca5aa797845`
- `yiciyuan-74.json` — SHA-256 `f0f8b0562c0cbb018d3a7de2a15b6dca27ba8467ff8bfa2275a73863942fc861`
- `yiciyuan-74.decoded.json` — SHA-256 `de882e330d04d78a36360ad23916d09e06a0a263fabbfa3dbabb28c8a1d8cf35`

## 来源与日期

- 开源阅读：<https://bitbucket.org/xiu2/yuedu/raw/master/shuyuan>
- 异次元：<https://www.yck2027.vip/yiciyuan/tuyuans/json/id/74.json>
- 拉取日期：2026-12-24；通过本机代理，TLS 波动时用 `curl --http1.1 --ssl-no-revoke`。

## 复现步骤

1. 用上面的 URL 下载两个文件到本目录（名字保持一致）。
2. 异次元：`python tools/decode_sample.py` → 生成 `yiciyuan-74.decoded.json`（Base64 校验 + zlib 解压 + 读 JSON）。
3. `cargo run -p stackview-core --example source_probe -- docs/samples/yuedu-shuyuan.json docs/samples/yiciyuan-74.json`
4. 对照 [source-format-study.md](../research/source-format-study.md) 与 [source-probe-output.txt](../research/source-probe-output.txt)。

再次提醒：**异次元是漫画平台，这 848 条是图源，不是小说书源。** 源清单里的内容归各站点所有，是否可用/合法由使用者自行判断；本项目不打包源内容、书籍正文或漫画图片。
