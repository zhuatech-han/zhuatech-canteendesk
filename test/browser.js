import {chromium} from 'playwright'
import assert from 'node:assert/strict'
import {base,env,empPass,client} from './client.js'
import {mkdirSync} from 'node:fs'
import {unzipSync,strFromU8} from 'fflate'
const b=await chromium.launch({channel:process.env.CHANNEL||'msedge'})
const p=await b.newPage({locale:'zh-CN',timezoneId:'Asia/Shanghai',reducedMotion:'reduce'})
try{
 const flags=[]
 p.on('pageerror',e=>flags.push(e.message))
 p.on('request',r=>{if(r.resourceType()==='font'&&new URL(r.url()).origin!==base)flags.push(r.url())})
 p.setDefaultTimeout(5500)
 const el=x=>p.locator(x),click=(name,root=p)=>root.getByRole('button',{name,exact:true}).first().click()
 const nav=async title=>{if(p.viewportSize().width<=720)await click('菜单');await click(title,el('nav'));await el('main h1').getByText(title,{exact:true}).or(p.getByRole('heading',{name:title,exact:true})).first().waitFor();await el('.results,.order').waitFor()}
 const sizes=[[1440,900],[1366,768],[768,900],[721,900],[720,900],[421,850],[420,850],[390,844],[360,800],[320,740]]
 const resize=(width,height)=>p.setViewportSize({width,height})
 let shots=0
 const shot=async name=>{
 await p.evaluate(()=>document.fonts.ready)
 const w=await p.evaluate(()=>[document.documentElement.scrollWidth,innerWidth,...Array.from(document.querySelectorAll('dialog[open],.workspace,.editor-body')).flatMap(e=>[e.scrollWidth,e.clientWidth])])
 for(let i=0;i<w.length;i+=2)assert(w[i]<=w[i+1]+1,name+' overflow '+w)
 await p.screenshot({path:'review/screens/'+name+'.png'});shots++}
 const log=async(admin)=>{
 await p.goto(base+(admin?'/admin.html':'/'));await el('[autocomplete=username]').waitFor()
 await shot(admin?'login':'employee-login')
 await el('[autocomplete=username]').fill(admin?'admin':'E101');await el('[autocomplete=current-password]').fill(admin?env.ADMIN_PASSWORD:empPass)
 await click('登录');await el('.results,.order').waitFor()}
 const close=()=>click('关闭详情')
 const edit=el('dialog.editor[open]')
 mkdirSync('review/screens',{recursive:true})
 await resize(1440,900);await log(true)
 await el('.pager').waitFor()
 await click('下一页');await el('.pager').getByText('上一页').waitFor();await el('.pager').filter({hasText:'2 /'}).waitFor()
 await click('上一页');await el('.pager').filter({hasText:'1 /'}).waitFor()
 for(const [w,h] of sizes){
 await resize(w,h);await shot('orders-'+w)
 assert.equal(await el('.mobile-record-list').isVisible(),w<=720)
 if([1440,390].includes(w)){
 await click('详情');await el('dialog.record-drawer').waitFor();await shot('detail-'+w)
 await click('修改登记',el('dialog.record-drawer'));await edit.waitFor()
 await edit.getByLabel('备注').fill('少盐，分装');await shot('edit-'+w)
 await click('返回');await close()}}
 console.log('报餐列表、翻页、详情、编辑、关闭及十档布局通过')
 if(process.env.LIST_ONLY){await b.close();process.exit(0)}
 await resize(1440,900)
 await el('.filters input').first().fill('E101');await el('.filters input').first().press('Enter');await el('.pager').filter({hasText:'共 3 条'}).waitFor();await shot('query')
 await p.route('**/api/page?*',r=>r.fulfill({status:503,json:{message:'读取失败'}}),{times:1})
 await click('重置');await el('[role=alert]').waitFor();await shot('retry');await click('重试');await el('.pager').waitFor()
 const exportSheet=async k=>{
 const wait=p.waitForEvent('download');await click('导出 Excel');const dl=await wait
 const chunks=[];for await(const part of await dl.createReadStream())chunks.push(part)
 const xml=strFromU8(unzipSync(Buffer.concat(chunks))['xl/worksheets/sheet1.xml'])
 assert(xml.includes('<row>')&&!xml.includes('<f>'));console.log(k,'xlsx',xml.split('<row>').length-2)}
 await exportSheet('orders')
 await click('取餐核销');await edit.waitFor();await shot('pickup');await click('返回')
 for(const [k,t] of Object.entries({prep:'备餐汇总',rank:'员工频次',ledger:'储值对账',notices:'站内提醒',accounts:'人员档案',meals:'用餐场次',dishes:'菜品管理',policy:'报餐规则',audit:'操作日志',proxy:'代订登记'})){
 await nav(t)
 if(k==='prep'){await el('.filters input[type=date]').fill('');await click('查询');await el('tbody').waitFor()}
 await shot(k)
 if(['prep','rank','ledger'].includes(k))await exportSheet(k)
 if(k==='accounts'){
 await click('编辑');await edit.waitFor();await edit.getByLabel('部门').fill('员工餐厅')
 await p.route('**/api/command',r=>r.fulfill({status:409,json:{message:'记录已更新'}}),{times:1})
 await click('确认提交');await edit.locator('[role=alert]').waitFor();assert.equal(await edit.getByLabel('部门').inputValue(),'员工餐厅');await shot('conflict')
 await click('确认提交');await el('tbody').getByText('员工餐厅').first().waitFor();await click('新增账号');await shot('new-account');await click('返回')}
 if(k==='meals'||k==='policy'||k==='dishes'){await click('编辑');await edit.waitFor();await shot(k+'-editor');await click('返回')}
 if(k==='meals'){await click('详情');await click('停订');await shot('pause');await click('返回');await close()}
 }
 await click('退出');await el('.login-content').waitFor()
 await resize(390,844);await log(false)
 const api=client();await api.login('E101',empPass,'employee')
 const {today}=await api.call('session')
 const day=new Date(Date.parse(today)+4*86400000).toISOString().slice(0,10)
 await el('.dates button').nth(4).click();await el('.slots button').filter({hasText:'晚餐'}).click()
 await click('增加笋干烧肉饭');await click('增加冬瓜排骨汤')
 for(const [w,h] of sizes){await resize(w,h);await shot('menu-'+w)}
 await resize(390,844);await click('提交报餐');await edit.getByLabel('车位预留').fill('南门 12');await shot('reserve')
 await click('确认提交');await el('dialog.record-drawer').waitFor();await shot('pending')
 await click('结算',el('dialog.record-drawer'));await edit.waitFor();await shot('payment');await click('确认提交')
 await el('[role=status]').filter({hasText:'结算成功'}).waitFor();await shot('mine')
 await click('详情');await el('canvas').waitFor();await shot('ticket')
 const current=(await api.list('orders',{day})).rows[0];assert(current.code&&current.parking==='南门 12'&&current.state==='待取餐')
 await click('取消预订',el('dialog.record-drawer'));await shot('refund');await click('确认提交')
 await el('[role=status]').filter({hasText:'取消预订成功'}).waitFor()
 assert.equal((await api.list('orders',{day})).rows[0].returned,current.due)
 await nav('站内提醒');await shot('messages');await nav('储值对账');await shot('wallet')
 await click('退出');await el('.login-content').waitFor();await p.reload();await el('.login-content').waitFor()
 assert.deepEqual(flags,[]);console.log('浏览器',b.version(),'截图',shots,'手机报餐、结算、二维码、取消退回、会话退出通过，无页面异常')
} catch(e){console.error((await p.locator('body').innerText()).slice(-400));throw e}finally{await b.close()}
