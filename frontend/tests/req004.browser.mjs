import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { chromium } from 'playwright-core'

assert.equal(process.env.REQ004_BROWSER_TEST, 'true')
const base = process.env.REQ004_FRONTEND || 'http://localhost:5173'
const browser = await chromium.launch({ channel: 'msedge', headless: true })

try {
  const errors = []

  async function login(page, accountNo, password) {
    await page.goto(base + '/login')
    await page.getByLabel('账号或绑定手机号', { exact: true }).fill(accountNo)
    await page.getByLabel('密码', { exact: true }).fill(password)
    await page.getByRole('button', { name: '登录', exact: true }).click()
    await page.waitForURL(url => !url.pathname.endsWith('/login'))
  }

  async function submitShipment(page, itemDesc) {
    const continueBtn = page.getByRole('button', { name: '继续新建寄件', exact: true })
    if (await continueBtn.isVisible().catch(() => false)) {
      await continueBtn.click()
    } else {
      await page.locator('aside').getByText('寄件申请', { exact: true }).click()
    }
    await page.getByLabel('寄件人姓名', { exact: true }).fill('沈同学')
    await page.getByLabel('寄件人手机号', { exact: true }).fill('13912345678')
    await page.getByLabel('收件人姓名', { exact: true }).fill('李收件')
    await page.getByLabel('收件人手机号', { exact: true }).fill('13787654321')
    await page.getByLabel('收件详细地址', { exact: true }).fill('浙江省杭州市钱塘区白杨街道2号大街1158号')
    await page.getByLabel('物品说明', { exact: true }).fill(itemDesc)
    await page.getByRole('button', { name: '提交寄件申请', exact: true }).click()
    await page.getByRole('heading', { name: '寄件申请已提交', exact: true }).waitFor()
    const appNo = (await page.locator('dl dd').first().innerText()).trim()
    assert.match(appNo, /^JJ[0-9]{14}$/)
    return appNo
  }

  const studentCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const student = await studentCtx.newPage()
  student.setDefaultTimeout(10000)
  student.on('pageerror', e => errors.push(e.name))

  const staffCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const staff = await staffCtx.newPage()
  staff.setDefaultTimeout(10000)
  staff.on('pageerror', e => errors.push(e.name))

  const adminCtx = await browser.newContext({ viewport: { width: 1440, height: 960 } })
  const admin = await adminCtx.newPage()
  admin.setDefaultTimeout(10000)
  admin.on('pageerror', e => errors.push(e.name))

  // 1. Student submits 3 shipments: one full dispatch lifecycle, one student cancel, one staff cancel
  await login(student, '00104001', 'TestPass0')
  const appDispatch = await submitShipment(student, '毕业论文纸质稿')
  const appStuCancel = await submitShipment(student, '旧教材两本')
  const appStaffCancel = await submitShipment(student, '实验器材盒')

  // Student cancels appStuCancel before acceptance (UI-004-02, UI-004-03, UI-004-07)
  await student.locator('aside').getByText('我的寄件', { exact: true }).click()
  await student.getByRole('row').filter({ hasText: appStuCancel }).getByRole('button', { name: '查看详情' }).click()
  await student.getByRole('button', { name: '取消寄件', exact: true }).click()
  await student.getByRole('dialog').getByRole('button', { name: '确认取消', exact: true }).click()
  await student.getByText('学生自主取消').waitFor()

  // 2. Staff handles appDispatch: accept -> field edit -> dispatch -> append note (UI-004-04~06, 09~11)
  await login(staff, 'staff001', 'TestPass0')
  await staff.locator('aside').getByText('寄件办理', { exact: true }).click()
  await staff.getByLabel('关键词', { exact: true }).fill(appDispatch)
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  const dispRow = staff.getByRole('row').filter({ hasText: appDispatch })
  await dispRow.waitFor()
  const listRowText = await dispRow.innerText()
  assert.ok(listRowText.includes('沈*') && listRowText.includes('139****5678'), '工作人员列表应脱敏')
  assert.ok(!listRowText.includes('1158号'), '工作人员列表不应暴露详细地址')

  await dispRow.getByRole('button', { name: '办理与详情' }).click()
  const drawer = staff.getByRole('dialog')
  await drawer.getByText('13912345678').waitFor()

  // Accept (UI-004-05)
  await drawer.getByRole('button', { name: '核对与受理', exact: true }).click()
  await drawer.getByRole('checkbox').check()
  await drawer.getByRole('button', { name: '确认受理', exact: true }).click()
  await drawer.getByText('受理完成，当前状态为「已受理」。').waitFor()

  // Field edit correction (UI-004-10)
  await drawer.getByRole('button', { name: '记录更正', exact: true }).click()
  await drawer.getByLabel('收件详细地址', { exact: true }).fill('浙江省杭州市西湖区文三路88号')
  await drawer.getByLabel('更正原因（必填）', { exact: true }).fill('寄件人现场核对更正门牌号')
  await drawer.getByRole('button', { name: '保存字段更正', exact: true }).click()
  await drawer.getByText('寄件信息更正已保存并记录留痕。').waitFor()
  await drawer.getByText('浙江省杭州市钱塘区白杨街道2号大街1158号 → 浙江省杭州市西湖区文三路88号').waitFor()

  // Dispatch (UI-004-06)
  const trackingNo = 'SF' + randomUUID().replace(/-/g, '').slice(0, 10).toUpperCase()
  await drawer.getByRole('button', { name: '寄出登记', exact: true }).click()
  await drawer.getByLabel('快递公司', { exact: true }).selectOption({ index: 1 })
  await drawer.getByLabel('运单号', { exact: true }).fill('  ' + trackingNo.toLowerCase() + '  ')
  await drawer.getByRole('checkbox').check()
  await drawer.getByRole('button', { name: '确认寄出登记', exact: true }).click()
  await drawer.getByText('寄出登记完成，当前状态为「已寄出」。').waitFor()
  await drawer.getByText(trackingNo, { exact: true }).waitFor()
  // Cancel restriction notice (UI-004-09)
  await drawer.getByText(/已寄出申请不支持普通取消/).waitFor()

  // Append note on completed record (UI-004-11)
  await drawer.getByRole('button', { name: '追加说明', exact: true }).click()
  await drawer.getByLabel('更正原因（必填）', { exact: true }).fill('网点交接补充')
  await drawer.getByLabel('更正说明（必填）', { exact: true }).fill('已贴易碎品标签')
  await drawer.getByRole('button', { name: '保存追加说明', exact: true }).click()
  await drawer.getByText('追加更正说明已保存。').waitFor()
  await staff.keyboard.press('Escape')
  await drawer.waitFor({ state: 'hidden' })

  // Staff accepts & cancels appStaffCancel (UI-004-08)
  await staff.getByLabel('关键词', { exact: true }).fill(appStaffCancel)
  await staff.getByRole('button', { name: '查询', exact: true }).click()
  await staff.getByRole('row').filter({ hasText: appStaffCancel }).getByRole('button', { name: '办理与详情' }).click()
  await drawer.getByRole('button', { name: '核对与受理', exact: true }).click()
  await drawer.getByRole('checkbox').check()
  await drawer.getByRole('button', { name: '确认受理', exact: true }).click()
  await drawer.getByText('受理完成，当前状态为「已受理」。').waitFor()
  await drawer.getByRole('button', { name: '取消寄件', exact: true }).click()
  await drawer.getByLabel('取消原因（必填）', { exact: true }).fill('物品含禁寄电池')
  await drawer.getByRole('button', { name: '确认取消寄件', exact: true }).click()
  await drawer.getByText('工作人员取消已生效，当前状态为「已取消」。').waitFor()
  await staff.keyboard.press('Escape')

  // 3. Admin read-only check (UI-004-12)
  await login(admin, 'admin001', 'TestPass0')
  await admin.locator('aside').getByText('寄件查询（只读）', { exact: true }).click()
  await admin.getByLabel('关键词', { exact: true }).fill(appDispatch)
  await admin.getByRole('button', { name: '查询', exact: true }).click()
  await admin.getByRole('row').filter({ hasText: appDispatch }).getByRole('button', { name: '查看详情' }).click()
  const adminDrawer = admin.getByRole('dialog')
  await adminDrawer.getByText(trackingNo, { exact: true }).waitFor()
  const adminText = await adminDrawer.innerText()
  assert.ok(adminText.includes('沈*') && adminText.includes('139****5678'), '管理员详情应脱敏')
  assert.ok(!adminText.includes('文三路88号') && !adminText.includes('1158号'), '管理员详情不应暴露地址或敏感原值')
  assert.equal(await adminDrawer.getByRole('button', { name: /受理|寄出|取消|更正|追加/ }).count(), 0, '管理员不应有任何办理按钮')

  assert.deepEqual(errors, [])
  console.log('REQ-004 browser E2E flow passed:', { appDispatch, appStuCancel, appStaffCancel, trackingNo })
} finally {
  await browser.close()
}
