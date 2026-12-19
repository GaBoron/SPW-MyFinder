# SPW MyFinder

用于测试 MyDockFinder 顶栏歌词兼容性的 Windows 版 SPW 插件。插件读取椒盐音乐当前歌词的原文，在桌面底部显示单行透明窗口。可以拖动文字调整位置。切歌、歌词清空或播放结束时窗口会隐藏。

**兼容性限制**　插件只提供桌面歌词窗口。MyFinder 有自己的窗口识别规则，可能只在桌面看到歌词。插件不会修改 MyDockFinder 配置，也不会替换播放器的歌词。

## 试用

1. 在 SPW 的插件管理中导入构建生成的 `.spmod` 并启用，播放一首带时间轴的歌曲。
2. 确认桌面歌词随歌曲换行。测试时可先关闭其他桌面歌词，以便确认来源。
3. 在 MyDockFinder 的「偏好设置 → MyFinder → 通用」中启用「显示音乐播放器歌词」，观察顶栏是否出现相同的歌词。
4. 如需关闭窗口，在 SPW 中停用 SPW MyFinder。

## 构建

使用 JDK 25，在项目根目录运行以下 PowerShell 命令。

```powershell
.\gradlew.bat test plugin --no-daemon
```

插件输出到 `build/libs/spw-myfinder-0.1.0.spmod`。测试使用模拟播放事件和离屏绘制，无需启动播放器。
