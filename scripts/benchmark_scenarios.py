"""Measure both scenario queries in a disposable PostgreSQL database.

Set standard libpq connection variables (PGHOST, PGPORT, PGUSER, PGPASSWORD).
Run: python scripts/benchmark_scenarios.py --psql /path/to/psql
"""
import argparse
import json
import os
from pathlib import Path
import statistics
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "src/main/resources"
SQL = RESOURCES / "db"
WARMUPS = 2
SAMPLES = 9
LOAD = """
INSERT INTO client (client_name, business_no)
SELECT 'Benchmark background client ' || n, 'PERF-C' || n FROM generate_series(1, 60) g(n);

INSERT INTO project (project_name, start_on, end_on, project_status, client_id)
SELECT 'Benchmark project ' || n, DATE '2019-01-01' + (n % 1000),
       DATE '2019-01-01' + (n % 1000) + 20, 'COMPLETED', c.client_id
FROM generate_series(1, 12000) g(n) JOIN client c ON c.business_no = 'PERF-C' || (1 + n % 60);

INSERT INTO project_participation (project_id, employee_id)
SELECT p.project_id, 'DEMO' || lpad((1 + (p.project_id + role_no) % 70)::text, 3, '0')
FROM project p JOIN client c USING (client_id) CROSS JOIN generate_series(1, 8) g(role_no)
WHERE c.business_no LIKE 'PERF-C%';

INSERT INTO assignment_history (participation_id, assigned_from, assigned_to, job_role_id)
SELECT pp.participation_id, p.start_on, p.end_on, 'PROGRAMMER'
FROM project_participation pp JOIN project p USING (project_id) JOIN client c USING (client_id)
WHERE c.business_no LIKE 'PERF-C%';

INSERT INTO leave_request (leave_start_at, leave_end_at, requested_minutes, requested_at,
                           request_status, processed_at, policy_id, applicant_id, processor_id)
SELECT day + TIME '09:00', day + TIME '17:00', 480, day - 7, 'APPROVED', day - 5,
       lp.policy_id, 'DEMO' || lpad((1 + (n - 1) % 70)::text, 3, '0'), 'DEMO081'
FROM generate_series(1, 100000) g(n)
CROSS JOIN LATERAL (SELECT DATE '2017-01-01' + (n - 1) / 70 AS day) d
JOIN leave_policy lp ON lp.leave_type_id = 'DEMO_ANNUAL';
"""


def read(path):
    return path.read_text(encoding="utf-8").strip().rstrip(";")


def psql(binary, database, statement):
    env = dict(os.environ, PGCLIENTENCODING="UTF8", PGCONNECT_TIMEOUT="5")
    return subprocess.run(
        [binary, "-XqAtw", "-v", "ON_ERROR_STOP=1", "-d", database, "-f", "-"],
        input=statement, encoding="utf-8", capture_output=True, check=True,
        timeout=90, env=env,
    ).stdout.strip()


def plan_lines(node, depth=0):
    relation = node.get("Relation Name", "")
    index = " using " + node["Index Name"] if "Index Name" in node else ""
    title = "  " * depth + node["Node Type"] + (" on " + relation if relation else "") + index
    return [title] + [line for child in node.get("Plans", []) for line in plan_lines(child, depth + 1)]


def measure(run, query):
    prefix = "EXPLAIN (ANALYZE, BUFFERS, TIMING OFF, FORMAT JSON) "
    # Keep each group in a single PostgreSQL session with identical planner settings.
    output = run(("SET jit = off;\n" + (prefix + query + ";\n") * (WARMUPS + SAMPLES)))
    decoder = json.JSONDecoder()
    plans = []
    while output.strip():
        entry, end = decoder.raw_decode(output.lstrip())
        plans.append(entry[0])
        output = output.lstrip()[end:]
    samples = plans[WARMUPS:]
    assert len(samples) == SAMPLES
    ordered = sorted(samples, key=lambda entry: entry["Execution Time"])
    middle = ordered[len(ordered) // 2]
    root = middle["Plan"]
    return {
        "median": f"{statistics.median(row['Execution Time'] for row in samples):.3f}",
        "samples": ", ".join(f"{row['Execution Time']:.3f}" for row in samples),
        "buffers": root["Shared Hit Blocks"] + root["Shared Read Blocks"],
        "rows": root["Actual Rows"],
        "plan": "\\n".join(plan_lines(root)),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--psql", default="psql")
    args = parser.parse_args()
    name = "workforce_perf_" + uuid.uuid4().hex[:10]
    psql(args.psql, "postgres", f"CREATE DATABASE {name};")
    run = lambda statement: psql(args.psql, name, statement)
    try:
        for migration in sorted((SQL / "migration").glob("V[1-4]__*.sql")):
            run(migration.read_text(encoding="utf-8"))
        run((SQL / "demo/workforce_seed.sql").read_text(encoding="utf-8"))
        run("BEGIN;\n" + LOAD + "\nCOMMIT;\nANALYZE;")
        queries = {
            "competition": read(SQL / "queries/client_competition_violations.sql"),
            "leave": read(SQL / "queries/leave_assignment_overlaps.sql")
                .replace(":from_at", "TIMESTAMP '2026-01-01 00:00:00'")
                .replace(":to_at", "TIMESTAMP '2026-02-01 00:00:00'"),
        }
        counts = run("SELECT (SELECT count(*) FROM project), (SELECT count(*) FROM project_participation), "
                     "(SELECT count(*) FROM assignment_history), (SELECT count(*) FROM leave_request);")
        projects, participation, assignments, leave_requests = counts.split("|")
        results = {
            "server": run("SHOW server_version;"), "projects": projects,
            "participation": participation, "assignments": assignments,
            "leaveRequests": leave_requests, "warmups": WARMUPS, "repetitions": SAMPLES,
        }
        def digest(query):
            return run(f"""SELECT count(*) || '|' || md5(string_agg(row_to_json(r)::text, chr(10)
                      ORDER BY row_to_json(r)::text COLLATE "C")) FROM ({query}) r;""")

        before = {case: digest(query) for case, query in queries.items()}
        assert [value.split("|")[0] for value in before.values()] == ["3", "9"]
        measures = {case: {"before": measure(run, query)} for case, query in queries.items()}
        v5, = (SQL / "migration").glob("V5__*.sql")
        run(v5.read_text(encoding="utf-8") + "\nANALYZE;")
        for case, query in queries.items():
            assert digest(query) == before[case], f"{case}: result rows changed after indexing"
            measures[case]["after"] = measure(run, query)
            for stage, values in measures[case].items():
                for key, value in values.items():
                    results[f"{case}.{stage}.{key}"] = value
            print(case, measures[case]["before"]["median"], "->", measures[case]["after"]["median"], "ms")
        proof = RESOURCES / "performance/scenario-benchmark.properties"
        proof.parent.mkdir(parents=True, exist_ok=True)
        proof.write_text("# Generated by scripts/benchmark_scenarios.py\n"
                         + "\n".join(f"{key}={value}" for key,value in results.items()) + "\n",
                         encoding="ascii", newline="\n")
    finally:
        psql(args.psql, "postgres", f"DROP DATABASE {name};")


if __name__ == "__main__":
    main()
