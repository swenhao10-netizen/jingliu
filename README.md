# 净流

一个 App 里刷知乎、B站、抖音，三站共用一套屏蔽词。

- 知乎：原生界面，接口与 x-zse-96 签名取自 [Zhihu++](https://github.com/zly2006/zhihu-plus-plus)（AGPL-3.0）。
- B站：原生界面 + Media3 播放，WBI 签名参考 [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus)（GPL-3.0）。
- 抖音：网页版，注入脚本压成手机布局、命中屏蔽词自动跳过。

下载：Releases 里的 `nightly` → `jingliu.apk`。

许可证：AGPL-3.0。

界面玻璃效果（ui/liquid、Glass.kt）沿用知行的实现，底层库 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）。
