#!/usr/bin/env bash
#
# Prepares a release on main, up to the push, which publishes it:
#
#   1. Sets project.build.outputTimestamp in the root pom.xml to the current UTC time.
#   2. Removes -SNAPSHOT from the version of the release in src/changes/changes.xml, and sets its date
#      to today.
#   3. Runs the checks of the release workflow, then builds and tests with: mvnw clean verify
#   4. Commits "release: Prep <version>", runs the checks again, and tags the commit.
#
# When a step fails, the script takes its changes back, except in a file that got another change meanwhile.
# It pushes nothing. On Windows, run it in Git Bash.
#
# Usage: release-prep.sh [--skip-build]
# Requires: an authenticated gh CLI, git, Python 3.9 or later, and what the build needs.

set -euo pipefail

build=true
case "$*" in
  "") ;;
  --skip-build) build=false ;;
  *)
    echo "Usage: $0 [--skip-build]" >&2
    exit 2
    ;;
esac

fail() {
  echo "ERROR: $1" >&2
  exit 1
}

cd "$(dirname "$0")/.."

# On Windows, python3 can be a stub that only opens the Microsoft Store, so try to run each one.
PYTHON=""
for candidate in python3 python; do
  if "${candidate}" -c 'import sys; sys.exit(sys.version_info < (3, 9))' > /dev/null 2>&1; then
    PYTHON="${candidate}"
    break
  fi
done
[ -n "${PYTHON}" ] || fail "The script needs Python 3.9 or later."
export PYTHON
export REPOSITORY="${REPOSITORY:-dbunit/dbunit-eclipse-plugin}"

[ "$(git branch --show-current)" = main ] || fail "Switch to main first."
git diff --quiet HEAD || fail "The working copy has changes that are not committed."
git fetch --quiet origin main
[ "$(git rev-parse HEAD)" = "$(git rev-parse FETCH_HEAD)" ] || fail "main is not level with main on GitHub."

pom_version="$(./mvnw -B -N -q help:evaluate -Dexpression=project.version -DforceStdout)"
version="${pom_version%-SNAPSHOT}"
[ "${version}" != "${pom_version}" ] || fail "The version of the root pom.xml, ${pom_version}, has no -SNAPSHOT."
tag="eclipse-plugin-${version}"
if git rev-parse --quiet --verify "refs/tags/${tag}" > /dev/null \
    || [ -n "$(git ls-remote --tags origin "refs/tags/${tag}")" ]; then
  fail "The tag ${tag} exists. After a failed release, delete it first, as the Releasing page says."
fi

start="$(git rev-parse HEAD)"
prepared_files=""
prep_commit=none
done=false
# Whether the file is still as this script left it.
is_untouched() {
  [ -z "${prepared_files}" ] || grep -qxF "$(git hash-object "$1")" <<< "${prepared_files}"
}
take_back() {
  if [ "${done}" = false ]; then
    echo "The release is not prepared. Taking back the changes of this script." >&2
    # Only the commit of this script goes away: someone can have made another one in this checkout.
    if [ "$(git rev-parse HEAD)" = "${prep_commit}" ]; then
      git reset --quiet --soft "${start}"
    fi
    for file in pom.xml src/changes/changes.xml; do
      if is_untouched "${file}"; then
        git restore --staged --worktree -- "${file}"
      else
        echo "Keeping ${file}, which got another change. Take back the change of this script by hand." >&2
      fi
    done
  fi
}
trap take_back EXIT

timestamp="$(date -u +%Y-%m-%dT%H:%M:00Z)"
echo "Preparing ${version} with the timestamp ${timestamp}"
"${PYTHON}" - "${timestamp}" <<'PYTHON_SCRIPT'
import re
import sys

# newline="" keeps the line ends of the file.
with open("pom.xml", encoding="utf-8", newline="") as file:
    pom = file.read()
name = "project.build.outputTimestamp"
pom, count = re.subn(rf"(<{re.escape(name)}>)[^<]*(</)", rf"\g<1>{sys.argv[1]}\g<2>", pom)
if count != 1:
    sys.exit(f"ERROR: pom.xml has {count} elements {name}, not one.")
with open("pom.xml", "w", encoding="utf-8", newline="") as file:
    file.write(pom)
PYTHON_SCRIPT
"${PYTHON}" .github/scripts/changes_release.py prep "${version}"
prepared_files="$(git hash-object pom.xml src/changes/changes.xml)"

# Before the build, so that a missing gh login or an incomplete release does not cost a build.
MAIN_REF=HEAD .github/scripts/verify-release.sh "${tag}"
if [ "${build}" = true ]; then
  ./mvnw clean verify
fi
[ "$(git branch --show-current)" = main ] || fail "main is not checked out any more."
[ "$(git rev-parse HEAD)" = "${start}" ] || fail "main got another commit during the build."
git fetch --quiet origin main
[ "$(git rev-parse FETCH_HEAD)" = "${start}" ] || fail "main on GitHub got another commit during the build."
for file in pom.xml src/changes/changes.xml; do
  is_untouched "${file}" || fail "${file} got another change during the build."
done

git commit --quiet --file - -- pom.xml src/changes/changes.xml <<MESSAGE
release: Prep ${version}

* Set project.build.outputTimestamp to the release time, which becomes
  the qualifier of the bundle and feature versions.
* Set the version and the date of the ${version} release in changes.xml.
MESSAGE
prep_commit="$(git rev-parse HEAD)"
# Again, because a build of main can have ended in the meantime.
MAIN_REF=HEAD .github/scripts/verify-release.sh "${tag}"
git tag "${tag}" "${prep_commit}"
done=true

git show --stat --format='%h %s' HEAD
echo
echo "The release ${version} is ready. This command publishes it:"
echo "  git push --atomic origin main ${tag}"
