"""Write a Markdown line for the job summary from a folder of JUnit XML reports.

Usage: junit_summary.py <label> <dir>. Prints nothing alarming when the folder is missing,
because a build that failed to compile never wrote one, and the compile error is already in the log.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

label, folder = sys.argv[1], sys.argv[2]
files = glob.glob(os.path.join(folder, "*.xml"))
if not files:
    print(f"**{label}:** no test reports were written.")
    sys.exit(0)

tests = failed = skipped = 0
failures = []
for path in sorted(files):
    suite = ET.parse(path).getroot()
    tests += int(suite.get("tests", 0))
    skipped += int(suite.get("skipped", 0))
    for case in suite.iter("testcase"):
        if case.find("failure") is not None or case.find("error") is not None:
            failed += 1
            failures.append(f"{case.get('classname')}.{case.get('name')}")

passed = tests - failed - skipped
print(f"**{label}:** {passed} passed, {failed} failed, {skipped} skipped, {tests} in all.")
for name in failures[:20]:
    print(f"- `{name}`")
if len(failures) > 20:
    print(f"- and {len(failures) - 20} more")
