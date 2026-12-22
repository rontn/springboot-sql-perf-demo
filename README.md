# springboot-sql-perf-demo

Order and inventory reporting API (Java 17, Spring Boot 3, PostgreSQL) that shows one slow read path
next to its fixed version, so the difference can be measured instead of claimed. All data is synthetic.

## Problem

`GET /api/v1/reports/orders/slow` returns a page of orders with customer, lines, product and stock
level. It looks like ordinary object navigation and has two defects:

1. **N+1 queries.** Every lazy association and every per-line stock lookup is a separate round trip, so
   the statement count grows with the page size.
2. **Missing indexes.** PostgreSQL does not index foreign keys automatically. Without
   `order_items (order_id)` each order's lines are found by scanning the whole table.

`GET /api/v1/reports/orders/optimized` returns the same JSON with at most
three statements for any page size: three on a full page, two on a partial last page or past the end,
where Spring Data does not need the count query or there are no lines to load.

```mermaid
flowchart LR
    C[Client] --> S[/reports/orders/slow/]
    C --> O[/reports/orders/optimized/]
    subgraph before [Before: statements grow with page size]
        S --> S1[page of orders + count]
        S1 --> S2[per order: customer, lines]
        S2 --> S3[per line: product, stock]
    end
    subgraph after [After: at most 3 statements]
        O --> O1[order + customer projection]
        O --> O2[count]
        O --> O3[all lines + product + stock WHERE order_id IN ...]
    end
    S1 & S2 & S3 --> DB[(PostgreSQL)]
    O1 & O2 & O3 --> DB
```

## Quickstart

```bash
docker compose up --build
```

The first start seeds 1,000 customers, 500 products, 50,000 orders and 150,000 order lines.

```bash
curl -i "http://127.0.0.1:8080/api/v1/reports/orders/slow?status=PAID&page=0&size=50"
curl -i "http://127.0.0.1:8080/api/v1/reports/orders/optimized?status=PAID&page=0&size=50"
curl "http://127.0.0.1:8080/api/v1/orders/1"
```

Every response carries `X-SQL-Query-Count`. `status` is `PENDING`, `PAID`, `SHIPPED` or `CANCELLED`;
`size` is 1 to 200. Errors, including unexpected 500s, are RFC 9457 problem details; the cause of a 500 is
logged and not sent to the client.

Stop and delete the data with `docker compose down -v`.

## Benchmark

With the stack running (Python 3.9+, standard library only):

```bash
python scripts/benchmark.py --matrix
```

The script measures both endpoints with and without the two performance indexes. Every cell gets the
same warm-up and sample count, the endpoint order is shuffled between blocks, and the schema states are
visited as with/without/without/with so that JIT warm-up does not favour the last cell. It stops if the
two endpoints return different results. Add `--concurrency 8` to measure under parallel load.

Results from 2026-12-22 on a local PostgreSQL with 50,000 orders and 150,000 order lines, page size 50,
200 samples per row. The matrix was run twice; each cell shows run 1 / run 2.

| Endpoint | Indexes | SQL statements | Median ms | p95 ms |
|---|---|---|---|---|
| slow | no | 393 | 358.7 / 359.2 | 421.5 / 388.0 |
| optimized | no | 3 | 48.6 / 44.0 | 61.9 / 64.4 |
| slow | yes | 393 | 81.0 / 82.5 | 107.3 / 107.0 |
| optimized | yes | 3 | 32.8 / 32.5 | 39.8 / 38.2 |

Another local app was running background scans on the same machine during the measurement, so minor
noise is possible. To reproduce:

```bash
docker compose up -d --build --wait && python scripts/benchmark.py --matrix
```

Numbers from a laptop show the relative effect only. The app and database share a host, so network
round trips cost almost nothing; with a remote database, each extra statement costs more.

Query plans (bash; in PowerShell use `Get-Content scripts/explain.sql | docker compose exec -T db psql -U orderperf -d orderperf`):

```bash
docker compose exec -T db psql -U orderperf -d orderperf < scripts/explain.sql
```

## Tests

| Command | Runs | Needs |
|---|---|---|
| `./mvnw test` | Unit tests, including "both services build the same report" from mocked data | JDK 17+ |
| `./mvnw verify` | Also integration tests against real PostgreSQL (Testcontainers) | JDK 17+, Docker |

The integration tests check, against the full seed, that:

- item counts and totals equal `SUM` computed by PostgreSQL, on both endpoints;
- a product without an inventory row keeps its order line and total on all three read paths, with
  `stockOnHand: null`;
- the optimized path takes three statements at any page size, and two on the last and empty pages, while
  the slow path's count grows with page size;
- the planner uses both indexes (`EXPLAIN`), and the benchmark scripts restore exactly the indexes the
  migration created;
- both endpoints return identical JSON and pages do not overlap;
- an unexpected error is a problem detail that reveals no internals.

## Running without Docker for the app

Point the app at any PostgreSQL 14+ database that is empty:

```bash
DB_URL=jdbc:postgresql://localhost:5432/orderperf DB_USER=orderperf DB_PASSWORD=... ./mvnw spring-boot:run
```

On Windows use `mvnw.cmd` and set the variables with `$env:NAME = "value"`. `--matrix` needs the
Compose database; without it, run `scripts/drop-indexes.sql` and `scripts/create-indexes.sql` yourself.

**Windows: `Unable to establish loopback connection`.** Some Windows setups cannot create the JVM's
internal socket in the default temp folder. Point it at another existing folder:
`$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:\jtmp"`.

## Design decisions

- **DTO projections instead of entities** on the list path: only the needed columns are read and nothing
  can lazy-load later.
- **`LEFT JOIN` to inventory:** the schema does not require a stock row for every product. An inner join
  would silently drop the line and understate the order total, so unknown stock is reported as `null`.
- **Two queries instead of one `JOIN FETCH`** for the paginated list: fetching a collection while
  paginating makes Hibernate load every match and page in memory. `JOIN FETCH` is used where it fits,
  on the single-order endpoint.
- **Composite index `(status, ordered_at DESC, id DESC)`** matches the filter and then the sort, so
  PostgreSQL reads one page straight from the index. `id` breaks ties and keeps paging stable.
- **`open-in-view=false`** so lazy loading cannot happen silently during JSON serialization.
- **Indexes in their own migration** to keep the before and after states easy to compare.

## Takeaways

- Count statements, not only milliseconds: N+1 is visible in the count on any machine.
- Fixing the access pattern and adding the index solve different problems; measure them separately.

## Production changes / trade-offs

**Scenario: 5 million orders, someone opens page 2,000.** The statement count is still at most three, and the
endpoint is slow anyway:

- **`OFFSET`:** page 2,000 at size 50 makes PostgreSQL produce 100,000 matching rows and discard them before it
  returns 50. The index supplies the order, but it cannot jump to a row number, and at some depth the planner
  switches to scanning and sorting. The cost grows with the page number.
- **`count(*)`:** usually the larger cost at this size. The total visits every row or index entry with that
  status, and it does so on every full page, including page 1.
- **What I would change:** keyset pagination, `WHERE (ordered_at, id) < (:lastOrderedAt, :lastId)` with the
  same index, which costs the same at any depth. The price is that users can go to the next page but not jump
  to page 2,000. The exact total is cached, approximated or dropped instead of being counted on every request.
- **How I would prove it:** `EXPLAIN (ANALYZE, BUFFERS)` on production-sized data, comparing actual rows and
  buffers read rather than the estimated cost. `scripts/explain.sql` runs OFFSET, keyset and count side by
  side on the demo data.

**Other limits**

- **Consistency:** the page, count and lines are separate statements under READ COMMITTED, so a concurrent
  write can fall between them. `REPEATABLE READ` would give one snapshot if the report needs it.
- **Index cost:** each index slows writes. On a live table I would build them with
  `CREATE INDEX CONCURRENTLY`, outside a transactional migration.
- **Operations:** there is no authentication, request id, structured logging or metrics. The statement
  counter is a demo aid; in production I would export it as a metric rather than a response header.

## License

[MIT](LICENSE)
