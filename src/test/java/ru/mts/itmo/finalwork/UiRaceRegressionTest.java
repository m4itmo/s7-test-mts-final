package ru.mts.itmo.finalwork;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
class UiRaceRegressionTest {
    @Test void cancelledOpenDetailsAreNotStale() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Page p = t.page();
            p.locator("#title").fill("Cancellation regression");
            p.locator("#create button").click();
            assertThat(p.locator("#message")).hasText("Заказ создан");
            p.getByText("Подробнее").click();
            assertThat(p.locator("#details")).containsText("\"status\": \"NEW\"");
            var response = p.waitForResponse(r -> r.url().endsWith("/cancel") && r.request().method().equals("POST"), () -> p.getByText("Отменить").click());
            assertEquals(200, response.status());
            assertThat(p.locator("#message")).hasText("Заказ отменён");
            assertThat(p.locator("#orders tr td").nth(3)).hasText("CANCELLED");
            assertThat(p.locator("#details")).hasText("Выберите заказ для просмотра.");
        }
    }

    @Test void cancellingVisibleOrderWhileAnotherDetailLoadsDoesNotLeaveOldStatus() throws Exception {
        try (TestSupport t = new TestSupport()) {
            assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"First order\",\"quantity\":1}").statusCode());
            assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Second order\",\"quantity\":1}").statusCode());
            Page p = t.page();
            var first = p.locator("#orders tr").filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("First order"));
            var second = p.locator("#orders tr").filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("Second order"));
            first.getByText("Подробнее").click();
            assertThat(p.locator("#details")).containsText("First order");
            p.evaluate("""
                () => { const original = window.fetch; window.gate = {};
                  window.fetch = async (...args) => { const response = await original(...args);
                    if (args[0].startsWith('/api/orders/') && args[1].method === 'GET') {
                      window.fetch = original; window.gate.captured = response.status;
                      await new Promise(resolve => window.gate.release = resolve);
                    } return response; };
                }
                """);
            second.getByText("Подробнее").click();
            p.waitForFunction("window.gate.captured === 200");
            assertEquals(200, p.waitForResponse(r -> r.url().endsWith("/cancel"), () -> first.getByText("Отменить").click()).status());
            assertThat(p.locator("#message")).hasText("Заказ отменён");
            assertFalse(p.locator("#details").textContent().contains("First order"), "cancelled previously displayed detail remains visible");
            p.evaluate("window.gate.release()");
            assertThat(p.locator("#details")).containsText("Second order");
        }
    }

    @Test void delayedPreviousUserDetailsCannotReappear() throws Exception {
        try (TestSupport t = new TestSupport()) {
            assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Alice detail\",\"quantity\":1}").statusCode());
            assertEquals(201, t.request("POST", "/api/orders", "bob", "{\"title\":\"Bob detail\",\"quantity\":1}").statusCode());
            Page p = t.page();
            assertThat(p.locator("#orders")).containsText("Alice detail");
            p.evaluate("""
                () => { const original = window.fetch; window.gate = {};
                  window.fetch = async (...args) => { const response = await original(...args);
                    if (args[0].startsWith('/api/orders/') && args[1].method === 'GET') {
                      window.fetch = original; window.gate.captured = response.status;
                      await new Promise(resolve => window.gate.release = resolve);
                      const json = response.json.bind(response);
                      response.json = async () => { const data = await json(); window.gate.processed = true; return data; };
                    } return response; };
                }
                """);
            p.getByText("Подробнее").click();
            p.waitForFunction("window.gate.captured === 200");
            p.selectOption("#user", "bob");
            assertThat(p.locator("#orders")).containsText("Bob detail");
            p.getByText("Подробнее").click();
            assertThat(p.locator("#details")).containsText("Bob detail");
            p.evaluate("window.gate.release()");
            p.waitForFunction("window.gate.processed === true");
            p.evaluate("() => new Promise(resolve => setTimeout(resolve, 0))");
            assertThat(p.locator("#details")).containsText("Bob detail");
            assertFalse(p.locator("#details").textContent().contains("Alice detail"));
        }
    }

    private void holdNext(Page p, String kind, boolean error) {
        p.evaluate("""
            ({kind, error}) => { const original = window.fetch; window.gate = {};
              window.fetch = async (...args) => { const response = await original(...args);
                const [url, options] = args;
                const matches = kind === 'detail' ? url.startsWith('/api/orders/') && options.method === 'GET'
                  : kind === 'list' ? url === '/api/orders' && options.method === 'GET'
                  : kind === 'create' ? url === '/api/orders' && options.method === 'POST'
                  : url.endsWith('/cancel') && options.method === 'POST';
                if (!matches) return response;
                window.fetch = original; window.gate.captured = response.status;
                await new Promise(resolve => window.gate.release = resolve);
                const result = error ? new Response(JSON.stringify({message: 'STALE ERROR'}),
                  {status: 500, headers: {'Content-Type': 'application/json'}}) : response;
                const json = result.json.bind(result);
                result.json = async () => { const data = await json(); window.gate.processed = true; return data; };
                return result;
              };
            }
            """, java.util.Map.of("kind", kind, "error", error));
    }

    private void releaseAndDrain(Page p) {
        p.evaluate("window.gate.release()");
        p.waitForFunction("window.gate.processed === true");
        p.evaluate("() => new Promise(resolve => setTimeout(resolve, 0))");
    }

    @Test void delayedDetailsForCancelledOrderCannotReappear() throws Exception {
        try (TestSupport t = new TestSupport()) {
            assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Delayed order\",\"quantity\":1}").statusCode());
            Page p = t.page();
            assertThat(p.locator("#orders")).containsText("Delayed order");
            holdNext(p, "detail", false);
            p.getByText("Подробнее").click();
            p.waitForFunction("window.gate.captured === 200");
            assertEquals(200, p.waitForResponse(r -> r.url().endsWith("/cancel"), () -> p.getByText("Отменить").click()).status());
            assertThat(p.locator("#message")).hasText("Заказ отменён");
            assertThat(p.locator("#details")).hasText("Выберите заказ для просмотра.");
            releaseAndDrain(p);
            assertThat(p.locator("#details")).hasText("Выберите заказ для просмотра.");
            assertThat(p.locator("#orders tr td").nth(3)).hasText("CANCELLED");
        }
    }

    @Test void delayedPreviousUserErrorsDoNotOverwriteMessage() throws Exception {
        for (String kind : new String[]{"detail", "list"}) {
            try (TestSupport t = new TestSupport()) {
                assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Alice order\",\"quantity\":1}").statusCode());
                Page p = t.page();
                assertThat(p.locator("#orders")).containsText("Alice order");
                if (kind.equals("list")) {
                    p.selectOption("#user", "bob");
                    assertThat(p.locator("#orders tr")).hasCount(0);
                }
                holdNext(p, kind, true);
                if (kind.equals("list")) p.selectOption("#user", "alice");
                else p.getByText("Подробнее").click();
                p.waitForFunction("window.gate.captured === 200");
                p.selectOption("#user", "bob");
                assertThat(p.locator("#orders tr")).hasCount(0);
                p.locator("#title").fill("Bob order");
                p.locator("#create button").click();
                assertThat(p.locator("#message")).hasText("Заказ создан");
                releaseAndDrain(p);
                assertThat(p.locator("#message")).hasText("Заказ создан");
                assertThat(p.locator("#orders")).containsText("Bob order");
            }
        }
    }

    @Test void pendingMutationsCannotAffectNewUser() throws Exception {
        for (String kind : new String[]{"create", "cancel"}) {
            for (boolean error : new boolean[]{false, true}) {
                try (TestSupport t = new TestSupport()) {
                    assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Alice order\",\"quantity\":1}").statusCode());
                    assertEquals(201, t.request("POST", "/api/orders", "bob", "{\"title\":\"Bob order\",\"quantity\":1}").statusCode());
                    Page p = t.page();
                    assertThat(p.locator("#orders")).containsText("Alice order");
                    holdNext(p, kind, error);
                    if (kind.equals("create")) {
                        p.locator("#title").fill("Alice new order");
                        p.locator("#create button").click();
                    } else p.getByText("Отменить").click();
                    p.waitForFunction("window.gate.captured === " + (kind.equals("create") ? "201" : "200"));
                    p.selectOption("#user", "bob");
                    assertThat(p.locator("#orders")).containsText("Bob order");
                    p.getByText("Подробнее").click();
                    assertThat(p.locator("#details")).containsText("Bob order");
                    assertThat(p.locator("#message")).hasText("");
                    releaseAndDrain(p);
                    assertThat(p.locator("#message")).hasText("");
                    assertThat(p.locator("#orders")).containsText("Bob order");
                    assertFalse(p.locator("#orders").textContent().contains("Alice"));
                    assertThat(p.locator("#details")).containsText("Bob order");
                }
            }
        }
    }

    @Test void delayedPreviousUserListCannotOverwriteCurrentUser() throws Exception {
        try (TestSupport t = new TestSupport()) {
            assertEquals(201, t.request("POST", "/api/orders", "alice", "{\"title\":\"Alice private\",\"quantity\":1}").statusCode());
            assertEquals(201, t.request("POST", "/api/orders", "bob", "{\"title\":\"Bob private\",\"quantity\":1}").statusCode());
            Page p = t.page();
            assertThat(p.locator("#orders")).containsText("Alice private");
            p.evaluate("""
                () => { const original = window.fetch; window.gate = {};
                  window.fetch = async (...args) => { const response = await original(...args);
                    if (window.gate.hold && args[0] === '/api/orders' && args[1].method === 'GET') {
                      window.gate.hold = false; window.gate.captured = response.status;
                      await new Promise(resolve => window.gate.release = resolve);
                      const json = response.json.bind(response);
                      response.json = async () => { const data = await json(); window.gate.processed = true; return data; };
                      window.gate.delivered = true;
                    } return response; };
                }
                """);
            p.selectOption("#user", "bob");
            assertThat(p.locator("#orders")).containsText("Bob private");
            p.evaluate("window.gate.hold = true");
            p.selectOption("#user", "alice");
            p.waitForFunction("window.gate.captured === 200");
            p.selectOption("#user", "bob");
            assertThat(p.locator("#orders")).containsText("Bob private");
            p.evaluate("window.gate.release()");
            p.waitForFunction("window.gate.processed === true");
            p.evaluate("() => new Promise(resolve => setTimeout(resolve, 0))");
            assertThat(p.locator("#orders")).containsText("Bob private");
            assertFalse(p.locator("#orders").textContent().contains("Alice private"));
        }
    }
}
