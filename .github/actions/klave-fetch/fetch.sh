#!/usr/bin/env bash
# klave-fetch: reads secrets from a klave server with the job's GitHub OIDC token (docs/api.md section 7), masks every
# value, then exports text secrets as environment variables and writes file secrets under $RUNNER_TEMP/klave/<random>/.
# Everything arrives through environment variables; nothing in here is built from workflow expressions. Needs bash
# 3.2+, curl, jq, base64, iconv and od.
#
# A copy: klave, the maintainer's secrets vault, is a private repository, and GitHub shares a private repository's
# actions with no public one. Change it there first.
#
#   KLAVE_SERVER_URL KLAVE_SECRETS KLAVE_EXPORT KLAVE_CLEANUP
#
# From the runner: ACTIONS_ID_TOKEN_REQUEST_URL, ACTIONS_ID_TOKEN_REQUEST_TOKEN, RUNNER_TEMP, GITHUB_ENV, GITHUB_OUTPUT,
# GITHUB_STEP_SUMMARY.
# Tuning (the defaults suit CI; the tests lower them): KLAVE_RETRY_DELAY (seconds, 2), KLAVE_MAX_ATTEMPTS (4),
# KLAVE_MAX_WAIT (the longest wait between attempts, 60).
#
# Where secrets live: the bearer only in a header file (curl -H @file), the answer and the decoded text values only in
# a umask 077 folder inside $RUNNER_TEMP that the EXIT trap removes. No value or token is ever an argument of a
# program, and xtrace is switched off first, so neither reaches a process list or a `set -x` log.
set +x
set -euo pipefail
umask 077

# Workflow-command data: % first, then CR and LF (the runner's escaping rules).
esc() {
  local s=$1
  s=${s//'%'/'%25'}
  s=${s//$'\r'/'%0D'}
  s=${s//$'\n'/'%0A'}
  printf '%s' "$s"
}
err() { printf '::error::%s\n' "$(esc "$*")"; }
# Every string the server (or curl) supplies goes through this before it is printed: control characters (so CR and LF,
# which could start a workflow command on a line of its own) are dropped, and it is cut to 300 bytes.
clean() { printf '%s' "$1" | LC_ALL=C tr -d '\000-\037\177' | head -c 300; }
die() { err "$*"; exit 1; }
lower() { printf '%s' "$1" | tr '[:upper:]' '[:lower:]'; }
trim() { local v=$1; v=${v#"${v%%[![:space:]]*}"}; v=${v%"${v##*[![:space:]]}"}; printf '%s' "$v"; }

for tool in jq curl base64 iconv od; do
  command -v "$tool" >/dev/null 2>&1 || die "klave-fetch needs $tool on the runner's PATH (preinstalled on GitHub-hosted runners; install it on a self-hosted one)."
done

SERVER=$(trim "${KLAVE_SERVER_URL:-}")
EXPORT=$(lower "$(trim "${KLAVE_EXPORT:-true}")")
CLEANUP=$(lower "$(trim "${KLAVE_CLEANUP:-false}")")
RETRY_DELAY=${KLAVE_RETRY_DELAY:-2}
MAX_ATTEMPTS=${KLAVE_MAX_ATTEMPTS:-4}
MAX_WAIT=${KLAVE_MAX_WAIT:-60}
OUT_FILE=${GITHUB_OUTPUT:-/dev/null}
SUMMARY_FILE=${GITHUB_STEP_SUMMARY:-/dev/null}
MAX_NAMES=50 # Limits.MAX_NAMES_PER_FETCH
MAX_ENV_BYTES=102400 # under Linux's 128 KiB limit on one NAME=value string (MAX_ARG_STRLEN)

case $EXPORT in true|false) ;; *) die "export must be 'true' or 'false', not '$EXPORT'." ;; esac
case $CLEANUP in true|false) ;; *) die "cleanup must be 'true' or 'false', not '$CLEANUP'." ;; esac

case ${RUNNER_TEMP:-} in
  /?*) ;;
  *) die "RUNNER_TEMP is not an absolute path; klave-fetch must run in a GitHub Actions job." ;;
esac
ROOT=${RUNNER_TEMP%/}/klave

# ---- cleanup: true -------------------------------------------------------------------------------------------------

if [ "$CLEANUP" = true ]; then
  if [ -e "$ROOT" ]; then
    rm -rf "$ROOT"
    echo "Removed $ROOT and every file secret this job fetched."
  else
    echo "Nothing to remove: $ROOT does not exist."
  fi
  exit 0
fi

# ---- inputs ----------------------------------------------------------------------------------------------------------

[ -n "$SERVER" ] || die "server-url is required."
SERVER=${SERVER%/}
# The origin only: the token's audience is <server-url>/api/v1/ci and must equal klave's KLAVE_PUBLIC_URL plus that path.
# Plain http only to this machine (the tests), by the exact host.
HTTPS_ORIGIN='^https://[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?(:[0-9]{1,5})?$'
LOCAL_ORIGIN='^http://(localhost|127\.0\.0\.1|\[::1\])(:[0-9]{1,5})?$'
if [[ ! $SERVER =~ $HTTPS_ORIGIN ]] && [[ ! $SERVER =~ $LOCAL_ORIGIN ]]; then
  die "server-url '$SERVER' must be klave's https:// origin with no path, such as https://klave.example.com (plain http only for localhost, 127.0.0.1 and [::1])."
fi

NAME_RE='^[A-Za-z_][A-Za-z0-9_]*$'
PART='[a-z0-9]([a-z0-9._-]{0,62}[a-z0-9])?'
PATH_RE="^$PART/$PART\$"

# The variable a file secret's path is exported as: Validation.envNameFor's rule applied to the file name
# (release.jks -> RELEASE_JKS), so the generated workflow step's file:<fileName> lines work as they are.
env_name_for() {
  local n
  n=$(printf '%s' "$1" | tr '[:lower:]' '[:upper:]' | LC_ALL=C tr -c 'A-Z0-9' '_')
  case $n in [0-9]*) n=_$n ;; esac
  printf '%s' "$n"
}

# Names a later step's shell, linker or runner reads: exporting a secret into one would change how they run.
reserved_name() {
  case $1 in
    GITHUB_*|RUNNER_*|ACTIONS_*|LD_*|DYLD_*|PATH|HOME|NODE_OPTIONS|BASH_ENV|ENV|IFS|SHELLOPTS|BASHOPTS|PS4|CDPATH) return 0 ;;
  esac
  return 1
}

E_KIND=() # env | file
E_NAME=() # the exported variable
E_FILE=() # file entries: the file name
E_PATH=() # project/name
U_PATH=() # distinct paths, in order: what is sent
SEEN_NAMES=$'\n'
SEEN_FILES=$'\n'
HAS_FILES=false
BAD=0
bad() { err "secrets: $*"; BAD=1; }

lineno=0
while IFS= read -r raw || [ -n "$raw" ]; do
  lineno=$((lineno + 1))
  line=$(trim "$raw")
  case $line in ''|'#'*) continue ;; esac
  # A trailing comment after blank space.
  line=$(trim "$(printf '%s' "$line" | sed -E 's/[[:space:]]+#.*$//')")
  case $line in
    *=*) ;;
    *) bad "line $lineno: '$line' is not NAME=project/name or file:NAME=project/name"; continue ;;
  esac
  # A path never holds '=', so the last one splits.
  left=$(trim "${line%=*}")
  path=$(trim "${line##*=}")
  if [[ ! $path =~ $PATH_RE ]]; then
    bad "line $lineno: '$path' is not a secret path (project/name, lowercase letters, digits, '.', '_' and '-')"
    continue
  fi
  case $left in
    file:*)
      kind="file"
      file=$(trim "${left#file:}")
      if [ -z "$file" ] || [ "$file" = . ] || [ "$file" = .. ] || [ "${#file}" -gt 255 ]; then
        bad "line $lineno: '$file' is not a file name"; continue
      fi
      case $file in
        */*|*\\*|*[[:cntrl:]]*) bad "line $lineno: '$file' is not a file name (no '/', '\\' or control characters)"; continue ;;
      esac
      lc=$(lower "$file")
      case $SEEN_FILES in
        *$'\n'"$lc"$'\n'*) bad "line $lineno: the file name '$file' is used twice (ignoring case)"; continue ;;
      esac
      SEEN_FILES=$SEEN_FILES$lc$'\n'
      HAS_FILES=true
      name=$(env_name_for "$file")
      ;;
    *)
      kind="env"
      file=
      name=$left
      if [[ ! $name =~ $NAME_RE ]]; then
        bad "line $lineno: '$name' is not an environment variable name (letters, digits and '_', not starting with a digit)"; continue
      fi
      ;;
  esac
  if reserved_name "$name"; then
    bad "line $lineno: '$name' is reserved (GITHUB_*, RUNNER_*, ACTIONS_*, LD_*, DYLD_*, PATH, HOME, NODE_OPTIONS, BASH_ENV, ENV, IFS, SHELLOPTS, BASHOPTS, PS4, CDPATH); choose another name"
    continue
  fi
  case $SEEN_NAMES in
    *$'\n'"$name"$'\n'*) bad "line $lineno: '$name' is set twice (a file:NAME line exports its path as $name)"; continue ;;
  esac
  SEEN_NAMES=$SEEN_NAMES$name$'\n'
  E_KIND+=("$kind"); E_NAME+=("$name"); E_FILE+=("$file"); E_PATH+=("$path")
  dup=false
  for p in ${U_PATH[@]+"${U_PATH[@]}"}; do [ "$p" != "$path" ] || dup=true; done
  [ "$dup" = true ] || U_PATH+=("$path")
done <<EOF_SECRETS
${KLAVE_SECRETS:-}
EOF_SECRETS

[ "$BAD" -eq 0 ] || die "The secrets input has the problems above; nothing was fetched."
COUNT=${#E_NAME[@]}
[ "$COUNT" -gt 0 ] || die "secrets is empty: give one line per secret, NAME=project/name or file:NAME=project/name."
[ "${#U_PATH[@]}" -le "$MAX_NAMES" ] || die "secrets names ${#U_PATH[@]} different secrets; klave answers at most $MAX_NAMES per request."
if [ "$EXPORT" = true ] && [ -z "${GITHUB_ENV:-}" ]; then
  die "GITHUB_ENV is not set; klave-fetch must run in a GitHub Actions job (or set export: false)."
fi
if [ -z "${ACTIONS_ID_TOKEN_REQUEST_URL:-}" ] || [ -z "${ACTIONS_ID_TOKEN_REQUEST_TOKEN:-}" ]; then
  die "No GitHub OIDC token available: add 'permissions: id-token: write' to the job (and keep 'contents: read')."
fi

# ---- scratch space ---------------------------------------------------------------------------------------------------

WORK=$(mktemp -d "${RUNNER_TEMP%/}/klave-fetch.XXXXXX")
DIR=
COMMITTED=false
on_exit() {
  rm -rf "$WORK"
  if [ "$COMMITTED" != true ] && [ -n "$DIR" ]; then rm -rf "$DIR"; fi
}
trap on_exit EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
RESP=$WORK/resp
HDRS=$WORK/headers
ERRF=$WORK/curl.err
HTTP_CODE=000

# ---- HTTP ------------------------------------------------------------------------------------------------------------

# request METHOD URL HEADER_FILE [curl args...]: one attempt. Body in $RESP, response headers in $HDRS, status in
# $HTTP_CODE (000 when curl itself failed). Redirects are not followed.
request() {
  local method=$1 url=$2 hdr=$3 rc=0
  shift 3
  : > "$RESP"
  : > "$HDRS"
  # -q first: no ~/.curlrc on the runner can add a trace file, --insecure, a proxy or a header.
  HTTP_CODE=$(curl -q -sS --proto '=https,http' -o "$RESP" -D "$HDRS" -w '%{http_code}' --connect-timeout 20 --max-time 120 \
    -X "$method" -H "@$hdr" "$@" "$url" 2>"$ERRF") || rc=$?
  [ "$rc" -eq 0 ] || HTTP_CODE=000
}

transient() { case $HTTP_CODE in 000|429|5??) return 0 ;; *) return 1 ;; esac; }

# The wait before attempt $1 + 1: the answer's Retry-After (seconds) when it has one, else 2, 4, 8... times
# KLAVE_RETRY_DELAY; never more than KLAVE_MAX_WAIT.
wait_for() {
  local attempt=$1 after delay
  after=$(tr -d '\r' < "$HDRS" | sed -n -E 's/^[Rr][Ee][Tt][Rr][Yy]-[Aa][Ff][Tt][Ee][Rr]:[[:space:]]*([0-9]{1,6})[[:space:]]*$/\1/p' | tail -n 1)
  if [ -n "$after" ]; then delay=$((10#$after)); else delay=$((RETRY_DELAY * (1 << (attempt - 1)))); fi
  [ "$delay" -le "$MAX_WAIT" ] || delay=$MAX_WAIT
  printf '%s' "$delay"
}

# One-line fixes for klave's refusals (README, Troubleshooting).
hint() {
  case $1 in
    UNAUTHORIZED) echo "klave did not accept the OIDC token: server-url must be klave's public URL exactly (the audience is $SERVER/api/v1/ci), and a token is good for one request." ;;
    GRANT_NOT_FOUND) echo "No enabled grant with this repository's numeric id covers every requested secret, or one does not exist, is deleted or expired: check the grant (its repository id) and the audit log in klave's web admin (it records which)." ;;
    REF_NOT_ALLOWED) echo "A grant names this repository but none admits this ref, workflow file or environment: run from an allowed ref (default refs/tags/v*) and workflow (default release.yml), or edit the grant." ;;
    VAULT_SEALED) echo "The vault is sealed: its owner has to unseal it." ;;
    DATABASE_UNAVAILABLE) echo "klave cannot reach its database." ;;
    RATE_LIMITED) echo "Too many refused fetches from this runner's address in a minute: fix the refusal above, then re-run after a minute." ;;
    BAD_REQUEST|VALIDATION_FAILED|PAYLOAD_TOO_LARGE|UNSUPPORTED_MEDIA_TYPE) echo "The action and the server disagree on the request: pin the action to the commit of the klave release the server runs." ;;
    INTERNAL) echo "klave failed; its log, and the audit log's ci_fetch event, say why (a stored value that fails its integrity check is one cause)." ;;
    *) echo "See the klave-fetch README, Troubleshooting." ;;
  esac
}

# Prints the last answer's failure as an annotation and exits. The body is read only for its code and message.
die_api() {
  local what=$1 code msg loc
  if [ "$HTTP_CODE" = 000 ]; then
    die "$what: network error: $(clean "$(tr '\n' ' ' < "$ERRF")")"
  fi
  # An ApiError: a code of capitals and underscores (ErrorCode's names), a message that is a string.
  code=$(jq -j 'if type == "object" and (.code | type) == "string" and (.code | test("^[A-Z][A-Z_]{0,39}$"))
    and ((.message // "") | type) == "string" then .code else empty end' "$RESP" 2>/dev/null || true)
  if [ -n "$code" ]; then
    msg=$(clean "$(jq -j '.message // ""' "$RESP" 2>/dev/null || true)")
    die "$what: HTTP $HTTP_CODE $code: $msg. $(hint "$code")"
  fi
  loc=$(clean "$(tr -d '\r' < "$HDRS" | sed -n -E 's/^[Ll]ocation:[[:space:]]*([a-z]+:\/\/[A-Za-z0-9.:-]*).*$/\1/p' | tail -n 1)")
  die "$what: HTTP $HTTP_CODE${loc:+ redirecting to $loc}, which is not an answer from klave. Check server-url, and what stands in front of the server."
}

# ---- the request -----------------------------------------------------------------------------------------------------

printf '%s\n' "${U_PATH[@]}" | jq -R . | jq -cs '{secrets: .}' > "$WORK/request.json"
printf '%s\n' "${U_PATH[@]}" | jq -R . | jq -cs . > "$WORK/paths.json"
AUDIENCE=$SERVER/api/v1/ci

printf '::add-mask::%s\n' "$(esc "$ACTIONS_ID_TOKEN_REQUEST_TOKEN")"
( umask 077; printf 'Authorization: Bearer %s\n' "$ACTIONS_ID_TOKEN_REQUEST_TOKEN" > "$WORK/hdr.oidc" )

# A new OIDC token for every fetch attempt: klave accepts a token's jti once, and spends it before it can fail (a sealed
# vault, a dropped answer), so a retry with the same token would only be told it was used.
new_token() {
  local attempt=1 delay
  while :; do
    request GET "$ACTIONS_ID_TOKEN_REQUEST_URL" "$WORK/hdr.oidc" -G --data-urlencode "audience=$AUDIENCE"
    transient || break
    [ "$attempt" -lt "$MAX_ATTEMPTS" ] || break
    delay=$(wait_for "$attempt")
    echo "  getting the OIDC token: attempt $attempt failed ($HTTP_CODE), retrying in ${delay}s"
    sleep "$delay"
    attempt=$((attempt + 1))
  done
  case $HTTP_CODE in 2??) ;; *) die_api "Could not get a GitHub OIDC token" ;; esac
  jq -e '(.value | type) == "string" and (.value | length) > 0 and (.value | test("[\\s]") | not)' "$RESP" >/dev/null 2>&1 ||
    die "GitHub returned no usable OIDC token."
  jq -r '"::add-mask::" + .value' "$RESP"
  jq -r '"Authorization: Bearer " + .value' "$RESP" > "$WORK/hdr.jwt"
  : > "$RESP"
}

echo "Fetching ${#U_PATH[@]} secret(s) from $SERVER for ${#E_NAME[@]} name(s)"
attempt=1
while :; do
  new_token
  request POST "$SERVER/api/v1/ci/fetch" "$WORK/hdr.jwt" \
    -H 'Content-Type: application/json' -H 'Accept: application/json' --data-binary "@$WORK/request.json"
  rm -f "$WORK/hdr.jwt"
  transient || break
  [ "$attempt" -lt "$MAX_ATTEMPTS" ] || break
  delay=$(wait_for "$attempt")
  echo "  attempt $attempt failed ($HTTP_CODE), retrying in ${delay}s with a new token"
  sleep "$delay"
  attempt=$((attempt + 1))
done
[ "$HTTP_CODE" = 200 ] || die_api "klave refused the fetch"

# The answer is checked whole before anything of it is printed or used (CiFetchResponse, docs/api.md section 7): an
# object whose secrets are exactly the requested paths, each once, each with a known kind, a whole version of at least
# 1, a fileName that is absent or a plain string, and a value in standard padded base64. Unknown extra fields are
# ignored, as KlaveJson ignores them. Anything else refuses the whole answer, with no detail from it.
jq -e --slurpfile want "$WORK/paths.json" '
  type == "object"
  and (.secrets | type) == "array"
  and (.secrets | length) == ($want[0] | length)
  and all(.secrets[]; type == "object")
  and ([.secrets[].path] | sort) == ($want[0] | sort)
  and all(.secrets[];
    (.path | type) == "string"
    and (.kind == "text" or .kind == "file")
    and (.version | type) == "number" and .version == (.version | floor) and .version >= 1 and .version < 1000000000
    and (.fileName == null or ((.fileName | type) == "string" and (.fileName | test("^[^[:cntrl:]/\\\\]{1,255}$"))))
    and (.valueBase64 | type) == "string"
    and (.valueBase64 | length) > 0 and (.valueBase64 | length) % 4 == 0
    and (.valueBase64 | test("^[A-Za-z0-9+/]*={0,2}$")))
' "$RESP" >/dev/null 2>&1 || die "klave answered 200, but not with exactly the requested secrets in the expected form; nothing was exported. Pin the action to the klave release the server runs."

# ---- masks, before anything else -------------------------------------------------------------------------------------

# Every value's base64 form, straight from the answer.
jq -r '.secrets[] | "::add-mask::" + .valueBase64' "$RESP"

# idx PATH: the answer's index of PATH.
idx() { jq -r --arg p "$1" '[.secrets[].path] | index($p)' "$RESP"; }

# decode PATH FILE: the value's bytes, straight from the answer into FILE (binary-safe, never through a variable).
decode() {
  local i
  i=$(idx "$1")
  jq -j --argjson i "$i" '.secrets[$i].valueBase64' "$RESP" | base64 --decode > "$2" ||
    die "$1: klave's value is not valid base64; nothing was exported."
}

# Text for an environment variable: valid UTF-8 and no NUL byte (a variable cannot hold one).
is_text() {
  iconv -f UTF-8 -t UTF-8 < "$1" > /dev/null 2>&1 || return 1
  [ "$(LC_ALL=C tr -d '\000' < "$1" | wc -c | tr -d ' ')" = "$(wc -c < "$1" | tr -d ' ')" ]
}

# mask_text FILE: the whole value, every line that is not blank (with and without a CR before its LF, and trimmed), and
# the JSON-escaped form that the values output carries; each escaped as workflow-command data.
mask_text() {
  jq -rn --rawfile v "$1" '
    def esc: gsub("%"; "%25") | gsub("\r"; "%0D") | gsub("\n"; "%0A");
    def lines: $v | split("\n")[];
    [ $v,
      lines,
      (lines | sub("\r$"; "")),
      (lines | sub("^\\s+"; "") | sub("\\s+$"; "")),
      ($v | tojson | .[1:-1])
    ] | map(select(test("\\S"))) | unique | .[] | "::add-mask::" + esc
  '
}

if [ "$HAS_FILES" = true ]; then
  mkdir -p "$ROOT"
  chmod 700 "$ROOT"
  DIR=$(mktemp -d "$ROOT/XXXXXXXXXX")
fi

TEXT_BAD=0
k=0
while [ "$k" -lt "$COUNT" ]; do
  if [ "${E_KIND[$k]}" = file ]; then
    f=$DIR/${E_FILE[$k]}
  else
    f=$WORK/val.$k
  fi
  decode "${E_PATH[$k]}" "$f"
  chmod 600 "$f"
  if is_text "$f"; then
    mask_text "$f"
    if [ "${E_KIND[$k]}" = env ] && [ "$(wc -c < "$f" | tr -d ' ')" -gt "$MAX_ENV_BYTES" ]; then
      err "secrets: ${E_NAME[$k]}=${E_PATH[$k]} is larger than 100 KiB; Linux refuses to start a program whose environment holds one variable of 128 KiB. Use file:NAME=${E_PATH[$k]}."
      TEXT_BAD=1
    fi
  elif [ "${E_KIND[$k]}" = env ]; then
    err "secrets: ${E_NAME[$k]}=${E_PATH[$k]} asks for an environment variable, but the value is not text (UTF-8 without NUL bytes). Use file:NAME=${E_PATH[$k]} for binary data."
    TEXT_BAD=1
  fi
  k=$((k + 1))
done
[ "$TEXT_BAD" -eq 0 ] || die "Nothing was exported."
echo "Masked every value. Exporting:"

# ---- export ----------------------------------------------------------------------------------------------------------

# A heredoc delimiter that occurs in none of the texts given (files), from 128 random bits.
delimiter() {
  local d f clash tries=0
  while :; do
    d=KLAVE_EOF_$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')
    clash=false
    for f in "$@"; do
      if LC_ALL=C grep -qF -- "$d" "$f"; then clash=true; fi
    done
    [ "$clash" = true ] || break
    tries=$((tries + 1))
    [ "$tries" -lt 5 ] || die "Could not find a heredoc delimiter absent from the values."
  done
  printf '%s' "$d"
}

# put NAME FILE >> target: NAME<<D, the file's bytes, LF, D. The runner keeps everything between the header line and
# the LF before the delimiter, so a value with or without a final newline comes back as it was.
put() {
  local d
  d=$(delimiter "$2")
  printf '%s<<%s\n' "$1" "$d"
  cat "$2"
  printf '\n%s\n' "$d"
}

ENV_OUT=$WORK/env
OUTPUTS=$WORK/outputs
: > "$ENV_OUT"
: > "$OUTPUTS"
printf '{}' > "$WORK/files.json"
printf '{}' > "$WORK/values.json"
k=0
while [ "$k" -lt "$COUNT" ]; do
  name=${E_NAME[$k]}
  path=${E_PATH[$k]}
  version=$(clean "$(jq -r --argjson i "$(idx "$path")" '.secrets[$i].version | tostring' "$RESP")")
  if [ "${E_KIND[$k]}" = file ]; then
    target=$DIR/${E_FILE[$k]}
    printf '%s' "$target" > "$WORK/path.$k"
    [ "$EXPORT" = false ] || put "$name" "$WORK/path.$k" >> "$ENV_OUT"
    jq -c --arg k "$name" --arg p "$target" '. + {($k): $p}' "$WORK/files.json" > "$WORK/files.next"
    mv "$WORK/files.next" "$WORK/files.json"
    line="$path v$version -> file $target"
    [ "$EXPORT" = false ] || line="$line, its path in $name"
  else
    if [ "$EXPORT" = true ]; then
      put "$name" "$WORK/val.$k" >> "$ENV_OUT"
      line="$path v$version -> $name"
    else
      jq -c --arg k "$name" --rawfile v "$WORK/val.$k" '. + {($k): $v}' "$WORK/values.json" > "$WORK/values.next"
      mv "$WORK/values.next" "$WORK/values.json"
      line="$path v$version -> $name in the values output"
    fi
  fi
  echo "  $line"
  printf -- '- %s\n' "$line" >> "$WORK/summary"
  k=$((k + 1))
done

{
  printf 'dir=%s\n' "$DIR"
  printf 'count=%s\n' "$COUNT"
  put files "$WORK/files.json"
  if [ "$EXPORT" = false ]; then put values "$WORK/values.json"; fi
} >> "$OUTPUTS"

if [ "$EXPORT" = true ]; then
  cat "$ENV_OUT" >> "$GITHUB_ENV" 2>/dev/null || die "Could not write GITHUB_ENV ($GITHUB_ENV); nothing was exported."
fi
cat "$OUTPUTS" >> "$OUT_FILE" || die "Could not write GITHUB_OUTPUT."
{
  echo "klave: fetched $COUNT secret(s) from $SERVER"
  cat "$WORK/summary"
} >> "$SUMMARY_FILE" 2>/dev/null || true
COMMITTED=true
echo "Done.${DIR:+ File secrets are in $DIR until the job ends; a later step with cleanup: true removes them sooner.}"
