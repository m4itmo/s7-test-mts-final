package ru.mts.itmo.finalwork;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("assignment")
class ApiStudentTest {
    @Test @Tag("api") @DisplayName("API01: создание и чтение заказа alice по HTTP")
    void API01_createOrderOverHttp() throws Exception {
        try (TestSupport t = new TestSupport()) {
            HttpResponse<String> response = t.request("POST", "/api/orders", "alice",
                    "{\"title\":\"  Книга  \",\"quantity\":3}");
            assertEquals(201, response.statusCode());
            JsonNode order = App.JSON.readTree(response.body());
            assertTrue(order.path("id").isTextual());
            String id = order.path("id").asText();
            assertEquals(id, UUID.fromString(id).toString());
            assertEquals("alice", order.path("owner").asText());
            assertEquals("Книга", order.path("title").asText());
            assertEquals(3, order.path("quantity").asInt());
            assertEquals(2700, order.path("totalRub").asInt());
            assertEquals("NEW", order.path("status").asText());

            HttpResponse<String> read = t.request("GET", "/api/orders/" + id, "alice", null);
            assertEquals(200, read.statusCode());
            assertEquals(order, App.JSON.readTree(read.body()));
        }
    }

    @Test @Tag("api") @DisplayName("API02: количество 6 отклоняется без создания записи")
    void API02_invalidQuantityIsRejected() throws Exception {
        try (TestSupport t = new TestSupport()) {
            HttpResponse<String> before = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, before.statusCode());
            JsonNode initialOrders = App.JSON.readTree(before.body());
            assertTrue(initialOrders.isArray());

            HttpResponse<String> response = t.request("POST", "/api/orders", "alice",
                    "{\"title\":\"Книга\",\"quantity\":6}");
            assertEquals(400, response.statusCode());
            assertEquals("VALIDATION", App.JSON.readTree(response.body()).path("code").asText());

            HttpResponse<String> after = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, after.statusCode());
            assertEquals(initialOrders, App.JSON.readTree(after.body()));
            try (var connection = t.app.database().connection();
                 var statement = connection.prepareStatement("SELECT COUNT(*) FROM orders");
                 var rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt(1));
            }
        }
    }

    @Test @Tag("api") @Tag("smoke") @DisplayName("API03: bob не может прочитать чужой заказ")
    void API03_anotherUserCannotRead() throws Exception {
        try (TestSupport t = new TestSupport()) {
            String title = "Уникальное название заказа Alice";
            HttpResponse<String> created = t.request("POST", "/api/orders", "alice",
                    App.JSON.writeValueAsString(java.util.Map.of("title", title, "quantity", 1)));
            assertEquals(201, created.statusCode());
            String id = App.JSON.readTree(created.body()).path("id").asText();
            assertDoesNotThrow(() -> UUID.fromString(id));

            HttpResponse<String> response = t.request("GET", "/api/orders/" + id, "bob", null);
            assertEquals(403, response.statusCode());
            JsonNode error = App.JSON.readTree(response.body());
            assertEquals("FORBIDDEN", error.path("code").asText());
            assertFalse(response.body().contains(title));
            for (String field : new String[]{"id", "owner", "title", "quantity", "totalRub", "status"}) {
                assertFalse(error.has(field), "Чужое поле заказа: " + field);
            }
        }
    }
}
