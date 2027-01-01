import {client,checks,secret,empPass} from './client.js'
import assert from 'node:assert/strict'
import {setTimeout as wait} from 'node:timers/promises'
const a=client(),b=client(),c=client(),s=client()
await a.list('orders',{},401)
await a.call('command',{op:'停用'},403,false)
await a.login()
const {today}=await a.call('session')
const plus=i=>new Date(Date.parse(today)+86400000*i).toISOString().slice(0,10)
const tomorrow=plus(1)
const names=['周宁','林秋','陆青','刘晓','方敏','罗琳','王莹','钱琳','施宜','沈晴','易远','朱平','韩雨','钟伟','许安','秦燕','杨木']
const ids=[]
const pwd=secret()
for(const [i,label] of names.entries())ids.push((await a.cmd('新增账号',{login:'E'+(101+i),label,dept:['行政部','研发部','生产一部','财务部'][i%4],kind:i===16?'staff':'employee',tier:i%3===0?'优享':'普通',password:i===0?empPass:pwd})).id)
await b.login('E101',empPass,'employee')
await c.login('E102',pwd,'employee')
await s.login('E117',pwd)
await b.list('accounts',{},403);await s.list('ledger',{},403);await b.list('orders',{export:true},403)
await s.cmd('储值',{id:ids[0],token:secret(),amount:'12',memo:'非主管'},403)
let deposit={id:ids[0],amount:'200',memo:'食堂窗口充值',token:secret()}
const race=async(n,f)=>Promise.all(Array.from({length:n},(_,i)=>f(i)))
const single=x=>assert.equal(x.filter(y=>y.http===200).length,1)
assert.equal(new Set((await race(4,()=>a.cmd('储值',deposit))).map(y=>y.id)).size,1)
await a.cmd('储值',{...deposit,amount:'201'},409)
assert.equal(+(await b.list('ledger')).summary.net,20000)
const policy=async patch=>a.cmd('保存规则',{...(await a.list('policy')).rows[0],...patch})
await policy({minutes:1,approval:1,refund:80,daily:1,weekly:1})
const hm=(t)=>new Date(t+8*3600000).toISOString().slice(11,16)
const now=Date.now(),until=Math.floor(now/60000)*60000+120000
const same=hm(until)>'00:01'&&hm(until)<'23:59'
const meal={title:'下午茶',capacity:1,weekdays:'1234567',cutoff:same?hm(until):'15:00',pickup:same?hm(until):'15:00',cancelat:same?hm(until):'14:30',finish:'23:59',counter:'点心窗口'}
const mid=(await a.cmd('保存餐次',meal)).id
const dish=(await a.cmd('保存菜品',{meal:mid,title:'桂花米糕',capacity:2,price:'10.01',weekend:'10.01',enabled:1})).id
const book=(day,extra={})=>({day,meal:mid,['q'+dish]:1,due:851,token:secret(),...extra})
const order=async(w,id)=>(await w.list('orders')).rows.find(x=>x.id===id)
const timeout=(await c.cmd('预订',book(plus(8),{due:1001}))).id
await c.cmd('结算',{id:timeout,due:1001},409)
await b.cmd('预订',book(tomorrow,{due:1}),409)
await b.cmd('预订',book(tomorrow,{login:'E102'}),403)
await b.cmd('预订',book(tomorrow,{['q'+dish]:3}),409)
await b.cmd('预订',book(tomorrow,{['q'+dish]:-1}),400)
const day=same?today:tomorrow
await wait(1800)
const first=book(day,{parking:'东区 08',memo:'打包'})
const id=(await b.cmd('预订',first)).id
assert.equal((await b.cmd('预订',first)).id,id)
await c.cmd('取消预订',{id},403);await a.cmd('结算',{id,due:851},403)
await c.cmd('订阅',{day,id:mid})
single(await race(3,()=>b.cmd('结算',{id,due:851},[200,409])))
assert.equal((await order(b,id)).state,'待确认')
assert.equal((await a.list('prep')).summary.total,0)
await s.cmd('确认报餐',{id})
const code=(await order(b,id)).code
assert(code&&!('code' in await order(s,id)))
await s.cmd('核销',{code},409);await b.cmd('核销',{code},403)
await b.cmd('预订',{meal:2,day,q4:1,token:secret(),due:1530},409)
await wait(2000)
const matchDay=plus(9)
single(await race(8,i=>s.cmd('预订',book(matchDay,{login:'E'+(103+i)}),[200,409])))
await c.cmd('订阅',{day:matchDay,id:mid})
const winning=(await a.list('orders',{day:matchDay})).rows[0]
await a.cmd('取消预订',{id:winning.id})
assert((await c.list('notices')).rows.some(x=>x.content.includes('已有空位')))
console.log('并发储值 4 → 1，结算 3 → 1，抢位 8 → 1，订阅释放、代订、金额及越权通过')
await wait(1900)
const m={...meal,id:mid,revision:1,capacity:50}
await a.cmd('保存餐次',m)
await a.cmd('保存餐次',m,409)
await a.cmd('停订',{id:mid,day:plus(10)})
await s.cmd('预订',book(plus(10),{login:'E104'}),409)
await a.cmd('恢复',{id:mid,day:plus(10)})
const p=await s.cmd('预订',book(plus(10),{login:'E104'}))
await s.cmd('预订',book(plus(10),{login:'E104'}),409)
await s.cmd('预订',book(plus(10),{login:'E105'}))
await s.cmd('预订',book(plus(10),{login:'E106'}),409)
const next=new Date(plus(10)).getUTCDay()===0?9:11
await s.cmd('预订',book(plus(next),{login:'E104'}),409)
await s.cmd('取消预订',{id:p.id})
await policy({daily:4,weekly:20,minutes:15,approval:0})
await wait(1800)
const other=same?tomorrow:plus(2)
const second=(await b.cmd('预订',book(other))).id
await b.cmd('结算',{id:second,due:851})
single(await race(3,()=>b.cmd('取消预订',{id:second},[200,409])))
assert.equal((await order(b,second)).returned,681)
assert.equal(+(await b.list('ledger')).summary.net,18979)
await policy({refund:100})
const dinnerPrice=[0,6].includes(new Date(tomorrow).getUTCDay())?2000:1800
const dinner=(await b.cmd('预订',{day:tomorrow,meal:2,q4:2,q6:1,token:secret(),due:(dinnerPrice*2+500)*.85})).id
await b.cmd('结算',{id:dinner,due:(dinnerPrice*2+500)*.85})
assert.equal((await a.list('prep',{day:tomorrow,q:'笋干'})).rows[0].qty,2)
await wait(1500)
for(let i=2;i<15;i++){
 const d=plus(i%3+1)
 await s.cmd('预订',{login:'E'+(101+i),day:d,meal:2,q4:i%2+1,q6:1,token:secret(),parking:i%3===0?'南区 '+i:'',memo:i%4===0?'少盐':''})
 await wait(120)}
for(const period of ['月','季','年'])assert.equal((await a.list('rank',{period,day:tomorrow})).rows[0].login,'E101')
assert.equal((await a.list('rank',{period:'年',day:tomorrow,max:0})).summary.total,15)
await a.cmd('停用',{id:ids[15]})
await a.cmd('停用',{id:ids[16]});await s.call('session',null,401);await a.cmd('启用',{id:ids[16]})
console.log('退款三并一，851 分按 80% 退 681 分，账面 18979 分，年季月与低频、停用会话通过。等待自然超时和取餐时段',hm(until))
await wait(Math.max(until-Date.now()+1200,now+79000-Date.now()))
assert.equal((await order(c,timeout)).state,'已超时')
await c.cmd('结算',{id:timeout,due:1001},409)
if(same){
 await b.cmd('预订',book(today),409)
 await b.cmd('取消预订',{id},409)
 single(await race(4,()=>a.cmd('核销',{code},[200,409])))
 assert.equal((await order(b,id)).state,'已取餐')
 console.log('截单、逾期取消、4 路取餐码核销仅成功 1 次')
}else console.log('跨午夜跳过现场领取')
assert((await b.list('notices')).rows.some(r=>r.content.includes('明日')))
const ledger=(await a.list('ledger')).summary
assert.equal(+ledger.deposits-ledger.spent+Number(ledger.refunds),+ledger.net)
assert.equal(+ledger.net,(await b.call('menu?day='+today)).balance)
console.log('自然超时、明日提醒、对账通过',ledger,'HTTP',checks)
