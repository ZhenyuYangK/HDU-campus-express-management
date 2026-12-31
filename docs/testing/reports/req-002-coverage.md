# REQ-002测试覆盖与证据复核

2026-12-30，TASK-013、014。Codex对照课程原件《测试用例&BUG清单（模板）.xls》、[功能分析表](../../requirements/function-analysis/任奕阳_REQ-002/任奕阳_REQ-002_功能分析表.xlsx)、[测试工作簿](../cases/outputs/01a2c6f6-0b79-7f33-8432-d66a42f90547/REQ-002_测试用例与BUG清单.xlsx)、[执行报告](req-002.md#2026-12-30系统测试)及上轮实际运行输出，检查当前工作区。此次只做审查，未重跑业务测试。

**结论**　现有5组用例共52行场景均有执行依据，尚有功能分析表中的分支待补测。50行可定位到仓库中的测试代码，部分具体值另据当时查库结果。T08-2和T13-2来自一次性脚本，报告保留操作和结果。上轮REQ-002的22组、REQ-003的9组后端测试和两套Edge脚本均通过。52行是按业务场景整理的结果，多行可来自同一方法，一行也可汇集多组断言。

## 模板核对

- 原模板含1张用例样表和1张BUG清单。交付表把用例样表复制为5张功能表。每张表的用例编号、模块名称、功能描述、测试目的、环境及数据等三类准备、预置条件、5列步骤与结果、5个合并区域均保留。每张表一个TC编号，A列记录T场景编号。
- BUG清单16列及严重程度、优先级、状态的下拉选项均保留。BUG-002-01～08均有历史问题记录和复测场景。P列为用例引用，工作簿没有嵌入截图。提交者均空白，解决者仅两条有记录，关闭者和关闭日期为空。8条状态为“已解决”。严重程度及原记录未载明的优先级是测试建议。
- 复现时要按业务顺序准备数据。以00UI-746为例，先做T04-1的入库步骤，再做T02-2、T07-1，随后建号并补关联。首次退件完成后才执行T03-2及T09-1～2。不能按首表从上到下重复创建同一运单。新增批次应替换动态账号、RK和TJ编号。T02-1的“数据库有1件”指第二家公司登记前的结果。
- [CR-09](../../course-requirements.md)要求全组至少两个模块，整体含录入或编辑与查询。本册覆盖REQ-002，学生端交接测试归入本模块的联调证据。

## 29条考核要素逐项核对

第一列为FUNC-002尾号和该功能分表B14中的条目序号。“已覆盖”表示列明的考核行为有对应证据。“部分”列出仍缺的检查。“缺项”表示没有对应该条的直接测试。按此口径，10条已覆盖、18条部分覆盖、1条缺项。右列的待补事项均未计入已通过场景。

| 功能及条目 | 结论 | 已有场景 | 核对结果及待补内容 |
| --- | --- | --- | --- |
| 01.1 | 已覆盖 | T01、T05-1、T06、T21-3 | 正常入库、占码冲突、到站时间、实际办理人及重放。 |
| 01.2 | 部分 | T02-1～2、T03-1、T14 | 缺从查重命中进入更正、成功改号后再查旧号和新号并登记的完整流程。 |
| 01.3 | 部分 | T03-2～3 | 已退件后重新入库有新旧记录追溯。补已取件终态、缺上次编号及未确认同一实物。 |
| 01.4 | 已覆盖 | T04-1～2、T07-3 | 零匹配入库、后建学生不可见和补关联后可见。多匹配使用模拟查询。 |
| 01.5 | 部分 | T06、T22-1 | 缺逐字段省略、传null和纯空白、公司不存在等用例，逐项检查没有入库事件。 |
| 01.6 | 部分 | T20-1 | 管理员登记已拒绝。补学生和匿名直接POST登记及失败前后数据比对。 |
| 02.1 | 部分 | T07-2～3、T08-2 | 已核对归属、方式及学生可见性。缺同笔补关联的实际办理人和时间。 |
| 02.2 | 部分 | T07-1、T08-1 | 预览不存在的学生与实际保存不同。补包裹不存在、学生不存在时直接保存和原归属核对。 |
| 02.3 | 部分 | T07-4、T08-1～2 | 已关联、退件中及并发均有检查。补其他非待取状态，排除手机号不符或过期版本也会触发409的干扰。 |
| 02.4 | 部分 | T07-2、T20-1 | 有空清单提示。补匿名、学生、管理员直接访问候选核对和补关联接口。 |
| 02.5 | 部分 | T08-1 | 原码和时间有前后比对。补同笔入库事件总数、期间入库量不变。 |
| 03.1 | 已覆盖 | T09-1～2 | 已撤回申请被拒绝，重提后按当前有效申请开始，双方状态同步。 |
| 03.2 | 已覆盖 | T10、T11-2、T12 | 已关联和待关联样本均可人工开始，待关联件可继续、完成。 |
| 03.3 | 已覆盖 | T09-2、T11-2、T12 | 退件编号、交接完成事实及对应申请处理结果一致。 |
| 03.4 | 部分 | T12、T17 | 同标识重放和模块内完成量有断言。补用新标识和最新版本再次开始或完成，核对记录数及首次完成时间。REQ-005统计验证另见原报告的分支说明。 |
| 03.5 | 已覆盖 | T09-1、T09-3、T13-1 | 撤回先成功、开始先成功及并发互斥均有证据。 |
| 03.6 | 部分 | T11-1～2、T12、T20-1 | 补伪造来源或错误入口、合法格式但不存在的RK和TJ、越权开始及完成。逐项核对包裹和申请状态不变。 |
| 04.1 | 部分 | T11-2、T14、T22-2 | 已见新旧值及条数。补同笔更正的原因、实际操作人、时间及多次更正的顺序。 |
| 04.2 | 部分 | T17 | 已退件可追加，完成时间和去向有核对。补已取件追加说明，并对两种终态核对原值、归属、状态及完成时间。 |
| 04.3 | 部分 | T17 | 保存前已办结时旧编辑被拒，缺页面改为追加说明的提示及入口核对。 |
| 04.4 | 已覆盖 | T14、T15-1～5 | 查重冲突、真实转移可见性、转待关联、原账号快照及原号不变。 |
| 04.5 | 缺项 | 无直接场景 | 补不存在的目标、缺原因或说明、越权、直接更改包裹状态。核对原字段、版本及留痕不变。 |
| 04.6 | 部分 | T17、T22-2 | 现有为退件先完成和双人更正。补更正与补关联同版本竞争、更正与开始退件竞争。12月24日另有移架与开始退件的历史实测。 |
| 05.1 | 已覆盖 | T20-1～2 | 工作人员、管理员查询，学生及匿名被拒，管理员页面只读。 |
| 05.2 | 已覆盖 | T18-1～2 | 空库、无匹配及有入库无退件均有断言。 |
| 05.3 | 已覆盖 | T19-2、T19-4 | 日期颠倒、缺结束日及超长关键词返回400。可补反向缺开始日。 |
| 05.4 | 部分 | T18-1～2 | 不存在的详情返回404。补页面提示及查询前后业务字段、归属、版本和留痕不变。 |
| 05.5 | 部分 | T19-1～5 | 已测到站时间端点及状态与运单筛选。补包裹状态、关联状态、关键词同时筛选，核对两角色结果及总数。 |
| 05.6 | 部分 | T20-1～2 | 已拒绝管理员入库和人工开始退件。补其余办理入口、单字姓名脱敏和敏感更正字段检查。 |

## 功能表与实现需要核对的地方

以下依据功能表B5、C8～C11、C13及代码检查提出，尚未作为运行失败或新增BUG登记。

- **入库**　[查重弹窗](../../../frontend/src/views/inbound/IntakeView.vue#L196-L206)列出状态和到站时间，未见归属或待关联标识。[最近入库](../../../frontend/src/views/inbound/ParcelList.vue#L19-L27)只取5件并引向全部记录。补查重信息、核对人与时间、连续入库保留公司及层位并清空其他字段。已有脚本检查了层位与运单。
- **补关联**　功能表C8要求显示账号姓名及绑定手机号并可查关联历史。[当前核对页](../../../frontend/src/views/inbound/ParcelForm.vue#L154-L155)显示号码一致、脱敏姓名和学号，[详情](../../../frontend/src/views/inbound/ParcelPanel.vue#L76-L82)显示当前关联信息。需核对历史展示及字段可见范围，避免直接扩大手机号展示。另补待关联升序分页、信息更正后返回补关联。
- **退件与更正**　03表C9和04表C8提到按退件编号查进度或定位更正。[定位输入](../../../frontend/src/views/inbound/RecordsView.vue#L37-L45)只接受RK，[关键词查询](../../../backend/src/main/java/cn/edu/hdu/express/repository/InboundRepository.java#L232-L247)只匹配姓名、运单或手机号。能够显示TJ编号与支持按TJ检索是两项不同能力。另补实物不一致先更正、继续办理保留原开始时间、退件中及已退件禁止取件、更正历史分页和排序。
- **查询**　05表C9提到退件完成时间排序。[当前实现](../../../backend/src/main/java/cn/edu/hdu/express/repository/InboundRepository.java#L220-L253)按所选时间字段筛选，排序仍用到站时间和内部ID，与[接口说明](../../api/README.md#req-002接口草案)一致。待核对是否需要增加完成时间排序。另补退件来源、开始时间和完成时间的筛选边界。
- **提示与统计**　C10各条提示应核对触发条件和关键信息。B16涉及REQ-005的统计结果应标明对应版本。原报告中统计分支的结果单列，未作为当前分支整体验收结果。

## 52行结果的证据索引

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
| T21-3 | 01表E22 | [sameSubmissionAndTerminalRace](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L822)、[idempotencyAndCodeRetry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L563) | 比较首次与重试回执及改内容后409。未独立断言两次eventTime都以+08:00结尾。 |
| T21-4 | 01表E23 | [入库29-96](../../../frontend/tests/req002.intake.mjs#L29-L96) | 真实写入后拦截回包、详情请求与打印调用。检查Edge打印内容，未输出纸质标签。 |
| T22-1 | 01表E24 | [companyDeleteAndRegister](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L435)、[页面250-252](../../../frontend/tests/req002.browser.mjs#L250-L252) | 数据库删除与HTTP登记竞争，另测删除预查409。首次扩展回归查库确认公司与对应包裹均为0。 |
| T07-1 | 02表E7 | [页面111-123](../../../frontend/tests/req002.browser.mjs#L111-L123) | 检查候选核对提示与错误手机号下无确认按钮，未向不存在账号直接提交补关联。 |
| T07-2 | 02表E8 | [页面124-139](../../../frontend/tests/req002.browser.mjs#L124-L139) | 核对建号、补关联成功、原码与筛选结果为空。 |
| T07-3 | 02表E9 | [newAccountNeedsPasswordChangeAndExplicitStaffLink](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L148) | 真实学生改密、历史不可见、补关联后查询及取件。 |
| T07-4 | 02表E10 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249) | 已关联和退件中请求均409。退件中样本的号码也不匹配，建议改用同号学生单独验证状态限制。 |
| T08-1 | 02表E11 | [manualLinkAndCorrections](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L678) | 直接用SQL模拟换绑，双工作人员竞争返回200和409，原码及时间不变。 |
| T08-2 | 02表E12 | [补充并发实测](req-002.md#用例与验证证据) | 临时Node脚本用同一工作人员的两个会话提交不同学号。保留了请求条件、响应与库中版本，脚本已清理。 |
| T09-1 | 03表E7 | [拒收17-48](../../../frontend/tests/req002.refusal.mjs#L17-L48) | 两个真实会话。断言旧请求409、页面回读撤回结果、原码与无退件编号。 |
| T09-2 | 03表E8 | [拒收49-78](../../../frontend/tests/req002.refusal.mjs#L49-L78) | 核对新申请、交接、两端时间及管理员脱敏。TJ尾号来自批次746查库。 |
| T09-3 | 03表E9 | [directPickupReplaysOriginalEvenAfterCodeReuse](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L171)、[withdrawAndHandoff](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L262) | 两件样本分别验证拒收期间取件和退件开始后撤回。 |
| T10 | 03表E10 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249)、[manualReturnSharesStaffNumberWithoutCreatingRefusal](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L215) | 两个样本分别核对无申请的人工退件及学生端编号。 |
| T11-1 | 03表E11 | [linkAndReturnPreconditions](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L249)、[manualReturnAndReentry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L583) | 缺去向、来源与原因冲突、其他无说明各返回400，补齐后201。 |
| T11-2 | 03表E12 | [页面162-194](../../../frontend/tests/req002.browser.mjs#L162-L194) | 页面核对去向留痕及交接提示，保存去向与TJ尾号来自查库。 |
| T12 | 03表E13 | [manualReturnAndReentry](../../../backend/src/test/java/cn/edu/hdu/express/Req002MySqlTest.java#L583) | 相同提交标识重放、未交接拒绝、两位办理人及模块内完成量增量。 |
| T13-1 | 03表E14 | [staffReturnAndWithdrawalAreExclusive](../../../backend/src/test/java/cn/edu/hdu/express/Req003MySqlTest.java#L309) | 断言两种合法并发组合之一。具体胜方由HANDOFFC2BD2C6B查库确定。 |
| T13-2 | 03表E15 | [补充并发实测](req-002.md#用例与验证证据) | 临时Node脚本真实并发提交取件与人工退件。QA746-PICK最终已取件、版本1。脚本已清理。 |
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
