#!/usr/bin/env python3
"""Compare latency and SQL statement count of the slow and optimized report endpoints.

Standard library only. With --matrix it also drops and re-creates the two performance indexes
through `docker compose exec`, giving the four combinations of code path and schema.

To keep the comparison fair, every cell gets the same warm-up and the same number of samples, the
samples are taken in short blocks whose endpoint order is shuffled, and the matrix visits the schema
states in the order with/without/without/with, so slow drift (JIT, caches, a busy laptop) does not
favour whichever cell happens to run last.
"""
import argparse
import json
import random
import statistics
import subprocess
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ENDPOINTS = ("slow", "optimized")


def fetch(url):
    started = time.perf_counter()
    with urllib.request.urlopen(url, timeout=120) as response:
        body = response.read()
        queries = response.headers.get("X-SQL-Query-Count", "?")
    return (time.perf_counter() - started) * 1000, queries, body


def block(args, endpoint, count):
    url = (f"{args.base_url}/api/v1/reports/orders/{endpoint}"
           f"?status={args.status}&page={args.page}&size={args.size}")
    with ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        return list(pool.map(fetch, [url] * count))


def measure(args, rng):
    """One pass over both endpoints; returns the samples of each."""
    for endpoint in ENDPOINTS:
        block(args, endpoint, args.warmup)
    samples = {endpoint: [] for endpoint in ENDPOINTS}
    for _ in range(args.rounds):
        for endpoint in rng.sample(ENDPOINTS, len(ENDPOINTS)):
            samples[endpoint] += block(args, endpoint, args.requests)
    bodies = [json.loads(samples[endpoint][-1][2]) for endpoint in ENDPOINTS]
    if bodies[0] != bodies[1]:
        sys.exit("Endpoints returned different results; the comparison would be meaningless.")
    return samples


def row(endpoint, indexes, samples):
    latencies = sorted(sample[0] for sample in samples)
    p95 = latencies[max(0, -(-95 * len(latencies) // 100) - 1)]
    queries = "/".join(sorted({sample[1] for sample in samples}))
    return (f"| {endpoint} | {indexes} | {queries} | {len(latencies)} "
            f"| {statistics.median(latencies):.1f} | {p95:.1f} |")


def run_sql_file(name):
    with open(ROOT / "scripts" / name, "rb") as script:
        subprocess.run(
            ["docker", "compose", "exec", "-T", "db", "psql", "-q", "-v", "ON_ERROR_STOP=1",
             "-U", "orderperf", "-d", "orderperf"],
            stdin=script, cwd=ROOT, check=True)


def matrix(args, rng):
    samples = {(e, state): [] for state in ("no", "yes") for e in ENDPOINTS}
    try:
        for state in ("yes", "no", "no", "yes"):
            run_sql_file("create-indexes.sql" if state == "yes" else "drop-indexes.sql")
            for endpoint, taken in measure(args, rng).items():
                samples[endpoint, state] += taken
    finally:
        run_sql_file("create-indexes.sql")
    return samples


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--status", default="PAID")
    parser.add_argument("--page", type=int, default=0)
    parser.add_argument("--size", type=int, default=50)
    parser.add_argument("--rounds", type=int, default=5, help="blocks per endpoint and pass")
    parser.add_argument("--requests", type=int, default=20, help="requests per block")
    parser.add_argument("--warmup", type=int, default=50, help="discarded requests per endpoint and pass")
    parser.add_argument("--concurrency", type=int, default=1, help="parallel clients")
    parser.add_argument("--seed", type=int, default=1, help="seed for the endpoint order")
    parser.add_argument("--matrix", action="store_true",
                        help="measure without and with indexes (needs the compose database)")
    args = parser.parse_args()
    if min(args.rounds, args.requests, args.concurrency) < 1 or args.warmup < 0:
        parser.error("--rounds, --requests and --concurrency must be at least 1, --warmup at least 0")

    rng = random.Random(args.seed)
    if args.matrix:
        samples = matrix(args, rng)
    else:
        samples = {(e, "as deployed"): taken for e, taken in measure(args, rng).items()}

    print(f"page size {args.size}, concurrency {args.concurrency}, "
          f"{args.warmup} warm-up requests per endpoint and pass, seed {args.seed}\n")
    print("| Endpoint | Indexes | SQL statements | Samples | Median ms | p95 ms |")
    print("|---|---|---|---|---|---|")
    for (endpoint, state), taken in samples.items():
        print(row(endpoint, state, taken))


if __name__ == "__main__":
    main()
