# 南师大 App 接口调研与电费小组件（脱敏版）

> 整理南京师范大学 App Android 安装包、缴费大厅、一卡通、生活用水、课表、统一认证、智慧公寓及网上服务大厅等入口中可观察到的接口与组件面，并附带一个已脱敏的 Android 电费桌面小组件源码。
> **本项目为个人学习与自用研究整理，与南京师范大学官方无关。**
> 最近更新：2026-12-28（新增校园码 ehallapp lwPsXykApp 接口与 WAF 约束，见 [增量调研 2026-12-28](docs/南师大接口增量调研-2026-12-28.md)）。

## 安全与使用边界

- **这是公开仓库（脱敏归档）。** 仓库内所有资料均为静态分析或匿名 / 本人只读查询的脱敏结果；请勿在 issue、PR 或提交里附带账号密码、Cookie、token、个人课表或电量读数。
- 仓库**不包含**签名盐值、第三方固定参数口令、任何 token / Cookie / 密码、个人账号信息、真实宿舍房间与电量读数、签名密钥库、已签名 APK、原始抓包响应或原始 H5 打包文件。
- 签名盐值与 UWC 协议固定口令需要在本地通过环境变量 `NNU_SIGN_SECRET`、`NNU_UWC_DES_KEY`、`NNU_UWC_MERCHANT_KEY` 注入；仓库内只保留算法。
- 接口可能随学校系统升级而变更。写操作通常需要登录态（`h5Token` 等），本仓库不提供绕过登录或代缴费的能力。
- 请仅查询本人或已获授权的房间、本人用水码，遵守学校网络与个人信息保护相关规定，不要批量探测或尝试未授权操作。
- 本仓库以 **GNU General Public License v3.0（GPL-3.0-only）** 发布，全文见 [LICENSE](LICENSE)。

## 目录

| 路径 | 说明 |
|---|---|
| [docs/南师大App能力调研.md](docs/南师大App能力调研.md) | 完整调研文档（脱敏版）：入口、签名算法、已验证接口、电费地址树、小组件说明等 |
| [api/payment-hall-endpoints.json](api/payment-hall-endpoints.json) | 缴费大厅 30 个接口的结构化清单（常量、路径、用途、匿名可用性） |
| [api/payment-hall.openapi.json](api/payment-hall.openapi.json) | 7 个匿名实测成功的只读接口的 OpenAPI 3.0 规范 |
| [api/easytong-endpoints.json](api/easytong-endpoints.json) | 一卡通 H5 的 125 个 `URL_` 常量 / 124 条唯一路径及匿名白名单、推定用途 |
| [api/easytong.openapi.json](api/easytong.openapi.json) | 3 个一卡通匿名只读接口的 OpenAPI 3.0 规范 |
| [api/water-code-endpoints.json](api/water-code-endpoints.json) | 生活用水（UWC WebApp）2 个用水码接口、3DES + sign 报文协议与返回字段 |
| [api/schedule-ehall-endpoints.json](api/schedule-ehall-endpoints.json) | 课表（ehallapp wdkbMobile）7 个 `.do` 接口、参数与字段说明 |
| [api/auth-sso-endpoints.json](api/auth-sso-endpoints.json) | 统一身份认证（CAS）与校园卡 / 课表 SSO 回调链路、域约束 |
| [api/campus-code-endpoints.json](api/campus-code-endpoints.json) | 校园码（ehallapp lwPsXykApp）页面入口、2 个业务接口、WAF 约束与刷新规则 |
| [api/dormitory-utility-endpoints.json](api/dormitory-utility-endpoints.json) | 智慧公寓水电相关的 3 个接口说明（需登录 token） |
| [api/dormitory-endpoints.json](api/dormitory-endpoints.json) | 1106 条智慧公寓接口的增强索引：客户端键名、已观测方法和参数线索（静态未逐一验证） |
| [api/dormitory-adorn-urls.csv](api/dormitory-adorn-urls.csv) | 从智慧公寓前端静态提取的 1106 个去重 `module,path` 组合（未逐一验证） |
| [data/easytong-h5-modules.json](data/easytong-h5-modules.json) | 一卡通 H5 公开的 17 个功能模块编号与中英文名称 |
| [data/fee-items.json](data/fee-items.json) | 14 个分类 / 47 个项目的公开编号与名称（已剔除账号信息，含 21 个电费项目） |
| [docs/南师大接口增量调研-2026-12-22.md](docs/南师大接口增量调研-2026-12-22.md) | 12-22 增量：一卡通签名 / 匿名白名单、只读复查与智慧公寓索引增强 |
| [docs/南师大接口增量调研-2026-12-25.md](docs/南师大接口增量调研-2026-12-25.md) | 12-25 增量：生活用水、课表、统一认证 / SSO 与电费确认 |
| [docs/南师大接口增量调研-2026-12-28.md](docs/南师大接口增量调研-2026-12-28.md) | 12-28 增量：校园码（ehallapp lwPsXykApp）、WAF 约束与刷新规则 |
| [docs/南师大App本体静态分析-2026-12-22.md](docs/南师大App本体静态分析-2026-12-22.md) | 10.1.2 安装包静态面：签名、加固、Manifest、SDK、权限、深链与公开门户线索 |
| [api/app-surface.json](api/app-surface.json) | 安装包版本 / 哈希 / 签名、组件、权限、深链、Cordova 桥和 SDK 族的脱敏结构化摘要 |
| [api/campus-portal-endpoints.json](api/campus-portal-endpoints.json) | 网上服务大厅公开前端中的 50 条 POST 接口路径及推定用途 |
| [api/feedback-h5-endpoints.json](api/feedback-h5-endpoints.json) | App 关联的意见反馈 H5 中静态提取的 5 条接口 |
| [api/cpdaily-public-endpoints.json](api/cpdaily-public-endpoints.json) | 今日校园 3 个公开租户配置只读接口（匿名验证） |
| [data/cpdaily-tenant-njnu.json](data/cpdaily-tenant-njnu.json) | 南师大公开租户配置脱敏快照（服务 URL 与公共开关，不含令牌 / 应用标识） |
| [scripts/njnu-api.mjs](scripts/njnu-api.mjs) | Node.js 参考脚本：缴费大厅签名与 `getLevel` / `getBalance`、生活用水 `water` 只读查询、离线 `selftest`（不内置凭据） |
| [electric_widget/](electric_widget/) | 电费桌面小组件 Android 工程源码（脱敏版） |
| [SECURITY.md](SECURITY.md) | 脱敏范围、未入库材料与验证方法 |

## 接口概览

### 1. 缴费大厅（核心）

- Base URL：`http://apppay.njnu.edu.cn:7081`
- 方法：`POST`，`Content-Type: application/json; charset=UTF-8`
- 响应：`{"code":"1","msg":"...","data":...}`，`code=="1"` 成功
- 签名：去掉空值 → 按 key 字典序拼接 `value + "|"` → 末尾接本地签名盐值 → MD5 小写 hex。盐值通过 `NNU_SIGN_SECRET` 提供。

已完成匿名实测的只读接口：

| 接口 | 作用 |
|---|---|
| `POST /query/itemApp/getFeeItem` | 查全部分类与项目列表 |
| `POST /query/itemApp/validFeeItem` | 校验项目当前是否可缴 |
| `POST /query/itemApp/queryDetail` | 查项目详情（限额、支付配置等） |
| `POST /adaptor/thirdParty/getLevel` | 查电费地址树某一层级（1～4 级） |
| `POST /adaptor/thirdParty/getBalance` | 查房间剩余电量（`data.usedAmp`） |
| `POST /query/dictType/get` | 按类型查字典（`typeNum=50` 为发票性质；`languageRecNum` 用 `1`/`2`） |
| `POST /query/feeListApp/getConditionCol` | 查清单缴费项目的表单列定义（如 `itemNum=494`、`551`） |

`getBalance` 只需 `itemNum + nodeId + time + sign`，请求体不携带用户信息。东区的 `addressId` 为数字型，后续层级必须使用接口返回的 `addressId`，不能把显示名当成 `nodeId`。21 个电费项目（仙林 7、随园 14）的 `itemNum` / `appNum` 见 [data/fee-items.json](data/fee-items.json)。

全部 30 个缴费大厅接口见 [api/payment-hall-endpoints.json](api/payment-hall-endpoints.json) 与调研文档第 4 节。

### 2. 一卡通 H5（部分匿名只读）

- 入口：`http://apppay.njnu.edu.cn:81/easytong_webapp/`；后端基址：`http://apppay.njnu.edu.cn:81/easytong_app`
- 从公开主脚本静态解析出 125 个 `URL_` 常量、124 条唯一路径。请求为 `POST application/x-www-form-urlencoded`，带 `Time` 与 `Sign`；未命中匿名白名单的调用还需要会话 `etToken`，仓库不含 token。
- 仅 3 个白名单只读接口完成了匿名实测：`POST /GetSysParams`、`POST /GetRandomNumberNew`、`POST /queryH5ModuleInfo`。其余接口为静态记录，未用任何登录态逐个验证。
- **SSO 与域**：走统一认证后，一卡通 SSO 回调（`SSO2H5`）在 `http://202.119.107.126` 域下发 `etToken`；该 token 只对 `http://202.119.107.126/easytong_app` 有效（对 `apppay.njnu.edu.cn:81` 返回 40004）。详见 [api/auth-sso-endpoints.json](api/auth-sso-endpoints.json)。
- 接口目录见 [api/easytong-endpoints.json](api/easytong-endpoints.json)，3 个已验证接口的规范见 [api/easytong.openapi.json](api/easytong.openapi.json)，公开模块名称见 [data/easytong-h5-modules.json](data/easytong-h5-modules.json)。

### 3. 生活用水 UWC WebApp（只读可匿名）

- 入口：`http://apppay.njnu.edu.cn:8080/uwc_webapp/`；接口基址同域 `/uwc_web_app/`。**不需要 `etToken`**，只需要校园卡账号 `accNum`。
- `POST /uwc_web_app/randomWaterCodeApp/queryRanCode`：查询当前有效用水码（只读，不扣次数）。
- `POST /uwc_web_app/randomWaterCodeApp/createRanCode`：获取新码，**会扣减当日次数**，只应由用户主动操作。
- 协议：`paramStr = urlencode(Base64(3DES-CBC-PKCS7(JSON{..., sign})))`；`sign = Base64(MD5(按 key 字典序拼 k=v&...，含临时 merchantKey))`；响应 `{"resultMap":"<Base64>"}` 用同一 key/iv 解密，`data` 为 JSON 字符串。固定口令不入库，通过环境变量 `NNU_UWC_DES_KEY` / `NNU_UWC_MERCHANT_KEY` 注入。
- 字段与语义见 [api/water-code-endpoints.json](api/water-code-endpoints.json)（`ranCode` / `ranValidTime` / `ranIntervalTime` / `ranGetTimes` / `ranValidTimes` / `ranApplyTime` / `serverTime` 等）。

### 4. 课表（ehallapp · wdkbMobile，需统一认证登录态）

- 入口 H5：`http://ehallapp.nnu.edu.cn/jwapp/sys/wdkbMobile/*default/index.do`；接口前缀 `/jwapp/sys/wdkbMobile/modules/wdkb/`。
- 统一认证 CAS 登录后由 ehallapp 下发会话 Cookie；请求带 `X-Requested-With: XMLHttpRequest` 与 `Referer`。
- 主要接口（GET）：`cxdqxnxq.do`（当前学期）、`cxjcsj.do`（节次时间）、`cxrqdydzcxq.do`（按日期查周次）、`xscxkb.do?XNXQDM=&SKZC=`（课程列表）。
- 字段：`KCM` 课程、`SKXQ` 星期、`KSJC` / `JSJC` 起止节次、`SKZC` 周次位串、`ZCMC` 周次文字、`JASMC` 教室、`SKJS` 教师。完整清单见 [api/schedule-ehall-endpoints.json](api/schedule-ehall-endpoints.json)。

### 4.1 校园码（ehallapp · lwPsXykApp，需统一认证登录态）

- 页面入口：`http://ehallapp.nnu.edu.cn/qljfw/sys/lwPsXykApp/qrcode.do` → `.../*default/index.do#/qrcode`（「我的虚拟校园码」）。
- `POST /qljfw/sys/lwPsXykApp/mobile/modules/WisCardViewController/getFirmInformation.do`（空表单）→ `data.CSXX.CSDM` / `JKFS` / `SJLY` 与 `JKXX` 开关。
- `POST /qljfw/sys/lwPsXykApp/mobile/modules/WisCardViewController/queryCommonQrCode.do`，表单 `data={"CSDM":"zjzy","JKFS":"HTTP"}` → `data.QRCODE`（二维码文本，约 120 字符 + `,` + 5 位数字）。
- 页面每 60 秒自动刷新，点击二维码立即重新获取；`QRCODE` 为敏感付款码，不要写入日志或文件。
- **瑞数 WAF**：页面内 XHR 会自动追加 `ua6R2Qbf` 等动态参数，仅带 Cookie 的外部直连返回 403；需在已加载页面的 WebView 上下文内通过同源 XHR 获取。详见 [api/campus-code-endpoints.json](api/campus-code-endpoints.json)。

### 5. 统一认证与 SSO

- 登录：`https://authserver.nnu.edu.cn/authserver/login?service={service}`；票据校验：`/authserver/p3/serviceValidate?service=...&ticket=...&format=JSON`。
- 校园卡 service：`http://202.119.107.126/easytong_app/h5/h5FunctionList/SSO2H5` → 回跳 `easytong_webapp/static/getAuthInfo.html?etToken=...&AccNum=...&Epid=...` → 一卡通首页。
- 课表 service：`http://ehallapp.nnu.edu.cn/jwapp/sys/wdkbMobile/*default/index.do`。
- 客户端只在设备端 WebView / 自定义标签页里完成统一认证，不保存统一认证密码。详见 [api/auth-sso-endpoints.json](api/auth-sso-endpoints.json)。

### 6. 智慧公寓（需登录 token）

- 入口：`http://apppay.njnu.edu.cn:83/wxweb/`，Vue SPA，请求头需要 `token` / 登录态
- 水电相关的 3 个静态提取接口（`personsn`、`type`、`startTime`、`endTime` 等参数）见 [api/dormitory-utility-endpoints.json](api/dormitory-utility-endpoints.json)
- `adornUrl` 去重清单见 [api/dormitory-adorn-urls.csv](api/dormitory-adorn-urls.csv)（1129 处调用 → 1106 个 `module+path` 组合，未逐项验证）
- 增强索引见 [api/dormitory-endpoints.json](api/dormitory-endpoints.json)：1083 条带客户端属性名，22 条带观测方法，16 条带参数线索；仍是静态整理，不代表授权或可匿名调用。

### 7. 其他入口

电子门锁、毕业生餐券、天翼缴费、云马 / 小富宝等入口摘要见调研文档第 1、6 节；第三方 appid 等标识已隐去。

### 8. App 本体（Android 10.1.2）

- 包名 `com.wisedu.cpdaily.njnu`，版本 `10.1.2`（100102），仅 `arm64-v8a`；安装包大小 126,559,008 字节，SHA-256 `21e651fff71475c626596166fb281c429e564f1fe76340baee67e7ac80c53220`。签名证书 Subject 为 `CN=南师大, O=南京师范大学`。
- Manifest 有 147 个 activity、34 个 service、10 个 receiver、21 个 provider，实际上报的有效导出组件 28 个；声明 74 条权限（71 个唯一）；有 31 个 Cordova/WebView 桥 feature。
- 真实业务 DEX 被 `s.h.e.l.l.*` 壳保护，包内只有一个 13,876 字节的壳 `classes.dex`；需运行时才能恢复的业务代码、未做动态脱壳。可读取面包括 Manifest、资源、Cordova 配置、原生库和公开 H5。
- 通过南师大公开租户配置定位到[网上服务大厅](https://njnu.campusphere.net/wec-amp-portal/login.html)、统一认证、一卡通、消息与意见反馈入口。网上服务大厅公开脚本中静态提取 50 条 POST 接口；意见反馈 H5 中 5 条；今日校园公开配置 3 条 GET（均已匿名验证）。门户 `/school/getSchoolInfo` 也匿名可读，个人任务 / 消息等接口未调用。
- 详见 [App 本体静态分析报告](docs/南师大App本体静态分析-2026-12-22.md) 与 [api/app-surface.json](api/app-surface.json)。Manifest 内嵌的第三方 SDK Key/Secret 与应用标识值均未入库。

## 快速使用

需要 Node.js 18+（自带 `fetch`、`crypto`）。签名盐值与 UWC 固定口令不要写入仓库，只在当前 shell 中设置：

```sh
export NNU_SIGN_SECRET='<本地签名盐值>'
# 查仙林东区（项目 34，appNum 7）一级地址树：
node scripts/njnu-api.mjs level 34 7 1
# 用 getLevel 返回的实际 nodeId 查剩余电量：
node scripts/njnu-api.mjs balance 34 '<由 getLevel 逐级得到的 nodeId>'

# 生活用水码只读查询（不扣次数；固定口令取自公开 H5 前端，勿提交）：
export NNU_UWC_DES_KEY='<本地 3DES key>'
export NNU_UWC_MERCHANT_KEY='<本地 merchantKey>'
node scripts/njnu-api.mjs water '<校园卡 accNum>'

# 离线自检（不需任何真实口令）：
node scripts/njnu-api.mjs selftest
```

脚本离线测试过签名算法与模拟请求；真实查询需自行提供有效签名盐值与 UWC 口令。也可以直接参考调研文档第 2.3 节的 `curl` 示例（已改为占位符）。

## 小组件构建

`electric_widget/` 使用 `aapt2 + javac + d8 + zipalign + apksigner` 的最小构建脚本，不包含 `electric.keystore`、已签名 APK 或 `build/` 产物。构建前自行生成密钥库并设置环境变量：

```sh
cd electric_widget
export NNU_SIGN_SECRET='<本地签名盐值，勿提交>'
export KEYSTORE_PATH="$HOME/.android/njnu-electric-local.keystore"
export KEY_ALIAS='electric'
export KEYSTORE_PASS='<自设密钥库口令>'
export KEY_PASS='<自设密钥口令>'
sh build.sh
```

`build.sh` 会在 `gen/` 下生成不入库的 `Secret.java` 后编译。详细说明见调研文档第 8 节。

## 开源许可

本项目以 **GNU General Public License v3.0（GPL-3.0-only）** 发布，全文见 [LICENSE](LICENSE)。

- 仓库内的调研文档、结构化接口资料、数据快照与参考脚本/小组件源码均按 GPL-3.0 提供，不附带任何担保。
- 接口与协议资料仅用于学习与个人自用研究；相关服务与接口归南京师范大学及其服务提供方所有，本项目与学校官方无关。
- 第三方名称与项目（如 Miuix、Jetpack Compose 等）仅作为事实提及，其许可归各自作者所有。

## 相关仓库

| 仓库 | 说明 |
|---|---|
| [xinya28/Nh](https://github.com/xinya28/Nh) | NNU Helper：基于本仓库接口资料的 Android 校园助手（课表 / 校园卡 / 校园码 / 电费 / 用水码 / 校园 VPN） |

## 验证与脱敏

这个仓库是从迁移包新建的脱敏归档，没有导入原始 Git 历史；原始抓包、H5 产物、APK、密钥库与含个人信息的响应未纳入任何提交。2026-12-22 又复查了公开 H5 及 App 安装包本体：只保存静态分析出的接口目录、组件 / SDK 摘要、少量匿名只读结果与公开配置字段；原始 bundle、APK / 解包文件、第三方 Key/Secret、令牌和会话数据均未入库。2026-12-25 增补生活用水、课表与统一认证 / SSO 资料时，同样只记录接口路径、字段名与协议算法，未写入任何固定口令、Cookie、token、个人课表或用水码；2026-12-28 增补校园码时只记录页面入口、接口路径、字段名与 WAF 约束，未保存真实 QRCODE 或会话数据。具体移除项与复核方法见 [SECURITY.md](SECURITY.md)。
