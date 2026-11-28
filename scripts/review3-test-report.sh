#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "========================================================================"
echo "  CRAVEDASH (PS034) - REVIEW 3 TESTING SUITE"
echo "  Unit Testing + Integration Testing + Contract Testing"
echo "========================================================================"
echo ""

mvn test -B

echo ""
echo "========================================================================"
echo "  CATEGORIZED TEST EXECUTION SUMMARY"
echo "========================================================================"
python3 - "$ROOT_DIR" << 'PYEOF'
import glob, os, sys, xml.etree.ElementTree as ET

root = sys.argv[1]
categories = {
    "UNIT TESTS": [],
    "INTEGRATION TESTS": [],
    "CONTRACT TESTS (Producer & Consumer)": []
}

for xml_path in sorted(glob.glob(os.path.join(root, "*/target/surefire-reports/TEST-*.xml"))):
    tree = ET.parse(xml_path)
    suite = tree.getroot()
    name = suite.attrib.get("name", os.path.basename(xml_path))
    tests = int(suite.attrib.get("tests", 0))
    failures = int(suite.attrib.get("failures", 0))
    errors = int(suite.attrib.get("errors", 0))
    skipped = int(suite.attrib.get("skipped", 0))
    short_name = name.split(".")[-1]
    module = os.path.relpath(xml_path, root).split(os.sep)[0]

    entry = (module, short_name, tests, failures, errors, skipped)
    if "ContractTest" in short_name:
        categories["CONTRACT TESTS (Producer & Consumer)"].append(entry)
    elif "IntegrationTest" in short_name or "ApplicationTests" in short_name:
        categories["INTEGRATION TESTS"].append(entry)
    else:
        categories["UNIT TESTS"].append(entry)

grand_tests = grand_fail = grand_err = 0
for title, entries in categories.items():
    cat_tests = sum(e[2] for e in entries)
    cat_fail = sum(e[3] for e in entries)
    cat_err = sum(e[4] for e in entries)
    grand_tests += cat_tests
    grand_fail += cat_fail
    grand_err += cat_err
    print(f"\n[{title}] ({cat_tests} tests | {cat_fail} failures | {cat_err} errors)")
    for mod, cls, t, f, err, sk in entries:
        status = "PASS" if (f == 0 and err == 0) else "FAIL"
        print(f"  [{status}] {mod:<20} -> {cls:<38} ({t} tests)")

print("\n------------------------------------------------------------------------")
print(f"  TOTAL: {grand_tests} tests executed | {grand_fail} failures | {grand_err} errors")
print("========================================================================")
PYEOF
