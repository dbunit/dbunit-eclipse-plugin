#!/usr/bin/env bash
#
# Checks that the checked-out commit is ready to be released under a tag, and reports every problem:
#
#   - The tag names the X.Y.Z-SNAPSHOT version of the root pom.xml. Tycho replaces the qualifier of the
#     bundles and the feature with project.build.outputTimestamp, so X.Y.Z.vYYYYMMDD-HHMM is newer than
#     every earlier build of X.Y.Z. A plain X.Y.Z version would give bundles without a qualifier, which
#     Eclipse orders below those builds and never offers as an update.
#   - The commit is on main.
#   - src/changes/changes.xml has the release X.Y.Z with a date, a description, and actions, each with a
#     known type and a text.
#   - project.build.outputTimestamp is a UTC time like 2026-10-15T14:30:00Z, and later than the end of every
#     successful build of another commit of main. Those builds have their build time as the qualifier, and
#     the nightly update site serves them.
#
# Usage: verify-release.sh <tag>
# Environment: REPOSITORY=<owner>/<repo>; GH_TOKEN for the gh CLI; MAIN_REF, by default origin/main;
#   PYTHON, by default python3.
# Output: "version=<X.Y.Z>" and "pom_version=<X.Y.Z-SNAPSHOT>" in the file $GITHUB_OUTPUT, if set.
# Requires: gh, git with the history of main, GNU date.

set -euo pipefail

if [ "$#" -ne 1 ]; then
  echo "Usage: $0 <tag>" >&2
  exit 2
fi

tag="$1"
repository="${REPOSITORY:?REPOSITORY must be set to <owner>/<repo>}"
main_ref="${MAIN_REF:-origin/main}"
python="${PYTHON:-python3}"
scripts_dir="$(cd "$(dirname "$0")" && pwd)"
problems=0

problem() {
  echo "::error::$1"
  problems=$((problems + 1))
}

evaluate() {
  ./mvnw -B -N -q help:evaluate -Dexpression="$1" -DforceStdout
}

cd "${scripts_dir}/../.."

commit="$(git rev-parse HEAD)"
pom_version="$(evaluate project.version)"
version="${pom_version%-SNAPSHOT}"
if ! [[ "${pom_version}" =~ ^[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT$ ]]; then
  problem "The version of the root pom.xml, '${pom_version}', is not an X.Y.Z-SNAPSHOT version."
elif [ "${tag}" != "eclipse-plugin-${version}" ]; then
  problem "The tag '${tag}' does not fit the version ${pom_version}, which needs 'eclipse-plugin-${version}'."
fi

if ! git merge-base --is-ancestor "${commit}" "${main_ref}"; then
  problem "The commit ${commit} is not on main."
fi

if ! "${python}" "${scripts_dir}/changes_release.py" check "${version}"; then
  problem "The release ${version} in src/changes/changes.xml is not complete."
fi

# gh runs in a plain assignment, where set -e stops the script when it fails.
timestamp="$(evaluate project.build.outputTimestamp)"
last_build="$(gh run list --repo "${repository}" --workflow build-any-branch.yml --branch main \
    --status success --limit 50 --json headSha,event,updatedAt \
    --jq "[.[] | select(.headSha != \"${commit}\")
               | select(.event == \"push\" or .event == \"workflow_dispatch\" or .event == \"schedule\")
               | .updatedAt] | max // empty")"
if ! [[ "${timestamp}" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$ ]] \
    || ! timestamp_seconds="$(date -ud "${timestamp}" +%s)"; then
  problem "project.build.outputTimestamp '${timestamp}' is not a UTC time like 2026-10-15T14:30:00Z."
elif [ -n "${last_build}" ] && [ "${timestamp_seconds}" -le "$(date -ud "${last_build}" +%s)" ]; then
  problem "project.build.outputTimestamp ${timestamp} is not later than the build of main that ended at ${last_build}, so Eclipse would treat the release as older than that build."
fi

if [ "${problems}" -gt 0 ]; then
  echo "${tag} is not ready to be released: ${problems} problem(s)."
  exit 1
fi
echo "${tag} is ready to be released from ${commit}."
if [ -n "${GITHUB_OUTPUT:-}" ]; then
  {
    echo "version=${version}"
    echo "pom_version=${pom_version}"
  } >> "${GITHUB_OUTPUT}"
fi
