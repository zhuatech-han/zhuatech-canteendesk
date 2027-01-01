package cn.zhuatech.canteendesk;

import static cn.zhuatech.canteendesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-CanteenDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.employee() != "employee".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-CanteenDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u, "today", now().toLocalDate());
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-CanteenDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          Book.OPS.contains(op) ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "名称、账号或交易已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  @GetMapping("/menu")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object menu(HttpServletRequest r, @RequestParam String day) {
    User u = current(r);
    var p = book.one("select * from policy where id=1");
    var t = now();
    var date = Book.date(day);
    var a = book.one("select balance,tier from account where id=?", u.id());
    var meals = new ArrayList<Map<String, Object>>();
    for (int id : db.queryForList("select id from meal order by pickup", Integer.class)) {
      var m = book.menu(date, id, p, t);
      m.put(
          "watching",
          book.count(
                  "select count(*) from watch where day=? and meal=? and employee=?",
                  date,
                  id,
                  u.id())
              > 0);
      meals.add(m);
    }
    return Map.of(
        "meals",
        meals,
        "rate",
        a.get("tier").equals("优享") ? p.get("discount") : 100,
        "balance",
        a.get("balance"),
        "days",
        p.get("days"),
        "today",
        t.toLocalDate(),
        "opening",
        p.get("opening"),
        "closing",
        p.get("closing"));
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String day,
      @RequestParam(defaultValue = "月") String period,
      @RequestParam(defaultValue = "") String max,
      @RequestParam(defaultValue = "false") boolean export) {
    User u = current(r);
    u.require(!u.employee() || Set.of("orders", "ledger", "notices").contains(kind));
    if (export)
      u.require(!u.employee() && Set.of("orders", "ledger", "prep", "rank").contains(kind));
    if (page < 1 || q.length() > 60) throw new Problem("查询条件无效");
    var args = new ArrayList<Object>();
    String sql, search, sort = "id desc";
    String summary = "count(*) total";
    switch (kind) {
      case "orders" -> {
        sql =
            "select b.id,a.label,a.login,b.dept,b.day,b.title,b.counter,b.pickup,b.finish,b.state,b.total,b.rate,b.due,b.refund,b.returned,b.parking,b.memo,b.created,b.paid,b.collected,b.updated,b.expires,b.cancelat,b.revision,x.login actor,(select group_concat(concat(i.title,' × ',i.qty,' @ ',cast(i.price/100 as decimal(12,2))) order by i.dish separator '、') from item i where i.booking=b.id) dishes"
                + (u.employee() ? ",if(b.state='待取餐',b.code,null) code" : "")
                + " from booking b join account a on a.id=b.employee join account x on x.id=b.actor"
                + (u.employee() ? " where b.employee=" + u.id() : "");
        search = "concat_ws(' ',id,label,login,dept,title,actor,dishes,parking)";
      }
      case "accounts" -> {
        u.require(u.admin());
        sql =
            "select id,label,login,dept,kind,tier,balance,revision,created,if(enabled,'启用','停用') state from account where kind<>'admin'";
        search = "concat_ws(' ',label,login,dept)";
      }
      case "ledger" -> {
        u.require(u.employee() || u.admin());
        sql =
            "select l.id,a.label,a.login,l.operation state,l.delta,l.balance,l.booking,l.memo,x.login actor,l.created,date(l.created) day from ledger l join account a on a.id=l.employee join account x on x.id=l.actor"
                + (u.employee() ? " where l.employee=" + u.id() : "");
        search = "concat_ws(' ',label,login,actor,booking,memo)";
        summary +=
            ",sum(if(state='储值',delta,0)) deposits,sum(if(state='餐费',-delta,0)) spent,sum(if(state='退回',delta,0)) refunds,sum(delta) net";
      }
      case "notices" -> {
        sql =
            "select id,content,created,date(created) day from notice where recipient="
                + (u.employee() ? u.id() : 0);
        search = "content";
      }
      case "audit" -> {
        u.require(u.admin());
        sql = "select id,event,actor,target,result state,created,date(created) day from audit";
        search = "concat_ws(' ',event,actor,target)";
      }
      case "meals" -> {
        u.require(u.admin());
        sql =
            "select m.*,(select group_concat(day order by day) from pause_day where meal=m.id and day>=?) paused from meal m";
        args.add(now().toLocalDate());
        search = "concat_ws(' ',title,counter)";
        sort = "pickup";
      }
      case "dishes" -> {
        u.require(u.admin());
        sql =
            "select d.*,m.title mealname,if(d.enabled,'上架','下架') state from dish d join meal m on d.meal=m.id";
        search = "concat_ws(' ',title,mealname)";
        sort = "meal,id";
      }
      case "policy" -> {
        u.require(u.admin());
        sql = "select * from policy";
        search = "''";
      }
      case "prep" -> {
        sql =
            "select min(b.id) id,b.day,b.title,b.counter,b.pickup,i.title dish,count(*) orders,sum(i.qty) qty,sum(if(b.state='已取餐',i.qty,0)) taken from booking b join item i on i.booking=b.id where b.state in ('待取餐','已取餐') group by b.day,b.meal,b.title,b.counter,b.pickup,i.dish,i.title";
        search = "concat_ws(' ',title,dish,counter)";
        sort = "day desc,pickup,qty desc,dish";
      }
      case "rank" -> {
        var dt = day.isEmpty() ? now().toLocalDate() : Book.date(day);
        int span =
            switch (period) {
              case "年" -> 12;
              case "季" -> 3;
              case "月" -> 1;
              default -> throw new Problem("统计周期无效");
            };
        var start = dt.withDayOfMonth(1).minusMonths((dt.getMonthValue() - 1) % span);
        day = "";
        sql =
            "select a.id,a.label,a.login,a.dept,count(b.id) orders,coalesce(sum(b.due),0) due,count(b.collected) taken from account a left join booking b on a.id=b.employee and b.day>=? and b.day<? and b.state in ('待取餐','已取餐') where a.kind='employee' group by a.id,a.label,a.login,a.dept";
        args.add(start);
        args.add(start.plusMonths(span));
        search = "concat_ws(' ',login,label,dept)";
        sort = "orders desc,taken desc,id";
      }
      default -> throw new Problem("未知列表");
    }
    String from = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      from += " and locate(?," + search + ")>0";
      args.add(q);
    }
    if (!day.isEmpty()) {
      if (!Set.of("orders", "notices", "audit", "prep", "ledger").contains(kind))
        throw new Problem("无日期筛选");
      from += " and day=?";
      args.add(Book.date(day));
    }
    if (!state.isEmpty()) {
      if (!Set.of("orders", "accounts", "audit", "ledger", "dishes").contains(kind))
        throw new Problem("无状态筛选");
      from += " and state=?";
      args.add(state);
    }
    if (kind.equals("rank") && !max.isBlank()) {
      from += " and orders<=?";
      args.add(Book.number(Map.of("max", max), "max", 0, 99999));
    }
    var totals = db.queryForMap("select " + summary + from, args.toArray());
    int total = Book.n(totals, "total");
    page = Math.min(page, Math.max(1, (total + 9) / 10));
    if (export) {
      if (total > 10000) throw new Problem("请将结果筛选到一万行以内");
      return localize(db.queryForList("select *" + from + " order by " + sort, args.toArray()));
    }
    args.add((page - 1) * 10);
    return Map.of(
        "rows",
        localize(
            db.queryForList(
                "select *" + from + " order by " + sort + " limit 10 offset ?", args.toArray())),
        "summary",
        totals,
        "page",
        page);
  }

  private static List<Map<String, Object>> localize(List<Map<String, Object>> rows) {
    for (var row : rows)
      row.replaceAll(
          (key, v) ->
              v instanceof java.sql.Date d
                  ? d.toLocalDate()
                  : v instanceof java.sql.Timestamp t ? t.toLocalDateTime() : v);
    return rows;
  }
}
