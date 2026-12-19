#!/usr/bin/env bash
# Read-only Maven Central release prerequisite checker for jaudio.
# It never reads or prints credential values, never modifies files and never deploys.
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
POM=""
PHASE="any"
VERSION=""
PROFILE=""
SERVER_ID=""
BRANCH="main"
SETTINGS="${HOME}/.m2/settings.xml"
TAG_PREFIX="v"
ALLOW_TAG_ANCESTOR=0

FAIL=0

pass() { printf 'PASS  %s\n' "$*"; }
warn() { printf 'WARN  %s\n' "$*"; }
fail() { printf 'FAIL  %s\n' "$*"; FAIL=1; }

usage() {
  cat <<'EOF'
Usage: check-prereqs.sh [options]

Read-only checks before deploying jaudio to Maven Central. Prints no secrets
and never runs mvn deploy.

Options:
  --root <dir>              Repository root (default: git top-level)
  --pom <file>              Project POM (default: <root>/pom.xml)
  --phase <phase>           any | publish (default: any)
  --version <x.y.z>         Expected version (default: from POM)
  --profile <id>            Release profile (default: nexus-central-release)
  --server-id <id>          Maven settings server id (default: from POM)
  --branch <name>           Expected branch (default: main)
  --settings <file>         Maven settings.xml (default: ~/.m2/settings.xml)
  --tag-prefix <prefix>     Git tag prefix (default: v, so v4.5.0)
  --allow-tag-ancestor      Allow an existing immutable tag that is an ancestor
                            of HEAD (only for the already-pushed v4.5.0 tag)
  -h, --help                Show help

Exit: 0 = PASS, 1 = at least one FAIL.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --root) ROOT="$2"; shift 2 ;;
    --pom) POM="$2"; shift 2 ;;
    --phase) PHASE="$2"; shift 2 ;;
    --version) VERSION="$2"; shift 2 ;;
    --profile) PROFILE="$2"; shift 2 ;;
    --server-id) SERVER_ID="$2"; shift 2 ;;
    --branch) BRANCH="$2"; shift 2 ;;
    --settings) SETTINGS="$2"; shift 2 ;;
    --tag-prefix) TAG_PREFIX="$2"; shift 2 ;;
    --allow-tag-ancestor) ALLOW_TAG_ANCESTOR=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage; exit 2 ;;
  esac
done

[[ -n "$POM" ]] || POM="$ROOT/pom.xml"
[[ -n "$PROFILE" ]] || PROFILE="nexus-central-release"
case "$PHASE" in any|publish) ;; *) echo "Invalid phase: $PHASE" >&2; exit 2 ;; esac

echo "=== jaudio Central release prerequisite check ==="
echo "root:    $ROOT"
echo "phase:   $PHASE"
echo "pom:     $POM"
echo "profile: $PROFILE"
echo

# Tooling ---------------------------------------------------------------------
for cmd in git mvn curl python3; do
  command -v "$cmd" >/dev/null 2>&1 && pass "command available: $cmd" || fail "command missing: $cmd"
done

# Git state -------------------------------------------------------------------
git -C "$ROOT" rev-parse --is-inside-work-tree >/dev/null 2>&1 && pass "git repository" || fail "not a git repository: $ROOT"
CURRENT_BRANCH="$(git -C "$ROOT" rev-parse --abbrev-ref HEAD 2>/dev/null || true)"
[[ "$CURRENT_BRANCH" == "$BRANCH" ]] && pass "on branch $BRANCH" || fail "current branch is '$CURRENT_BRANCH', expected '$BRANCH'"
if [[ -z "$(git -C "$ROOT" status --porcelain 2>/dev/null || true)" ]]; then
  pass "working tree clean"
else
  fail "working tree is not clean"
fi
UPSTREAM="$(git -C "$ROOT" rev-parse --abbrev-ref --symbolic-full-name '@{u}' 2>/dev/null || true)"
if [[ -n "$UPSTREAM" ]]; then
  COUNTS="$(git -C "$ROOT" rev-list --left-right --count "HEAD...$UPSTREAM" 2>/dev/null || true)"
  AHEAD="$(printf '%s' "$COUNTS" | awk '{ print $1 }')"
  BEHIND="$(printf '%s' "$COUNTS" | awk '{ print $2 }')"
  if (( ${BEHIND:-0} > 0 )); then
    fail "local branch is behind $UPSTREAM by $BEHIND commit(s); sync first"
  elif (( ${AHEAD:-0} > 0 )); then
    warn "local branch is ahead of $UPSTREAM by $AHEAD commit(s); expected before release push"
  else
    pass "local branch is in sync with $UPSTREAM"
  fi
else
  warn "no upstream tracking branch configured"
fi

# POM metadata / release profile ---------------------------------------------
if [[ ! -f "$POM" ]]; then
  fail "POM not found: $POM"
else
  pass "POM found"
  POM_INFO=()
  while IFS= read -r line; do
    POM_INFO+=("$line")
  done < <(python3 - "$POM" "$PROFILE" <<'PY'
import sys
import xml.etree.ElementTree as ET
pom, profile_id = sys.argv[1], sys.argv[2]
ns = {'m':'http://maven.apache.org/POM/4.0.0'}
root = ET.parse(pom).getroot()
def local(tag): return tag.split('}')[-1]
def child(e, name): return next((c for c in e if local(c.tag)==name), None)
def text(e, path):
    n=e
    for part in path.split('/'):
        n=child(n,part)
        if n is None: return ''
    return (n.text or '').strip()
version=text(root,'version')
group=text(root,'groupId')
artifact=text(root,'artifactId')
print(version or '__MISSING__')
print(group or '__MISSING__')
print(artifact or '__MISSING__')
prof=next((p for p in root.findall('.//m:profile',ns) if text(p,'id')==profile_id), None)
print('yes' if prof is not None else 'no')
server=''
if prof is not None:
    for e in prof.iter():
        if local(e.tag)=='publishingServerId' and e.text: server=e.text.strip()
plugins=[text(p,'artifactId') for p in prof.findall('.//m:plugin',ns)] if prof is not None else []
print(server or '__MISSING__')
for wanted in ['maven-source-plugin','maven-javadoc-plugin','maven-gpg-plugin','central-publishing-maven-plugin','maven-shade-plugin']:
    print(wanted if wanted in plugins else 'MISSING-'+wanted)
PY
)
  POM_VERSION="${POM_INFO[0]:-}"
  GROUP_ID="${POM_INFO[1]:-}"
  ARTIFACT_ID="${POM_INFO[2]:-}"
  [[ -n "$VERSION" ]] || VERSION="$POM_VERSION"
  pass "POM coordinates: ${GROUP_ID}:${ARTIFACT_ID}:${POM_VERSION}"
  [[ "$POM_VERSION" != "__MISSING__" && -n "$POM_VERSION" ]] && pass "project version: $POM_VERSION" || fail "cannot read project version from POM"
  [[ "${POM_INFO[3]:-}" == "yes" ]] && pass "release profile found: $PROFILE" || fail "release profile not found: $PROFILE"
  [[ -n "$SERVER_ID" ]] || SERVER_ID="${POM_INFO[4]:-}"
  [[ "$SERVER_ID" != "__MISSING__" && -n "$SERVER_ID" ]] && pass "publishingServerId from POM: $SERVER_ID" || fail "publishingServerId missing in profile"
  for plugin in "${POM_INFO[@]:5}"; do
    case "$plugin" in
      MISSING-*) fail "release profile missing plugin: ${plugin#MISSING-}" ;;
      *) pass "release profile plugin present: $plugin" ;;
    esac
  done
fi
if [[ -n "${POM_VERSION:-}" && -n "$VERSION" && "$VERSION" != "$POM_VERSION" ]]; then
  fail "expected version $VERSION does not match POM version $POM_VERSION"
fi

# settings.xml server id (existence only; never print credentials) ------------
if [[ -n "${SERVER_ID:-}" && "$SERVER_ID" != "__MISSING__" ]]; then
  if [[ -f "$SETTINGS" ]]; then
    HAS_SERVER="$(python3 - "$SETTINGS" "$SERVER_ID" <<'PY'
import sys, xml.etree.ElementTree as ET
path, wanted = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
def local(tag): return tag.split('}')[-1]
found=False
for server in root.iter():
    if local(server.tag) != 'server': continue
    sid = next((c.text.strip() for c in server if local(c.tag)=='id' and c.text), '')
    if sid == wanted:
        found=True
        break
print('yes' if found else 'no')
PY
)"
    if [[ "$HAS_SERVER" == "yes" ]]; then
      pass "settings.xml contains server id '$SERVER_ID' (content not read)"
    else
      if [[ "$PHASE" == "publish" ]]; then fail "server id '$SERVER_ID' not found in $SETTINGS"; else warn "server id '$SERVER_ID' not found in $SETTINGS (required for publish)"; fi
    fi
  else
    if [[ "$PHASE" == "publish" ]]; then fail "settings.xml not found: $SETTINGS"; else warn "settings.xml not found: $SETTINGS (required for publish)"; fi
  fi
fi

# GPG (metadata only) ---------------------------------------------------------
GPG_ERR="$(mktemp)"
SEC_COUNT="$(gpg --list-secret-keys --with-colons 2>"$GPG_ERR" | grep -c '^sec:' || true)"
if [[ "$SEC_COUNT" -eq 0 ]]; then
  DETAIL="$(head -n 1 "$GPG_ERR" || true)"
  if [[ "$PHASE" == "publish" ]]; then fail "no readable GPG secret key found${DETAIL:+: $DETAIL}"; else warn "no readable GPG secret key found (required for publish)${DETAIL:+: $DETAIL}"; fi
elif [[ "$SEC_COUNT" -gt 1 ]]; then
  warn "multiple GPG secret keys found ($SEC_COUNT); pass -Dgpg.keyname=<keyId> explicitly"
  pass "GPG secret keyring readable"
else
  pass "GPG secret key available"
fi
rm -f "$GPG_ERR"

# Java / Maven ----------------------------------------------------------------
if command -v java >/dev/null 2>&1; then
  JAVA_VER="$(java -version 2>&1 | awk -F'"' '/version/ { print $2; exit }')"
  JAVA_MAJOR="${JAVA_VER%%.*}"
  if [[ "$JAVA_MAJOR" == "1" ]]; then JAVA_REST="${JAVA_VER#1.}"; JAVA_MAJOR="${JAVA_REST%%.*}"; fi
  if [[ -n "$JAVA_MAJOR" ]] && (( JAVA_MAJOR >= 17 )); then pass "Java version: $JAVA_VER"; else fail "Java 17+ required for release tooling, found: ${JAVA_VER:-unknown}"; fi
fi
if command -v mvn >/dev/null 2>&1; then
  MVN_VER="$(mvn -v 2>/dev/null | awk '/Apache Maven/ { print $3; exit }')"
  MVN_MAJOR="${MVN_VER%%.*}"; MVN_REST="${MVN_VER#*.}"; MVN_MINOR="${MVN_REST%%.*}"
  if [[ -n "$MVN_MAJOR" ]] && (( MVN_MAJOR > 3 || (MVN_MAJOR == 3 && MVN_MINOR >= 9) )); then pass "Maven version: $MVN_VER"; else fail "Maven 3.9+ required, found: ${MVN_VER:-unknown}"; fi
fi

# Release state ---------------------------------------------------------------
if [[ "$PHASE" == "publish" ]]; then
  if [[ "${POM_VERSION:-}" == *-SNAPSHOT ]]; then
    fail "phase 'publish' requires a non-SNAPSHOT version, found: $POM_VERSION"
  else
    pass "release version is not a SNAPSHOT: $POM_VERSION"
  fi
  if [[ -n "$VERSION" && "$VERSION" != "$POM_VERSION" ]]; then
    fail "expected version $VERSION differs from POM $POM_VERSION"
  fi
  TAG="${TAG_PREFIX}${POM_VERSION}"
  if git -C "$ROOT" rev-parse -q --verify "refs/tags/$TAG" >/dev/null 2>&1; then
    TAG_COMMIT="$(git -C "$ROOT" rev-list -n 1 "refs/tags/$TAG")"
    HEAD_COMMIT="$(git -C "$ROOT" rev-parse HEAD)"
    if [[ "$TAG_COMMIT" == "$HEAD_COMMIT" ]]; then
      pass "tag $TAG points at HEAD"
    elif [[ "$ALLOW_TAG_ANCESTOR" -eq 1 ]] && git -C "$ROOT" merge-base --is-ancestor "$TAG_COMMIT" "$HEAD_COMMIT" 2>/dev/null; then
      warn "tag $TAG points to an ancestor of HEAD (immutable pre-release-metadata tag allowed by --allow-tag-ancestor)"
    else
      fail "tag $TAG does not point at HEAD (${TAG_COMMIT:0:7} != ${HEAD_COMMIT:0:7})"
    fi
  else
    fail "tag $TAG not found"
  fi
else
  pass "phase 'any': no publish-state assertion"
fi

echo
echo "=== Summary ==="
echo "coordinates: ${GROUP_ID:-unknown}:${ARTIFACT_ID:-unknown}:${VERSION:-unknown}"
echo "profile:     ${PROFILE:-unknown}"
echo "server id:   ${SERVER_ID:-unknown}"
echo "tag:         ${TAG_PREFIX}${VERSION:-unknown}"
if [[ "$FAIL" -eq 0 ]]; then
  echo "result:      PASS"
  exit 0
fi
echo "result:      FAIL"
exit 1
