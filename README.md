# 通知筛（NotifySieve）

LSPosed 通知拦截模块。只作用于系统框架，在通知入队前判定，不注入任何应用。

## 功能
- 按标题、正文、渠道 ID 匹配：含任一、含全部、完全相同、正则；可加排除词、限定应用。
- 放行规则优先于拦截规则；规则修改后无需重启。
- 通话、闹钟、导航、媒体、前台服务始终放行；验证码默认放行。
- 本机记录（最多 2000 条），可据此新建规则、试跑规则；规则可导入导出。应用被强制停止时照常拦截，记录在下次打开应用时补上（期间重启手机会丢失未写入的记录）。
- 可隐藏桌面图标，之后从 LSPosed 的模块列表打开。
- 全局关键词不作用于系统自身通知，需在规则里明确选中该应用。
- 判定出错即放行；system_server 连续 3 次启动后未稳定运行 2 分钟，下一次启动不装 Hook。

## 要求
Android 10+，支持 libxposed API 101 以上的 LSPosed。启用或更新模块后需重启手机。

## 构建
JDK 17、Gradle 8.7：`gradle testDebugUnitTest assembleDebug`

`app/libs` 是 Maven Central 上 `io.github.libxposed` 102.0.0 各 AAR 中的 `classes.jar`。它们采用 Apache License 2.0，见 `app/libs/LICENSE-libxposed.txt`。
