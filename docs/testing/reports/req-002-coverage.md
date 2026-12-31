# REQ-002测试覆盖与证据复核

2026-12-31，TASK-013、014。Codex依据[功能分析表](../../requirements/function-analysis/任奕阳_REQ-002/任奕阳_REQ-002_功能分析表.xlsx)和课程XLS原件复核[测试工作簿](../cases/outputs/01a2c6f6-0b79-7f33-8432-d66a42f90547/REQ-002_测试用例与BUG清单.xlsx)。[本轮执行记录](req-002.md#2026-12-31补测与复测)列出环境、命令和查库结果。

**累计85行实测场景，82行通过，3行与功能表存在差异。** 原52行保留12月30日执行数据。新增T23～T55共33行，30行通过，T46～T48需评审。BUG清单共13条，10条已解决，3条已提交。工作簿中5张用例表保留原栏目及每表5个合并区域，BUG清单16列，下拉范围已延至第14行。附件栏引用用例编号，未嵌入截图。

## 29条考核要素逐项核对

第一列为FUNC-002尾号和相应分表B14的条目序号。首轮10条完整、18条部分、1条缺项。补测后29条均有对应验证。C8、C9中的附加行为另列，B14覆盖数与场景通过数分开统计。T23～T55是补充测试编号，原详细设计编号为T01～T22。

| 功能及条目 | 结论 | 已有场景 | 核对结果 |
| --- | --- | --- | --- |
| 01.1 | 已覆盖 | T01、T05-1、T06、T21-3、T51 | 正常入库、占码冲突、到站时间、实际办理人及重放。 |
| 01.2 | 已覆盖 | T02-1～2、T03-1、T14、T41、T45、T55 | 查重命中后更正运单，新号指向原件，旧号可重新登记。两种确认结论的人员和时间已查库。 |
| 01.3 | 已覆盖 | T03-2～3、T25 | 已取件与已退件均覆盖。缺上次编号、缺确认或确认值为否时拒绝，合法重入生成新编号和新码。 |
| 01.4 | 已覆盖 | T04-1～2、T07-3 | 零匹配入库、后建学生不可见和补关联后可见。多匹配使用模拟查询。 |
| 01.5 | 已覆盖 | T06、T22-1、T23 | 6项各省略、传null及传空白，另测无效公司。查询与期间入库量均未增加。 |
| 01.6 | 已覆盖 | T20-1、T24 | 匿名、学生和管理员直接登记及重复确认均被拒，原记录不变。 |
| 02.1 | 已覆盖 | T07-2～3、T08-2、T28、T44 | 同一件核对学号、人工补关联、staff001、时间与学生端404转200。 |
| 02.2 | 已覆盖 | T07-1、T08-1、T27 | 错号及包裹、学生缺失时直接保存均失败，详情未变。 |
| 02.3 | 已覆盖 | T07-4、T08-1～2、T28～T30、T32、T35～T36、T52 | 匹配手机号与最新版本下，已关联及非待取状态均被拒。两个正确请求并发也只成功一次。 |
| 02.4 | 已覆盖 | T07-2、T20-1、T27 | 空清单页面提示及匿名、学生、管理员访问候选和保存接口均有检查。 |
| 02.5 | 已覆盖 | T08-1、T28 | 同一笔原码、到站时间、运单命中数及期间入库量保持。 |
| 03.1 | 已覆盖 | T09-1～2 | 已撤回申请被拒绝，重提后按当前有效申请开始，双方状态同步。 |
| 03.2 | 已覆盖 | T10、T11-2、T12 | 已关联和待关联样本均可人工开始，待关联件可继续、完成。 |
| 03.3 | 已覆盖 | T09-2、T11-2、T12 | 退件编号、交接完成事实及对应申请处理结果一致。 |
| 03.4 | 已覆盖 | T12、T17、T33 | 同标识重放及新标识、最新版本重复办理均已检查。退件编号与首次完成时间保持，REQ-005完成量仅加1。 |
| 03.5 | 已覆盖 | T09-1、T09-3、T13-1 | 撤回先成功、开始先成功及并发互斥均有证据。 |
| 03.6 | 已覆盖 | T11-1～2、T12、T20-1、T32～T33 | 核对错误入口、伪造来源、失效申请、无效原因、资源缺失、权限和交接确认。逐组比对状态及申请。 |
| 04.1 | 已覆盖 | T11-2、T14、T22-2、T38、T50 | 同一字段连续变更两次，核对原值、新值、原因、办理人、回执时间及倒序。 |
| 04.2 | 已覆盖 | T17、T35～T36 | 已取件及已退件只追加说明，除版本和留痕外详情不变，期间取件量或完成退件量不变。 |
| 04.3 | 已覆盖 | T17、T43 | 保存前已取件，旧表单409。回读提示未保存，原字段退出编辑，可进入追加说明。 |
| 04.4 | 已覆盖 | T14、T15-1～5 | 查重冲突、真实转移可见性、转待关联、原账号快照及原号不变。 |
| 04.5 | 已覆盖 | T35～T37、T33 | 不存在的RK与TJ、缺原因或说明、越权、通过字段名或附加参数直接改状态均失败，版本及留痕未改变。 |
| 04.6 | 已覆盖 | T17、T22-2、T31、T39 | 补关联及开始退件分别与更正竞争。每次仅一方生效，版本均为1，逐项核对层位、归属、退件及更正事实。 |
| 05.1 | 已覆盖 | T20-1～2 | 工作人员、管理员查询，学生及匿名被拒，管理员页面只读。 |
| 05.2 | 已覆盖 | T18-1～2 | 空库、无匹配及有入库无退件均有断言。 |
| 05.3 | 已覆盖 | T19-2、T19-4、T40 | 缺起始日及缺结束日均已验证，另含颠倒日期与超长关键词。 |
| 05.4 | 已覆盖 | T18-1～2、T40、T42 | 两角色读取不存在的详情均404，页面提示记录不存在。已有包裹前后详情相等。 |
| 05.5 | 已覆盖 | T19-1～5、T40、T54 | 两角色三条件组合命中同一件，核对到站、开始、完成日期端点及退件来源。 |
| 05.6 | 已覆盖 | T20-1～2、T24、T27、T32～T33、T35～T37、T40 | 管理员直接办理均被拒，核对单字姓名、电话、学号、取件码及敏感留痕。 |

## 功能表其他栏目与实现差异

| 检查 | 实测及处理 |
| --- | --- |
| T45、T49 | 批次837复现查重弹窗缺归属、人工开始退件缺少不一致提示。增加关联状态和更正入口后，838批次复测通过。 |
| T46 · BUG-002-11 | 02表C8第3、7项。补关联候选显示脱敏姓名、学号和号码一致，详情有收件号码及本次人工办理人和时间。候选未另列绑定号码，未见初始匹配记录。待评审号码可见范围及历史来源。 |
| T47 · BUG-002-12 | 03表C9第3项、04表C8第1项。[定位输入](../../../frontend/src/views/inbound/RecordsView.vue#L37-L45)只接受RK。[关键词](../../../backend/src/main/java/cn/edu/hdu/express/repository/InboundRepository.java#L232-L247)查姓名、运单或手机号。实测现有TJ编号无命中，待确认查询及更正入口是否扩展。 |
| T48 · BUG-002-13 | 05表C9第1项。选择完成时间会改变筛选字段，[现有排序](../../../backend/src/main/java/cn/edu/hdu/express/repository/InboundRepository.java#L220-L253)仍按到站时间、内部ID倒序，与[接口草案](../../api/README.md#req-002接口草案)一致。完成时间倒序选项待确认。 |

## 新增33行结果的证据索引

按12月31日批次838的实际输出登记。T54、T55取自独立库24组全通过的JUnit运行记录。其余31行由脚本逐项输出，链接指向断言完成后的结果行。并发请求的先后顺序可能变化，验收核对单次成功及最终事实。

| 场景 | 结果单元格 | 执行入口 | 判定 | 核对结果 |
| --- | --- | --- | --- | --- |
| T23 | 01表E25 | [脚本L100](../../../frontend/tests/req002.coverage.mjs#L100) | 通过 | 18次400、1次404，入库增量0 |
| T24 | 01表E26 | [脚本L101](../../../frontend/tests/req002.coverage.mjs#L101) | 通过 | 登记与重复确认各401/403/403，原记录未变 |
| T25 | 01表E27 | [脚本L117](../../../frontend/tests/req002.coverage.mjs#L117) | 通过 | RK20261231000012→RK20261231000013 |
| T26 | 02表E13 | [脚本L134](../../../frontend/tests/req002.coverage.mjs#L134) | 通过 | 待关联两页共4件，按入库顺序无重复 |
| T27 | 02表E14 | [脚本L142](../../../frontend/tests/req002.coverage.mjs#L142) | 通过 | 404/404/409，候选与保存各401/403/403，详情不变 |
| T28 | 02表E15 | [脚本L172](../../../frontend/tests/req002.coverage.mjs#L172) | 通过 | RK20261231000014由staff001于14:17:45办理，入库增量0 |
| T29 | 02表E16 | [脚本L179](../../../frontend/tests/req002.coverage.mjs#L179) | 通过 | RK20261231000015返回200和409 |
| T30 | 02表E17 | [脚本L185](../../../frontend/tests/req002.coverage.mjs#L185) | 通过 | 待关联且已匹配手机号，退件中及已退件均409 |
| T31 | 04表E16 | [脚本L193](../../../frontend/tests/req002.coverage.mjs#L193) | 通过 | RK20261231000016，更正/补关联分别返回409和200 |
| T32 | 03表E17 | [脚本L221](../../../frontend/tests/req002.coverage.mjs#L221) | 通过 | 错误来源/申请/入口、越权及不存在的RK与TJ均拒绝，当前申请未变 |
| T33 | 03表E18 | [脚本L246](../../../frontend/tests/req002.coverage.mjs#L246) | 通过 | TJ20261231000005于14:17:46完成，完成量仅加1 |
| T34 | 03表E19 | [脚本L255](../../../frontend/tests/req002.coverage.mjs#L255) | 通过 | RK20261231000021，退件/取件分别返回409和200 |
| T35 | 04表E17 | [脚本L285](../../../frontend/tests/req002.coverage.mjs#L285) | 通过 | RK20261231000012已取件，仅新增一条说明 |
| T36 | 04表E18 | [脚本L285](../../../frontend/tests/req002.coverage.mjs#L285) | 通过 | RK20261231000019已退件，仅新增一条说明 |
| T37 | 04表E19 | [脚本L301](../../../frontend/tests/req002.coverage.mjs#L301) | 通过 | 2×404，6×400，401/403/403，原值、版本、留痕均不变 |
| T38 | 04表E20 | [脚本L312](../../../frontend/tests/req002.coverage.mjs#L312) | 通过 | RK20261231000022两条留痕均在14:17:46，同秒按更正编号倒序 |
| T39 | 04表E21 | [脚本L322](../../../frontend/tests/req002.coverage.mjs#L322) | 通过 | RK20261231000023，更正/开始退件分别返回201和409 |
| T40 | 05表E16 | [脚本L351](../../../frontend/tests/req002.coverage.mjs#L351) | 通过 | 两角色三条件只命中RK20261231000024，单字姓名为`*`，缺起始日400，缺详情404 |
| T41 | 01表E28 | [脚本L420](../../../frontend/tests/req002.coverage.mjs#L420) | 通过 | RK20261231000027，改号后重新入库RK20261231000028 |
| T42 | 05表E17 | [脚本L436](../../../frontend/tests/req002.coverage.mjs#L436) | 通过 | 不存在提示，原包裹详情未变 |
| T43 | 04表E22 | [脚本L455](../../../frontend/tests/req002.coverage.mjs#L455) | 通过 | RK20261231000029，取件后旧保存409，展示未保存提示与追加说明入口 |
| T44 | 02表E18 | [脚本L490](../../../frontend/tests/req002.coverage.mjs#L490) | 通过 | RK20261231000030，更正返回补关联，版本2 |
| T45 | 01表E29 | [脚本L416](../../../frontend/tests/req002.coverage.mjs#L416) | 通过 | 弹窗可区分待关联与已关联 |
| T46 | 02表E19 | [脚本L484](../../../frontend/tests/req002.coverage.mjs#L484) | 差异 | 候选未单列绑定号码，未见初始匹配历史 |
| T47 | 03表E20 | [脚本L529](../../../frontend/tests/req002.coverage.mjs#L529) | 差异 | TJ20261231000009命中0件，定位框要求RK编号 |
| T48 | 05表E18 | [脚本L538](../../../frontend/tests/req002.coverage.mjs#L538) | 差异 | 最后完成RK20261231000032，首条RK20261231000033 |
| T49 | 03表E21 | [脚本L513](../../../frontend/tests/req002.coverage.mjs#L513) | 通过 | 实物不一致提示及更正入口有效，更正完成前无退件记录 |
| T50 | 04表E23 | [脚本L558](../../../frontend/tests/req002.coverage.mjs#L558) | 通过 | 更正页21件，第2页留痕倒序，返回保留页码 |
| T51 | 01表E30 | [脚本L85](../../../frontend/tests/req002.coverage.mjs#L85) | 通过 | RK20261231000012重放时间一致，为2026-12-31T14:17:44+08:00 |
| T52 | 02表E20 | [脚本L154](../../../frontend/tests/req002.coverage.mjs#L154) | 通过 | RK20261231000018，匹配/不匹配分别返回200和409 |
| T53 | 01表E31 | [脚本L429](../../../frontend/tests/req002.coverage.mjs#L429) | 通过 | 最近入库经查看全部翻至第2页再返回，首屏含新入库记录 |
| T54 | 05表E19 | [returnTimeBoundariesAndSource](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L898) | 通过 | 两角色开始命中1件，完成2件，切换来源0件 |
| T55 | 01表E32 | [duplicateAuditActorAndTime](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L932) | 通过 | 两次确认均为staff002，时间逐条与回执一致 |

## 12月30日首轮审查

2026-12-30，TASK-013、014。Codex对照课程原件《测试用例&BUG清单（模板）.xls》、[功能分析表](../../requirements/function-analysis/任奕阳_REQ-002/任奕阳_REQ-002_功能分析表.xlsx)、[测试工作簿](../cases/outputs/01a2c6f6-0b79-7f33-8432-d66a42f90547/REQ-002_测试用例与BUG清单.xlsx)、[执行报告](req-002.md#2026-12-30系统测试)及上轮实际运行输出，检查当前工作区。此次只做审查，未重跑业务测试。

**结论**　现有5组用例共52行场景均有执行依据，尚有功能分析表中的分支待补测。50行可定位到仓库中的测试代码，部分具体值另据当时查库结果。T08-2和T13-2来自一次性脚本，报告保留操作和结果。上轮REQ-002的22组、REQ-003的9组后端测试和两套Edge脚本均通过。52行是按业务场景整理的结果，多行可来自同一方法，一行也可汇集多组断言。

### 模板核对

- 原模板含1张用例样表和1张BUG清单。交付表把用例样表复制为5张功能表。每张表的用例编号、模块名称、功能描述、测试目的、环境及数据等三类准备、预置条件、5列步骤与结果、5个合并区域均保留。每张表一个TC编号，A列记录T场景编号。
- BUG清单16列及严重程度、优先级、状态的下拉选项均保留。BUG-002-01～08均有历史问题记录和复测场景。P列为用例引用，工作簿没有嵌入截图。提交者均空白，解决者仅两条有记录，关闭者和关闭日期为空。8条状态为“已解决”。严重程度及原记录未载明的优先级是测试建议。
- 复现时要按业务顺序准备数据。以00UI-746为例，先做T04-1的入库步骤，再做T02-2、T07-1，随后建号并补关联。首次退件完成后才执行T03-2及T09-1～2。不能按首表从上到下重复创建同一运单。新增批次应替换动态账号、RK和TJ编号。T02-1的“数据库有1件”指第二家公司登记前的结果。
- [CR-09](../../course-requirements.md)要求全组至少两个模块，整体含录入或编辑与查询。本册覆盖REQ-002，学生端交接测试归入本模块的联调证据。

### 52行结果的证据索引

01～05表按工作簿顺序编号，首表名为“功能测试用例设计”。链接定位到本次审查时的代码。方法名和脚本说明断言范围，执行状态依据[实际运行记录](req-002.md#执行记录)。临时容器及原始数据已清理，复跑生成的动态编号和竞争胜方可能变化。上轮导表统一在结果文字前添加“通过”，逐行导入比对只检查写入是否准确。

| 场景 | 结果单元格 | 执行入口 | 证据范围 |
| --- | --- | --- | --- |
| T01 | 01表E7 | [permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493) | 72项、编号规范化、学号和取件码有断言。待取状态与自动匹配来自001A-B查库。 |
| T02-1 | 01表E8 | [duplicateAndConcurrency](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L530) | 先断言同公司只存1件。两种核对各返回201，查库共2条、重复标志合计1。 |
| T02-2 | 01表E9 | [页面95-110](../../../frontend/tests/req002.browser.mjs#L95-L110) | 关闭恢复焦点、确认重复有断言。同批SQL核对仅1次确认。 |
| T03-1 | 01表E10 | [duplicateAndConcurrency](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L530) | 第二家公司返回201。查库两条RACE均为待取。 |
| T03-2 | 01表E11 | [页面216-227](../../../frontend/tests/req002.browser.mjs#L216-L227) | 页面比较新旧码，批次746查库核对新旧RK引用。 |
| T03-3 | 01表E12 | [chooseEarlierIndependentParcelAndRejectReusedHistory](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L646)、[入库97-120](../../../frontend/tests/req002.intake.mjs#L97-L120) | 核对历史候选、错误引用、较早独立记录及重复引用。 |
| T04-1 | 01表E13 | [页面58-94](../../../frontend/tests/req002.browser.mjs#L58-L94)、[页面111-139](../../../frontend/tests/req002.browser.mjs#L111-L139) | 首次登记与后建账号分段执行。后建账号后仍经确认补关联。 |
| T04-2 | 01表E14 | [ambiguousMatchAndLookupFailure](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L174) | 模拟JDBC双行返回，验证匹配分支及真实入库后的待关联结果。数据库绑定手机号有唯一约束。 |
| T04-3 | 01表E15 | [ambiguousMatchAndLookupFailure](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L174) | 注入账号查询故障，断言500、零结果及原请求重试201。 |
| T05-1 | 01表E16 | [competingCodesAndNumberExhaustion](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L297) | 指定生成器返回值，核对两次201、两个不同取件码和两条记录。 |
| T05-2 | 01表E17 | [idempotencyAndCodeRetry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L563) | 固定返回占用码，断言500及主表无残留。 |
| T05-3 | 01表E18 | [competingCodesAndNumberExhaustion](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L297) | 在回滚事务内直接验证RK耗尽和独立TJ流水。 |
| T06 | 01表E19 | [permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493)、[listFailureAndFilterBoundaries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L224) | 两组方法合计5个非法输入和30位正例，单独检查了31位及非法层位无落库。 |
| T21-1 | 01表E20 | [versionAndRollback](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L460) | 用临时CHECK约束触发失败，验证主表回滚与重试。自动匹配来自重试后查库。 |
| T21-2 | 01表E21 | [failureBeforeCommitDoesNotLeaveReceipt](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L201) | 提交前抛错，主表和回执表均无残留，恢复后重试。未模拟数据库已经提交但连接断开的情形。 |
| T21-3 | 01表E22 | [sameSubmissionAndTerminalRace](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L822)、[idempotencyAndCodeRetry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L563) | 比较首次与重试回执及改内容后409。首轮未单独断言两次eventTime的时区，T51已补。 |
| T21-4 | 01表E23 | [入库29-96](../../../frontend/tests/req002.intake.mjs#L29-L96) | 真实写入后拦截回包、详情请求与打印调用。检查Edge打印内容，未输出纸质标签。 |
| T22-1 | 01表E24 | [companyDeleteAndRegister](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L435)、[页面250-252](../../../frontend/tests/req002.browser.mjs#L250-L252) | 数据库删除与HTTP登记竞争，另测删除预查409。首次扩展回归查库确认公司与对应包裹均为0。 |
| T07-1 | 02表E7 | [页面111-123](../../../frontend/tests/req002.browser.mjs#L111-L123) | 检查候选核对提示与错误手机号下无确认按钮，未向不存在账号直接提交补关联。 |
| T07-2 | 02表E8 | [页面124-139](../../../frontend/tests/req002.browser.mjs#L124-L139) | 核对建号、补关联成功、原码与筛选结果为空。 |
| T07-3 | 02表E9 | [newAccountNeedsPasswordChangeAndExplicitStaffLink](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L148) | 真实学生改密、历史不可见、补关联后查询及取件。 |
| T07-4 | 02表E10 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249) | 已关联和退件中请求均409。退件中样本的号码也不匹配，T30已用同号学生单独验证状态限制。 |
| T08-1 | 02表E11 | [manualLinkAndCorrections](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L678) | 直接用SQL模拟换绑，双工作人员竞争返回200和409，原码及时间不变。 |
| T08-2 | 02表E12 | [补充并发实测](req-002.md#用例与验证证据) | 临时Node脚本用同一工作人员的两个会话提交不同学号。保留了请求条件、响应与库中版本，脚本已清理。T52已补可复跑断言。 |
| T09-1 | 03表E7 | [拒收17-48](../../../frontend/tests/req002.refusal.mjs#L17-L48) | 两个真实会话。断言旧请求409、页面回读撤回结果、原码与无退件编号。 |
| T09-2 | 03表E8 | [拒收49-78](../../../frontend/tests/req002.refusal.mjs#L49-L78) | 核对新申请、交接、两端时间及管理员脱敏。TJ尾号来自批次746查库。 |
| T09-3 | 03表E9 | [directPickupReplaysOriginalEvenAfterCodeReuse](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L171)、[withdrawAndHandoff](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L262) | 两件样本分别验证拒收期间取件和退件开始后撤回。 |
| T10 | 03表E10 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249)、[manualReturnSharesStaffNumberWithoutCreatingRefusal](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L215) | 两个样本分别核对无申请的人工退件及学生端编号。 |
| T11-1 | 03表E11 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249)、[manualReturnAndReentry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L583) | 缺去向、来源与原因冲突、其他无说明各返回400，补齐后201。 |
| T11-2 | 03表E12 | [页面162-194](../../../frontend/tests/req002.browser.mjs#L162-L194) | 页面核对去向留痕及交接提示，保存去向与TJ尾号来自查库。 |
| T12 | 03表E13 | [manualReturnAndReentry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L583) | 相同提交标识重放、未交接拒绝、两位办理人及模块内完成量增量。 |
| T13-1 | 03表E14 | [staffReturnAndWithdrawalAreExclusive](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L309) | 断言两种合法并发组合之一。具体胜方由HANDOFFC2BD2C6B查库确定。 |
| T13-2 | 03表E15 | [补充并发实测](req-002.md#用例与验证证据) | 临时Node脚本真实并发提交取件与人工退件。QA746-PICK最终已取件、版本1。脚本已清理，T34已补可复跑断言。 |
| T21-5 | 03表E16 | [studentRefusalRollback](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L866) | 模拟拒收协作冲突和失败，验证收件侧回滚与重试。 |
| T14 | 04表E7 | [manualLinkAndCorrections](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L678) | 断言两次201、冲突409、留痕2条。查库核对原运单LINK及版本3。 |
| T15-1 | 04表E8 | [correctionEndsOriginalRequest](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L293) | 真实拒收申请终止、新旧学生可见性。随机生成的运单号由查库确认。 |
| T15-2 | 04表E9 | [rollbackAndTransfer](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L788) | 以SQL预置拒收状态，模拟终止协作，核对回滚和重试后归属及原码。 |
| T15-3 | 04表E10 | [candidateMustStillMatchWhenSaving](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L758) | SQL模拟换绑，核对409、重新确认后待关联及原账号快照。 |
| T15-4 | 04表E11 | [入库122-164](../../../frontend/tests/req002.intake.mjs#L122-L164) | 统计的仅是候选预览和更正请求，详情查询照常发生。原归属、版本与留痕有断言。 |
| T15-5 | 04表E12 | [unchangedPhonePreviewFollowsExistingLinkEvenAfterReassignment](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L730) | SQL调整绑定，接口断言原号预览、无变化保存和历史归属。 |
| T16 | 04表E13 | [manualReturnAndReentry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L583)、[rollbackAndTransfer](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L788)、[页面162-180](../../../frontend/tests/req002.browser.mjs#L162-L180) | 退件中改号、更正去向、拒收待退件无匹配及页面字段限制。拒收状态由SQL预置。 |
| T17 | 04表E14 | [terminalSaveRaceAndReadFailure](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L325) | 乙完成后按旧版本提交，两次409。新版本追加、重放及完成事实有断言。 |
| T22-2 | 04表E15 | [页面253-296](../../../frontend/tests/req002.browser.mjs#L253-L296) | 第2页两次冲突后列表更新。第一轮显式断言409，第二轮检查页面最新值。 |
| T18-1 | 05表E7 | [setup](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L68)、[listFailureAndFilterBoundaries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L224)、[permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493) | 空库、无退件详情、无匹配与目标不存在分散在不同方法中。 |
| T18-2 | 05表E8 | [listFailureAndFilterBoundaries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L224)、[terminalSaveRaceAndReadFailure](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L325) | 清单及历史读取故障分别注入，恢复后核对实际记录。 |
| T19-1 | 05表E9 | [datesStatisticsAndPaging](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L408) | SQL布置同秒和次日零点，核对排序、分页及待关联子集。 |
| T19-2 | 05表E10 | [listFailureAndFilterBoundaries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L224)、[permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493)、[datesStatisticsAndPaging](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L408)、[页面195-199](../../../frontend/tests/req002.browser.mjs#L195-L199) | 三组接口边界检查及页面日期缺项提示。 |
| T19-3 | 05表E11 | [unicodeAndLiteralKeywordSearch](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L275) | 工作人员及管理员分别查询，核对目标编号、命中条数和脱敏。 |
| T19-4 | 05表E12 | [unicodeAndLiteralKeywordSearch](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L275) | 50个码点命中，51个中英文字符各返回400，百分号与下划线组合无匹配。 |
| T19-5 | 05表E13 | [页面195-215](../../../frontend/tests/req002.browser.mjs#L195-L215) | 三档视口，断言列表和页面宽度、详情文本及关闭后的筛选值。 |
| T20-1 | 05表E14 | [permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493)、[linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249) | 匿名和学生访问的是清单。管理员写入覆盖登记及人工开始退件。 |
| T20-2 | 05表E15 | [permissionsAndQueries](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L493)、[manualLinkAndCorrections](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L678)、[页面303-322](../../../frontend/tests/req002.browser.mjs#L303-L322) | 清单及详情脱敏、隐藏更正原值、管理员路由拦截。 |
