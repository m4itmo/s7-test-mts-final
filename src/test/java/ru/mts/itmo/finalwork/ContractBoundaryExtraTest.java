package ru.mts.itmo.finalwork;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContractBoundaryExtraTest {
  private static long count(TestSupport t) throws Exception {
    try (var c = t.app.database().connection();
        var s = c.prepareStatement("SELECT COUNT(*) FROM orders");
        var r = s.executeQuery()) {
      assertTrue(r.next());
      return r.getLong(1);
    }
  }

  @Test
  void validationBoundariesDoNotPersistInvalidOrders() throws Exception {
    try (TestSupport t = new TestSupport()) {
      String[] invalid = {
        "",
        "{",
        "{}",
        "null",
        "{\"title\":null,\"quantity\":1}",
        "{\"title\":\"   \",\"quantity\":1}",
        "{\"title\":\"" + "x".repeat(81) + "\",\"quantity\":1}",
        "{\"title\":\"x\",\"quantity\":0}",
        "{\"title\":\"x\",\"quantity\":6}",
        "{\"title\":\"x\",\"quantity\":1.5}",
        "{\"title\":\"x\",\"quantity\":\"1\"}",
        "{\"title\":\"x\",\"quantity\":null}",
        "{\"title\":\"x\"}"
      };
      for (String body : invalid) {
        var response = t.request("POST", "/api/orders", "alice", body);
        assertEquals(400, response.statusCode(), body);
        assertEquals("VALIDATION", App.JSON.readTree(response.body()).path("code").asText(), body);
        assertEquals(0, count(t), body);
      }
      for (int q = 1; q <= 5; q++) {
        String title = q == 1 ? "x" : "x".repeat(80);
        var response =
            t.request(
                "POST",
                "/api/orders",
                "alice",
                App.JSON.writeValueAsString(
                    java.util.Map.of("title", " " + title + " ", "quantity", q)));
        assertEquals(201, response.statusCode());
        var order = App.JSON.readTree(response.body());
        assertEquals(title, order.path("title").asText());
        assertEquals(
            new int[] {1000, 2000, 2700, 3600, 4500}[q - 1], order.path("totalRub").asInt());
      }
      assertEquals(5, count(t));
    }
  }

  @Test
  void cancellationIsPersistedAndForeignCancellationCannotChangeIt() throws Exception {
    try (TestSupport t = new TestSupport()) {
      var created =
          t.request("POST", "/api/orders", "alice", "{\"title\":\"Book\",\"quantity\":3}");
      assertEquals(201, created.statusCode());
      String id = App.JSON.readTree(created.body()).path("id").asText();
      var foreign = t.request("POST", "/api/orders/" + id + "/cancel", "bob", null);
      assertEquals(403, foreign.statusCode());
      var error = App.JSON.readTree(foreign.body());
      assertEquals("FORBIDDEN", error.path("code").asText());
      for (String field : new String[] {"id", "owner", "title", "quantity", "totalRub", "status"})
        assertFalse(error.has(field));
      assertDatabaseStatus(t, id, "NEW");
      var cancelled = t.request("POST", "/api/orders/" + id + "/cancel", "alice", null);
      assertEquals(200, cancelled.statusCode());
      assertEquals("CANCELLED", App.JSON.readTree(cancelled.body()).path("status").asText());
      assertDatabaseStatus(t, id, "CANCELLED");
      var repeat = t.request("POST", "/api/orders/" + id + "/cancel", "alice", null);
      assertEquals(409, repeat.statusCode());
      assertEquals("ALREADY_CANCELLED", App.JSON.readTree(repeat.body()).path("code").asText());
      assertDatabaseStatus(t, id, "CANCELLED");
    }
  }

  private static void assertDatabaseStatus(TestSupport t, String id, String expected)
      throws Exception {
    try (var c = t.app.database().connection();
        var s = c.prepareStatement("SELECT status FROM orders WHERE id = ?")) {
      s.setString(1, id);
      try (var r = s.executeQuery()) {
        assertTrue(r.next());
        assertEquals(expected, r.getString(1));
        assertFalse(r.next());
      }
    }
  }

  @Test
  void h2EnforcesQuantityStatusAndUniqueId() throws Exception {
    try (TestSupport t = new TestSupport();
        var c = t.app.database().connection();
        var insert =
            c.prepareStatement(
                "INSERT INTO orders (id, owner, title, quantity, total_rub, status) VALUES (?, ?,"
                    + " ?, ?, ?, ?)")) {
      String id = UUID.randomUUID().toString();
      insert.setString(1, id);
      insert.setString(2, "alice");
      insert.setString(3, "Book");
      insert.setInt(5, 1000);
      for (int q : new int[] {0, 6}) {
        insert.setInt(4, q);
        insert.setString(6, "NEW");
        assertEquals(
            "23513", assertThrows(SQLException.class, insert::executeUpdate).getSQLState());
        assertEquals(0, count(t));
      }
      insert.setInt(4, 1);
      insert.setString(6, "OTHER");
      assertEquals("23513", assertThrows(SQLException.class, insert::executeUpdate).getSQLState());
      assertEquals(0, count(t));
      insert.setString(6, "NEW");
      assertEquals(1, insert.executeUpdate());
      assertEquals("23505", assertThrows(SQLException.class, insert::executeUpdate).getSQLState());
      assertEquals(1, count(t));
    }
  }

  @Test
  void authIsolationAndMissingOrders() throws Exception {
    try (TestSupport t = new TestSupport()) {
      for (String user : new String[] {null, "unknown"}) {
        var r = t.request("GET", "/api/orders", user, null);
        assertEquals(401, r.statusCode());
        assertEquals("UNAUTHORIZED", App.JSON.readTree(r.body()).path("code").asText());
      }
      var a = t.request("POST", "/api/orders", "alice", "{\"title\":\"A\",\"quantity\":1}");
      var b = t.request("POST", "/api/orders", "bob", "{\"title\":\"B\",\"quantity\":1}");
      assertEquals(201, a.statusCode());
      assertEquals(201, b.statusCode());
      var list = t.request("GET", "/api/orders", "alice", null);
      assertEquals(200, list.statusCode());
      var orders = App.JSON.readTree(list.body());
      assertTrue(orders.isArray());
      assertEquals(1, orders.size());
      assertEquals(App.JSON.readTree(a.body()), orders.get(0));
      String missing = UUID.randomUUID().toString();
      for (String[] request :
          new String[][] {
            {"GET", "/api/orders/" + missing}, {"POST", "/api/orders/" + missing + "/cancel"}
          }) {
        var r = t.request(request[0], request[1], "alice", null);
        assertEquals(404, r.statusCode());
        assertEquals("NOT_FOUND", App.JSON.readTree(r.body()).path("code").asText());
      }
    }
  }
}
