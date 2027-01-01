package cn.zhuatech.canteendesk;

import static cn.zhuatech.canteendesk.Rules.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  private final JdbcTemplate db;
  private final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  static final Set<String> OPS =
      Set.of(
          "新增账号", "修改档案", "停用", "启用", "重置密码", "改密", "储值", "保存规则", "保存餐次", "停订", "恢复", "保存菜品", "预订",
          "订阅", "退订", "修改登记", "结算", "取消预订", "确认报餐", "核销");
  static final String LIVE = "state in ('待支付','待确认','待取餐','已取餐')";

  static int n(Map<String, ?> r, String key) {
    return Integer.parseInt(r.get(key).toString());
  }

  static long amount(Map<String, ?> r, String key) {
    return Long.parseLong(r.get(key).toString());
  }

  static String s(Map<String, ?> r, String key) {
    return r.get(key).toString();
  }

  static void checkState(boolean ok, String msg) {
    if (!ok) throw new Problem(409, msg);
  }

  static int number(Map<String, String> d, String k, int min, int max) {
    String v = field(d, k, 9);
    if (!v.matches("[0-9]+") || Integer.parseInt(v) < min || Integer.parseInt(v) > max)
      throw new Problem(k + " 范围 " + min + "–" + max);
    return Integer.parseInt(v);
  }

  static LocalDate date(String v) {
    try {
      return LocalDate.parse(v);
    } catch (Exception e) {
      throw new Problem("日期无效");
    }
  }

  static String clock(Map<String, String> d, String key) {
    String v = field(d, key, 5);
    if (!v.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) throw new Problem("时间无效");
    return v;
  }

  static String optional(Map<String, String> d, String k, int max) {
    return d.get(k) == null || d.get(k).isBlank() ? "" : field(d, k, max);
  }

  static LocalDateTime at(LocalDate day, Map<String, Object> m, String key) {
    return day.atTime(LocalTime.parse(s(m, key)));
  }

  static long percent(long total, int rate) {
    return (total * rate + 50) / 100;
  }

  Map<String, Object> one(String sql, Object... a) {
    var rows = db.queryForList(sql, a);
    if (rows.size() != 1) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  int count(String sql, Object... a) {
    return db.queryForObject(sql, Integer.class, a);
  }

  int last() {
    return count("select last_insert_id()");
  }

  User active(User u, boolean writing) {
    if (u == null
        || count(
                "select count(*) from account where id=? and enabled=1 and revision=?",
                u.id(),
                u.revision())
            != 1) throw new Problem(401, "请重新登录");
    return u;
  }

  void audit(String actor, String op, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created)values(?,?,?,?,?)",
        actor,
        op,
        target,
        result,
        now());
  }

  void tell(int recipient, String content) {
    db.update(
        "insert into notice(recipient,content,created) values(?,?,?)", recipient, content, now());
  }

  // A short per-canteen critical section covers shared capacity, employee quotas and the ledger.
  Map<String, Object> lock() {
    return one("select * from policy where id=1 for update");
  }

  static String window(
      LocalDate day, Map<String, Object> m, Map<String, Object> policy, LocalDateTime t) {
    if (day.isBefore(t.toLocalDate()) || !t.isBefore(at(day, m, "cutoff"))) return "已截单";
    if (day.isAfter(t.toLocalDate().plusDays(n(policy, "days")))) return "未开放";
    if (!s(m, "weekdays").contains("" + day.getDayOfWeek().getValue())) return "休息";
    String h = t.toLocalTime().toString().substring(0, 5);
    if (h.compareTo(s(policy, "opening")) < 0 || h.compareTo(s(policy, "closing")) > 0)
      return "非开放时段";
    return "可预订";
  }

  Map<String, Object> menu(LocalDate day, int meal, Map<String, Object> p, LocalDateTime t) {
    var m = one("select * from meal where id=?", meal);
    String status = window(day, m, p, t);
    if (count("select count(*) from pause_day where day=? and meal=?", day, meal) > 0)
      status = "停订";
    int left =
        Math.max(
            0,
            n(m, "capacity")
                - count(
                    "select count(*) from booking where day=? and meal=? and " + LIVE, day, meal));
    var dishes =
        db.queryForList(
            "select d.id,d.title,if(weekday(?)>=5,d.weekend,d.price) price,greatest(0,d.capacity-coalesce((select sum(i.qty) from item i join booking b on b.id=i.booking where i.dish=d.id and b.day=? and b."
                + LIVE
                + "),0)) remain from dish d where meal=? and enabled=1 order by id",
            day,
            day,
            meal);
    if (status.equals("可预订") && (left == 0 || dishes.stream().noneMatch(x -> n(x, "remain") > 0)))
      status = "已订满";
    m.put("remain", left);
    m.put("state", status);
    m.put("dishes", dishes);
    return m;
  }

  void vacancies(Map<String, Object> p, LocalDateTime t) {
    db.update("delete from watch where day<?", t.toLocalDate());
    for (var w : db.queryForList("select distinct day,meal from watch")) {
      var day = date(s(w, "day"));
      int meal = n(w, "meal");
      var m = menu(day, meal, p, t);
      if (s(m, "state").equals("可预订")) {
        db.update(
            "insert into notice(recipient,content,created) select employee,?,? from watch where day=? and meal=?",
            day + " " + s(m, "title") + " 已有空位，可重新预订",
            t,
            day,
            meal);
        db.update("delete from watch where day=? and meal=?", day, meal);
      }
    }
  }

  void expire(LocalDateTime t) {
    for (var b :
        db.queryForList("select id,employee from booking where state='待支付' and expires<=?", t)) {
      db.update("update booking set state='已超时',updated=? where id=?", t, b.get("id"));
      tell(n(b, "employee"), "报餐单 #" + b.get("id") + " 超时未付，已释放名额");
      audit("系统", "超时取消", "#" + b.get("id"), "成功");
    }
  }

  @Scheduled(fixedDelay = 15000)
  @Transactional
  public void tick() {
    var p = lock();
    var t = now();
    expire(t);
    vacancies(p, t);
    db.update(
        "insert into notice(recipient,content,created,reminder) select employee,concat('明日 ',title,' · ',pickup,'–',finish,' ',counter,' 取餐，订单 #',id),?,id from booking b where day=? and state='待取餐' and not exists(select 1 from notice where reminder=b.id)",
        t,
        t.toLocalDate().plusDays(1));
  }

  int post(int emp, int actor, String op, long delta, Integer order, String memo) {
    var a = one("select balance from account where id=? and kind='employee'", emp);
    long balance = amount(a, "balance") + delta;
    checkState(balance >= 0, "储值余额不足");
    if (delta > 0 && order == null) checkState(balance <= 999999999, "储值超限");
    db.update("update account set balance=? where id=?", balance, emp);
    db.update(
        "insert into ledger(employee,actor,operation,delta,balance,booking,created,memo)values(?,?,?,?,?,?,?,?)",
        emp,
        actor,
        op,
        delta,
        balance,
        order,
        now(),
        memo);
    return last();
  }

  static void revision(Map<String, Object> r, Map<String, String> d) {
    checkState(n(r, "revision") == id(d, "revision"), "记录已更新，请刷新核对");
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    String op = field(d, "op", 20);
    if (!OPS.contains(op)) throw new Problem("未知操作");
    var p = lock();
    active(u, true);
    var t = now();
    expire(t);
    int ref = d.containsKey("id") ? id(d, "id") : 0;
    String token = null, hash = null;
    if (Set.of("储值", "预订").contains(op)) {
      token = field(d, "token", 48);
      if (!token.matches("[a-zA-Z0-9-]{16,48}")) throw new Problem("请求标识无效");
      var canonical = new StringBuilder();
      new TreeMap<>(d)
          .forEach(
              (k, v) ->
                  canonical
                      .append(k.length())
                      .append(':')
                      .append(k)
                      .append(':')
                      .append(v == null ? -1 : v.length())
                      .append(':')
                      .append(v));
      hash = java.util.HexFormat.of().formatHex(sha(canonical.toString()));
      var old = db.queryForList("select * from request_log where token=?", token);
      if (!old.isEmpty()) {
        var row = old.getFirst();
        checkState(n(row, "actor") == u.id() && s(row, "fingerprint").equals(hash), "重复标识与原请求不符");
        return Map.of("id", row.get("ref"));
      }
    }
    switch (op) {
      case "新增账号", "修改档案" -> {
        u.require(u.admin());
        String label = field(d, "label", 48),
            dept = field(d, "dept", 48),
            tier = field(d, "tier", 16);
        if (!Set.of("普通", "优享").contains(tier)) throw new Problem("等级无效");
        if (op.equals("新增账号")) {
          String login = field(d, "login", 32), kind = field(d, "kind", 12);
          if (!login.matches("[A-Za-z0-9_-]{2,32}") || !Set.of("employee", "staff").contains(kind))
            throw new Problem("账号或角色无效");
          db.update(
              "insert into account(login,label,kind,dept,tier,passhash,created) values(?,?,?,?,?,?,?)",
              login,
              label,
              kind,
              dept,
              tier,
              encoder.encode(password(d.get("password"))),
              t);
          ref = last();
        } else {
          revision(one("select revision from account where id=? and kind<>'admin'", ref), d);
          db.update(
              "update account set label=?,dept=?,tier=?,revision=revision+1 where id=?",
              label,
              dept,
              tier,
              ref);
        }
      }
      case "停用", "启用", "重置密码", "改密" -> {
        if (op.equals("改密")) {
          ref = u.id();
          u.require(
              encoder.matches(
                  field(d, "old", 72),
                  s(one("select passhash from account where id=?", ref), "passhash")));
        } else
          u.require(
              u.admin()
                  && count("select count(*) from account where id=? and kind<>'admin'", ref) == 1);
        if (op.endsWith("密") || op.equals("重置密码"))
          db.update(
              "update account set passhash=?,revision=revision+1 where id=?",
              encoder.encode(password(d.get("password"))),
              ref);
        else
          db.update(
              "update account set enabled=?,revision=revision+1 where id=?",
              op.equals("启用") ? 1 : 0,
              ref);
      }
      case "储值" -> {
        u.require(u.admin());
        one("select id from account where id=? and enabled=1 and kind='employee'", ref);
        ref = post(ref, u.id(), op, money(d.get("amount")), null, field(d, "memo", 80));
      }
      case "保存规则" -> {
        u.require(u.admin());
        revision(p, d);
        String start = clock(d, "opening"), end = clock(d, "closing");
        checkState(start.compareTo(end) <= 0, "开放时间顺序错误");
        db.update(
            "update policy set days=?,daily=?,weekly=?,minutes=?,opening=?,closing=?,discount=?,approval=?,refund=?,revision=revision+1 where id=1",
            number(d, "days", 0, 90),
            number(d, "daily", 1, 50),
            number(d, "weekly", 1, 350),
            number(d, "minutes", 1, 120),
            start,
            end,
            number(d, "discount", 1, 100),
            number(d, "approval", 0, 1),
            number(d, "refund", 0, 100));
        ref = 1;
      }
      case "保存餐次" -> {
        u.require(u.admin());
        String title = field(d, "title", 32),
            week = field(d, "weekdays", 7),
            counter = field(d, "counter", 40),
            cut = clock(d, "cutoff"),
            cancel = clock(d, "cancelat"),
            pickup = clock(d, "pickup"),
            end = clock(d, "finish");
        int cap = number(d, "capacity", 1, 50000);
        if (!week.matches("[1-7]+")
            || cut.compareTo(pickup) > 0
            || cancel.compareTo(pickup) > 0
            || pickup.compareTo(end) >= 0) throw new Problem("请核对星期、截单、取消和取餐时间");
        if (ref == 0) {
          db.update(
              "insert into meal(title,weekdays,capacity,cutoff,cancelat,pickup,finish,counter) values(?,?,?,?,?,?,?,?)",
              title,
              week,
              cap,
              cut,
              cancel,
              pickup,
              end,
              counter);
          ref = last();
        } else {
          revision(one("select revision from meal where id=?", ref), d);
          db.update(
              "update meal set title=?,weekdays=?,capacity=?,cutoff=?,cancelat=?,pickup=?,finish=?,counter=?,revision=revision+1 where id=?",
              title,
              week,
              cap,
              cut,
              cancel,
              pickup,
              end,
              counter,
              ref);
        }
      }
      case "停订", "恢复" -> {
        u.require(u.admin());
        var day = date(d.get("day"));
        one("select id from meal where id=?", ref);
        if (op.equals("停订")) {
          db.update("insert into pause_day values(?,?)", ref, day);
          db.update(
              "update booking set expires=? where day=? and meal=? and state='待支付'", t, day, ref);
          expire(t);
        } else db.update("delete from pause_day where meal=? and day=?", ref, day);
      }
      case "保存菜品" -> {
        u.require(u.admin());
        int meal = id(d, "meal"),
            cap = number(d, "capacity", 1, 50000),
            on = number(d, "enabled", 0, 1);
        String title = field(d, "title", 40);
        one("select id from meal where id=?", meal);
        long price = money(d.get("price")), weekend = money(d.get("weekend"));
        if (ref == 0) {
          db.update(
              "insert into dish(meal,title,capacity,price,weekend,enabled)values(?,?,?,?,?,?)",
              meal,
              title,
              cap,
              price,
              weekend,
              on);
          ref = last();
        } else {
          revision(one("select revision from dish where id=? and meal=?", ref, meal), d);
          db.update(
              "update dish set title=?,capacity=?,price=?,weekend=?,enabled=?,revision=revision+1 where id=?",
              title,
              cap,
              price,
              weekend,
              on,
              ref);
        }
      }
      case "订阅", "退订" -> {
        u.require(u.employee());
        var day = date(d.get("day"));
        if (op.equals("订阅")) {
          checkState("已订满".equals(menu(day, ref, p, t).get("state")), "仅满场可订阅");
          db.update("insert into watch values(?,?,?)", u.id(), day, ref);
        } else
          db.update("delete from watch where employee=? and day=? and meal=?", u.id(), day, ref);
      }
      case "预订" -> ref = reserve(u, d, p, t);
      default -> ref = transition(op, u, d, ref, t);
    }
    if (token != null)
      db.update("insert into request_log values(?,?,?,?)", token, u.id(), hash, ref);
    vacancies(p, t);
    audit(
        u.login(),
        op,
        "#" + ref + (Set.of("停订", "恢复", "订阅", "退订").contains(op) ? " " + d.get("day") : ""),
        "成功");
    return Map.of("id", ref);
  }

  static byte[] sha(String value) {
    try {
      return java.security.MessageDigest.getInstance("SHA-256")
          .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @SuppressWarnings("unchecked")
  int reserve(User u, Map<String, String> d, Map<String, Object> p, LocalDateTime t) {
    var day = date(d.get("day"));
    int meal = id(d, "meal");
    String login = u.employee() ? u.login() : field(d, "login", 32);
    u.require(!u.employee() || login.equals(d.getOrDefault("login", login)));
    var a = one("select * from account where login=? and kind='employee' and enabled=1", login);
    int emp = n(a, "id");
    var m = menu(day, meal, p, t);
    checkState(s(m, "state").equals("可预订"), s(m, "state"));
    LocalDate mon = day.minusDays(day.getDayOfWeek().getValue() - 1);
    String base = "select count(*) from booking where employee=? and " + LIVE + " and ";
    checkState(count(base + "day=? and meal=?", emp, day, meal) == 0, "同一餐次不可重复报餐");
    checkState(count(base + "day=?", emp, day) < n(p, "daily"), "已达每日上限");
    checkState(
        count(base + "day between ? and ?", emp, mon, mon.plusDays(6)) < n(p, "weekly"), "已达每周上限");
    long total = 0;
    var lines = new ArrayList<Map<String, Object>>();
    for (var dish : (List<Map<String, Object>>) m.get("dishes")) {
      String k = "q" + dish.get("id");
      if (!d.containsKey(k)) continue;
      int qty = number(d, k, 1, 99);
      checkState(qty <= n(dish, "remain"), s(dish, "title") + " 余量不足");
      total += amount(dish, "price") * qty;
      dish.put("qty", qty);
      lines.add(dish);
    }
    checkState(
        !lines.isEmpty()
            && lines.size() <= 30
            && d.keySet().stream().filter(k -> k.matches("q[0-9]+")).count() == lines.size(),
        "请核对菜品，最多 30 种");
    int rate = s(a, "tier").equals("优享") ? n(p, "discount") : 100;
    long due = Math.max(1, percent(total, rate));
    checkState(due <= 999999999, "金额超限");
    if (u.employee()) checkState(Long.toString(due).equals(d.get("due")), "价格已更新，请刷新后重选");
    var expiry = t.plusMinutes(n(p, "minutes"));
    if (expiry.isAfter(at(day, m, "cutoff"))) expiry = at(day, m, "cutoff");
    db.update(
        "insert into booking(employee,actor,day,meal,title,dept,counter,pickup,finish,cancelat,total,rate,due,refund,approval,parking,memo,state,created,expires,updated)values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'待支付',?,?,?)",
        emp,
        u.id(),
        day,
        meal,
        m.get("title"),
        a.get("dept"),
        m.get("counter"),
        m.get("pickup"),
        m.get("finish"),
        m.get("cancelat"),
        total,
        rate,
        due,
        p.get("refund"),
        p.get("approval"),
        optional(d, "parking", 32),
        optional(d, "memo", 80),
        t,
        expiry,
        t);
    int ref = last();
    for (var line : lines)
      db.update(
          "insert into item values(?,?,?,?,?)",
          ref,
          line.get("id"),
          line.get("title"),
          line.get("price"),
          line.get("qty"));
    tell(
        emp,
        day
            + " "
            + m.get("title")
            + " #"
            + ref
            + " 请在 "
            + expiry.toString().replace('T', ' ')
            + " 前结算");
    return ref;
  }

  int transition(String op, User u, Map<String, String> d, int ref, LocalDateTime t) {
    boolean scan = op.equals("核销");
    if (scan) u.require(!u.employee());
    var b =
        scan
            ? one("select * from booking where code=?", field(d, "code", 24))
            : one("select * from booking where id=?", ref);
    ref = n(b, "id");
    int emp = n(b, "employee");
    u.require(!u.employee() || emp == u.id());
    var day = date(s(b, "day"));
    String state = s(b, "state"), label = day + " " + s(b, "title") + " #" + ref;
    long due = amount(b, "due");
    boolean pending = state.equals("待支付"),
        waiting = state.equals("待确认"),
        ready = state.equals("待取餐");
    switch (op) {
      case "修改登记" -> {
        checkState((pending || waiting || ready) && t.isBefore(at(day, b, "pickup")), "已不可修改");
        revision(b, d);
        db.update(
            "update booking set parking=?,memo=?,revision=revision+1,updated=? where id=?",
            optional(d, "parking", 32),
            optional(d, "memo", 80),
            t,
            ref);
      }
      case "结算" -> {
        u.require(u.employee());
        checkState(pending, "订单已处理或超时");
        checkState(Long.toString(due).equals(d.get("due")), "金额与订单不符");
        post(emp, u.id(), "餐费", -due, ref, label);
        String next = n(b, "approval") == 1 ? "待确认" : "待取餐";
        db.update(
            "update booking set state=?,paid=?,code=?,updated=? where id=?",
            next,
            t,
            UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT),
            t,
            ref);
        tell(0, label + " 已支付 · " + next);
        tell(emp, label + " " + next);
      }
      case "确认报餐" -> {
        u.require(!u.employee());
        checkState(waiting && t.isBefore(at(day, b, "finish")), "无法确认");
        db.update("update booking set state='待取餐',updated=? where id=?", t, ref);
        tell(emp, label + " 已确认");
      }
      case "取消预订" -> {
        checkState(pending || waiting || ready, "无法取消");
        u.require(u.employee() || u.admin() || pending && n(b, "actor") == u.id());
        checkState(pending || u.admin() || t.isBefore(at(day, b, "cancelat")), "已过取消时间");
        long returned = pending ? 0 : u.admin() ? due : percent(due, n(b, "refund"));
        if (returned > 0) post(emp, u.id(), "退回", returned, ref, label);
        db.update(
            "update booking set state='已取消',returned=?,updated=? where id=?", returned, t, ref);
        tell(emp, label + " 已取消");
        tell(0, label + " 已取消");
      }
      case "核销" -> {
        checkState(ready, "已核销或状态无效");
        checkState(
            !t.isBefore(at(day, b, "pickup")) && t.isBefore(at(day, b, "finish")), "非本单取餐时段");
        db.update("update booking set state='已取餐',collected=?,updated=? where id=?", t, t, ref);
        tell(emp, label + " 已取餐");
      }
      default -> throw new Problem("未知操作");
    }
    return ref;
  }
}
