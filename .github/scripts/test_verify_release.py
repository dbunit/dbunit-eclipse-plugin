"""Tests of verify-release.sh, in the sandbox of conftest.py, whose version is 1.2.0-SNAPSHOT."""

import pytest

SCRIPT = ".github/scripts/verify-release.sh"
TAG = "eclipse-plugin-1.2.0"
TIMESTAMP = "2026-12-24T16:00:00Z"
LAST_BUILD = {"headSha": "a" * 40, "event": "push", "updatedAt": "2026-12-24T15:00:00Z"}


@pytest.fixture
def prepared(sandbox):
    """The sandbox at a release commit that is ready, an hour after the last build of main."""
    prepare(sandbox, TIMESTAMP)
    sandbox.answer("runs", [LAST_BUILD])
    sandbox.environment["MAIN_REF"] = "main"
    return sandbox


def prepare(sandbox, timestamp, changes=('"1.2.0-SNAPSHOT" date="TBD"', '"1.2.0" date="Dec 24, 2026"')):
    sandbox.write("pom.xml", sandbox.read("pom.xml").replace("2026-12-24T14:00:00Z", timestamp))
    sandbox.write("src/changes/changes.xml", sandbox.read("src/changes/changes.xml").replace(*changes))
    sandbox.commit("release: Prep 1.2.0")


def assert_refused(sandbox, problem, tag=TAG):
    """Asserts that the script reports only this problem, and gives the workflow no version."""
    code, output = sandbox.run(SCRIPT, tag)
    problems = [line for line in output.splitlines() if line.startswith("::error::")]
    assert (code, problems, sandbox.output.read_text(encoding="utf-8")) == (1, [f"::error::{problem}"], ""), output


def test_verify_when_the_release_is_ready_passes(prepared):
    code, output = prepared.run(SCRIPT, TAG)
    assert (code, prepared.output.read_text(encoding="utf-8")) == (0, "version=1.2.0\npom_version=1.2.0-SNAPSHOT\n"), output


def test_verify_when_main_has_no_other_build_passes(prepared):
    own_build = LAST_BUILD | {"headSha": prepared.git("rev-parse", "HEAD"), "updatedAt": "2026-12-24T17:00:00Z"}
    fork_build = LAST_BUILD | {"event": "pull_request", "updatedAt": "2026-12-24T17:00:00Z"}
    prepared.answer("runs", [own_build, fork_build])
    code, output = prepared.run(SCRIPT, TAG)
    assert code == 0, output


@pytest.mark.parametrize("event", ["push", "workflow_dispatch", "schedule"])
@pytest.mark.parametrize("end", ["2026-12-24T16:00:00Z", "2026-12-24T17:00:00Z"])
def test_verify_when_a_build_of_main_ended_at_the_timestamp_or_later_fails(prepared, event, end):
    prepared.answer("runs", [LAST_BUILD, LAST_BUILD | {"event": event, "updatedAt": end}])
    assert_refused(
        prepared,
        f"project.build.outputTimestamp {TIMESTAMP} is not later than the build of main that ended at {end}, "
        "so Eclipse would treat the release as older than that build.",
    )


# Tycho accepts epoch seconds; these are 14:00 UTC, before the last build.
@pytest.mark.parametrize(
    "timestamp", ["1798120800", "2026-12-24T24:30:00Z", "2026-12-24T16.00:00Z", "2026-12-24T16:00:00", "2026-12-24", ""]
)
def test_verify_when_the_timestamp_is_not_a_utc_time_fails(sandbox, timestamp):
    prepare(sandbox, timestamp)
    sandbox.answer("runs", [LAST_BUILD])
    sandbox.environment["MAIN_REF"] = "main"
    assert_refused(
        sandbox, f"project.build.outputTimestamp '{timestamp}' is not a UTC time like 2026-10-15T14:30:00Z."
    )


def test_verify_when_the_tag_does_not_fit_the_version_fails(prepared):
    problem = "The tag 'eclipse-plugin-1.2.1' does not fit the version 1.2.0-SNAPSHOT, which needs 'eclipse-plugin-1.2.0'."
    assert_refused(prepared, problem, tag="eclipse-plugin-1.2.1")


def test_verify_when_the_pom_has_no_snapshot_version_fails(prepared):
    prepared.write("pom.xml", prepared.read("pom.xml").replace("-SNAPSHOT", ""))
    assert_refused(prepared, "The version of the root pom.xml, '1.2.0', is not an X.Y.Z-SNAPSHOT version.")


def test_verify_when_the_commit_is_not_on_main_fails(prepared):
    prepared.git("switch", "--quiet", "--create", "topic")
    prepared.write("notes.txt", "A change.\n")
    commit = prepared.commit("A commit of a branch")
    assert_refused(prepared, f"The commit {commit} is not on main.")


def test_verify_when_changes_xml_still_has_the_snapshot_fails(sandbox):
    prepare(sandbox, TIMESTAMP, changes=("TBD", "Dec 24, 2026"))
    sandbox.answer("runs", [LAST_BUILD])
    sandbox.environment["MAIN_REF"] = "main"
    assert_refused(sandbox, "The release 1.2.0 in src/changes/changes.xml is not complete.")


def test_verify_when_the_release_has_several_problems_reports_each(prepared):
    prepared.answer("runs", [LAST_BUILD | {"updatedAt": "2026-12-24T17:00:00Z"}])
    code, output = prepared.run(SCRIPT, "eclipse-plugin-9.9.9")
    assert (code, output.count("::error::")) == (1, 2), output
    assert "eclipse-plugin-9.9.9 is not ready to be released: 2 problem(s)." in output


def test_verify_when_gh_fails_stops(prepared):
    (prepared.answers / "runs.json").unlink()
    code, output = prepared.run(SCRIPT, TAG)
    assert (code, prepared.output.read_text(encoding="utf-8")) == (4, ""), output
    assert "gh auth login" in output
