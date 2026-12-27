# 南师大 App（南京师范大学）能力调研与接口整理（脱敏版）

> 目的：把「南师大 App / 智慧公寓 / 缴费大厅」里能捞出来的功能、接口、参数、签名规则和现有小组件工程整理成一份可迁移文档，方便在 dsh 上继续做。
> 整理时间：2026-12-21，2026-12-22 增量补充（见第 11、12 节），2026-12-25 增量补充（见第 13 节）。**脱敏版**：设备型号、真实房间与读数、凭据与密钥材料已移除。标注「已验证」的接口曾在 Android 真机上实测；其余为静态分析整理，未逐项验证。

---

## 1. 一页结论

| 入口 | 地址 | 登录 | 能干什么 | 状态 |
|---|---|---|---|---|
| **缴费大厅（payment_webapp）** | `http://apppay.njnu.edu.cn:7081` | **不需要登录**（只要 `time` + `sign`） | 查全部缴费项目、查任意电费房间的地址树、**查任意房间剩余电量**、查项目详情、查/发起缴费单等（部分写操作需要 h5Token/accNum） | ✅ 实测可用 |
| 智慧公寓（wxweb H5，原「智慧公寓/在线缴费」） | `http://apppay.njnu.edu.cn:83/wxweb/` | 需要 App 内 SSO token（`h5Token`/personId） | 学生水电信息、账单、抄表读数、报修、晚归、水电退费等 1106 个去重 `adornUrl` 路径组合 | ⚠️ 未登录时 302 跳 `hoyOauth`；App 内 token 曾提示「该账号已在其它地方登录」，此路当前不通 |
| 一卡通（easytong） | `http://apppay.njnu.edu.cn:81/easytong_webapp/`，后端基址 `http://apppay.njnu.edu.cn:81/easytong_app` | 多数接口需要会话 `etToken`；少量白名单接口匿名 | 卡户、钱包、充值/提现、交易、门禁/水控、人脸、通知等 | 2026-12-22 已静态整理 124 条路径；3 个匿名只读接口实测通过，见第 11 节；2026-12-25 补充 SSO 回调在 `202.119.107.126` 下发 `etToken`（只对该域有效），见第 13 节 |
| 生活用水（UWC WebApp） | `http://apppay.njnu.edu.cn:8080/uwc_webapp/`，接口基址同域 `/uwc_web_app/` | 不需要 `etToken`，只要校园卡账号 `accNum` | 查询当前用水码（只读）、获取新码（扣当日次数） | 2026-12-25 还原 3DES + sign 协议并实测解密，见第 13 节 |
| 课表（ehallapp · wdkbMobile） | `http://ehallapp.nnu.edu.cn/jwapp/sys/wdkbMobile/*default/index.do` | 统一认证 CAS 后的 ehallapp 会话 Cookie | 当前学期、节次时间、周次、课程列表 | 2026-12-25 已接入客户端并取到课表，见第 13 节 |
| 电子门锁 | `http://apppay.njnu.edu.cn:18081/redirect/mobile/cas/sso` | CAS SSO | 电子门锁 | 仅入口 |
| 毕业生餐券 | `http://apppay.njnu.edu.cn:19093/uetplatform/simple/login?tenantCode=nsd` | 登录 | 餐券 | 仅入口 |
| 天翼缴费 | `http://apppay.njnu.edu.cn:4001/APP_PAY/sso.jsp` | SSO | 天翼缴费 | 仅入口 |
| 订餐（注释里） | `http://apppay.njnu.edu.cn:8090/hbweixin/slwx/page/appLoginByWorkno.do` | 工号登录 | 订餐 | 仅注释 |
| 云马/小富宝 | `https://open.xiaofubao.com`（schoolCode 10319，第三方 appid 已隐去） | 绑卡 | 第三方支付 | 仅配置 |

**最重要的成果**：缴费大厅接口 `POST /adaptor/thirdParty/getBalance` 只要 `itemNum` + `nodeId` + `time` + `sign`，不校验账号，能查到全校任意宿舍房间的剩余电量。已经用它做了 Android 桌面小组件（见第 8 节）。

---

## 2. 缴费大厅接口通用规则（核心）

### 2.1 基础信息

- Base URL：`http://apppay.njnu.edu.cn:7081`
- 方法：全部 `POST`，`Content-Type: application/json; charset=UTF-8`
- 响应：JSON，`{"code":"1","msg":"...","data":...}`；`code=="1"` 成功，`code=="-1"` 多为「验证签名失败」
- 明文 HTTP，Android 端需 `usesCleartextTraffic=true`
- 签名盐值：**不在仓库中**。运行时从环境变量 `NNU_SIGN_SECRET` 读取本地配置；仓库只保留签名算法。

### 2.2 签名算法（从 `app.513bbd8e.js` 的 axios 请求拦截器还原，已实测）

1. 去掉请求体中 值为 `null` / `undefined` / `""` / 空数组 的字段。
2. 若没有 `time`，则加上 `time = 当前时间`，格式 `yyyyMMddHHmmss`（前端用 moment 的 `yyyyMMDDhhmmss`，北京时间；服务端实测用 24 小时制 `HH` 也能通过）。
3. 把剩余字段**按 key 字典序排序**，依次把「值 + `|`」拼成字符串；值是对象时用 `JSON.stringify(value) + "|"`。
4. `sign = MD5(拼接串 + 签名盐值)`，小写 hex。
5. 请求体里带上 `time` 和 `sign`。

等价伪代码：

```python
def sign(body: dict, secret: str) -> dict:  # secret 为本地签名盐值，不入库
    b = {k: v for k, v in body.items() if v not in (None, "", [])}
    b.setdefault("time", now_shanghai().strftime("%Y%m%d%H%M%S"))
    raw = "".join(f"{json.dumps(b[k], ensure_ascii=False) if isinstance(b[k], (dict, list)) else b[k]}|" for k in sorted(b))
    b["sign"] = md5((raw + secret).encode()).hexdigest()
    return b
```

> 注意：签名只拼「值」，不拼 key；数组会参与签名（JSON 序列化后加 `|`），但空数组会被直接删掉。
> 我们 Java 版 `Api.java` 做的是去掉空值后按 key 拼接值 + `|` + 盐，实测通过。

### 2.3 实测 curl（Android shell 里能直接联网；Linux proot 里 DNS 不可用）

```sh
T=$(date +%Y%m%d%H%M%S)
NODE_ID='<校区>,<楼栋>,<楼层>,<房间>'   # 占位符，替换成待查房间的四级 addressId
RAW="30|$NODE_ID|$T|$NNU_SIGN_SECRET"
S=$(printf %s "$RAW" | md5sum | cut -d' ' -f1)
printf '{"itemNum":"30","nodeId":"%s","time":"%s","sign":"%s"}' "$NODE_ID" "$T" "$S" > q.json
curl -sS -X POST -H 'Content-Type: application/json; charset=UTF-8' --data-binary @q.json \
  http://apppay.njnu.edu.cn:7081/adaptor/thirdParty/getBalance
# 响应结构示例（非真实读数）：
# {"code":"1","msg":"null","data":{"usedAmp":"<剩余电量，两位小数字符串>"}}
```


`getLevel` 示例（注意 key 排序后是 `appNum|iLevel|itemNum|time`）：

```sh
T=$(date +%Y%m%d%H%M%S)
RAW="8|1|34|$T|$NNU_SIGN_SECRET"   # appNum|iLevel|itemNum|time
S=$(printf %s "$RAW" | md5sum | cut -d' ' -f1)
printf '{"itemNum":"34","appNum":"8","iLevel":"1","nodeId":"","time":"%s","sign":"%s"}' "$T" "$S" > q.json
curl -sS -X POST -H 'Content-Type: application/json; charset=UTF-8' --data-binary @q.json \
  http://apppay.njnu.edu.cn:7081/adaptor/thirdParty/getLevel
```

---

## 3. 已验证可用的缴费大厅接口

### 3.1 电费流程用到的 4 个

| 接口 | 作用 | 请求参数（除 `time`/`sign` 外） | 实测 |
|---|---|---|---|
| `POST /query/itemApp/getFeeItem` | 查全部分类 + 项目列表 | `epId="1"`, `languageRecNum="zh"`（accNum 可空） | ✅ 返回 14 个分类，含全部电费项目 |
| `POST /adaptor/thirdParty/getLevel` | 电费地址树某层选项（1~4 级） | `itemNum`, `appNum`, `iLevel`（1~4）, `nodeId`（前几级 addressId 用逗号拼，第一级为空串） | ✅ 四区全部实测 |
| `POST /adaptor/thirdParty/getBalance` | 查房间剩余电量 | `itemNum`, `nodeId`（4 级 addressId 逗号拼） | ✅ 返回 `data.usedAmp` |
| `POST /query/itemApp/queryDetail` | 项目详情（min/max 金额、appName 等） | `epId="1"`, `itemNum`, `languageRecNum="zh"` | ✅ 返回 `appName:"科通达电控"`、`minDealMoney:"5.0"` 等 |
| `POST /query/itemApp/validFeeItem` | 校验项目当前是否可缴 | `itemNum`, `languageRecNum="zh"` | ✅ `{"code":"1","msg":"项目校验通过"}` |

### 3.2 getLevel 实测结构

返回：

```json
{"code":"1","msg":"null","data":{"address":[
  {"addressMap":{"level":"1","addressName":"仙林西区","isEnd":"false","addressId":"仙林西区"}}
]}}
```

- `iLevel=1` 返回校区/区域；`iLevel=2` 传 `nodeId=<1级id>` 返回楼栋；`iLevel=3` 传 `<1级>,<2级>` 返回楼层；`iLevel=4` 传 `<1级>,<2级>,<3级>` 返回房间，房间的 `isEnd="true"`。
- 西区/北区/新北区：`addressId` 就是中文名（形如 `仙林西区,<楼栋>,<楼层>,<房间>`；尖括号部分为占位符）。
- **东区（itemNum=34）不一样**：一至四级 `addressId` 都是数字型，一级 `addressName="仙林东区"` 对应 `addressId="1"`；后续层级必须使用上级返回的 `addressId` 继续查询，不能拿显示名当 `nodeId`。因此东区 nodeId 形如 `1,<楼栋ID>,<楼层ID>,<房间ID>`，但页面显示名是中文的「楼栋 / 楼层 / 房间」。
- 一级里还会混入其它区域（随园各舍、家属区等，itemNum 30 的一级列表里有 `十四舍/仙林西区/十舍/十三舍/仙林北区/仙林南区/敬师楼/四舍/新北区/十一舍/三舍`），客户端按 `addressName` 挑出「仙林西区/仙林东区/仙林北区/新北区」再往下走。
- **东区二级用 addressName（"仙林东区"）查会返回空数组**，必须用 addressId（`"1"`）。

### 3.3 getBalance 返回结构

实测多个房间均返回 `code="1"`，且 `usedAmp` 为两位小数字符串（具体房间与读数不随仓库保留）。`usedAmp` 即剩余电量（度）；接口 `remarkHint` 说该值通常在当日凌晨更新。

`getBalance` 只需 `itemNum + nodeId + time + sign`，**不携带任何用户信息**。响应结构示例：

```json
{"code":"1","msg":"null","data":{"usedAmp":"<剩余电量，形如 xx.xx>"}}
```


### 3.4 电费项目全表

> 原始响应已脱敏、未随仓库分发；只保留公开的项目分类、编号与名称，整理后的数据见 [data/fee-items.json](../data/fee-items.json)。

仙林学生公寓电控缴费（typeNum=4）：

| 项目名 | itemNum | appNum |
|---|---|---|
| 东区学生公寓电费 | 34 | 7 |
| 西区学生公寓电费 | 30 | 8 |
| 南区学生公寓电费 | 31 | 8 |
| 北区学生公寓电费 | 32 | 8 |
| 新北区学生公寓电费 | 35 | 8 |
| 博士楼区公寓电费 | 36 | 7 |
| 青教公寓电费 | 90 | 7 |

随园学生公寓电控缴费（typeNum=10）：

| 项目名 | itemNum | appNum |
|---|---|---|
| 敬师楼博士生公寓电费 | 474 | 8 |
| 随园一舍学生公寓电费 | 166 | 15 |
| 随园二舍学生公寓电费 | 167 | 15 |
| 随园三舍学生公寓电费 | 118 | 8 |
| 随园四舍学生公寓电费 | 117 | 8 |
| 随园五舍学生公寓电费 | 119 | 15 |
| 随园六舍学生公寓电费 | 120 | 15 |
| 随园七舍学生公寓电费 | 121 | 15 |
| 随园八舍学生公寓电费 | 122 | 15 |
| 随园十舍学生公寓电费 | 116 | 8 |
| 随园十一舍学生公寓电费 | 115 | 8 |
| 随园十二舍学生公寓电费 | 123 | 15 |
| 随园十三舍学生公寓电费 | 168 | 8 |
| 随园十四舍学生公寓电费 | 169 | 8 |
| 随园家属区水电（typeNum=15） | 496 | 0（清单缴费，不适用 getBalance） |

> 随园一舍（166, appNum 15）已实测 `getLevel` 一级正常返回（八舍/二舍/…）。其余随园项目结构未逐个验证。

### 3.5 getFeeItem 里的其它缴费分类（同样免登录可查列表）

`财务缴费(3)`、`图书馆(1)`（论文查重/查收查引/超期）、`研究生院(12)`（同等学力申硕）、`校医院(8)`、`继续教育管理处(7)`、`教务处(6)`、`培训中心(11)`、`新生缴费(9)`、`爱心募捐(14)`、`化科院(13)`、`其它测试(5)`。

---

## 4. 缴费大厅全部 30 个接口（从 `payjs/app.513bbd8e.js` 模块 365c 完整提取）

> Base URL 为 `window.sysConfig.baseUrl`（缴费大厅页里就是 `http://apppay.njnu.edu.cn:7081`）。
> 写操作（缴费、取消、合并支付等）需要页面里的 `h5Token` 请求头以及已登录的 `accInfo`（accNum/perCode 等），**不是纯匿名可调**；下表标注「查」的接口大多可匿名或只需项目参数。

| 常量 | 路径 | 推定用途 | 匿名可用性 |
|---|---|---|---|
| `j` | `/query/itemApp/getFeeItem` | 首页分类 + 项目列表 | ✅ 已实测 |
| `D` | `/query/itemApp/validFeeItem` | 项目有效性校验 | ✅ 已实测 |
| `y` | `/query/itemApp/queryDetail` | 项目详情（地址树/表单/限额） | ✅ 已实测 |
| `r` | `/query/itemApp/queryFeeItemFeeList` | 项目下待缴费用列表 | 查 |
| `s` | `/query/feeListApp/queryFeeListPro` | 清单缴费查询 | 查 |
| `c` | `/query/feeListApp/selectFeeListPro` | 选择清单条目 | 查 |
| `d` | `/query/feeListApp/appSelectFeelist` | 移动端选择清单 | 查 |
| `f` | `/query/feeListApp/getFeeListDetail` | 清单详情 | 查 |
| `k` | `/query/feeListApp/getConditionCol` | 清单条件列 | 查 |
| `u` | `/query/feeItemTypeApp/list` | 项目分类列表 | 查 |
| `j2` | `/adaptor/thirdParty/getLevel` | 第三方（电控等）地址树层级 | ✅ 已实测 |
| `D2` | `/adaptor/thirdParty/getFeeList` | 第三方费用/地址列表 | 查 |
| `R` | `/adaptor/thirdParty/getConditionCol` | 第三方条件列 | 查 |
| `O` | `/adaptor/thirdParty/getBalance` | 第三方余额查询（电费剩余电量） | ✅ 已实测 |
| `l` | `/bill/payBook/evokePayment` | 发起支付（普通项目） | 需 h5Token/accInfo |
| `m` | `/bill/payBook/mergePayment` | 合并支付 | 需登录 |
| `p` | `/bill/payBook/evokeFeeItem` | 发起单项目缴费 | 需登录 |
| `P` | `/bill/payBook/payFeeItem` | 项目缴费确认 | 需登录 |
| `v` | `/bill/payBook/cancelPayment` | 取消支付 | 需登录 |
| `g` | `/bill/payBook/paymentSupplement` | 补缴 | 需登录 |
| `A` | `/bill/payBook/evokeThirdFeeItem` | 第三方项目发起缴费（电费充值） | 需登录 |
| `M` | `/bill/payBook/mergeThirdPayment` | 第三方合并支付 | 需登录 |
| `h` | `/query/payBookApp/count` | 待缴笔数 | 需登录 |
| `b` | `/query/payBookApp/list` | 缴费单列表 | 需登录 |
| `L` | `/query/payBookApp/detail` | 缴费单详情 | 需登录 |
| `I` | `/query/payBookApp/type` | 缴费单类型 | 需登录 |
| `w` | `/query/dockingYm/getAccInfo` | 云马账号信息（免登页用 code 换 h5Token） | 匿名换取 token |
| `C` | `/invoice/voucherInfo/apply` | 电子票据申请 | 需登录 |
| `H` | `/query/dictType/get` | 字典 | 查 |
| `T` | `/query/dockingYm/getYunMaCode` | 云马缴费码 | 需登录 |

前端登录换取 token 的函数（`app.js` 中的 `F(e)`）：`code`（来自 SSO 回调）→ `POST /query/dockingYm/getAccInfo`，body `{code, languageRecNum:"1", time, sign}`，返回 `data.h5Token` / `data.accNum` / `data.epId` / `data.easytongcode` / `data.thirdOpenid`。

电费支付流程（`ItemPayment.7f670d16.js`）大致是：
1. `queryDetail` 拿项目配置（`payByAddress="1"` 表示要选地址）；
2. `getLevel` 逐级选到房间（`iLevel` 1→4，`nodeId` 拼接）；
3. `getBalance` 显示余额；
4. 点充值 → `evokeThirdFeeItem`（第三方发起）带 `mustFieldValueDTOList`（姓名/身份证/学号/手机号）、`payAddrNum`（地址 id）、`payAddrInfo`（地址名）、`appRecNum=appNum` 等；
5. 支付跳转 / 查询 / 取消等。

---

## 5. 智慧公寓（wxweb，apppay.njnu.edu.cn:83）

- 入口：`http://apppay.njnu.edu.cn:83/wxweb/`，从南师大 App「智慧公寓」进来会 302 到 `#/hoyOauth?sqcode=...&appmodule=home&personId=...`（带单点 code）。
- 前端是 Vue SPA（原始打包脚本约 725KB，未入库）；配置里 base 是 `http://apppay.njnu.edu.cn:83/`，`wxAuthUrl: http://apppay.njnu.edu.cn:83/appsys/wechat/getWxUserInfo`。
- 请求封装：`$http.adornUrl(path, "appdata"/"appco"/"appsys"/...)`；请求头需要 `token`/登录态（sessionStorage 里的 token，`/sso/exchange` 换 token）。静态提取到 1129 处调用，按 `module + path` 去重后为 **1106 个**组合，清单见 [api/dormitory-adorn-urls.csv](../api/dormitory-adorn-urls.csv)（均未逐一验证）。
- 2026-12-22 的 AST 再解析补充见 [api/dormitory-endpoints.json](../api/dormitory-endpoints.json)：1083 条有客户端映射键名、22 条能关联到明确的请求方法、16 条提取到静态参数名线索。
- 电费相关 3 个（从水电模块前端脚本静态提取，原始脚本未入库）：
  - `POST /fee/keanfeeinfo/getKeanStudenUtilitiesInfoByStudentsn`（`appdata`），参数 `personsn=<学号>` → 学生水电信息
  - `POST /fee/keanfeeinfo/getBillByZhnum`，参数 `personsn` → 账单列表
  - `POST /fee/keanfeeinfo/getMeterReadingByZhnum`，参数 `personsn, type, startTime, endTime` → 抄表明细
- 其它模块前缀（按接口数量 top）：`/mobile/api`(69)、`/actualcome/*` 实际到宿(40+)、`/repairmanage/*` 报修(22+)、`/accessAnalysisVersion/*` 门禁分析(21)、`/breakrules/*` 违纪(18)、`/consult/*` 咨询(18)、`/apply/*` 各类申请（继续住/假期留宿/夜不归宿/水电退费 `applyElectricRefund`/退宿 `applycheckout` 等）、`/dormitory/*` 宿舍管理(29)、`/freshman/*` 新生选床、`/thirdpart/pay/*` 第三方支付（goKeanPayFee 等）、`/fee/*` 住宿费/押金/水电、`/register/appOpenElectricity/*` 开电申请。
- 之前实测：App 内智慧公寓 WebView 里调 `getKeanStudenUtilitiesInfoByStudentsn` 时返回 500 且 token 一侧提示「该账号已在其它地方登录」，所以电费查询走的是缴费大厅那条路。

---

## 6. 其它从 App/配置里捞到的入口

> 2026-12-22 已对一卡通 H5 做增量静态分析，得到 125 个 `URL_` 常量（124 条唯一路径）和 3 个匿名只读实测结果；详见第 11 节与 [增量调研文档](南师大接口增量调研-2026-12-22.md)。以下 2026-12-21 的入口记录保留。

从缴费大厅、一卡通、智慧公寓 H5 配置中整理出的 host（原始配置文件未入库）：

- `http://apppay.njnu.edu.cn:81/easytong_webapp/#/login`（一卡通缴费平台 H5，`paymentRedirect` 指到 7081 缴费大厅）
- `http://202.119.107.126/easytong_app`（一卡通后端，一卡通 H5 的 `baseUrl:/easytong_app`）
- `http://apppay.njnu.edu.cn:4001/APP_PAY/sso.jsp`（天翼缴费）
- `http://apppay.njnu.edu.cn:18081/redirect/mobile/cas/sso`（电子门锁）
- `http://apppay.njnu.edu.cn:19093/uetplatform/simple/login?tenantCode=nsd`（毕业生餐券）
- `http://apppay.njnu.edu.cn:8090/hbweixin/slwx/page/appLoginByWorkno.do`（订餐，注释）
- `https://open.xiaofubao.com`（云马开放平台，schoolCode=10319；第三方 appid 等标识已隐去）
- 公寓管理系统 `https://gygl.nnudy.cn`（app_wx.js 内提到）
- `<内网服务地址已脱敏>`（智慧公寓脚本中出现的内网服务）
- 一卡通菜单能力（`et_config.js` frontMenu）：卡片挂失、卡户信息、生活用水、通知公告、虚拟卡/校园码、门禁记录、人脸照上传、电子门锁、毕业生餐券等。
- 缴费大厅本身支持的缴费类别见 3.5。

---

## 7. 仓库文件清单

| 路径 | 说明 |
|---|---|
| `README.md` | 仓库说明与脱敏声明 |
| `docs/南师大App能力调研.md` | 本调研文档（脱敏版） |
| `api/payment-hall-endpoints.json` | 缴费大厅 30 个接口的结构化清单 |
| `api/payment-hall.openapi.json` | 5 个已实测只读接口的 OpenAPI 3.0 描述 |
| `api/dormitory-adorn-urls.csv` | 智慧公寓前端的 1106 个去重 `module + path` 组合 |
| `api/dormitory-utility-endpoints.json` | 智慧公寓水电相关的 3 个接口说明 |
| `data/fee-items.json` | 由 `getFeeItem` 响应提取的公开项目分类、编号与名称（已去除账号信息） |
| `scripts/njnu-api.mjs` | Node.js 参考实现：请求签名与 `getBalance` / `getLevel` 只读命令（签名盐值由环境变量注入） |
| `electric_widget/` | 电费桌面小组件 Android 源码（已脱敏，不含 keystore、APK 或构建产物） |

以下原始迁移材料含有凭据或个人信息，**未纳入仓库**：

- 原始 H5 前端打包文件与抓包响应（含签名盐值、固定参数口令、会话字段等）；
- 原始 `feeitem.json`（含账号姓名、证件号、手机号、学号等 `accInfo` 字段）；
- 原始 `bal_req.json`（含真实房间与历史签名）；
- 已签名 APK、签名密钥库 `electric.keystore` 及构建脚本中原有的口令。


## 8. 已做的电费桌面小组件工程（可迁移）

包名 `com.njnu.electricwidget`，应用名「南师大电费」，当前版本 **2.1 (versionCode 12)**，minSdk 26 / targetSdk 34。

### 8.1 目录结构（`electric_widget/`）

```
AndroidManifest.xml
build.sh                     # 构建脚本；签名盐值与签名口令经环境变量注入
res/
  values/{attrs,colors,themes,strings}.xml
  drawable/{bg_card,bg_sheet,bg_button_primary,bg_button_secondary,bg_app_icon,ic_launcher,widget_bg_light,widget_bg_dark}.xml
  layout/{activity_main,dialog_picker,item_option,widget_electric}.xml
  xml/electric_widget_info.xml              # 1×1 小组件
src/com/njnu/electricwidget/
  Api.java                  # 缴费大厅客户端（getLevel / getBalance / 通用签名 POST）
  ElectricWidgetProvider.java  # AppWidgetProvider：刷新、配色、透明度、点击跳转
  MainActivity.java         # 设置页：选择弹层 + 深色开关 + 透明度滑块 + 操作行
.gitignore
```

仓库不包含 `electric.keystore`、已签名 APK 与 `build/` 产物；本地构建时自行生成密钥库，并由 `build.sh` 在 `gen/` 下生成不入库的 `Secret.java`。


### 8.2 关键常量（`Api.java` / `ElectricWidgetProvider.java`）

- `Api.BASE = http://apppay.njnu.edu.cn:7081`
- 请求签名盐值：不设硬编码常量；`build.sh` 根据环境变量 `NNU_SIGN_SECRET` 在 `gen/` 生成包内可见的 `Secret.java`（已 `gitignore`）。
- 四区：`AREA_NAMES = 西区/东区/北区/新北区`；`AREA_ITEM = 30/34/32/35`；`AREA_APP = 8/7/8/8`；`AREA_TREE_NAME = 仙林西区/仙林东区/仙林北区/新北区`
- SharedPreferences 文件 `electric_widget`（键：`kwh`、`updated`、`error`、`item_num`、`node_id`、`node_name`、`bg_transparency`（0-100）、`theme_mode`（0 自动 / 1 浅色 / 2 深色））

### 8.3 行为

- 刷新广播：`am broadcast -a com.njnu.electricwidget.action.REFRESH -n com.njnu.electricwidget/.ElectricWidgetProvider -f 0x00000020 --receiver-foreground`
  - **必须带 `-f 0x00000020`**，否则 HyperOS freezer 会延迟/丢弃广播。
  - 成功后写 `kwh/updated/error`，并 `AppWidgetManager.updateAppWidget`。
- 未设置宿舍时小组件显示 `-- / 剩余（度）/ 点此设置`，点它打开 MainActivity；已设置后点它跳南师大 App（`com.wisedu.cpdaily.njnu`）。
- 选房间后自动保存并刷新（弹层选完即存），`formatKwh` 去掉两位小数字符串末尾多余的 0（整数度显示为整数，有小数则保留小数）。
- 小组件透明度：`ImageView widget_bg` 的 `setAlpha((100-transparency)/100)`；深色模式用 `widget_bg_dark` + 白字。
- 每日更新：小组件 `updatePeriodMillis=86400000`；也可由外部自动化定时发送上述刷新广播作为兜底。具体设备上的定时任务 ID 与配置不在此仓库记录。
- 具体桌面实例编号、所在页面与所选房间因设备而异，不在此仓库记录。

### 8.4 构建与安装

```sh
cd electric_widget
export NNU_SIGN_SECRET='<本地签名盐值，勿提交>'
export KEYSTORE_PATH="$HOME/.android/njnu-electric-local.keystore"
export KEY_ALIAS='electric'
export KEYSTORE_PASS='<自设密钥库口令>'
export KEY_PASS='<自设密钥口令>'
sh build.sh
# 产物：build/ElectricWidget.apk（不入库）
adb install -r build/ElectricWidget.apk
```

- 首次使用请自行生成密钥库，例如：`keytool -genkeypair -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000`。
- 工具链沿用原 Linux proot 环境：`aapt2`、`zipalign`、`android.jar`（API 28）、D8、`apksigner`，脚本还调用 `javac` 与 `python3`；工具路径可用环境变量覆盖。
- 该项目使用 `aapt2 + javac + d8 + zipalign + apksigner` 的最小构建脚本，不依赖 Gradle。


### 8.5 环境与迁移注意事项

- Linux proot 里 **DNS 解析不可用**，联网测试需用 Android shell 的 `curl`。
- Linux 侧编辑工具对 Android 侧创建的 `/workspace` 文件偶尔报 Permission denied；可先在 Android 根 shell 执行 `chmod -R a+rwX`，或改动后从 Android 侧复制回 Linux 目录再编译。
- 同一目录可能以不同挂载路径出现在 Android 与 Linux 侧；安装或发送广播前先核对实际路径。
- 读取 App 私有目录可用根 shell 的 `nsenter -t 1 -m -- cat <文件>`。
- 小米桌面添加小组件的广播动作是 `com.miui.home.launcher.action.INSTALL_WIDGET`，目标组件 `com.miui.home/.launcher.InstallWidgetReceiver`，附加 extras `miui.intent.extra.provider_component_name`、`android.intent.extra.UID`、`skipConfirmDialog=true`；也可在 App 中使用 `requestPinAppWidget`。
- 广播、`am start` 后若焦点被其他工具拉回，可用 `dumpsys window | grep mCurrentFocus` 确认；截图用 `screencap -p`。
- 深色主题：本项目不用系统 `values-night`，而是自己 `setTheme(AppThemeDark/Light)` + `?attr/colorXxx`，并在 `onCreate` 前读取 `theme_mode`；`Switch`/`SeekBar` 加了 `saveEnabled=false` 防止系统恢复旧状态。

## 9. 可继续做的事（给 dsh 的待办建议）

1. **电费阈值提醒**：用 `getBalance` 定时查，低于 N 度推送通知。
2. **电费趋势**：定时抓 `usedAmp` 存本地，画每日消耗曲线（接口只给剩余，需要自己差分）。
3. **支持随园/南区/博士楼等更多项目**：把第 3.4 节表格全部接进 App（目前只接了仙林四区），注意 `appNum` 不同（7/8/15）和 `itemNum` 不同。
4. **缴费自动化**：`evokeThirdFeeItem` 那条路需要登录态 h5Token + 个人信息，且付款页不能代操作；建议只做「余额查询 + 跳转缴费页面」。
5. **其它缴费查询**：`getFeeItem` 全部分类的查询可匿名读列表；`queryFeeListPro` 等可尝试匿名。
6. **智慧公寓**：需拿到有效 token（`/sso/exchange` 或 App 内 SSO code）后才能查水电账单/抄表/报修等 1106 个去重路径组合，且目前该 token 已被挤下线，需要重新在 App 里登录拿 code。
7. **迁移与构建**：本仓库只保留脱敏后的源码与接口资料；原始 H5 产物、抓包数据和签名密钥应留在本地安全位置。构建需要 Android build-tools（aapt2、android.jar、D8、apksigner）并在本地注入签名盐值与密钥。

---

## 10. 验证记录（摘要）

- `getFeeItem`（epId=1, languageRecNum=zh）→ 14 个分类，含仙林 7 个电费项目、随园 14 个电费项目、家属区水电 1 个。原始响应因含账号信息未入库，脱敏后清单见 `data/fee-items.json`。
- `getLevel`：项目 34/30/32/35 的四级查询全部成功；随园 166 的一级查询成功。
- `getBalance`：多个不同房间均返回 `code=1` 与合理数值；`usedAmp` 与南师大 App 内显示的剩余电量一致。具体房间与读数不在仓库保留。
- `queryDetail`（itemNum=30）→ `typeName=仙林学生公寓电控缴费`、`itemName=西区学生公寓电费`、`appName=科通达电控`、`minDealMoney=5.0`、`maxDealMoney=500.0`。
- `validFeeItem`（itemNum=30）→ `项目校验通过`。
- 小组件 2.1 在 Android 真机上验证过深/浅色与透明度显示；其签名密钥库与构建产物未入库。

---

## 11. 2026-12-22 增量：一卡通 H5 与只读接口复查

### 11.1 一卡通 H5

- 入口 `http://apppay.njnu.edu.cn:81/easytong_webapp/`，后端基址 `http://apppay.njnu.edu.cn:81/easytong_app`。
- 从公开主脚本 `static/js/app.8ab37043309027f0f995.js` 解析出 **125 个 `URL_` 常量、124 条唯一路径**；当前配置版本 `5.1.20.1130-20260901`。
- 调用形式：`POST application/x-www-form-urlencoded`，带 `Time`、`Sign`，请求头 `h5Req: Y`。字段按 key 排序后把字符串化值加 `|` 拼接；匿名白名单路径（按末段不区分大小写匹配）取 `MD5(拼接串)`，其余取 `MD5(拼接串 + 会话 etToken)`。计算后再加入 `Sign` 与 `ContentType=application/json`。
- 白名单共 11 个名称，在当前 bundle 中命中 10 条导出路径（`AccountLogin` 未找到对应 `URL_` 常量）。仅对 3 个安全只读接口做了匿名实测：`POST /GetSysParams`、`POST /GetRandomNumberNew`、`POST /queryH5ModuleInfo`，均 HTTP 200、`code=1`（数字）；响应头为 `text/html`，正文是 JSON。
- 全部条目见 [api/easytong-endpoints.json](../api/easytong-endpoints.json)，已验证接口的 OpenAPI 见 [api/easytong.openapi.json](../api/easytong.openapi.json)，公开模块清单见 [data/easytong-h5-modules.json](../data/easytong-h5-modules.json)（17 个模块编号）。
- 未逐个验证的接口保持 `static-unverified`；没有保存原始 bundle、配置中的第三方标识、token 或个人数据，也没有测试登录、短信、密码、写操作或带用户标识的接口。

### 11.2 缴费大厅复查

- 新增匿名实测成功的只读接口：`POST /query/dictType/get`（`typeNum=50`、`languageRecNum=1/2`，返回 3 个发票性质字典项）与 `POST /query/feeListApp/getConditionCol`（`itemNum=494/551` 返回表单列定义，`itemNum=30/490` 返回空 `data`）。
- `dictType/get` 的 `languageRecNum` 传 `zh` 会得到 HTTP 500（`parseInt error`），应使用数字语言码 `1`/`2`。
- 未登录探测：`feeItemTypeApp/list`、`payBookApp/type` 返回 `accessToken不存在`；`queryFeeItemFeeList`（code=-1，验证签名异常）与 `adaptor/thirdParty/getConditionCol`（code=-1，msg=null）标记为 `inconclusive`。未用任何账号信息继续尝试。
- 更新后的规范共 7 个匿名只读接口，见 [api/payment-hall.openapi.json](../api/payment-hall.openapi.json)。

### 11.3 智慧公寓索引增强

- 当前主脚本 `js/app.9c2fe02b.js` 与迁移包中的 `data/app_wx.js` SHA-256 一致，1106 条路径未变。
- [api/dormitory-endpoints.json](../api/dormitory-endpoints.json) 补充客户端键名（1083 条）、调用点观测方法（22 条）与参数名线索（16 条）；全部仍为静态未逐一验证。

完整过程、安全边界与未调用清单见 [南师大接口增量调研（2026-12-22）](南师大接口增量调研-2026-12-22.md)。

---

## 12. 2026-12-22 增量：南师大 App Android 安装包静态面

- 对象：`com.wisedu.cpdaily.njnu` 10.1.2（100102），安装包 126,559,008 字节，MD5 `c76191e580c24e40db3d4007ee42d03a`，SHA-256 `21e651fff71475c626596166fb281c429e564f1fe76340baee67e7ac80c53220`；签名证书 Subject 为 `CN=南师大, O=南京师范大学`，SHA-256 `20:58:41:11:…:36:07:2F`。
- 安装包只有一个 13,876 字节的壳 `classes.dex`（`s.h.e.l.l.A/C/N/S`）；Manifest 的 Application 与 AppComponentFactory 指向壳；`assets/ijiami.*`、`alauncher.dat`、`ijm_lib` 等载荷高熵且不含明文类名。真实业务 DEX 无法静态读取，本次未做运行时脱壳。
- Manifest 可见：147 activity、1 activity-alias、34 service、10 receiver、21 provider，有效导出 28 个；74 条权限声明（71 个唯一）；15 条去重 intent data 规则；31 个 Cordova feature；全局 cleartext 允许。完整脱敏摘要与 SDK/权限列表见 [api/app-surface.json](../api/app-surface.json)。
- 通过今日校园公开租户接口确认南师大入口（统一认证 `authserver.nnu.edu.cn`、服务大厅 `njnu.campusphere.net/wec-amp-portal/`、ehallapp 一卡通入口、反馈页等）；原文中的令牌/应用标识字段不入库。脱敏快照见 [data/cpdaily-tenant-njnu.json](../data/cpdaily-tenant-njnu.json)。
- 新增接口线索：网上服务大厅公开前端 50 条 POST 路径（[api/campus-portal-endpoints.json](../api/campus-portal-endpoints.json)）、反馈 H5 5 条（[api/feedback-h5-endpoints.json](../api/feedback-h5-endpoints.json)）、今日校园公开配置 3 条 GET（[api/cpdaily-public-endpoints.json](../api/cpdaily-public-endpoints.json)）。门户 `POST /school/getSchoolInfo` 匿名实测成功，其余个人/写接口未调用。
- Manifest 中第三方 SDK 的 Key/AppSecret/AppID 实际值均隐藏；只保留字段名作为安全提示。完整说明见 [南师大App本体静态分析（2026-12-22）](南师大App本体静态分析-2026-12-22.md)。

---

## 13. 2026-12-25 增量：生活用水、课表、统一认证 / SSO

> 详细内容与字段表见 [南师大接口增量调研-2026-12-25.md](南师大接口增量调研-2026-12-25.md)，结构化数据见 `api/water-code-endpoints.json`、`api/schedule-ehall-endpoints.json`、`api/auth-sso-endpoints.json`。

- **生活用水 UWC WebApp**：`http://apppay.njnu.edu.cn:8080/uwc_webapp/`，接口 `POST /uwc_web_app/randomWaterCodeApp/queryRanCode`（只读）与 `createRanCode`（**扣当日次数**，仅用户主动调用）。报文 `paramStr=urlencode(Base64(3DES-CBC-PKCS7(JSON{...,sign})))`，`sign = Base64(MD5(按 key 排序 k=v&...，含临时 merchantKey))`；响应 `resultMap` 同 key 解密得 `{code,sign,data}`，`data` 为 JSON 字符串，字段 `ranCode`/`ranValidTime`/`ranIntervalTime`/`ranGetTimes`/`ranValidTimes`/`ranApplyTime`/`serverTime`。固定口令不入库（见 SECURITY.md）。`/getH5QRCode` 是虚拟校园码，不是用水码。
- **课表 ehallapp wdkbMobile**：入口 `http://ehallapp.nnu.edu.cn/jwapp/sys/wdkbMobile/*default/index.do`，统一认证登录后带 Cookie 请求 `/jwapp/sys/wdkbMobile/modules/wdkb/{cxdqxnxq,cxjcsj,cxrqdydzcxq,xscxkb}.do`；字段 `KCM`/`SKXQ`/`KSJC`/`JSJC`/`SKZC`（位串）/`ZCMC`/`JASMC`/`SKJS`。
- **统一认证与校园卡 SSO**：`https://authserver.nnu.edu.cn/authserver/login?service={service}`；校园卡 service `http://202.119.107.126/easytong_app/h5/h5FunctionList/SSO2H5` → `easytong_webapp/static/getAuthInfo.html?etToken=...&AccNum=...&Epid=...`。**SSO 签发的 etToken 只在 `202.119.107.126/easytong_app` 域有效**（对 `apppay.njnu.edu.cn:81` 返回 40004）。
- **电费**：`getLevel` 逐级 1～4 级（用接口返回的 `addressId`）、`getBalance` 返回 `data.usedAmp`；21 个电费项目与 `data/fee-items.json` 一致。
- **参考脚本**：`scripts/njnu-api.mjs` 新增 `water <accNum>`（只读查询）与 `selftest`（离线自检）。

---

## 14. 2026-12-28 增量：校园码（ehallapp · lwPsXykApp）

> 详细内容见 [南师大接口增量调研-2026-12-28.md](南师大接口增量调研-2026-12-28.md)，结构化数据见 [api/campus-code-endpoints.json](../api/campus-code-endpoints.json)。

- **入口**：`http://ehallapp.nnu.edu.cn/qljfw/sys/lwPsXykApp/qrcode.do` → `http://ehallapp.nnu.edu.cn/qljfw/sys/lwPsXykApp/*default/index.do#/qrcode`，页面标题「我的虚拟校园码」，提示「每分钟自动刷新，请当面使用勿泄漏」。
- **接口**：`POST .../WisCardViewController/getFirmInformation.do`（空表单）取 `CSDM`（`zjzy`）、`JKFS`（`HTTP`）、`SJLY`（`2`）；`POST .../WisCardViewController/queryCommonQrCode.do`（表单 `data={"CSDM":"zjzy","JKFS":"HTTP"}`）返回 `data.QRCODE`（二维码文本，约 120 字符 + `,` + 5 位数字）。
- **刷新**：页面每 60 秒自动获取一次，点击二维码可立即刷新。
- **WAF**：ehallapp 有瑞数动态防护，页面内 XHR 会自动追加 `ua6R2Qbf` 等动态参数；仅带 Cookie 直连返回 403，须在已加载页面的 WebView 上下文中通过同源 XHR 获取。
- **注意**：`QRCODE` 是敏感付款码，不写入日志、文件或仓库；与一卡通 easytong 的 `/getH5QRCode` 不是同一入口。
