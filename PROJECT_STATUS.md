# 2026-12-13
1.0.0 测试版已构建并运行。最终一次 UI 变更为 WindowWeather 贴屏粒子层，挂载在 MainActivity 的首页滚动区之上，顶栏之下，由 Scene 调度。支持在视觉设置关闭。测试范围和未完成项见测试报告与功能完成清单。
新增中文空气等级与时段详情玻璃弹窗，等级判断见 Meteo.airGrade。
定位详见 Places，离线库由 tools/geonames.cjs 构建。系统模式对应 theme=4。应用内弹窗统一使用 GlassPrompt。
目前首页换装见 Walker 和 Meteo.wardrobe，设置入口 wardrobePage。农历格式统一由 Meteo.lunarDate 负责。关于、隐私与数据来源已拆分。
首页模块使用长按拖放排序，顺序写入 order，未改变开关的隐藏含义。
最新一轮仅重绘 Walker 及其动画，保留已有选择和穿搭规则。
城市排序使用 enableSorting，定位信息随整行移动。官方预警尚未接入，当前提醒由本地计算。
