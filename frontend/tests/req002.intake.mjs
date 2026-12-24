import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

// Called by req002.browser.mjs with its disposable database and two staff sessions.
export async function verifyIntake({ page, peer, fixture, suffix, api, mobile, btn, label, link, dialog }) {
  const post = async (path, fields, expected = 201) => {
    const res = await peer.post(path, { data: { submissionId: randomUUID(), ...fields } })
    assert.equal(res.status(), expected, path)
    return (await res.json()).data
  }
  const detail = async no => (await (await peer.get('inbounds/' + no)).json()).data
  const finish = async (no, version = 0) => {
    const ret = await post('inbounds/' + no + '/returns', {
      version, returnReason: '包装破损', returnDestination: '退回原快递公司',
    })
    await post('returns/' + ret.returnNo + '/completion', { version: ret.version, handedOver: true }, 200)
  }
  const fill = async track => {
    await label('快递公司').selectOption({ label: '顺丰速运' })
    await label('运单号').fill(track)
    await label('收件人姓名').fill('入库复核')
    await label('收件手机号').fill(mobile)
    await label('存放位置').selectOption({ label: 'A-1' })
  }
  const move = (no, version, value) => post('inbounds/' + no + '/corrections', {
    version, field: 'locationCode', value, reason: '移架核对',
  })
  const labelBox = page.locator('.pickup-label')
  await link('收件入库')
  // Capture the verified print DOM without opening the OS print dialog.
  await page.evaluate(() => {
    window.printedLabels = []
    window.print = () => {
      const box = document.querySelector('.pickup-label.print-verified')
      window.printedLabels.push(box?.getClientRects().length ? box.querySelector('b').innerText : null)
    }
  })
  for (const terminal of [false, true]) {
    const tracking = (terminal ? 'RET-' : 'MOVE-') + suffix
    await fill(tracking)
    let no
    const ids = []
    await page.route(api + 'inbounds', async route => {
      if (route.request().method() !== 'POST') return route.continue()
      ids.push(route.request().postDataJSON().submissionId)
      const result = await route.fetch()
      if (ids.length === 1) {
        assert.equal(result.status(), 201)
        no = (await result.json()).data.inboundNo
        return route.abort('failed')
      }
      assert.equal(result.status(), 200)
      return route.fulfill({ response: result })
    })
    await btn('保存入库').click()
    await btn('重试原提交').waitFor()
    if (terminal) await finish(no)
    else await move(no, 0, 'L-6')
    await btn('重试原提交').click()
    await page.getByText('入库成功 · 已关联').waitFor()
    await page.unroute(api + 'inbounds')
    assert.equal(ids.length, 2)
    assert.equal(ids[0], ids[1])
    assert.equal((await (await peer.get('inbounds?keyword=' + tracking)).json()).data.total, 1)
    if (terminal) {
      await page.getByText(/当前状态.*已退件/).waitFor()
      assert.equal(await labelBox.count(), 0)
      assert.equal(await btn('打印标签').count(), 0)
    } else {
      await labelBox.getByText(/L-6/).waitFor()
      await move(no, 1, 'K-5')
      await btn('打印标签').click()
      await labelBox.getByText(/K-5/).waitFor()
      assert.deepEqual(await page.evaluate(() => window.printedLabels), [])
      await page.emulateMedia({ media: 'print' })
      assert.equal(await labelBox.isVisible(), false)
      await page.locator('.parcel-success button.quiet').evaluate(button => button.click())
      await page.waitForFunction(() => window.printedLabels.length === 1)
      assert.deepEqual(await page.evaluate(() => window.printedLabels), ['存放位置　K-5'])
      await labelBox.waitFor({ state: 'hidden' })
      await page.emulateMedia({ media: 'screen' })
      await page.route(api + 'inbounds/' + no, route => route.abort('failed'), { times: 1 })
      await btn('打印标签').click()
      await page.getByText(/暂时无法核对标签/).waitFor()
      assert.equal(await labelBox.count(), 0)
      await btn('重新核对').click()
      await labelBox.getByText(/K-5/).waitFor()
      await finish(no, 2)
      await btn('打印标签').click()
      await page.getByText(/当前状态.*已退件/).waitFor()
      assert.equal(await labelBox.count(), 0)
      assert.equal(await page.evaluate(() => window.printedLabels.length), 1)
    }
    await btn('继续入库').click()
  }
  console.log('回执重试、打印前移架、直接打印、读取失败和退件停印通过')
  const companies = (await (await peer.get('inbounds/options')).json()).data.companies
  const companyId = companies.find(c => c.companyName === '顺丰速运').companyId
  const parcel = { companyId, trackingNo: 'HISTORY-' + suffix, receiverPhone: mobile,
    receiverName: '同号样例', locationCode: 'B-2' }
  const first = await post('inbounds', parcel)
  await finish(first.inboundNo)
  const latest = await post('inbounds', parcel)
  await finish(latest.inboundNo)
  await fill(parcel.trackingNo)
  await btn('保存入库').click()
  await dialog.getByText(latest.inboundNo, { exact: true }).waitFor()
  await label('其他已办结入库编号').fill('RK0000')
  await btn('核对编号').click()
  await dialog.getByText(/请输入RK开头/).waitFor()
  assert.ok(await btn('同一包裹再次到站').isDisabled())
  await label('其他已办结入库编号').fill(first.inboundNo.toLowerCase())
  await btn('核对编号').click()
  await dialog.getByText(first.inboundNo, { exact: true }).waitFor()
  assert.ok(!(await dialog.innerText()).includes(mobile))
  await btn('同一包裹再次到站').click()
  await btn('保存入库').click()
  const next = await labelBox.locator('div').last().innerText()
  assert.equal((await detail(next)).previousInboundNo, first.inboundNo)
  console.log('较早独立记录的编号校验、脱敏核对与关联通过')

  const original = '13222334' + suffix
  const student = { role: 'student', accountNo: '00831' + suffix, accountName: '复测甲', boundPhone: original }
  async function createStudent(info) {
    const response = await fixture.post('accounts', { data: { ...info, initialPassword: 'TempCase9' } })
    assert.equal(response.status(), 201)
    return (await response.json()).data.accountId
  }
  const id = await createStudent(student)
  const trackingNo = 'OWNER-' + suffix
  const created = await post('inbounds', { ...parcel, trackingNo, receiverPhone: original })
  const { role, ...identity } = student
  const rebound = await fixture.put('accounts/' + id + '/bound-phone', {
    data: { identity: { ...identity, confirmed: true }, newPhone: '13122334' + suffix },
  })
  assert.equal(rebound.status(), 200)
  await link('记录更正')
  await label('运单号、收件人或手机号').fill(trackingNo)
  await btn('查询').click()
  const requests = []
  const trace = req => {
    if (/\/(candidate|corrections)$/.test(req.url())) requests.push(req.url())
  }
  page.on('request', trace)
  for (const reused of [false, true]) {
    if (reused) await createStudent({ ...student, accountNo: '00832' + suffix, accountName: '复测乙' })
    await btn('更正', page.getByRole('row').filter({ hasText: trackingNo })).click()
    await label('更正字段').selectOption('receiverPhone')
    await label('更正后的内容').fill(original)
    await dialog.getByText(/号码未变化/).waitFor()
    assert.equal(await btn('预览归属').count(), 0)
    assert.equal(await btn('前往补关联').count(), 0)
    await label('更正原因').fill('核对原号码')
    await label('更正原因').press('Enter')
    await page.keyboard.press('Escape')
    await dialog.waitFor({ state: 'hidden' })
    const after = await detail(created.inboundNo)
    assert.equal(after.studentNo, student.accountNo)
    assert.equal(after.record.version, 0)
    assert.equal(after.corrections.length, 0)
  }
  page.off('request', trace)
  assert.deepEqual(requests, [])
  console.log('原号码空闲及重新分配时均保留历史归属，未发出预览和更正请求')
}
