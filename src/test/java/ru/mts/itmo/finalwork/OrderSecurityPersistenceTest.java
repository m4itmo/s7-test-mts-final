package ru.mts.itmo.finalwork;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderSecurityPersistenceTest {
  private record OrderRow(
      String id, String owner, String title, int quantity, int totalRub, String status) {}

  @Test
  void everyOrderRouteRejectsMissingAndUnknownTokensWithoutChangingOrders() throws Exception {
    try (TestSupport t = new TestSupport()) {
      var created =
          t.request(
              "POST", "/api/orders", "alice", "{\"title\":\"Existing order\",\"quantity\":3}");
      assertEquals(201, created.statusCode());
      String id = App.JSON.readTree(created.body()).path("id").asText();
      List<OrderRow> before = allOrders(t);
      assertEquals(1, before.size());

      for (String user : new String[] {null, "unknown"}) {
        String[][] requests = {
          {"GET", "/api/orders", null},
          {"POST", "/api/orders", "{\"title\":\"Unauthorized\",\"quantity\":1}"},
          {"GET", "/api/orders/" + id, null},
          {"POST", "/api/orders/" + id + "/cancel", null}
        };
        for (String[] request : requests) {
          String context = "user=" + user + ", " + request[0] + " " + request[1];
          var response = t.request(request[0], request[1], user, request[2]);
          assertEquals(401, response.statusCode(), context);
          var error = App.JSON.readTree(response.body());
          assertEquals("UNAUTHORIZED", error.path("code").asText(), context);
          assertTrue(error.path("message").isTextual(), context);
          for (String field :
              new String[] {"id", "owner", "title", "quantity", "totalRub", "status"}) {
            assertFalse(error.has(field), context + ": leaked " + field);
          }
          assertEquals(before, allOrders(t), context + ": database changed");
        }
      }
    }
  }

  @Test
  void orderCreatedOverHttpIsStoredWithTheSameIdAndFields() throws Exception {
    try (TestSupport t = new TestSupport()) {
      var response =
          t.request("POST", "/api/orders", "alice", "{\"title\":\"  Book  \",\"quantity\":3}");
      assertEquals(201, response.statusCode());
      var order = App.JSON.readTree(response.body());
      String id = order.path("id").asText();
      assertEquals(id, UUID.fromString(id).toString());
      assertEquals("alice", order.path("owner").asText());
      assertEquals("Book", order.path("title").asText());
      assertEquals(3, order.path("quantity").asInt());
      assertEquals(2700, order.path("totalRub").asInt());
      assertEquals("NEW", order.path("status").asText());

      try (var connection = t.app.database().connection();
          var statement =
              connection.prepareStatement(
                  "SELECT id, owner, title, quantity, total_rub, status FROM orders WHERE id ="
                      + " ?")) {
        statement.setString(1, id);
        try (var rows = statement.executeQuery()) {
          assertTrue(rows.next(), "HTTP order must exist in the database");
          assertEquals(new OrderRow(id, "alice", "Book", 3, 2700, "NEW"), readRow(rows));
          assertFalse(rows.next(), "ID must identify exactly one row");
        }
      }
    }
  }

  private static List<OrderRow> allOrders(TestSupport t) throws Exception {
    List<OrderRow> result = new ArrayList<>();
    try (var connection = t.app.database().connection();
        var statement =
            connection.prepareStatement(
                "SELECT id, owner, title, quantity, total_rub, status FROM orders ORDER BY id");
        var rows = statement.executeQuery()) {
      while (rows.next()) {
        result.add(readRow(rows));
      }
    }
    return result;
  }

  private static OrderRow readRow(java.sql.ResultSet rows) throws Exception {
    return new OrderRow(
        rows.getString("id"),
        rows.getString("owner"),
        rows.getString("title"),
        rows.getInt("quantity"),
        rows.getInt("total_rub"),
        rows.getString("status"));
  }
}
