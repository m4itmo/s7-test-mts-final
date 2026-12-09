package ru.mts.itmo.finalwork;

import org.junit.jupiter.api.*;
import java.sql.SQLException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@Tag("assignment")
class DbStudentTest {
    @Test @Tag("db") @DisplayName("DB01: Создайте заказ и проверьте его через прямой SELECT: owner/title/quantity/total_rub/status.")
    void DB01_savedOrderHasExpectedColumns() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Order order = new OrderService(t.app.database()).create("alice", "  Книга  ", 3);
            try (var connection = t.app.database().connection();
                 var statement = connection.prepareStatement(
                         "SELECT owner, title, quantity, total_rub, status FROM orders WHERE id = ?")) {
                statement.setString(1, order.id());
                try (var rows = statement.executeQuery()) {
                    assertTrue(rows.next(), "Созданный заказ отсутствует в БД");
                    assertEquals("alice", rows.getString("owner"));
                    assertEquals("Книга", rows.getString("title"));
                    assertEquals(3, rows.getInt("quantity"));
                    assertEquals(2700, rows.getInt("total_rub"));
                    assertEquals("NEW", rows.getString("status"));
                    assertFalse(rows.next(), "Найдено несколько строк с одним ID");
                }
            }
        }
    }

    @Test @Tag("db") @DisplayName("DB02: Через прямой INSERT попытайтесь записать quantity=0: SQLState 23513. Проверьте отсутствие строки.")
    void DB02_databaseRejectsInvalidQuantity() throws Exception {
        try (TestSupport t = new TestSupport(); var connection = t.app.database().connection()) {
            String id = UUID.randomUUID().toString();
            try (var insert = connection.prepareStatement(
                    "INSERT INTO orders (id, owner, title, quantity, total_rub, status) VALUES (?, ?, ?, ?, ?, ?)")) {
                insert.setString(1, id);
                insert.setString(2, "alice");
                insert.setString(3, "Книга");
                insert.setInt(4, 0);
                insert.setInt(5, 1000);
                insert.setString(6, "NEW");
                SQLException error = assertThrows(SQLException.class, insert::executeUpdate);
                assertEquals("23513", error.getSQLState());
            }
            try (var select = connection.prepareStatement("SELECT id FROM orders WHERE id = ?")) {
                select.setString(1, id);
                try (var rows = select.executeQuery()) {
                    assertFalse(rows.next(), "Некорректный заказ был сохранён");
                }
            }
        }
    }
}
