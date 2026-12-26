#!/usr/bin/env bash
# Uploads one build to an appdist server (docs/api.md section 4). Everything arrives through environment
# variables; nothing in here is ever built from workflow expressions. Needs bash 3.2+, curl and jq.
#
#   APPDIST_SERVER_URL APPDIST_APP APPDIST_FILE APPDIST_PLATFORM APPDIST_GROUPS APPDIST_RELEASE_NOTES
#   APPDIST_RELEASE_NOTES_FILE APPDIST_TOKEN APPDIST_KIND APPDIST_VERSION_NAME APPDIST_VERSION_CODE APPDIST_ABI
#
# Tuning (the defaults suit CI; the tests lower them): APPDIST_RETRY_DELAY (seconds, 2), APPDIST_MAX_ATTEMPTS (4),
# APPDIST_MAX_ROUNDS (3), APPDIST_POLL_INTERVAL (3), APPDIST_POLL_TIMEOUT (600).
#
# A copy: appdist, the maintainer's distribution server, is a private repository, and GitHub shares a private
# repository's actions with no public one. Change it there first.
set -euo pipefail

# Annotation text must not break the workflow-command line.
esc() {
  local s=$1
  s=${s//'%'/'%25'}
  s=${s//$'\r'/'%0D'}
  s=${s//$'\n'/'%0A'}
  printf '%s' "$s"
}
err() { printf '::error::%s\n' "$(esc "$*")"; }
warn() { printf '::warning::%s\n' "$(esc "$*")"; }
die() { err "$*"; exit 1; }

command -v jq >/dev/null 2>&1 || die "appdist-upload needs jq on the runner's PATH (preinstalled on GitHub-hosted runners; install it on a self-hosted one)."
command -v curl >/dev/null 2>&1 || die "appdist-upload needs curl on the runner's PATH."

SERVER=${APPDIST_SERVER_URL:-}
APP=${APPDIST_APP:-}
FILE=${APPDIST_FILE:-}
PLATFORM=$(printf '%s' "${APPDIST_PLATFORM:-android}" | tr '[:upper:]' '[:lower:]')
GROUPS_CSV=${APPDIST_GROUPS:-}
NOTES=${APPDIST_RELEASE_NOTES:-}
NOTES_FILE=${APPDIST_RELEASE_NOTES_FILE:-}
TOKEN=${APPDIST_TOKEN:-}
KIND=${APPDIST_KIND:-}
VERSION_NAME=${APPDIST_VERSION_NAME:-}
VERSION_CODE=${APPDIST_VERSION_CODE:-}
ABI=${APPDIST_ABI:-}

RETRY_DELAY=${APPDIST_RETRY_DELAY:-2}
MAX_ATTEMPTS=${APPDIST_MAX_ATTEMPTS:-4}
MAX_ROUNDS=${APPDIST_MAX_ROUNDS:-3}
POLL_INTERVAL=${APPDIST_POLL_INTERVAL:-3}
POLL_TIMEOUT=${APPDIST_POLL_TIMEOUT:-600}
OUT_FILE=${GITHUB_OUTPUT:-/dev/null}
SUMMARY_FILE=${GITHUB_STEP_SUMMARY:-/dev/null}

# ---- inputs -----------------------------------------------------------------------------------------------

[ -n "$SERVER" ] || die "server-url is required."
[ -n "$APP" ] || die "app is required."
[ -n "$FILE" ] || die "file is required."
[ -f "$FILE" ] || die "file '$FILE' does not exist or is not a regular file."
SERVER=${SERVER%/}
case $PLATFORM in
  android) ;;
  desktop)
    [ -n "$KIND" ] || die "kind (dmg, msi or deb) is required for platform desktop."
    [ -n "$VERSION_NAME" ] || die "version-name is required for platform desktop."
    [ -n "$VERSION_CODE" ] || die "version-code is required for platform desktop."
    ;;
  windowsphone)
    case $KIND in
      ''|appx) ;;
      *) die "kind must be appx (or left out) for platform windowsphone, not '$KIND'." ;;
    esac
    [ -z "$VERSION_NAME$VERSION_CODE" ] || die "version-name and version-code come from the .appx on platform windowsphone: leave them out."
    [ -z "$ABI" ] || die "abi is Android only."
    ;;
  *) die "platform must be 'android', 'desktop' or 'windowsphone', not '$PLATFORM'." ;;
esac
case $VERSION_CODE in
  '') ;;
  *[!0-9]*) die "version-code must be a whole number, not '$VERSION_CODE'." ;;
esac
if [ -n "$NOTES" ] && [ -n "$NOTES_FILE" ]; then
  die "Give release-notes or release-notes-file, not both."
fi
if [ -n "$NOTES_FILE" ]; then
  [ -f "$NOTES_FILE" ] || die "release-notes-file '$NOTES_FILE' does not exist."
  NOTES=$(cat "$NOTES_FILE")
fi
# Plain http only to this machine: the host must be exactly localhost, 127.0.0.1 or [::1] (so not
# http://localhost.example.com, nor http://localhost:x@example.com, whose host is example.com).
LOCAL_HTTP='^http://(localhost|127\.0\.0\.1|\[::1\])(:[0-9]+)?(/.*)?$'
case $SERVER in
  https://*) ;;
  *)
    [[ $SERVER =~ $LOCAL_HTTP ]] ||
      die "server-url '$SERVER' is not https: the token and the build would travel in the clear. Plain http is allowed only for localhost, 127.0.0.1 and [::1]."
    ;;
esac

# ---- scratch space ----------------------------------------------------------------------------------------

WORK=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/appdist.XXXXXX")
cleanup() { rm -rf "$WORK"; }
trap cleanup EXIT
RESP=$WORK/resp
PART=$WORK/part
ERRF=$WORK/curl.err
INIT_HDR=$WORK/hdr.init
UPLOAD_HDR=$WORK/hdr.upload
HTTP_CODE=000

# ---- HTTP -------------------------------------------------------------------------------------------------

# api METHOD URL HEADER_FILE [curl args...]
# Body lands in $RESP, status in $HTTP_CODE (000 when curl itself failed). Network errors, 429 and 5xx are retried
# with exponential backoff; whatever the last attempt gave is left for the caller to judge.
api() {
  local method=$1 url=$2 hdr=$3 attempt=1 rc delay
  shift 3
  while :; do
    : > "$RESP"
    rc=0
    HTTP_CODE=$(curl -sS -o "$RESP" -w '%{http_code}' --connect-timeout 30 --max-time 900 \
      -X "$method" -H "@$hdr" "$@" "$url" 2>"$ERRF") || rc=$?
    [ "$rc" -eq 0 ] || HTTP_CODE=000
    case $HTTP_CODE in
      000|429|5??) ;;
      *) return 0 ;;
    esac
    [ "$attempt" -lt "$MAX_ATTEMPTS" ] || return 0
    delay=$((RETRY_DELAY * (1 << (attempt - 1))))
    [ "$delay" -le 30 ] || delay=30
    echo "  attempt $attempt failed ($HTTP_CODE), retrying in ${delay}s"
    sleep "$delay"
    attempt=$((attempt + 1))
  done
}

is_ok() { case $HTTP_CODE in 2??) return 0 ;; *) return 1 ;; esac; }
is_transient() { case $HTTP_CODE in 000|429|5??) return 0 ;; *) return 1 ;; esac; }

# Prints the failure of the last request as an annotation and exits.
die_api() {
  local what=$1 code msg
  if [ "$HTTP_CODE" = 000 ]; then
    die "$what: network error: $(tr '\n' ' ' < "$ERRF")"
  fi
  code=$(jq -r '.code // empty' "$RESP" 2>/dev/null || true)
  msg=$(jq -r '.message // empty' "$RESP" 2>/dev/null || true)
  if [ -z "$code" ]; then
    msg=$(head -c 300 "$RESP" | tr '\n' ' ')
    code=HTTP_$HTTP_CODE
  fi
  die "$what: HTTP $HTTP_CODE $code: $msg"
}

# ---- credentials ------------------------------------------------------------------------------------------

write_header() { # file token
  ( umask 077; printf 'Authorization: Bearer %s\n' "$2" > "$1" )
}

if [ -n "$TOKEN" ]; then
  echo "::add-mask::$TOKEN"
  write_header "$INIT_HDR" "$TOKEN"
else
  if [ -z "${ACTIONS_ID_TOKEN_REQUEST_URL:-}" ] || [ -z "${ACTIONS_ID_TOKEN_REQUEST_TOKEN:-}" ]; then
    die "No token given and no OIDC token available: add 'permissions: id-token: write' to the job, or pass 'token'."
  fi
  echo "::add-mask::$ACTIONS_ID_TOKEN_REQUEST_TOKEN"
  write_header "$WORK/hdr.oidc" "$ACTIONS_ID_TOKEN_REQUEST_TOKEN"
  api GET "$ACTIONS_ID_TOKEN_REQUEST_URL" "$WORK/hdr.oidc" -G --data-urlencode "audience=$SERVER"
  is_ok || die_api "Could not get a GitHub OIDC token"
  JWT=$(jq -r '.value // empty' "$RESP")
  [ -n "$JWT" ] || die "GitHub returned no OIDC token."
  echo "::add-mask::$JWT"
  write_header "$INIT_HDR" "$JWT"
fi

# ---- hash and size ----------------------------------------------------------------------------------------

if command -v sha256sum >/dev/null 2>&1; then
  SHA=$(sha256sum "$FILE" | cut -d' ' -f1)
elif command -v shasum >/dev/null 2>&1; then
  SHA=$(shasum -a 256 "$FILE" | cut -d' ' -f1)
else
  die "Neither sha256sum nor shasum is available."
fi
SIZE=$(wc -c < "$FILE" | tr -d ' ')
[ "$SIZE" -ge 1 ] || die "file '$FILE' is empty."
FILE_NAME=$(basename "$FILE")

# ---- init -------------------------------------------------------------------------------------------------

RUN_URL=
if [ -n "${GITHUB_REPOSITORY:-}" ] && [ -n "${GITHUB_RUN_ID:-}" ]; then
  RUN_URL="${GITHUB_SERVER_URL:-https://github.com}/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID"
fi

jq -n \
  --arg app "$APP" --arg name "$FILE_NAME" --argjson size "$SIZE" --arg sha "$SHA" --arg platform "$PLATFORM" \
  --arg kind "$KIND" --arg abi "$ABI" --arg vname "$VERSION_NAME" --arg vcode "$VERSION_CODE" \
  --arg groups "$GROUPS_CSV" --arg notes "$NOTES" \
  --arg commit "${GITHUB_SHA:-}" --arg branch "${GITHUB_REF_NAME:-}" --arg run "$RUN_URL" '
  ({commit: $commit, branch: $branch, runUrl: $run} | with_entries(select(.value != ""))) as $build
  | {app: $app, fileName: $name, size: $size, sha256: $sha, platform: $platform}
  + (if $kind != "" then {kind: $kind} else {} end)
  + (if $abi != "" then {abi: $abi} else {} end)
  + (if $vname != "" then {versionName: $vname} else {} end)
  + (if $vcode != "" then {versionCode: ($vcode | tonumber)} else {} end)
  + {groups: ($groups | split(",") | map(gsub("^\\s+|\\s+$"; "")) | map(select(. != "")))}
  + (if ($notes | test("\\S")) then {releaseNotes: $notes} else {} end)
  + (if ($build | length) > 0 then {build: $build} else {} end)
' > "$WORK/init.json"

echo "Uploading $FILE_NAME ($SIZE bytes, sha256 $SHA) to $APP on $SERVER"
api POST "$SERVER/api/v1/uploads" "$INIT_HDR" -H 'Content-Type: application/json' --data-binary "@$WORK/init.json"
is_ok || die_api "Could not start the upload"
UPLOAD_ID=$(jq -r '.uploadId // empty' "$RESP")
UPLOAD_TOKEN=$(jq -r '.uploadToken // empty' "$RESP")
PART_SIZE=$(jq -r '.partSize // empty' "$RESP")
PART_COUNT=$(jq -r '.partCount // empty' "$RESP")
if [ -z "$UPLOAD_ID" ] || [ -z "$UPLOAD_TOKEN" ] || [ -z "$PART_SIZE" ] || [ -z "$PART_COUNT" ]; then
  die "The server's answer to the upload init was incomplete."
fi
[ "$PART_SIZE" -ge 1 ] 2>/dev/null || die "The server answered an invalid partSize '$PART_SIZE'."
echo "::add-mask::$UPLOAD_TOKEN"
write_header "$UPLOAD_HDR" "$UPLOAD_TOKEN"
UPLOAD_URL=$SERVER/api/v1/uploads/$UPLOAD_ID

# ---- parts ------------------------------------------------------------------------------------------------

# Cuts part $1 into $PART without reading the rest of the file into memory. tail seeks, head stops early (and
# tail dies of SIGPIPE, which pipefail would report), so the pipeline runs with pipefail off.
cut_part() {
  local n=$1 offset len
  offset=$((n * PART_SIZE))
  len=$((SIZE - offset))
  [ "$len" -le "$PART_SIZE" ] || len=$PART_SIZE
  ( set +o pipefail; tail -c +$((offset + 1)) "$FILE" | head -c "$len" > "$PART" )
  [ "$(wc -c < "$PART" | tr -d ' ')" -eq "$len" ] || die "Could not read part $n from '$FILE'."
  PART_LEN=$len
}

# Returns 0 when the part is stored, 2 when the retries ran out on a transient failure; exits on anything else.
send_part() {
  local n=$1
  cut_part "$n"
  echo "Part $((n + 1))/$PART_COUNT ($PART_LEN bytes)"
  api PUT "$UPLOAD_URL/parts/$n" "$UPLOAD_HDR" -H 'Content-Type: application/octet-stream' -T "$PART"
  if is_ok; then return 0; fi
  if is_transient; then return 2; fi
  die_api "Part $n was refused"
}

fetch_state() {
  api GET "$UPLOAD_URL" "$UPLOAD_HDR"
  case $HTTP_CODE in
    404|410) die "The upload session is gone (HTTP $HTTP_CODE); start the job again." ;;
  esac
  is_ok || die_api "Could not read the upload state"
}

missing=$(seq 0 $((PART_COUNT - 1)))
round=1
while :; do
  failed=0
  for n in $missing; do
    rc=0
    send_part "$n" || rc=$?
    if [ "$rc" -ne 0 ]; then failed=1; break; fi
  done
  [ "$failed" -eq 1 ] || break
  if [ "$round" -ge "$MAX_ROUNDS" ]; then
    die_api "Part upload kept failing after $round rounds"
  fi
  echo "Part upload failed after retries; asking the server what it already holds (round $round of $MAX_ROUNDS)"
  sleep "$RETRY_DELAY"
  fetch_state
  missing=$(jq -r --argjson count "$PART_COUNT" '([range(0; $count)] - [(.receivedParts // [])[].n]) | .[]' "$RESP")
  [ -n "$missing" ] || break
  echo "Missing parts: $(echo "$missing" | tr '\n' ' ')"
  round=$((round + 1))
done

# ---- complete ---------------------------------------------------------------------------------------------

RESULT=$WORK/result.json

# Returns 0 with the finished upload's result in $RESULT, 1 while it is still going; a failed one exits here.
settle_state() { # state JSON in $RESP
  local status
  status=$(jq -r '.status // empty' "$RESP")
  case $status in
    complete)
      jq -e '.result' "$RESP" > "$RESULT" || die "The upload completed but the server sent no result."
      return 0 ;;
    failed)
      HTTP_CODE=422
      jq -c '.error // {}' "$RESP" > "$WORK/err.json"
      cp "$WORK/err.json" "$RESP"
      die_api "The server rejected the upload" ;;
  esac
  return 1
}

poll() {
  local waited=0
  echo "The server is still processing the upload; polling every ${POLL_INTERVAL}s for up to ${POLL_TIMEOUT}s"
  while :; do
    if settle_state; then return 0; fi
    [ "$waited" -lt "$POLL_TIMEOUT" ] || die "Gave up waiting for the server to finish processing after ${POLL_TIMEOUT}s."
    sleep "$POLL_INTERVAL"
    waited=$((waited + POLL_INTERVAL))
    fetch_state
  done
}

echo "Completing the upload"
api POST "$UPLOAD_URL/complete" "$UPLOAD_HDR" -d ''
case $HTTP_CODE in
  200|201) cp "$RESP" "$RESULT" ;;
  202) poll ;;
  409)
    # A retried complete may find the session already past 'open': read what became of it.
    if [ "$(jq -r '.code // empty' "$RESP" 2>/dev/null || true)" = UPLOAD_NOT_OPEN ]; then
      fetch_state
      if ! settle_state; then poll; fi
    else
      die_api "The upload could not be completed"
    fi ;;
  *) die_api "The upload could not be completed" ;;
esac

# ---- outcome ----------------------------------------------------------------------------------------------

field() { jq -r --arg k "$1" '.[$k] // empty | tostring' "$RESULT" | tr -d '\r\n'; }
RELEASE_ID=$(field releaseId)
RELEASE_URL=$(field releaseUrl)
OUT_VERSION_CODE=$(field versionCode)
OUT_VERSION_NAME=$(field versionName)
FORM_FACTOR=$(field formFactor)
DUPLICATE=$(jq -r '.duplicate // false' "$RESULT")

{
  echo "release-id=$RELEASE_ID"
  echo "release-url=$RELEASE_URL"
  echo "version-code=$OUT_VERSION_CODE"
  echo "version-name=$OUT_VERSION_NAME"
  echo "form-factor=$FORM_FACTOR"
  echo "duplicate=$DUPLICATE"
} >> "$OUT_FILE"

NOTE=
if [ "$DUPLICATE" = true ]; then
  echo "This exact file is already in release $RELEASE_ID; nothing changed."
  NOTE=" (already uploaded, unchanged)"
fi
echo "Release $RELEASE_ID: $OUT_VERSION_NAME ($OUT_VERSION_CODE) $RELEASE_URL"
# The server reads it from the APK: a Wear OS APK becomes the version's watch build, beside the phone one.
[ -z "$FORM_FACTOR" ] || echo "Form factor (from the APK's manifest): $FORM_FACTOR"
echo "- appdist: uploaded \`$FILE_NAME\` to \`$APP\` ($PLATFORM${FORM_FACTOR:+, $FORM_FACTOR}) as $OUT_VERSION_NAME ($OUT_VERSION_CODE)$NOTE: $RELEASE_URL" >> "$SUMMARY_FILE"

WARNINGS=$(jq -r '(.warnings // [])[]' "$RESULT")
if [ -n "$WARNINGS" ]; then
  while IFS= read -r w; do warn "appdist: $w"; done <<EOF_WARN
$WARNINGS
EOF_WARN
  die "The upload finished with warnings (see above); failing the step."
fi
