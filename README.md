# Gamepad Studio

Windows 手柄测试与按键映射工具。插上手柄即可实时看到**按键、摇杆、扳机、十字键**的状态，
支持自定义映射方案（JSON）、震动测试（Switch Joy-Con HD 震动 / Xbox SD 触觉），
并附带一键安装程序，装完桌面直接启动。

![测试台](docs/images/tester.png)

## 功能

| 模块 | 说明 |
| --- | --- |
| 测试台 | 设备信息、摇杆轨迹与死区、17 个语义按键高亮、扳机行程、原始通道数据、按键事件日志 |
| 手柄测评 | 按键→摇杆→扳机三步体检，自动打分（S/A/B/C/D）、列缺陷清单，一键导出可分享的报告长图 |
| 游戏库 | 扫描本机游戏（注册表 + Steam 库）并一键后台启动；识别 MuMu 模拟器（含发烧版），列出并启动里面装的手游 |
| 社区 | 注册 / 登录、发帖、点赞、UID 徽标（金底「认证」/ 金边「靓号」）、个性化称号 / 配色 / 签名，数据托管在云端，重装不丢 |

## 管理后台（/admin）

服务端自带一个网页管理后台，开局域网 / 公网都能用，界面是深色单页，不依赖任何前端框架。

启用方式：给服务进程加两个环境变量后重启。

```
GS_ADMIN_PASS=<管理员密码>       # 不设就整个后台关闭
GS_ADMIN_SECRET=<随机长字符串>    # 会话签名密钥，不设则每次重启掉登录
```

功能：

| 模块 | 能干什么 |
|------|---------|
| 概览 | 用户 / 帖子 / 评论 / 点赞数，今日与 7 天新注册，认证与靓号数量，封禁数，最近操作、最新注册 |
| 用户 | 搜索（用户名 / UID / 称号）、改称号与签名与配色、直接指定徽标（认证 / 靓号 / 自动）、封禁、改角色、删号（连带帖子评论点赞） |
| 帖子 | 搜索标题 / 正文 / 作者，删除（连带评论和点赞） |
| 评论 | 全站评论列表，删除 |
| 公告 | 发公告（同时只生效一条，等级分普通 / 重要），停用、启用、删除；客户端和官网都会读 `/api/notice` |
| 日志 | 后台每一步操作都有审计记录，分页查看 |
| 工具 | 导出用户 / 帖子 / 评论 JSON，在线热备份数据库 |

登录用 HttpOnly Cookie + HMAC 签名，12 小时有效；密码只在服务端环境变量里，不进数据库。

```
https://<你的域名>/admin
```

API 一览：`POST /admin/api/login`、`POST /admin/api/logout`、`GET /admin/api/overview`、
`GET /admin/api/users`、`POST /admin/api/users/{uid}`、`DELETE /admin/api/users/{uid}`、
`GET /admin/api/posts`、`DELETE /admin/api/posts/{pid}`、`GET /admin/api/comments`、
`DELETE /admin/api/comments/{cid}`、`GET|POST /admin/api/notices`、
`POST /admin/api/notices/{id}/toggle`、`DELETE /admin/api/notices/{id}`、
`GET /admin/api/logs`、`GET /admin/api/export?kind=users|posts|comments`、`GET /admin/api/backup`
| 摇杆校准 | 自动采集中心零点与行程、独立死区、漂移过滤、5 种响应曲线、X/Y 反向、扳机行程校准与反向，方案按手柄自动匹配加载 |
| 3D 模型 | 自绘软件投影渲染，拖动机身旋转 / 自动旋转 / 复位视角，按键摇杆实时高亮 |
| 按键映射 | 捕获手柄来源 → 指定输出（键盘/鼠标、虚拟 Xbox 360、虚拟 DualShock 4）；触发模式支持按住 / 按下切换 / 连发（2–30 Hz）/ 宏序列；方案存为 JSON，可加载/分享 |
| 轮询统计 | 有效频率、平均间隔、P99、抖动 σ、最差帧、卡顿与断流计数，间隔走势图与一句话结论，可导出 CSV |
| 震动测试 | 4 种波形（持续/脉冲/渐强渐弱/心跳）、低频高频独立强度、单通道分测，带包络可视化 |
| 关于 | 运行环境自检（pygame/SDL、hidapi、vgamepad、ViGEmBus、键盘注入）、数据目录、快捷键 |

支持设备：Xbox 系列（XInput / 蓝牙）、DualShock 4 / DualSense、Switch Pro Controller、
Joy-Con（L/R，走 HID 直连读报文与 HD 震动）、各类通用 HID 手柄。

## 快速开始

### 方式一：安装包（推荐）

1. 运行 `GamepadStudio-Setup-1.4.0.exe`，按向导完成安装（默认包含 Python 运行时与全部依赖，离线可装）；
2. 桌面出现「Gamepad Studio」快捷方式，双击启动；
3. 手柄 USB 直连或蓝牙配对后，左侧设备列表会自动出现该手柄，点选即可开始测试。

安装程序会创建以下目录结构：

```
C:\Program Files\Gamepad Studio\
├─ runtime\     内嵌 Python 3.11 + pygame/hidapi/inputs/vgamepad
├─ app\         Gamepad Studio 程序、字体、示例映射方案、文档
└─ tools\       依赖自检脚本、ViGEmBus 驱动安装包
```

### 方式二：源码运行

```powershell
pip install pygame hidapi inputs vgamepad
$env:PYTHONPATH = "src"
python -m gamepadstudio.main
```

## 目录结构

```
GamepadStudio/
├─ src/gamepadstudio/          程序源码
│  ├─ main.py                  入口（日志 / DPI / 截图自检）
│  ├─ paths.py                 安装版与源码版的路径解析
│  ├─ settings.py              %APPDATA%\GamepadStudio\settings.json
│  ├─ core/                    设备与输入
│  │  ├─ model.py              DeviceInfo / PadState / 死区与归一化
│  │  ├─ layouts.py            SDL 通道 → 语义按键，品牌布局标签
│  │  ├─ backend_sdl.py        pygame/SDL2 后端（枚举、轮询、震动）
│  │  ├─ backend_hid.py        hidapi 后端（Nintendo 设备线程读报文）
│  │  ├─ hid/joycon.py         Joy-Con 协议：0x30 报文解析 + 震动编码
│  │  ├─ device_manager.py     双后端聚合、热插拔、震动路由
│  │  ├─ game_library.py       注册表 / Steam 扫描、MuMu 检测与手游启动
│  │  ├─ community.py          社区 REST 客户端（注册 / 登录 / 发帖 / 点赞 / 个性化）
│  │  ├─ mapping.py            映射方案 JSON、来源捕获、输出换算
│  │  ├─ rumble.py             波形引擎（包络调度）
│  │  └─ virtual_pad.py        ViGEmBus + vgamepad 虚拟手柄
│  ├─ gui/                     pygame 自绘界面
│  │  ├─ app.py                主循环、侧边栏、状态栏、页面调度
│  │  ├─ widgets.py            即时模式控件库
│  │  ├─ theme.py              配色与字体
│  │  └─ screens/              十个页面（测试台 / 手柄测评 / 游戏库 / 社区 / 校准 / 3D / 映射 / 统计 / 震动 / 关于）
│  └─ platform/                Windows 原生能力
│     ├─ win_keyboard.py       SendInput 键盘鼠标注入
│     └─ win_dialog.py         comdlg32 原生文件对话框
├─ server/                     社区后端（FastAPI + SQLite，可自行部署）
│  ├─ app.py                  主服务：注册 / 登录 / 帖子 / 评论 / 点赞 / 个性化 / 公告
│  └─ admin_panel.py          管理后台：/admin 网页 + JSON API（用户、内容、公告、日志、备份）
├─ profiles/                   示例映射方案（JSON）
├─ assets/                     字体（思源黑体 SC）、图标
├─ installer/                  NSIS 安装脚本
├─ build/                      打包脚本与产物
├─ tests/                      单元测试（33 项）
└─ docs/                       使用说明、架构说明、界面截图
```

## 按键映射 JSON 格式

```json
{
  "schema": "gamepadstudio.mapping/1",
  "name": "FPS · 键盘映射",
  "target": "keyboard",
  "deadzone": 0.12,
  "invert_axes": ["ly", "ry"],
  "bindings": [
    {"source": "button:rb", "action": "keyboard:mouse_left"},
    {"source": "axis:rt:+", "action": "keyboard:SPACE"}
  ]
}
```

* `source`：`button:<语义键>` 或 `axis:<轴>:<+ / ->`（轴：`lx ly rx ry lt rt`）
* `action`：`keyboard:<按键或组合>`、`virtual:<手柄键>`、`none`
* `target`：`monitor`（仅监视）、`keyboard`、`virtual_xbox360`、`virtual_dualshock4`

界面上的「启用输出」默认关闭 —— 只有显式打开后才会真的向系统发送按键或驱动虚拟手柄。

## 打包

```bash
python build/build_installer.py          # 组装 runtime + 调 NSIS 出安装包
python build/make_icon.py                # 重新生成图标
python -m unittest discover -s tests -t .   # 单元测试
```

详见 [docs/架构与打包.md](docs/架构与打包.md)。

## 开源组件与协议参考

* [pygame](https://github.com/pygame/pygame) / SDL2 —— 设备枚举、输入轮询、触觉反馈
* [hidapi](https://github.com/apmorton/pyhidapi) —— Joy-Con 直连读写
* [vgamepad](https://github.com/yannbouteiller/vgamepad)、[ViGEmBus](https://github.com/nefarius/ViGEmBus) —— 虚拟手柄输出与驱动
* [Nintendo_Switch_Reverse_Engineering](https://github.com/dekuNukem/Nintendo_Switch_Reverse_Engineering) —— 报文布局与震动编码公式
* [joycon-python](https://github.com/ytai/joycon-python) —— 输出报文握手流程参考
* [gamepad-tester](https://github.com/robertodr/gamepad-tester) —— 界面信息组织参考
* [inputs](https://github.com/zeth/inputs) —— 键盘/手柄事件抽象参考

字体：Noto Sans CJK SC（SIL Open Font License）。

## 许可

MIT
