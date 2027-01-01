export const titles = {
  menu: "选择餐次",
  orders: "报餐记录",
  prep: "备餐汇总",
  rank: "员工频次",
  notices: "站内提醒",
  accounts: "人员档案",
  ledger: "储值对账",
  meals: "用餐场次",
  dishes: "菜品管理",
  policy: "报餐规则",
  audit: "操作日志",
};
export const labels = {
  id: "编号",
  label: "姓名",
  login: "员工账号",
  dept: "部门",
  kind: "角色",
  tier: "等级",
  balance: "余额",
  created: "登记时间",
  state: "状态",
  day: "用餐日期",
  title: "餐次",
  counter: "取餐窗口",
  pickup: "开始取餐",
  finish: "结束取餐",
  total: "原价",
  rate: "计价比例 %",
  due: "应付",
  refund: "取消退回 %",
  returned: "已退",
  parking: "车位预留",
  memo: "备注",
  paid: "支付时间",
  collected: "核销时间",
  updated: "变更时间",
  expires: "支付截止",
  cancelat: "取消截止",
  actor: "经办账号",
  dishes: "菜品 / 份数 / 单价",
  code: "取餐码",
  delta: "变动",
  booking: "报餐单号",
  content: "通知内容",
  event: "动作",
  target: "对象",
  weekdays: "开放星期",
  capacity: "限量",
  cutoff: "截单时间",
  paused: "停订日期",
  mealname: "餐次",
  price: "平日价",
  weekend: "周末价",
  enabled: "上架状态",
  dish: "菜品",
  orders: "有效单数",
  qty: "备餐份数",
  taken: "已取",
  days: "提前天数",
  daily: "每日次数",
  weekly: "每周次数",
  minutes: "支付时限（分）",
  opening: "每天开放",
  closing: "每天结束",
  discount: "优享计价 %",
  approval: "后台确认",
  password: "新密码",
  old: "原密码",
  amount: "金额（元）",
  meal: "所属餐次",
  revision: "版本",
};
export const columns = {
  orders: "label day title state dishes due actor",
  accounts: "label dept kind tier balance state",
  ledger: "label state delta balance booking created actor",
  notices: "content created",
  audit: "event actor target state created",
  meals: "title weekdays capacity cutoff cancelat pickup finish counter paused",
  dishes: "title mealname price weekend capacity state",
  prep: "dish day title counter pickup orders qty taken",
  rank: "label dept orders taken due",
  policy: "days daily weekly minutes opening closing discount refund approval",
};
export const filters = {
  orders: ["待支付", "待确认", "待取餐", "已取餐", "已取消", "已超时"],
  ledger: ["储值", "餐费", "退回"],
  accounts: ["启用", "停用"],
  audit: ["成功", "失败", "拒绝"],
  dishes: ["上架", "下架"],
};
export const money = [
  "balance",
  "price",
  "weekend",
  "due",
  "delta",
  "total",
  "returned",
];
export const yuan = (v) => "¥" + (Number(v || 0) / 100).toFixed(2);
export const number = (k) =>
  money.includes(k) || ["qty", "orders", "taken", "capacity"].includes(k);
export const name = (k, kind) =>
  k === "title" && kind === "dishes"
    ? "菜品名称"
    : k === "state" && kind === "ledger"
      ? "业务"
      : k === "taken"
        ? kind === "rank"
          ? "取餐次数"
          : "已取份数"
        : labels[k];
export function show(row, k) {
  let v = row[k];
  if (v == null || v === "") return "—";
  if (money.includes(k)) return yuan(v);
  if (k === "kind") return v === "employee" ? "员工" : "食堂人员";
  if (k === "weekdays")
    return [...v].map((x) => "一二三四五六日"[x - 1]).join("、");
  if (k === "approval") return +v ? "开启" : "关闭";
  if (k === "enabled") return +v ? "上架" : "下架";
  return String(v)
    .replace(/^(\d{4}-\d\d-\d\d)T/, "$1 ")
    .replace(/\.0$/, "");
}
export const fields = {
  新增账号: "login label dept kind tier password",
  修改档案: "label dept tier",
  重置密码: "password",
  改密: "old password",
  储值: "amount memo",
  保存规则: columns.policy,
  保存餐次: "title weekdays capacity cutoff cancelat pickup finish counter",
  保存菜品: "meal title price weekend capacity enabled",
  停订: "day",
  恢复: "day",
  修改登记: "parking memo",
  核销: "code",
};
export const choices = {
  kind: { employee: "员工", staff: "食堂人员" },
  tier: { 普通: "普通", 优享: "优享" },
  approval: { 0: "关闭", 1: "开启" },
  enabled: { 1: "上架", 0: "下架" },
};
export const types = (k) =>
  ["password", "old"].includes(k)
    ? "password"
    : k === "day"
      ? "date"
      : [
            "cutoff",
            "cancelat",
            "pickup",
            "finish",
            "opening",
            "closing",
          ].includes(k)
        ? "time"
        : [
              "days",
              "capacity",
              "minutes",
              "discount",
              "refund",
              "weekly",
              "daily",
            ].includes(k)
          ? "number"
          : "text";
