# 接口协作规范

## 当前范围

本文件与`openapi.yaml`共同定义前后端公共协议，是项目工程约定。REQ-001～005业务端点已登记为任务分支草案。[项目计划书](../management/plans/project-plan.md)已确认学生、工作人员、管理员三类角色及业务范围，已确认的业务规则见[业务决策记录](../management/decisions.md)及[共享数据定义](../requirements/data-analysis/shared-data-dictionary.md)，具体权限映射、路径和数据字段在需求与设计阶段登记。取件采用学生自助核验、系统确认出库，执行[ADR-005](../management/decisions.md#adr-005跨文档分工统一与自助取件确认)。

OpenAPI是接口结构的唯一维护入口；本文件解释协作规则。两者发生冲突时必须一起修正，不允许前端、后端各维护一套不同定义。

业务含义与跨模块数据约束按[数据分析规范](../requirements/data-analysis/README.md)及[共享数据定义登记](../requirements/data-analysis/shared-data-dictionary.md)维护，阶段交接按[全过程规范](../standards.md)执行。接口设计将已确认业务定义映射到传输结构，不直接复制数据库字段，也不因接口设计擅自改变业务规则。

## 自助取件的业务依据

REQ-003由张海睿负责，后续接口设计沿用以下已确认规则：

- 学生登录后查询本人获准访问的包裹，无需先提交取件申请；到站后自助提交取件码和收件手机号后四位。
- 系统结合上述信息和当前业务条件核验，通过后确认取件并出库；核验失败不完成出库，学生不能绕过核验直接标记已取件，工作人员不执行取件核验或确认。
- 已取件包裹不能重复取件；提交拒收后暂停取件。工作人员尚未开始退件时，学生可撤回拒收，恢复待取后才允许重新取件；退件开始后不能自行撤回，已完成退件不能恢复取件。

张海睿与收件、退件负责人任奕阳共同核对这些条件。具体路径、字段、权限和错误约定见下方REQ-003草案，尚待联合评审。

## 传输与命名

| 项目 | 约定 |
| --- | --- |
| 基础路径 | `/api/v1` |
| 开发地址 | `http://localhost:8080/api/v1`，应用初始化并启动后才可访问 |
| 数据格式 | 请求和响应使用`application/json`、UTF-8 |
| 资源路径 | 小写英文复数名词，多词用短横线，资源ID放路径参数 |
| JSON字段 | camelCase |
| 主键、单号、手机号等标识 | JSON字符串，避免大整数精度与前导零丢失；具体长度在业务Schema中定义 |
| 时间 | RFC3339，必须包含`Z`或时区偏移，如`2026-10-22T10:30:00+08:00` |
| 纯日期 | `YYYY-MM-DD` |
| 必填与可空 | 分别通过`required`与`nullable`定义，不把空字符串当作缺省值 |
| 业务枚举 | 经需求评审后登记，前后端使用相同枚举值 |
| 认证 | 服务端Session；HttpOnly Cookie携带会话编号。退出注销当前会话，改密和管理员重置按ADR-011第43项失效。Cookie名称随具体操作登记。 |

GET读取资源，POST创建资源或执行已确认的业务动作，PUT完整替换可编辑内容，PATCH局部修改，DELETE删除。每个接口只声明实际需要的方法，不机械生成全部CRUD。

## 请求与响应

客户端可提供`X-Request-Id`，限制1～64个字母、数字、下划线或短横线；未提供时由后端生成。后端将最终值放入响应头和响应体，用于关联问题记录。此能力是待实现的技术契约。

成功响应统一为：

```json
{
  "code": "OK",
  "message": "成功",
  "data": {},
  "requestId": "req-example-001"
}
```

`data`必须是对象或`null`。每个业务接口必须将对象细化为明确Schema，禁止以通用对象代替最终字段定义。列表也放在对象中，使用`data.items`。

失败响应统一为：

```json
{
  "code": "INVALID_ARGUMENT",
  "message": "请求参数不符合约定",
  "data": null,
  "requestId": "req-example-001",
  "errors": [
    {"field": "size", "message": "取值范围为1到100"}
  ]
}
```

`errors`仅在需要逐字段说明时返回。错误响应不包含异常堆栈、数据库语句或凭据。

## 分页

- 页码参数为`page`，从1开始，默认1。
- 每页数量为`size`，默认20，范围1～100；非法值返回400，不默默改成其他值。
- 分页结果的`data`为`{items, page, size, total}`，`total`表示筛选后的总记录数，空结果使用空数组和0。
- 每个列表接口明确筛选字段及默认排序，排序必须稳定；有排序参数时列出允许字段和方向，不直接透传数据库列名。
- 非分页集合须在接口说明中明确，不自动套用分页参数。

## HTTP状态与错误码

| HTTP状态 | code | 使用场景 |
| --- | --- | --- |
| 200 | `OK` | 查询、修改、删除等同步操作成功 |
| 201 | `OK` | 创建成功；适用时返回`Location` |
| 202 | `OK` | 接受了契约明确的异步任务，不代表完成 |
| 400 | `INVALID_ARGUMENT` | 缺少参数、格式错误或字段校验失败 |
| 401 | `UNAUTHENTICATED` | 用于未认证或认证失效 |
| 403 | `FORBIDDEN` | 用于无权限 |
| 404 | `NOT_FOUND` | 目标资源不存在 |
| 409 | `CONFLICT` | 与资源当前状态或唯一约束冲突 |
| 500 | `INTERNAL_ERROR` | 未预期的服务异常 |

本项目成功操作保留响应体，因此不使用204。失败使用相应HTTP状态，不能全部返回200再让前端猜测。

业务错误码须在接口登记后扩展，采用大写英文加下划线，并说明触发条件。重复提交、并发修改、状态迁移及唯一性规则在相应业务需求确定后定义，当前不擅自规定。

## 接口登记与评审

每个端点必须包含：需求编号、方法与路径、唯一`operationId`、输入Schema、成功及失败响应、权限、业务约束、正反例和验收用例。新增公共字段、枚举及错误码同时更新相关Schema。

同时引用功能编号、相关数据项编号、使用页面或调用模块；明确参数位置、长度与范围、必填及可空、字段是否允许调用方设置、默认值、筛选与排序、业务失败条件。修改接口时分别约定字段未提供、传null和传空字符串的处理，不由前后端各自推断。

公共字段含义一致时复用公共Schema或显式引用同一数据定义。请求、响应及不同角色可见字段按需要分别定义，不因复用而暴露不应接收或返回的字段。DTO、前端类型和数据库字段允许类型或名称不同，但须记录转换，尤其核对标识字符串、时间、状态及空值。

有重复提交、并发冲突或跨模块修改的操作，须引用详细设计中的处理结果与事务边界；实现前共同确认HTTP状态和错误码。接口评审记录注明契约版本或提交、维护方、调用方和结论，不能仅以Swagger能显示认定业务接口可用。

| 需求编号 | 方法与路径 | 权限 | 前端负责人 | 后端负责人 | 测试负责人 | 状态 |
| --- | --- | --- | --- | --- | --- | --- |
| REQ-001 | 见下方REQ-001接口草案 | 按操作登记 | 杨振煜 | 杨振煜 | 张海睿统筹 | 草案 |
| REQ-002 | 见下方REQ-002接口草案 | 工作人员办理，管理员只读 | 任奕阳 | 任奕阳 | 张海睿统筹 | 草案 |
| REQ-003 | 见下方REQ-003接口草案 | 学生本人 | 张海睿 | 张海睿 | 张海睿统筹 | 草案 |
| REQ-004 | 见下方REQ-004接口草案 | 按操作登记（学生/工作人员/管理员只读） | 沈翔宇 | 沈翔宇 | 张海睿统筹 | 草案 |
| REQ-005 | 见下方REQ-005接口草案 | 管理员和工作人员 | 戴靖桓 | 戴靖桓 | 张海睿统筹 | 草案（已实现，待联合评审） |

模块负责人已在[团队分工表](../management/team.md)确认：REQ-001杨振煜、REQ-002任奕阳、REQ-003张海睿、REQ-004沈翔宇、REQ-005戴靖桓。每人承担本模块的前后端实现与模块测试，张海睿负责系统测试统筹。表中“待登记”仅表示具体端点尚未登记，不表示模块无人负责。

接口从“草案”经前后端和测试共同评审进入“已确认”，实现后进入“已实现”，按契约验证通过才进入“已联调”。变更时写明兼容性和调用方影响，更新本表、OpenAPI及相关用例。

OpenAPI3.0.3格式依据[官方规范](https://spec.openapis.org/oas/v3.0.3)。公共类型已经定义，不代表应用已实现这些能力。

统计汇总和来源明细允许管理员和工作人员访问，返回字段按ADR-011第38项。角色、包裹状态、拒收状态、寄件状态和取消方式复用OpenAPI公共枚举。业务操作以TASK-003登记为准。

## REQ-001接口草案

REQ-001按授权在任务分支实现。接口登记待前端、测试和使用方复核，当前实现及实测结果见[REQ-001验证报告](../testing/reports/req-001.md)。

| 批次 | 方法和路径 | 权限 |
| --- | --- | --- |
| FUNC-001-01 | `POST /sessions` | 公开 |
| FUNC-001-01 | `GET /sessions/current` | 有效会话，含强制改密期间 |
| FUNC-001-01 | `DELETE /sessions/current` | 有效会话，含强制改密期间 |
| FUNC-001-03 | `PUT /accounts/current/password` | 有效会话，含强制改密期间 |
| FUNC-001-04、FUNC-001-05 | `GET /accounts` | 管理员且已改密 |
| FUNC-001-02 | `POST /accounts` | 管理员且已改密 |
| FUNC-001-04、FUNC-001-05 | `GET /accounts/{accountId}/identity` | 管理员且已改密 |
| FUNC-001-04 | `POST /accounts/{accountId}/password-reset` | 管理员且已改密 |
| FUNC-001-05 | `PUT /accounts/{accountId}/bound-phone` | 管理员且已改密 |
| FUNC-001-06、FUNC-001-07、FUNC-001-08 | `GET /courier-companies` | 管理员且已改密 |
| FUNC-001-06 | `POST /courier-companies` | 管理员且已改密 |
| FUNC-001-07 | `PUT /courier-companies/{companyId}` | 管理员且已改密 |
| FUNC-001-08 | `POST /courier-companies/{companyId}/deletion-check` | 管理员且已改密 |
| FUNC-001-08 | `DELETE /courier-companies/{companyId}` | 管理员且已改密 |
| FUNC-001-12 | `GET /storage-locations` | 管理员且已改密 |

Cookie名为`EXPRESS_SESSION`，HttpOnly，默认SameSite=Lax。刷新通过当前会话接口恢复。登录、本人改密和退出通过响应设置或清理Cookie。无会话或已失效返回401，未改密直访业务和角色越权返回403。配置中的前端来源是唯一允许跨域携带Cookie的来源。OpenAPI相对路径统一以`/api/v1`为基址。

必填请求字段缺失、传null或传空字符串返回400。普通改密要求原密码，强制改密不需要原密码。登录格式不符在字段处提示，凭据不匹配返回401；达到5次失败或暂停期间返回409并提示暂停。账号、手机号和公司唯一冲突返回409并给出字段错误。身份核对资料发生变化返回409，页面须刷新身份资料并重新核对。引用冲突返回409，引用未核实时返回500并提示重试。删除凭据仅在两侧均确认无引用时签发，绑定当前会话和公司，取消不提交删除；会话保留最近64次核对凭据用于同一成功请求重试。公司与层位均为非分页集合。

客户端提供的`X-Request-Id`合法时沿用，缺失或格式错误时生成有效值，响应头与响应体相同。账号和绑定手机号保持JSON字符串，可用`00120001`和`13800000001`核对前导零及手机号登录。登录标识带空白返回400，创建`staff001`时分配admin返回400，`Cafe`与`CAFÉ`在同一公司清单中冲突返回409。测试前置和预期见REQ-001验证报告。

## REQ-002接口草案

2026-12-17，TASK-003待联合评审。下表为FUNC-002尾号，路径相对/api/v1。除listInbounds和getInbound允许管理员只读外，均限已改密工作人员。学生通过REQ-003操作。原公司及层位管理API权限不变。

| 功能 | 方法及路径 | operationId | 用途 |
| --- | --- | --- | --- |
| 01 | `GET /inbounds/options` | `inboundOptions` | 获取工作人员入库选项 |
| 01 | `GET /inbounds/check` | `checkInbound` | 核对未办结同号记录和最近办结候选 |
| 01 | `POST /inbounds` | `registerInbound` | 登记入库或确认重新入库 |
| 05 | `GET /inbounds` | `listInbounds` | 查询记录、待关联清单或退件工作台 |
| 04、05 | `GET /inbounds/{inboundNo}` | `getInbound` | 按RK或TJ编号读取同一入库详情，按角色控制可见字段 |
| 01 | `POST /inbounds/{inboundNo}/duplicate-confirmations` | `confirmDuplicate` | 记录核对结论，两种结论均不新增入库 |
| 02 | `POST /inbounds/{inboundNo}/candidate` | `previewStudent` | 按学号核对补关联或按新手机号预览归属，二选一 |
| 02 | `POST /inbounds/{inboundNo}/link` | `linkStudent` | 人工补关联 |
| 03 | `POST /inbounds/{inboundNo}/returns` | `startManualReturn` | 开始人工异常退件 |
| 03 | `POST /inbounds/{inboundNo}/refusals/{requestNo}/returns` | `startRefusalReturn` | 按当前拒收申请开始退件 |
| 03 | `POST /returns/{returnNo}/completion` | `completeReturn` | 确认已实际交接 |
| 04 | `POST /inbounds/{inboundNo}/corrections` | `correctInbound` | 更正入库字段或追加说明 |
| 04 | `POST /returns/{returnNo}/corrections` | `correctReturn` | 更正退件字段或追加说明 |

- 写入时每次业务提交由客户端生成submissionId，双击和超时重试沿用同一标识。相同操作、办理人、标识与内容返回首次结果和200，内容或目标变化返回409。X-Request-Id只追踪请求。首次创建返回201，补关联、完成及无变化返回200。发生409后重新查询详情，失败响应data为null。
- 入库示例为`{"submissionId":"demo1","companyId":"1","trackingNo":"ab-001","receiverName":"示例","receiverPhone":"13800000000","locationCode":"A-1"}`。查重成功返回200，命中未办结项时返回open，直接重复入库返回409。查重确认接受false。重新入库须传previousInboundNo及sameParcel=true，先前记录必须是同一实物包裹上一次已办结、未被后续入库引用的记录。查重默认提示最近一笔，若同公司同号曾用于不同包裹，工作人员可按入库编号读取并核对较早的独立记录。保存时复核公司、规范化运单、办结状态和引用情况，冲突返回409。首次登记省略这两项。
- 查询默认按到站时间、内部ID倒序。timeField=completedAt时按退件完成时间倒序，未完成排在最后，同一时间按到站时间、内部ID倒序。pendingOnly=true优先，只查待取且待关联，按到站时间、内部ID升序。日期成对输入，UTC+08:00自然日含首尾，按timeField选择到站、开始或完成时间。关键词去首尾空白后最多50个字符，超长返回400。按字面模糊匹配运单、姓名或电话，%和_不作为通配符。完整TJ编号额外精确匹配退件编号，忽略前缀大小写。详情读取支持RK和TJ，TJ先定位对应的入库记录。写入路径的编号类型不变。清单及管理员详情脱敏。未接入REQ-003时studentHistoryAvailable=false，不将缺失的学生历史当作已核实的空结果。
- 补关联、更正、开始及完成退件带查询所得version。补关联按8位学号预览并confirmed=true，保存时复核绑定手机号。手机号更正先传receiverPhone预览，再提交expectedAccountId或NONE。未完成更正每次传field、value及reason，已完成只传note和reason及公共提交字段。空串仅允许用于清除非必填原因说明。要更正为其他原因且当前无说明时，先补reasonDetail，再用最新version更正returnReason。无变化不新增留痕。详细白名单及状态见[实施方案](../design/detail/任奕阳_REQ-002/README.md#req-002编码实施方案)。
- 工作人员按学号核对且号码一致时，候选返回脱敏姓名和脱敏绑定号码maskedBoundPhone。按手机号预览更正不返回绑定号码。工作人员详情的linkHistory按版本列出入库自动匹配结果及历次人工补关联的状态、时间和操作人，来源为已提交的入库及补关联回执。手机号更正继续查corrections。管理员不返回linkHistory。
- 原手机号预览与无变化保存使用同一归属。账号换绑或号码重新分配后，已关联包裹仍返回原账号ID和脱敏姓名，待关联包裹仍返回matched=false。后建账号通过学号核对和补关联取得包裹。
- 开始退件必须选择去向。学生拒收入口携带当前申请号，原因省略时默认学生拒收，人工异常必须明确原因且不得选学生拒收。选其他须有说明。继续办理读取原详情，完成须handedOver=true。缺少必要的拒收协作实现时返回500并中止事务。
- 必填字段缺失、null、空白或非法格式返回400，非必填项未提供时省略。未登录401，越权403，目标缺失404，业务冲突409，内部异常500。验收对应详细设计T01～T22，重点检查同号并发、归属变更、退件撤回竞争和角色脱敏。

## REQ-003学生包裹接口（0.4.1-draft，待联合评审）

2026-12-24按授权先在任务分支实现。张海睿主责，合并前由前后端、测试及REQ-002、005使用方复核。路径相对/api/v1，仅允许已改密学生访问本人包裹。

| 功能 | 方法与路径 | operationId | 用途 |
| --- | --- | --- | --- |
| FUNC-003-01 | GET /student/parcels | listStudentParcels | 查询本人包裹 |
| FUNC-003-01 | GET /student/parcels/{inboundNo} | getStudentParcel | 本人包裹详情 |
| FUNC-003-02 | POST /student/parcels/{inboundNo}/pickup | pickUpParcel | 核验并取件 |
| FUNC-003-02 | POST /student/pickups | pickUpByCode | 侧栏及列表直接核验取件 |
| FUNC-003-03 | POST /student/parcels/{inboundNo}/refusals | refuseParcel | 提交拒收 |
| FUNC-003-04 | POST /student/parcels/{inboundNo}/refusals/{requestNo}/withdraw | withdrawRefusal | 撤回拒收 |

按[详细设计](../design/detail/张海睿_REQ-003/README.md)执行。成功200，参数或凭证不符400，未登录401，无权限403，不可见记录404，版本、状态冲突或暂停409，内部异常500。复用公共错误码。冲突后回读详情。取件码仅待取详情返回，任何响应均不含收件手机号或后四位。

UI-003-01～05直接核验时提交submissionId（每次办理生成UUID，结果未知时沿用原值）、pickupCode和phoneSuffix。成功重试只读取同一学生的原记录。详情入口继续绑定入库编号和版本。两个入口共用DATA-003-04、07～09的核验规则与账号限次。UI-003-06～10的previousRequests为本人历史拒收，returnNo取自DATA-002-02，人工退件也显示。未改动REQ-001、002接口。

## REQ-004寄件与取消接口草案（0.5.0-draft，待联合评审）

2026-12-24按授权实现，沈翔宇主责，合并前由前后端、测试及REQ-001、005使用方复核。路径相对`/api/v1`，所有接口均须已改密有效会话。

| 功能 | 方法与路径 | operationId | 权限 | 用途 |
| --- | --- | --- | --- | --- |
| FUNC-004-04 | `GET /shipments/options` | `shipmentOptions` | 工作人员 | 获取当前快递公司清单 |
| FUNC-004-01 | `POST /shipments` | `submitShipment` | 学生 | 提交寄件申请，首次创建返回201，同`submitToken`重试返回200 |
| FUNC-004-02 | `GET /shipments` | `listShipments` | 学生、工作人员、管理员 | 多角色分页查询寄件清单（按提交时间倒序、编号升序） |
| FUNC-004-02 | `GET /shipments/{applicationNo}` | `getShipment` | 学生、工作人员、管理员 | 多角色查询寄件详情及按角色过滤的更正留痕 |
| FUNC-004-03 | `POST /shipments/{applicationNo}/acceptance` | `acceptShipment` | 工作人员 | 核对并受理待受理申请 |
| FUNC-004-04 | `POST /shipments/{applicationNo}/dispatch` | `dispatchShipment` | 工作人员 | 选择公司并登记规范化运单号确认实际寄出 |
| FUNC-004-05 | `POST /shipments/{applicationNo}/cancellation` | `cancelShipment` | 学生、工作人员 | 分阶段取消（待受理学生自主取消免填原因；已受理工作人员必填原因） |
| FUNC-004-06 | `POST /shipments/{applicationNo}/corrections` | `correctShipment` | 工作人员 | 未完成记录字段更正（`FIELD_EDIT`）或已完成记录追加说明（`APPEND_NOTE`） |

- 申请编号由服务端按UTC+08:00业务日原子生成`JJ`+8位日期+6位当日流水，共16字符。一次填表复用同一`submitToken`（1～64位半角字母、数字、下划线或短横线），双击或超时重试返回原申请与200，主动新建换新标识。
- 列表查询支持单选`shipmentStatus`、成对`submittedFrom`/`submittedTo`（UTC+08:00自然日含首尾）、`keyword`（去空白≤50字符，匹配申请编号或运单号）、`page`（默认1）与`size`（默认20，1～100）。
- 学生仅可查本人申请，访问他人详情返回403且不泄露任何字段。工作人员与管理员列表脱敏联系人姓名与手机号且不返回收件详细地址；管理员详情继续脱敏且不返回详细地址与敏感字段更正原值；学生本人详情返回六项完整资料，但隐藏敏感字段更正原值；工作人员办理详情返回完整六项与历次字段新旧值对照。
- 受理、寄出、取消、更正均在事务内行锁核对当前状态，互斥并发仅先提交者生效，后到者返回409并由前端刷新最新详情；同受理人、同公司同运单号寄出或同方式取消的重复请求返回原结果。快递公司引用通过`CompanyReferenceSource(OUTBOUND)`和`fk_shipment_company`保护。

## REQ-005业务统计接口草案（0.6.0-draft，待联合评审）

2026-12-29按授权实现，戴靖桓主责，合并前由前后端、测试及REQ-002～004使用方复核。路径相对`/api/v1`，均须已改密有效会话；管理员和工作人员可访问，学生返回403。统计结果、查询条件与核对结果不落库。

| 功能 | 方法与路径 | operationId | 用途 |
| --- | --- | --- | --- |
| FUNC-005-01～10 | `GET /statistics` | `getStatisticSummary` | 查询七项指标汇总、期间、查询时刻、生成时刻与来源失败标记 |
| FUNC-005-03～09 | `GET /statistics/details` | `getStatisticDetails` | 分页查询单项指标的来源明细 |
| FUNC-005-11 | `POST /statistics/reconciliation-checks` | `checkStatistic` | 按原统计期间重算系统值并与实际值核对，结果不保存 |

- `from`与`to`必填，纯日期`YYYY-MM-DD`，按UTC+08:00自然日含起止两日读取`[from 00:00:00, to次日 00:00:00)`；`from`晚于`to`、缺少日期或格式错误返回400。当前待取量为查询时刻存量，不使用统计期间，但明细接口仍要求成对日期以保持页面状态一致。
- 七项指标按`statistic_indicator.sort_no`固定顺序返回：期间入库量、期间取件量、当前待取量、期间寄出量、期间有效拒收量、期间退件完成量、期间寄件取消量。指标代码为`PERIOD_INBOUND`、`PERIOD_PICKUP`、`CURRENT_PENDING_PICKUP`、`PERIOD_DISPATCH`、`PERIOD_EFFECTIVE_REFUSAL`、`PERIOD_RETURN_COMPLETED`、`PERIOD_SHIPMENT_CANCEL`。
- 来源读取成功且匹配零条时`value`为0；单个来源失败时，其覆盖指标`value`为null、`available`为false，`failedSources`列出`REQ-002`、`REQ-003`或`REQ-004`，`complete`为false，其余指标照常返回。三个来源全部失败返回500。
- 明细只返回记录编号、运单号、事件类型、事件时间、状态和公司编号与名称，不返回收件人姓名、手机号、详细地址或敏感更正原值；响应同时给出`queriedAt`与`generatedAt`。事件类型为`INBOUND`、`PICKUP_COMPLETED`、`PENDING_PICKUP`、`DISPATCHED`、`REFUSAL_SUBMITTED`、`RETURN_COMPLETED`、`CANCELLED`，已取消寄件无运单号时`trackingNo`为null。分页`page`从1开始、`size`默认20且范围1～100。
- 核对请求提交`indicatorCode`、`from`、`to`和`actualValue`；系统值按当前业务记录重算，`difference`为实际值减系统值。来源失败时`systemValue`与`difference`为null。页面将七项指标放在同一张核对表内，对填写了实际值的指标逐项调用本端点；差异说明只在当前页面保留。差异处理交来源模块按权限核对更正，统计模块不直接改写业务记录；差异记录数据项尚未登记，故不建差异表、不保存核对历史。
- 来源只读入口为REQ-002的`InboundStatistics`、REQ-003的`StudentStatistics`、REQ-004的`ShipmentStatistics`。`StudentStatistics`为本轮新增，待张海睿评审；REQ-002/004沿用各自已实现的统计只读服务。
