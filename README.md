# SPW MyFinder

在 Windows 的 MyDockFinder 顶栏显示椒盐音乐当前播放的单行歌词。歌词来自 SPW，使用播放器或其他插件选定的原文。插件不会联网搜词，也不会修改 MyDockFinder 的配置。

[![v0.1.0](docs/badges/release.svg)](https://github.com/GaBoron/SPW-MyFinder/releases/tag/v0.1.0) ![Windows](docs/badges/windows.svg) [![安装指南](docs/badges/install.svg)](#开启顶栏歌词) [![故障排查](docs/badges/troubleshoot.svg)](#看不到歌词时) [![构建指南](docs/badges/build.svg)](#构建和联调)

## 开启顶栏歌词

1. 启动 MyDockFinder，在「偏好设置 → MyFinder → 通用」中开启「显示音乐播放器歌词」。
2. 在 SPW 的插件管理中导入 `spw-myfinder-0.1.0.spmod` 并启用。
3. 播放一首带时间轴歌词的歌曲。顶栏应随歌曲换行，暂停时保留当前行，切歌或播放结束时清空。

顶栏换行时，上一句向上淡出，下一句由下方依次浮入。SPW 提供与原文匹配的逐字时间时，唱到的字会轻轻抬起并逐渐提亮。暂停时高亮停在当前位置，拖动进度条后跟随新的进度。只有整句时间的歌词保留换行动画。

歌词按顶栏实际高度绘制，24 像素高的顶栏使用 18 像素字号，长句会缩小以完整显示。优先使用本机的 MiSans Demibold。若未安装，依次尝试 MiSans Medium、苹方、思源黑体和系统字体。无需另装字体。

**浅色背景上看不清歌词时**，在「偏好设置 → MyFinder → 通用」开启「显示彩色播放器歌词」，然后重启 MyDockFinder。插件会读取当前 MyDockFinder 的这项设置，在白字边缘加一圈细暗边。单色模式或无法读取设置时不加描边，字色由 MyFinder 决定。

MyFinder 运行时，插件通过屏幕外的透明窗口提供歌词，桌面不额外显示一份。短暂的歌词空白会立即清空文字，连续两秒没有歌词时释放窗口。未检测到 MyFinder 或窗口创建失败时，歌词会显示在桌面底部，可以拖动。重新启动 MyFinder 后，在下一次歌词更新时切回顶栏。要完全关闭歌词，请在 SPW 中停用插件。

## 看不到歌词时

- **顶栏空白**　先确认 SPW 播放页有同步歌词，再检查「显示音乐播放器歌词」开关。单独开启媒体控制不会显示歌词。顶栏空间不足时可收起其他图标。
- **显示了其他播放器的歌词**　关闭其他桌面歌词来源，再重新启用本插件。MyFinder 自行选择捕获的窗口。
- **只有桌面歌词**　确认 MyFinder 顶栏正在运行，再停用并重新启用插件。

插件使用 MyFinder 1.19.2 可识别的桌面歌词窗口类名和标题。这种识别方式依赖 MyFinder 的版本和设置。

## 构建和联调

在项目根目录使用 JDK 25 运行 `.\gradlew.bat test plugin --no-daemon`。安装包生成在 `build/libs/spw-myfinder-0.1.0.spmod`。常规测试无需启动播放器或 MyFinder。

要单独检查顶栏，请先开启 MyFinder 歌词并关闭其他桌面歌词来源，包括已运行的 SPW MyFinder。运行 `.\gradlew.bat finderCheck --no-daemon` 会在独立进程中从安装包加载插件。观察测试歌词的换行、逐字提亮、暂停、跳转和清空。此检查不会向 SPW 安装插件。
