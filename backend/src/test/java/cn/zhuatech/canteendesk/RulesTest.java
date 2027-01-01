package cn.zhuatech.canteendesk;

import static org.junit.jupiter.api.Assertions.*;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RulesTest {
  LocalDate day = LocalDate.of(2027, 1, 4);
  Map<String, Object> m = Map.of("weekdays", "12345", "cutoff", "10:00");
  Map<String, Object> p = Map.of("opening", "08:00", "closing", "18:00", "days", 7);

  @Test
  void cutoff() {
    assertEquals("已截单", Book.window(day, m, p, day.atTime(10, 0)));
  }

  @Test
  void open() {
    assertEquals("可预订", Book.window(day, m, p, day.atTime(8, 0)));
  }

  @Test
  void early() {
    assertEquals("非开放时段", Book.window(day, m, p, day.atTime(7, 59)));
  }

  @Test
  void weekend() {
    assertEquals("休息", Book.window(day.plusDays(5), m, p, day.atTime(9, 0)));
  }

  @Test
  void advance() {
    assertEquals("未开放", Book.window(day.plusDays(8), m, p, day.atTime(9, 0)));
  }

  @Test
  void rounding() {
    assertEquals(851, Book.percent(1001, 85));
  }

  @Test
  void invalid() {
    assertThrows(Problem.class, () -> Rules.money("3.1415"));
  }

  @Test
  void password() {
    assertThrows(Problem.class, () -> Rules.password("短"));
  }

  @Test
  void quantity() {
    assertThrows(Problem.class, () -> Book.number(Map.of("n", "100"), "n", 1, 99));
  }
}
