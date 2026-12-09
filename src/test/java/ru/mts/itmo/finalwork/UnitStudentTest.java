package ru.mts.itmo.finalwork;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@Tag("assignment")
class UnitStudentTest {
    @Test @Tag("unit") @DisplayName("UT01: Цена одной единицы — 1000 рублей")
    void UT01_oneItemPrice() {
        assertEquals(1000, OrderService.totalRub(1));
    }

    @Test @Tag("unit") @Tag("smoke") @DisplayName("UT02: Граница скидки при количестве 2 и 3")
    void UT02_discountBoundary() {
        assertEquals(2000, OrderService.totalRub(2));
        assertEquals(2700, OrderService.totalRub(3));
    }

    @Test @Tag("unit") @DisplayName("UT03: Некорректное количество не вызывает репозиторий")
    void UT03_invalidQuantityDoesNotWrite() {
        OrderRepository repository = mock(OrderRepository.class);
        OrderService service = new OrderService(repository);

        assertThrows(IllegalArgumentException.class, () -> service.create("alice", "Книга", 0));
        verifyNoInteractions(repository);
    }
}
