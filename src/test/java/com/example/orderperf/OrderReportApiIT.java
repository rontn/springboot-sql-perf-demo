package com.example.orderperf;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Runs the real queries and migrations against PostgreSQL, using the full default seed so the
 * migration is tested at the size people actually run. Needs a running Docker daemon.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(OrderReportApiIT.Postgres.class)
class OrderReportApiIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Postgres {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"PAID,0,50", "PENDING,3,20", "SHIPPED,0,1", "CANCELLED,9999,50"})
    void slowAndOptimizedReturnIdenticalResults(String status, int page, int size) {
        String query = "?status=" + status + "&page=" + page + "&size=" + size;

        JsonNode slow = get("/api/v1/reports/orders/slow" + query).getBody();
        JsonNode optimized = get("/api/v1/reports/orders/optimized" + query).getBody();

        assertThat(optimized).isEqualTo(slow);
        assertThat(optimized.get("totalElements").asLong()).isPositive();
    }

    @Test
    void pagesDoNotOverlap() {
        Set<Long> ids = new HashSet<>();
        for (int page = 0; page < 3; page++) {
            get("/api/v1/reports/orders/optimized?size=25&page=" + page).getBody().get("content")
                    .forEach(order -> assertThat(ids.add(order.get("orderId").asLong())).isTrue());
        }
        assertThat(ids).hasSize(75);
    }

    @Test
    void optimizedStatementCountDoesNotDependOnPageSize() {
        assertThat(queryCount("/api/v1/reports/orders/optimized?size=10")).isEqualTo(3);
        assertThat(queryCount("/api/v1/reports/orders/optimized?size=200")).isEqualTo(3);
    }

    @Test
    void lastAndEmptyPagesAreCorrectAndTakeTwoStatements() {
        int total = jdbc.queryForObject("SELECT count(*) FROM orders WHERE status = 'PAID'", Integer.class);
        int size = 200;
        assertThat(total % size).as("the seed must leave a partial last page").isPositive();
        String url = "/api/v1/reports/orders/optimized?size=" + size + "&page=";

        ResponseEntity<JsonNode> last = get(url + total / size);
        ResponseEntity<JsonNode> empty = get(url + (total / size + 1));

        assertThat(last.getBody().get("content")).hasSize(total % size);
        assertThat(last.getBody().get("totalElements").asInt()).isEqualTo(total);
        assertThat(last.getHeaders().getFirst("X-SQL-Query-Count")).isEqualTo("2");
        assertThat(empty.getBody().get("content")).isEmpty();
        assertThat(empty.getBody().get("totalElements").asInt()).isEqualTo(total);
        assertThat(empty.getHeaders().getFirst("X-SQL-Query-Count")).isEqualTo("2");
    }

    @ParameterizedTest
    @CsvSource({"slow", "optimized"})
    void totalsMatchSumsComputedByTheDatabase(String endpoint) {
        JsonNode content = get("/api/v1/reports/orders/" + endpoint + "?size=100").getBody().get("content");

        assertThat(content).hasSize(100);
        content.forEach(this::assertMatchesDatabaseSums);
    }

    @Test
    void missingInventoryKeepsTheLineAndTheTotalOnEveryReadPath() {
        String page = "?status=PAID&size=1";
        long orderId = get("/api/v1/reports/orders/optimized" + page)
                .getBody().get("content").get(0).get("orderId").asLong();
        Map<String, Object> stock = jdbc.queryForMap("""
                SELECT * FROM inventory WHERE product_id =
                    (SELECT product_id FROM order_items WHERE order_id = ? ORDER BY id LIMIT 1)
                """, orderId);
        jdbc.update("DELETE FROM inventory WHERE id = ?", stock.get("id"));
        try {
            JsonNode slow = get("/api/v1/reports/orders/slow" + page).getBody().get("content").get(0);
            JsonNode optimized = get("/api/v1/reports/orders/optimized" + page)
                    .getBody().get("content").get(0);
            JsonNode detail = get("/api/v1/orders/" + orderId).getBody();

            assertMatchesDatabaseSums(optimized);
            assertThat(optimized.get("lines").get(0).get("stockOnHand").isNull()).isTrue();
            assertThat(slow).isEqualTo(optimized);
            assertThat(detail).isEqualTo(optimized);
        } finally {
            jdbc.update("INSERT INTO inventory (id, product_id, quantity_on_hand) VALUES (?, ?, ?)",
                    stock.get("id"), stock.get("product_id"), stock.get("quantity_on_hand"));
        }
    }

    @Test
    void plannerUsesBothPerformanceIndexes() {
        String page = plan("""
                SELECT o.id FROM orders o JOIN customers c ON c.id = o.customer_id
                WHERE o.status = 'PAID' ORDER BY o.ordered_at DESC, o.id DESC LIMIT 50
                """);
        String lines = plan("SELECT * FROM order_items WHERE order_id IN (1, 2, 3)");

        assertThat(page).contains("idx_orders_status_ordered_at").doesNotContain("Sort");
        assertThat(lines).contains("idx_order_items_order_id").doesNotContain("Seq Scan");
    }

    /** The benchmark drops and re-creates the indexes; this keeps its scripts equal to V3. */
    @Test
    void benchmarkScriptsRestoreTheMigratedIndexes() throws Exception {
        String indexes = "SELECT indexdef FROM pg_indexes WHERE indexname LIKE 'idx_%' ORDER BY 1";
        List<String> migrated = jdbc.queryForList(indexes, String.class);
        try {
            jdbc.execute(Files.readString(Path.of("scripts/drop-indexes.sql")));
            assertThat(jdbc.queryForList(indexes, String.class)).isEmpty();
        } finally {
            jdbc.execute(Files.readString(Path.of("scripts/create-indexes.sql")));
        }

        assertThat(migrated).hasSize(2);
        assertThat(jdbc.queryForList(indexes, String.class)).isEqualTo(migrated);
    }

    @Test
    void slowStatementCountGrowsWithPageSize() {
        int small = queryCount("/api/v1/reports/orders/slow?size=10");
        int large = queryCount("/api/v1/reports/orders/slow?size=100");

        assertThat(small).isGreaterThan(20);
        assertThat(large).isGreaterThan(small * 5);
    }

    @Test
    void orderDetailMatchesTheReportRow() {
        JsonNode fromReport = get("/api/v1/reports/orders/optimized?size=1")
                .getBody().get("content").get(0);

        ResponseEntity<JsonNode> detail = get("/api/v1/orders/" + fromReport.get("orderId").asLong());

        assertThat(detail.getBody()).isEqualTo(fromReport);
        assertThat(detail.getHeaders().getFirst("X-SQL-Query-Count")).isEqualTo("2");
    }

    @Test
    void reportsClientErrors() {
        assertThat(get("/api/v1/orders/999999999").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(get("/api/v1/reports/orders/optimized?size=0").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(get("/api/v1/reports/orders/slow?size=201").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(get("/api/v1/reports/orders/optimized?status=NOPE").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unexpectedErrorsAreProblemDetailsWithoutInternals() {
        jdbc.execute("ALTER TABLE inventory RENAME TO inventory_gone");
        try {
            ResponseEntity<String> response = http.getForEntity("/api/v1/orders/1", String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(response.getBody()).contains("\"status\":500").doesNotContain("inventory", "SQL");
        } finally {
            jdbc.execute("ALTER TABLE inventory_gone RENAME TO inventory");
        }
    }

    private void assertMatchesDatabaseSums(JsonNode order) {
        Map<String, Object> sums = jdbc.queryForMap("""
                SELECT count(*) AS lines, sum(quantity) AS items, sum(quantity * unit_price) AS total
                FROM order_items WHERE order_id = ?
                """, order.get("orderId").asLong());
        assertThat(order.get("lines")).hasSize(((Number) sums.get("lines")).intValue());
        assertThat(order.get("itemCount").asLong()).isEqualTo(((Number) sums.get("items")).longValue());
        assertThat(order.get("totalAmount").decimalValue())
                .isEqualByComparingTo((BigDecimal) sums.get("total"));
    }

    private String plan(String sql) {
        return String.join("\n", jdbc.queryForList("EXPLAIN " + sql, String.class));
    }

    private ResponseEntity<JsonNode> get(String path) {
        return http.getForEntity(path, JsonNode.class);
    }

    private int queryCount(String path) {
        return Integer.parseInt(get(path).getHeaders().getFirst("X-SQL-Query-Count"));
    }
}
