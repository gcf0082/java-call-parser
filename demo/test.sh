#!/usr/bin/env bash
set -euo pipefail

JAR="target/java-call-parser-1.0-SNAPSHOT.jar"
DEMO_JAR="demo/demo-app.jar"
DB="demo/calls.db"
EXCLUDE="demo/custom-exclude.yaml"
PASS=0
FAIL=0

red()   { printf "\033[31m%s\033[0m\n" "$1"; }
green() { printf "\033[32m%s\033[0m\n" "$1"; }

run() {
    "$@" 2>/dev/null
}

grepq() { grep -F -q -- "$@"; }

check_contains() {
    local name="$1" pattern="$2"
    shift 2
    local output; output=$(run "$@")
    if echo "$output" | grepq "$pattern"; then
        green "  PASS: $name"
        PASS=$((PASS + 1))
    else
        red "  FAIL: $name (expected output containing: $pattern)"
        echo "$output" | head -5
        FAIL=$((FAIL + 1))
    fi
}

check_not_contains() {
    local name="$1" pattern="$2"
    shift 2
    local output; output=$(run "$@")
    if ! echo "$output" | grepq "$pattern"; then
        green "  PASS: $name"
        PASS=$((PASS + 1))
    else
        red "  FAIL: $name (unexpected output containing: $pattern)"
        echo "$output" | head -5
        FAIL=$((FAIL + 1))
    fi
}

echo "=== Java Call Parser Test Suite ==="
echo

# --- parse ---
echo "[Parse]"
rm -f "$DB"

check_contains "parse demo jar" "Done! Processed 6 classes" \
    java -jar "$JAR" parse --internal 'com.myapp.*' "$DEMO_JAR" --db "$DB"

echo

# --- query (default all) ---
echo "[Query: default all]"
check_contains "count all functions" "Total functions: 48" \
    java -jar "$JAR" query --db "$DB"

check_contains "contains internal function" "[internal] com.myapp.service.UserService" \
    java -jar "$JAR" query --db "$DB"

check_contains "contains external function" "[external] com.thirdparty.HttpClient" \
    java -jar "$JAR" query --db "$DB"

echo

# --- query --type internal ---
echo "[Query: type internal]"
check_contains "internal only count" "Total functions: 17" \
    java -jar "$JAR" query --type internal --db "$DB"

check_not_contains "no external tag in internal mode" "[external]" \
    java -jar "$JAR" query --type internal --db "$DB"

echo

# --- query --type external (with default exclude) ---
echo "[Query: type external, default exclude]"
check_contains "external with defaults count" "Total functions: 31" \
    java -jar "$JAR" query --type external --db "$DB"

check_not_contains "no java.lang.Object" "java.lang.Object" \
    java -jar "$JAR" query --type external --db "$DB"

check_not_contains "no java.lang.String" "java.lang.String" \
    java -jar "$JAR" query --type external --db "$DB"

check_not_contains "no java.lang.Throwable" "java.lang.Throwable" \
    java -jar "$JAR" query --type external --db "$DB"

echo

# --- query --type external --exclude ---
echo "[Query: external + custom exclude]"
check_contains "external with custom exclude count" "Total functions: 15" \
    java -jar "$JAR" query --type external --db "$DB" --exclude "$EXCLUDE"

check_not_contains "no java.io with custom exclude" "java.io." \
    java -jar "$JAR" query --type external --db "$DB" --exclude "$EXCLUDE"

check_not_contains "no java.time with custom exclude" "java.time." \
    java -jar "$JAR" query --type external --db "$DB" --exclude "$EXCLUDE"

echo

# --- query --class + --method ---
echo "[Query: class + method filter]"
check_contains "class+meth filter count" "Total functions: 1" \
    java -jar "$JAR" query --class 'com.myapp.service.*' --method 'create*' --db "$DB"

check_contains "correct function name" "UserService.createUser" \
    java -jar "$JAR" query --class 'com.myapp.service.*' --method 'create*' --db "$DB"

check_contains "class-only filter count" "Total functions: 3" \
    java -jar "$JAR" query --class 'com.myapp.service.*' --db "$DB"

check_contains "method-only filter count" "Total functions: 11" \
    java -jar "$JAR" query --method '<init>*' --db "$DB"

echo

# --- call trace ---
echo "[Call trace]"
check_contains "caller arrow" "<-" \
    java -jar "$JAR" query --class 'com.myapp.service.UserService' --method 'createUser' --db "$DB"

check_contains "callee arrow" "->" \
    java -jar "$JAR" query --class 'com.myapp.service.UserService' --method 'createUser' --db "$DB"

check_contains "line number present" ":" \
    java -jar "$JAR" query --class 'com.myapp.service.UserService' --method 'createUser' --db "$DB"

echo

# --- help ---
echo "[Help]"
check_contains "help output" "Usage:" \
    java -jar "$JAR"

echo
echo "=== Results: $PASS passed, $FAIL failed ==="
exit $FAIL
