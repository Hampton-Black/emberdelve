"""Check that a beads JSONL export is something `bd` can import.

Each non-blank line must be one JSON object with a string `id`, and no id may appear twice.
Usage: check_beads.py <path>. Exits 1 and names every bad line.
"""
import json
import sys

path = sys.argv[1]
problems = []
seen = {}
count = 0
with open(path, encoding="utf-8") as f:
    for number, line in enumerate(f, 1):
        if not line.strip():
            continue
        try:
            issue = json.loads(line)
        except json.JSONDecodeError as e:
            problems.append(f"line {number}: not JSON ({e.msg} at column {e.colno})")
            continue
        if not isinstance(issue, dict):
            problems.append(f"line {number}: not a JSON object")
            continue
        issue_id = issue.get("id")
        if not isinstance(issue_id, str) or not issue_id:
            problems.append(f"line {number}: no id")
            continue
        if issue_id in seen:
            problems.append(f"line {number}: {issue_id} already on line {seen[issue_id]}")
        seen[issue_id] = number
        count += 1

for p in problems:
    print(f"::error file={path}::{p}")
if problems:
    sys.exit(1)
print(f"{count} issues, all readable.")
