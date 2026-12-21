# 南师大 App 接口调研与电费小组件（脱敏私有版）

> 整理南京师范大学缴费大厅、智慧公寓等 H5 入口中可观察到的接口，并附带一个已脱敏的 Android 电费桌面小组件源码。
> **本项目为个人学习与自用研究整理，与南京师范大学官方无关。**

## 安全与使用边界

- **这是私有仓库。** 请勿公开转发、转为公开仓库或分发其中的接口资料。
- 仓库**不包含**签名盐值、第三方固定参数口令、任何 token / Cookie / 密码、个人账号信息、真实宿舍房间与电量读数、签名密钥库、已签名 APK、原始抓包响应或原始 H5 打包文件。
- 签名盐值需要在本地通过环境变量 `NNU_SIGN_SECRET` 注入；仓库内只保留签名算法。
- 接口可能随学校系统升级而变更。写操作通常需要登录态（`h5Token` 等），本仓库不提供绕过登录或代缴费的能力。
- 请仅查询本人或已获授权的房间，遵守学校网络与个人信息保护相关规定，不要批量探测或尝试未授权操作。
- 本仓库未声明开源许可，保留所有权利。

## 目录

| 路径 | 说明 |
|---|---|
| [docs/南师大App能力调研.md](docs/南师大App能力调研.md) | 完整调研文档（脱敏版）：入口、签名算法、已验证接口、电费地址树、小组件说明等 |
| [api/payment-hall-endpoints.json](api/payment-hall-endpoints.json) | 缴费大厅 30 个接口的结构化清单（常量、路径、用途、匿名可用性） |
| [api/payment-hall.openapi.json](api/payment-hall.openapi.json) | 5 个已实测只读接口的 OpenAPI 3.0 规范 |
| [api/dormitory-utility-endpoints.json](api/dormitory-utility-endpoints.json) | 智慧公寓水电相关的 3 个接口说明（需登录 token） |
| [api/dormitory-adorn-urls.csv](api/dormitory-adorn-urls.csv) | 从智慧公寓前端静态提取的 1106 个去重 `module,path` 组合（未逐一验证） |
| [data/fee-items.json](data/fee-items.json) | 14 个分类 / 47 个项目的公开编号与名称（已剔除账号信息） |
| [scripts/njnu-api.mjs](scripts/njnu-api.mjs) | Node.js 参考脚本：请求体签名、`getLevel`、`getBalance`（不内置凭据） |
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

`getBalance` 只需 `itemNum + nodeId + time + sign`，请求体不携带用户信息。东区的 `addressId` 为数字型，后续层级必须使用接口返回的 `addressId`，不能把显示名当成 `nodeId`。

全部 30 个缴费大厅接口见 [api/payment-hall-endpoints.json](api/payment-hall-endpoints.json) 与调研文档第 4 节。

### 2. 智慧公寓（需登录 token）

- 入口：`http://apppay.njnu.edu.cn:83/wxweb/`，Vue SPA，请求头需要 `token` / 登录态
- 水电相关的 3 个静态提取接口（`personsn`、`type`、`startTime`、`endTime` 等参数）见 [api/dormitory-utility-endpoints.json](api/dormitory-utility-endpoints.json)
- `adornUrl` 去重清单见 [api/dormitory-adorn-urls.csv](api/dormitory-adorn-urls.csv)（1129 处调用 → 1106 个 `module+path` 组合，未逐项验证）

### 3. 其他入口

一卡通、电子门锁、毕业生餐券、天翼缴费、云马/小富宝等入口摘要见调研文档第 1、6 节；第三方 appid 等标识已隐去。

## 快速使用

需要 Node.js 18+（自带 `fetch`、`crypto`）。签名盐值不要写入仓库，只在当前 shell 中设置：

```sh
export NNU_SIGN_SECRET='<本地签名盐值>'
# 查仙林东区（项目 34，appNum 7）一级地址树：
node scripts/njnu-api.mjs level 34 7 1
# 用 getLevel 返回的实际 nodeId 查剩余电量：
node scripts/njnu-api.mjs balance 34 '<由 getLevel 逐级得到的 nodeId>'
```

脚本离线测试过签名算法与模拟请求；真实查询需自行提供有效签名盐值。也可以直接参考调研文档第 2.3 节的 `curl` 示例（已改为占位符）。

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

## 验证与脱敏

这个仓库是从迁移包新建的脱敏归档，没有导入原始 Git 历史；原始抓包、H5 产物、APK、密钥库与含个人信息的响应未纳入任何提交。具体移除项与复核方法见 [SECURITY.md](SECURITY.md)。
