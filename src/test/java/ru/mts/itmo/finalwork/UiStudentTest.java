package ru.mts.itmo.finalwork;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("assignment")
class UiStudentTest {
    @Test @Tag("ui") @Tag("smoke")
    @DisplayName("UI01: создание заказа на 3 единицы, просмотр и отмена в Chromium")
    void UI01_createAndCancelInBrowser() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Page page = t.page();
            page.locator("#title").fill("Книга");
            page.locator("#quantity").fill("3");
            page.locator("#create button[type=submit]").click();

            assertThat(page.locator("#message")).hasText("Заказ создан");
            Locator row = page.locator("#orders tr");
            assertThat(row).hasCount(1);
            assertThat(row.locator("td").nth(0)).hasText("Книга");
            assertThat(row.locator("td").nth(1)).hasText("3");
            assertThat(row.locator("td").nth(2)).hasText("2700");
            assertThat(row.locator("td").nth(3)).hasText("NEW");

            row.getByText("Подробнее").click();
            assertThat(page.locator("#details")).containsText("\"title\": \"Книга\"");
            assertThat(page.locator("#details")).containsText("\"status\": \"NEW\"");
            row.getByText("Отменить").click();
            assertThat(page.locator("#message")).hasText("Заказ отменён");
            assertThat(row.locator("td").nth(3)).hasText("CANCELLED");
            assertThat(row.getByText("Отменить")).isDisabled();
        }
    }

    @Test @Tag("ui")
    @DisplayName("UI02: серверная ошибка при пустом названии, строка не добавлена")
    void UI02_showServerValidationError() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Page page = t.page();
            page.locator("#title").fill("");
            Response response = page.waitForResponse(
                    r -> r.url().endsWith("/api/orders") && r.request().method().equals("POST"),
                    () -> page.locator("#create button[type=submit]").click());
            assertEquals(400, response.status());
            JsonNode error = new ObjectMapper().readTree(response.text());
            assertEquals("VALIDATION", error.path("code").asText());
            String expected = "Название: от 1 до 80 символов после удаления пробелов по краям";
            assertEquals(expected, error.path("message").asText());
            assertThat(page.locator("#message")).hasText(expected);
            assertThat(page.locator("#orders tr")).hasCount(0);
        }
    }
}
