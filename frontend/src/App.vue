<script setup>
import { ref, computed, nextTick, onMounted } from "vue";
import QRCode from "qrcode";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  titles,
  columns,
  labels,
  money,
  number,
  filters,
  name,
  show,
  yuan,
  fields,
  choices,
  types,
} from "./model";
import { download } from "./excel";
const self = location.pathname != "/admin.html",
  user = ref(),
  loading = ref(true),
  busy = ref(false),
  error = ref(""),
  issue = ref(""),
  message = ref(""),
  mobile = ref(false);
const creds = ref({ login: "", password: "" }),
  kind = ref(self ? "menu" : "orders"),
  date = ref(""),
  today = ref(""),
  menu = ref(),
  data = ref(),
  page = ref(1),
  draft = ref({}),
  query = ref({}),
  detail = ref(),
  dialog = ref(),
  form = ref({}),
  op = ref(""),
  target = ref({}),
  qr = ref(),
  qty = ref({}),
  selected = ref(0);
const admin = computed(() => user.value?.kind === "admin"),
  nav = computed(() =>
    self
      ? ["menu", "orders", "notices", "ledger"]
      : [
          "orders",
          "menu",
          "prep",
          "rank",
          "notices",
          ...(admin.value
            ? ["accounts", "ledger", "meals", "dishes", "policy", "audit"]
            : []),
        ],
  );
const title = computed(() =>
  kind.value === "menu" && !self ? "代订登记" : titles[kind.value],
);
const cols = computed(() => columns[kind.value]?.split(" ") || []);
const hasDay = computed(() =>
  ["orders", "rank", "prep", "ledger", "audit", "notices"].includes(kind.value),
);
const meal = computed(() =>
  menu.value?.meals.find((m) => m.id === selected.value),
);
const total = computed(
  () =>
    meal.value?.dishes.reduce(
      (a, x) => a + x.price * (qty.value[x.id] || 0),
      0,
    ) || 0,
);
const due = computed(() =>
  Math.max(
    total.value ? 1 : 0,
    Math.floor((total.value * (menu.value?.rate || 100) + 50) / 100),
  ),
);
const fieldList = computed(() =>
  op.value === "预订"
    ? [...(!self ? ["login"] : []), "parking", "memo"]
    : fields[op.value]?.split(" ") || [],
);
const editable = computed(
  () =>
    ({
      accounts: "修改档案",
      meals: "保存餐次",
      dishes: "保存菜品",
      policy: "保存规则",
    })[kind.value],
);
let epoch = 0;
function dayPlus(day, n) {
  const d = new Date(day + "T00:00:00Z");
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}
function signout() {
  epoch++;
  user.value = null;
  loading.value = false;
  dialog.value?.close();
  detail.value = null;
  form.value = {};
  data.value = null;
  menu.value = null;
  mobile.value = false;
  message.value = "";
  error.value = "";
  issue.value = "";
  op.value = "";
  creds.value = { login: "", password: "" };
}
async function api(path, body) {
  const version = epoch;
  const r = await fetch("/api/" + path, {
    method: body ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-CanteenDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: body ? JSON.stringify(body) : null,
  }).catch(() => {
    throw Error(body ? "未收到结果，请先核对记录" : "网络不可用");
  });
  const x = await r.json().catch(() => ({}));
  if (version !== epoch) throw Error("请求已过期");
  if (!r.ok) {
    if (r.status === 401 && user.value) signout();
    throw Error(
      x.message ||
        (r.status === 429 ? "请求频繁，请稍后重试" : "请求失败 " + r.status),
    );
  }
  return x;
}
async function session(login = false) {
  busy.value = true;
  error.value = "";
  try {
    if (login)
      await api("login", { ...creds.value, mode: self ? "employee" : "staff" });
    const x = await api("session");
    if ((x.user.kind === "employee") !== self) throw Error("请切换登录入口");
    user.value = x.user;
    today.value = x.today;
    date.value = x.today;
    creds.value.password = "";
    await go(self ? "menu" : "orders");
  } catch (e) {
    if (login || e.message !== "请重新登录") error.value = e.message;
  } finally {
    busy.value = false;
    loading.value = false;
  }
}
onMounted(() => session());
async function logout() {
  try {
    await api("logout", {});
    signout();
  } catch (e) {
    error.value = e.message;
  }
}
function go(k) {
  kind.value = k;
  detail.value = null;
  mobile.value = false;
  message.value = "";
  window.scrollTo(0, 0);
  return reset();
}
function reset() {
  draft.value =
    kind.value === "rank"
      ? { day: today.value, period: "月" }
      : kind.value === "prep"
        ? { day: today.value }
        : {};
  return search();
}
function search() {
  query.value = Object.fromEntries(
    Object.entries(draft.value).filter(([, v]) => v != null),
  );
  return load(1);
}
function url() {
  return (
    "page?" +
    new URLSearchParams({ ...query.value, kind: kind.value, page: page.value })
  );
}
async function load(pg = page.value) {
  const version = ++epoch;
  loading.value = true;
  error.value = "";
  page.value = pg;
  try {
    if (kind.value === "menu") {
      const x = await api("menu?day=" + date.value);
      menu.value = x;
      today.value = x.today;
      qty.value = {};
      selected.value =
        x.meals.find((m) => m.state === "可预订")?.id || x.meals[0]?.id;
    } else {
      if (kind.value === "dishes")
        menu.value = await api("menu?day=" + today.value);
      const x = await api(url());
      data.value = x;
      page.value = x.page;
    }
  } catch (e) {
    if (version === epoch) error.value = e.message;
  } finally {
    if (version === epoch) loading.value = false;
  }
}
async function exportFile() {
  busy.value = true;
  try {
    download(kind.value, title.value, await api(url() + "&export=true"));
  } catch (e) {
    message.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function view(row) {
  detail.value = row;
  await nextTick();
  if (row.code && qr.value)
    await QRCode.toCanvas(qr.value, row.code, { width: 196, margin: 3 });
}
function actions(r) {
  if (kind.value === "orders") {
    const live = ["待支付", "待确认", "待取餐"].includes(r.state);
    return [
      ...(self && r.state === "待支付" ? ["结算"] : []),
      ...(!self && r.state === "待确认" ? ["确认报餐"] : []),
      ...(live ? ["修改登记"] : []),
      ...(live &&
      (self ||
        admin.value ||
        (r.actor === user.value.login && r.state === "待支付"))
        ? ["取消预订"]
        : []),
    ];
  }
  if (kind.value === "accounts")
    return [
      "修改档案",
      ...(r.kind === "employee" && r.state === "启用" ? ["储值"] : []),
      r.state === "启用" ? "停用" : "启用",
      "重置密码",
    ];
  if (kind.value === "meals") return ["保存餐次", "停订", "恢复"];
  return editable.value ? [editable.value] : [];
}
function edit(action, r = {}) {
  issue.value = "";
  op.value = action;
  target.value = r;
  const defaults = {
    kind: "employee",
    tier: "普通",
    weekdays: "12345",
    capacity: 50,
    enabled: 1,
    day: date.value,
  };
  const d = { op: action };
  for (const key of fieldList.value)
    d[key] =
      r[key] != null
        ? money.includes(key)
          ? (r[key] / 100).toFixed(2)
          : r[key]
        : (defaults[key] ?? "");
  if (r.id) d.id = r.id;
  if (r.revision) d.revision = r.revision;
  if (["预订", "订阅", "退订"].includes(action)) d.day = date.value;
  if (action === "结算") d.due = r.due;
  if (["预订", "储值"].includes(action)) d.token = crypto.randomUUID();
  if (action === "预订") {
    d.meal = meal.value.id;
    if (self) d.due = due.value;
    for (const [k, v] of Object.entries(qty.value)) if (v) d["q" + k] = v;
  }
  form.value = d;
  dialog.value.showModal();
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  issue.value = "";
  try {
    const result = await api("command", form.value);
    dialog.value.close();
    detail.value = null;
    form.value = {};
    if (op.value === "改密") {
      signout();
      return;
    }
    const booked = op.value === "预订";
    if (booked) await go("orders");
    else await load();
    message.value = booked
      ? "已登记 #" + result.id + "，请由用餐员工结算"
      : op.value + "成功 · #" + result.id;
    if (booked && self) {
      const r = data.value?.rows.find((x) => x.id === result.id);
      if (r) await view(r);
    }
  } catch (e) {
    if (user.value) issue.value = e.message;
    else error.value = e.message;
  } finally {
    busy.value = false;
  }
}
function choose(m) {
  selected.value = m.id;
  qty.value = {};
}
function step(d, n) {
  qty.value[d.id] = Math.min(
    99,
    +d.remain,
    Math.max(0, (qty.value[d.id] || 0) + n),
  );
}
const description = computed(() => {
  let r = target.value;
  if (op.value === "预订")
    return (
      date.value +
      " · " +
      meal.value?.title +
      " · " +
      (self
        ? "应付 " + yuan(due.value)
        : "原价 " + yuan(total.value) + "，按员工等级结算")
    );
  if (op.value === "取消预订")
    return r.state === "待支付"
      ? "取消后释放名额"
      : "取消后退回储值 " +
          yuan(admin.value ? r.due : Math.floor((r.due * r.refund + 50) / 100));
  if (op.value === "结算")
    return "从本人储值扣除 " + yuan(r.due) + " · 截止 " + show(r, "expires");
  if (op.value === "停订") return "待支付单将关闭，已支付单保留";
  if (op.value === "停用") return "停用后该账号将无法登录";
  if (op.value === "保存餐次")
    return "星期用 1 至 7 表示周一至周日，例如 12345";
  return "";
});
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="mobile = !mobile"
    >
      <i class="next-icon next-icon-menu next-medium"></i></button
    ><a href="https://www.zhuatech.cn/" class="brand"
      >知华科技<span>食堂订餐与报餐</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="edit('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="!loading" class="login-content" @submit.prevent="session(true)">
      <h1>{{ self ? "员工报餐" : "食堂管理" }}</h1>
      <label
        >账号<input v-model.trim="creds.login" autocomplete="username" required
      /></label>
      <label
        >密码<input
          v-model="creds.password"
          type="password"
          autocomplete="current-password"
          required
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button
      ><a :href="self ? '/admin.html' : '/'">{{
        self ? "食堂管理入口" : "员工报餐入口"
      }}</a>
    </form>
  </main>
  <template v-else>
    <div v-if="mobile" class="shade" @click="mobile = false"></div>
    <nav :class="['sidebar', { open: mobile }]">
      <h2>{{ self ? "员工食堂" : "食堂管理" }}</h2>
      <button
        v-for="k in nav"
        :key="k"
        :class="{ active: kind === k }"
        :disabled="busy"
        @click="go(k)"
      >
        {{ k === "menu" && !self ? "代订登记" : titles[k] }}
      </button>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(nav[0])">工作台</button> / {{ title }}
      </div>
      <div class="heading">
        <h1>{{ title }}</h1>
        <div class="row-actions">
          <template v-if="kind === 'orders' && !self"
            ><button @click="go('menu')">代订登记</button
            ><button class="primary" @click="edit('核销')">
              取餐核销
            </button></template
          >
          <button
            v-if="kind === 'accounts'"
            class="primary"
            @click="edit('新增账号')"
          >
            新增账号
          </button>
          <button
            v-if="['meals', 'dishes'].includes(kind)"
            class="primary"
            @click="edit(editable)"
          >
            新增{{ kind === "meals" ? "餐次" : "菜品" }}
          </button>
          <button v-if="kind === 'menu'" @click="load()">刷新余量</button>
        </div>
      </div>
      <p v-if="message" role="status">{{ message }}</p>
      <div v-if="loading" class="empty">正在加载…</div>
      <div v-else-if="error" role="alert">
        {{ error }} <button @click="load()">重试</button>
      </div>
      <section v-else-if="kind === 'menu' && menu" class="order">
        <div class="bar">
          <label
            >用餐日期<input
              v-model="date"
              type="date"
              required
              :min="today"
              :max="dayPlus(today, menu.days)"
              @change="load()" /></label
          ><span class="spacer"></span
          ><span v-if="self"
            >余额 {{ yuan(menu.balance) }} · 按 {{ menu.rate }}% 结算</span
          >
        </div>
        <div class="dates">
          <button
            v-for="n in Math.min(menu.days + 1, 7)"
            :key="n"
            :class="{ chosen: date === dayPlus(today, n - 1) }"
            @click="
              date = dayPlus(today, n - 1);
              load();
            "
          >
            {{
              n === 1
                ? "今天"
                : "周" +
                  "日一二三四五六"[new Date(dayPlus(today, n - 1)).getUTCDay()]
            }}<strong>{{ dayPlus(today, n - 1).slice(5) }}</strong>
          </button>
        </div>
        <div class="slots">
          <button
            v-for="m in menu.meals"
            :key="m.id"
            :class="{ chosen: selected === m.id }"
            @click="choose(m)"
          >
            <strong>{{ m.title }}</strong
            >{{ m.pickup }}–{{ m.finish }} ·
            {{ m.state === "可预订" ? "余 " + m.remain + " 位" : m.state }}
          </button>
        </div>
        <template v-if="meal">
          <div class="bar">
            {{ meal.counter }} · {{ meal.cutoff }} 截单 ·
            {{ meal.cancelat }} 前可取消
            <span class="muted"
              >每日 {{ menu.opening }}–{{ menu.closing }} 开放</span
            >
          </div>
          <div v-for="dish in meal.dishes" :key="dish.id" class="food">
            <div>
              <strong>{{ dish.title }}</strong>
              <p class="muted">
                {{ yuan(dish.price) }} · 剩 {{ dish.remain }} 份
              </p>
            </div>
            <span class="spacer"></span>
            <button
              :aria-label="'减少' + dish.title"
              :disabled="!qty[dish.id]"
              @click="step(dish, -1)"
            >
              −</button
            >{{ qty[dish.id] || 0
            }}<button
              :aria-label="'增加' + dish.title"
              :disabled="
                meal.state !== '可预订' ||
                !+dish.remain ||
                qty[dish.id] >= Math.min(+dish.remain, 99)
              "
              @click="step(dish, 1)"
            >
              +
            </button>
          </div>
          <div class="food checkout">
            <span
              >{{ self ? "应付" : "原价" }}
              <strong>{{ yuan(self ? due : total) }}</strong></span
            ><span class="spacer"></span>
            <button
              v-if="self && (meal.state === '已订满' || meal.watching)"
              @click="edit(meal.watching ? '退订' : '订阅', meal)"
            >
              {{ meal.watching ? "取消订阅" : "订阅空位" }}
            </button>
            <button
              v-else
              class="primary"
              :disabled="!total || meal.state !== '可预订'"
              @click="edit('预订')"
            >
              {{ meal.state === "可预订" ? "提交报餐" : meal.state }}
            </button>
          </div>
        </template>
      </section>
      <section v-else-if="data" class="results">
        <form v-if="kind !== 'policy'" class="filters" @submit.prevent="search">
          <input
            v-model.trim="draft.q"
            aria-label="关键词"
            :placeholder="
              kind === 'orders' ? '姓名、账号、单号、餐次或菜品' : '关键词'
            "
          />
          <select v-if="filters[kind]" v-model="draft.state" aria-label="状态">
            <option :value="undefined">全部状态</option>
            <option v-for="st in filters[kind]" :key="st">{{ st }}</option>
          </select>
          <input
            v-if="hasDay"
            v-model="draft.day"
            aria-label="日期"
            type="date"
          />
          <template v-if="kind === 'rank'"
            ><select v-model="draft.period" aria-label="周期">
              <option v-for="v in ['年', '季', '月']" :key="v" :value="v">
                按{{ v }}
              </option></select
            ><input
              v-model="draft.max"
              type="number"
              min="0"
              placeholder="最多报餐次数"
          /></template>
          <button class="primary">查询</button
          ><button type="button" @click="reset">重置</button>
          <button
            v-if="!self && ['orders', 'ledger', 'prep', 'rank'].includes(kind)"
            type="button"
            class="setup"
            :disabled="busy"
            @click="exportFile"
          >
            导出 Excel
          </button>
        </form>
        <div v-if="kind === 'ledger'" class="metrics">
          <div
            v-for="(v, k) in {
              deposits: '储值',
              spent: '餐费',
              refunds: '退回',
              net: '净变动',
            }"
            :key="k"
          >
            {{ v }}<strong>{{ yuan(data.summary[k]) }}</strong>
          </div>
        </div>
        <div v-if="!data.rows.length" class="empty">
          暂无记录 <button class="link" @click="reset">重置条件</button>
        </div>
        <template v-else>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th v-for="k in cols" :key="k" :class="{ number: number(k) }">
                    {{ name(k, kind) }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in data.rows" :key="[r.id, r.dish].join('-')">
                  <td
                    v-for="(k, j) in cols"
                    :key="k"
                    :class="{ number: number(k) }"
                  >
                    <template v-if="!j"
                      ><button class="link name" @click="view(r)">
                        {{ show(r, k) }}</button
                      ><span
                        v-if="r.login || kind === 'orders'"
                        class="code-line"
                        >{{ r.login }}
                        {{ kind === "orders" ? " · #" + r.id : "" }}</span
                      ></template
                    >
                    <StatusText
                      v-else-if="k === 'state'"
                      :text="r.state"
                    /><template v-else>{{ show(r, k) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="view(r)">详情</button
                      ><button
                        v-for="a in actions(r).slice(
                          0,
                          kind === 'accounts' ? 2 : 1,
                        )"
                        :key="a"
                        class="link"
                        @click="edit(a, r)"
                      >
                        {{ a === editable ? "编辑" : a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="r in data.rows" :key="[r.id, r.dish].join('-')">
              <div class="mobile-record-heading">
                <button class="link name" @click="view(r)">
                  {{ show(r, cols[0]) }} {{ r.login }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>
                {{
                  cols
                    .slice(1)
                    .filter((k) => k !== "state")
                    .map(
                      (k) =>
                        (["dishes", "day", "title"].includes(k)
                          ? ""
                          : name(k, kind) + " ") + show(r, k),
                    )
                    .join(" · ")
                }}
              </p>
              <div class="row-actions">
                <button class="link" @click="view(r)">详情</button
                ><button
                  v-for="a in actions(r).slice(0, 2)"
                  :key="a"
                  class="link"
                  @click="edit(a, r)"
                >
                  {{ a === editable ? "编辑" : a }}
                </button>
              </div>
            </article>
          </div>
        </template>
        <div class="pager">
          共 {{ data.summary.total }} 条<button
            :disabled="page <= 1"
            @click="load(page - 1)"
          >
            上一页</button
          >{{ page }} / {{ Math.max(1, Math.ceil(data.summary.total / 10))
          }}<button
            :disabled="page * 10 >= data.summary.total"
            @click="load(page + 1)"
          >
            下一页
          </button>
        </div>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="detail"
      :title="title + ' · ' + show(detail, cols[0])"
      @close="detail = null"
    >
      <div class="detail-context">
        #{{ detail.id }} {{ detail.login
        }}<StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div v-if="detail.code" class="ticket">
        <canvas ref="qr"></canvas><strong>{{ detail.code }}</strong>
        <p>
          {{ detail.day }} · {{ detail.counter }} · {{ detail.pickup }}–{{
            detail.finish
          }}
        </p>
      </div>
      <div class="action-bar">
        <button v-for="a in actions(detail)" :key="a" @click="edit(a, detail)">
          {{ a }}
        </button>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter(
            (k) =>
              labels[k] &&
              !['code', 'id', 'revision', 'state', 'meal', 'enabled'].includes(
                k,
              ),
          )"
          :key="k"
          ><div>{{ name(k, kind) }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="dialog"
      class="editor"
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="submit">
        <h2>
          {{ op }} {{ target.label || target.title || "" }}
          {{ target.id ? "#" + target.id : "" }}
        </h2>
        <div class="editor-body">
          <p v-if="description" class="context">{{ description }}</p>
          <label v-for="k in fieldList" :key="k"
            ><span>{{ name(k, kind) }}</span>
            <select v-if="choices[k]" v-model="form[k]" required>
              <option v-for="(v, val) in choices[k]" :key="val" :value="val">
                {{ v }}
              </option>
            </select>
            <select
              v-else-if="k === 'meal'"
              v-model="form[k]"
              :disabled="!!target.id"
              required
            >
              <option v-for="m in menu?.meals" :key="m.id" :value="m.id">
                {{ m.title }}
              </option>
            </select>
            <input
              v-else
              v-model="form[k]"
              :type="types(k)"
              :minlength="types(k) === 'password' ? 10 : undefined"
              :required="k !== 'parking' && (k !== 'memo' || op === '储值')"
              :maxlength="k === 'memo' ? 80 : 72"
              :placeholder="types(k) === 'password' ? '至少 10 个字符' : ''"
          /></label>
          <p v-if="issue" role="alert">{{ issue }}</p>
        </div>
        <div class="bar">
          <button type="button" :disabled="busy" @click="dialog.close()">
            返回</button
          ><button class="primary" :disabled="busy">确认提交</button>
        </div>
      </form>
    </dialog>
  </template>
</template>
