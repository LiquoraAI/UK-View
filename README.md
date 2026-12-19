# UK View 0.2

[**在 Android 电视上试用**](#从源码构建)　·　[反馈问题](https://github.com/LiquoraAI/UK-View/issues/new)

为 Android 9 及以上电视制作的个人播放器，包名为 `tv.local.ukview`。使用 Media3 的 DASH 播放器，直接读取 BBC 网站的节目、播放清单和可用英文字幕。此客户端由个人独立制作，与 BBC 无隶属关系。使用时须符合 BBC 的地区、电视许可和相关服务条款。没有账号同步、下载或字幕翻译功能。可选用 Cisco Secure Client 发起 VPN 连接。

![UK View 首页的热门点播和直播频道](docs/screenshots/home.png)

播放时按确定键打开控制栏，可以切换字幕、调整画质或收藏节目。

![UK View 直播字幕与画质控制栏](docs/screenshots/captions.png)

## 节目目录

首页展示热门节目、分类、直播、最近观看和 BBC 首页推荐。分类展示网站提供的首批专题卡片。要查找更多节目，请使用 A–Z。索引按需加载，每个条目可以是一部电影、一集或整个系列。节目数量随 BBC 上架及下架变化，出现在目录中不保证可播放。海报缓存在超过约 128 MiB 时分批清理。版本名为 0.2，Android versionCode 为 6，可以覆盖安装同签名的 1.3.1。

## 遥控器

- 首页用左右键选节目，上下键换行。顶部可选分类、A–Z、直播、搜索、我的。分类按 BBC 专题展示。A–Z 按英文标题首字母或数字浏览，自动合并分页，每 20 条换一行。搜索合并 BBC 返回结果与对应首字母下的标题匹配。多季节目先选季，再选集。按返回逐层返回。
- 确定键打开播放控制栏。向右一次选字幕，再按确定切换。遥控器有菜单键时也可在播放中直接切换。字幕默认开启，会记住选择。字号以 1080p 界面为基准为 60 px，常规字重，底部居中，控制栏打开时自动上移。
- 控制栏关闭时，上下切换直播频道，点播左右跳转 10 秒，同方向 650 毫秒内的重复按键合并处理。返回键先关闭浮层，再退出播放。
- 自动画质随线路变化。手动画质会优先选择不超过指定分辨率的可用档位。画面右上方显示当前视频分辨率和帧率。缓冲频繁时请选择自动。
- 收藏、历史和断点保存在电视本地。不会从 Cisco 提取配置或凭据。节目、图片和字幕依赖 BBC 在线服务，页面结构变动可能需要更新解析逻辑。

## 启动时连接 AnyConnect（可选）

默认关闭。先在电视的 Cisco Secure Client 中创建并测试连接。回到 UK View 顶部导航，按遥控器菜单键，填写完全相同的连接名称并保存。再次打开可关闭自动连接。连接名称栏只填写名称。可选的密码栏用于下方的登录辅助，不需要此功能时留空。

如果 Cisco 禁用了外部控制，请先了解此设置会影响设备上的其他应用。选择“提示”可逐次确认请求。UK View 在调用 URI 中只发送连接名称。Cisco 仍会负责身份认证。连接成功后应用尝试返回并刷新节目单。检测到已有 VPN 时保留当前连接，不核实出口国家。退出 UK View 不会断开 VPN。

### 可选的 Cisco 登录辅助

该功能默认关闭。在可信的私人电视上，先确认 Cisco 已记住正确的用户名和服务器。通过上面的设置保存密码，再在系统无障碍设置中开启 UK View · Cisco 登录。固定密码使用 Android Keystore 的 AES-GCM 密钥加密，密文与连接名称绑定。关闭自动连接清除密文；停用辅助服务需另到系统无障碍设置操作。任何能打开本机应用的人都可能使用已配置的连接。

辅助服务只订阅 Cisco 的界面事件，在本应用发起连接后的 45 秒内识别登录页。只确认已填用户名，再对密码框提交一次。适配环境为 Cisco Secure Client 5.1.5.56、中文连接按钮和英文服务器提示。若窗口、语言或认证流程变化，请手动登录。不会处理验证码、证书警告或额外授权。强行停止应用可能使系统关闭其无障碍服务，必要时重新启用。

## 电视与播放依赖

在 Android 9（API 28、32 位 ARM）电视上验证过。使用 Android 系统解码器，不依赖 Kodi、Google Play 服务或外部播放器。直播频道列表固定，节目和清晰度取决于在线服务、网络和设备。仓库不提供媒体、账号或观看权限。请遵守 [BBC 条款](https://www.bbc.co.uk/usingthebbc/terms/) 和 [TV Licence 要求](https://www.tvlicensing.co.uk/iplayer/need-a-licence)。

## 代码导读

| 文件 | 职责 |
| --- | --- |
| [Home.java](src/Home.java) | 遥控器焦点、页面、ExoPlayer 生命周期、画质和字幕 |
| [Bbc.java](src/Bbc.java) | 频道目录、网页数据解析、可用视频和字幕地址 |
| [LiveText.java](src/LiveText.java) | 直播 TTML 分片加载及按媒体时间同步 |
| [Store.java](src/Store.java) | 本地收藏、历史和播放进度 |
| [libs.sh](libs.sh) | 用 D8 把依赖转换为第二个 DEX 文件 |

运行库包括 AndroidX Media3 1.4.1（ExoPlayer、DASH、Common、DataSource、Database、Decoder、Extractor、Container）、Guava Android 33.0.0、failureaccess 1.0.1，以及 AndroidX Annotation 1.5.0、Collection 1.2.0、Core 1.8.0 和 ExifInterface 1.3.6。

## 从源码构建

使用 macOS 和 JDK 17。脚本使用 macOS 版 AAPT2，默认查找 Homebrew 的 openjdk@17，也会查找 PATH。准备 bash、curl、zip、unzip、openssl、shasum 和 Android Platform Tools 的 adb。无需 Android Studio 或 Gradle。

[依赖清单](buildtools/dependencies.lock) 逐项记录 SHA-256、文件名和下载地址。[下载脚本](buildtools/fetch) 校验文件后提取 Android API 35 的 android.jar 和 AAPT2 8.7.3。编译使用 javac、R8/D8 8.7.18 和 apksig 8.7.3。应用最低 API 28，目标 API 34。


```sh
git clone https://github.com/LiquoraAI/UK-View.git
cd UK-View
bash buildtools/fetch
bash build.sh
```

构建完成后脚本验证 APK 签名并输出 SHA-256。第一次构建生成独立的 signing.p12 和 signing.pass。请私下备份，后续覆盖安装需沿用原签名。可用 SIGNING_DIR 指定已有签名目录，若存在 .signing-dir 则优先使用其中的路径。请勿上传签名、密码或个人设备设置。

## 安装与验证

电视开启 ADB 调试，在电视端确认授权。下面的命令在项目根目录运行。先将 TV 改成自己的设备地址，USB 连接可跳过 adb connect 并使用设备序列号。

```sh
TV='电视地址:5555'
adb connect "$TV"
adb devices
export ANDROID_SERIAL="$TV"
ADB=adb bash deploy.sh "$TV"
adb disconnect "$TV"
```

安装后用遥控器打开一个直播频道和一集点播，检查字幕、跳转和断点恢复。只有直播无字幕时，先确认频道提供 TTML，再检查 LiveText 的时间同步。目录为空时检查 Bbc 的网页解析和网络。更新运行库后先运行 `bash libs.sh` 再构建，避免沿用旧的依赖 DEX。
