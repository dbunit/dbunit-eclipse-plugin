"""Tests of release-prep.sh, in the sandbox of conftest.py, whose version is 1.2.0-SNAPSHOT."""

import datetime
import re

import pytest

SCRIPT = "releng/release-prep.sh"
TAG = "eclipse-plugin-1.2.0"
LAST_BUILD = {"headSha": "a" * 40, "event": "push", "updatedAt": "2026-12-24T15:00:00Z"}
COMMIT_DURING_THE_BUILD = """echo "A note." > notes.txt
git add notes.txt
git commit --quiet --message "docs: Add a note" -- notes.txt
"""
COMMIT_ON_GITHUB_DURING_THE_BUILD = """commit="$(git commit-tree -p HEAD -m "docs: Add a note" "HEAD^{tree}")"
git push --quiet origin "${commit}:refs/heads/main"
"""
EDIT_DURING_THE_BUILD = """sed -i "s/Move rows.</Move rows and tables.</" src/changes/changes.xml
"""


@pytest.fixture
def ready(sandbox, tmp_path):
    """The sandbox with main level with GitHub, for which a bare repository stands in."""
    sandbox.copy(SCRIPT)
    sandbox.commit("Add the script")
    origin = (tmp_path / "origin.git").as_posix()
    sandbox.git("init", "--quiet", "--bare", "--initial-branch=main", origin)
    sandbox.git("remote", "add", "origin", origin)
    sandbox.git("push", "--quiet", "origin", "main")
    sandbox.answer("runs", [LAST_BUILD])
    return sandbox


def build_with(sandbox, commands):
    """Sets the commands that the build runs."""
    (sandbox.answers / "build.sh").write_text(commands, encoding="utf-8", newline="\n")


def builds(sandbox):
    log = sandbox.answers / "builds"
    return len(log.read_text(encoding="utf-8").splitlines()) if log.exists() else 0


def subjects(sandbox):
    """Returns the subjects of the commits that are not on GitHub, newest first."""
    return sandbox.git("log", "--format=%s", "refs/remotes/origin/main..HEAD").splitlines()


def assert_prepared(sandbox, expected_builds):
    code, output = sandbox.run(SCRIPT)
    today = datetime.date.today()
    assert code == 0, output
    assert (subjects(sandbox), builds(sandbox)) == (["release: Prep 1.2.0"], expected_builds)
    assert sandbox.git("rev-parse", TAG) == sandbox.git("rev-parse", "HEAD")
    assert sandbox.git("status", "--short") == ""
    assert f'version="1.2.0" date="{today:%b} {today.day}, {today.year}"' in sandbox.read("src/changes/changes.xml")
    timestamp = re.search(r"<project.build.outputTimestamp>(.*)</", sandbox.read("pom.xml"))[1]
    age = datetime.datetime.now(datetime.timezone.utc) - datetime.datetime.fromisoformat(timestamp.replace("Z", "+00:00"))
    assert datetime.timedelta(0) <= age < datetime.timedelta(minutes=5)
    assert f"git push --atomic origin main {TAG}" in output


def assert_taken_back(sandbox, message, expected_builds, expected_subjects=(), arguments=()):
    """Asserts that the script fails and leaves no change, no commit of its own, and no tag."""
    code, output = sandbox.run(SCRIPT, *arguments)
    actual = (code, subjects(sandbox), sandbox.git("status", "--short"), sandbox.git("tag"), builds(sandbox))
    assert (actual[0] != 0, *actual[1:]) == (True, list(expected_subjects), "", "", expected_builds), output
    assert message in output


def test_prep_when_main_is_ready_commits_and_tags_the_release(ready):
    assert_prepared(ready, expected_builds=1)


def test_prep_when_an_earlier_release_failed_prepares_it_again(ready):
    changes = ready.read("src/changes/changes.xml")
    ready.write("src/changes/changes.xml", changes.replace('"1.2.0-SNAPSHOT" date="TBD"', '"1.2.0" date="Dec 1, 2026"'))
    ready.commit("release: Prep 1.2.0")
    ready.git("push", "--quiet", "origin", "main")
    assert_prepared(ready, expected_builds=1)


def test_prep_when_the_build_is_skipped_does_not_build(ready):
    code, output = ready.run(SCRIPT, "--skip-build")
    assert (code, subjects(ready), builds(ready)) == (0, ["release: Prep 1.2.0"], 0), output


def test_prep_when_the_build_fails_takes_the_changes_back(ready):
    build_with(ready, "exit 1\n")
    assert_taken_back(ready, "Taking back the changes of this script.", expected_builds=1)


def test_prep_when_gh_has_no_login_fails_before_the_build(ready):
    (ready.answers / "runs.json").unlink()
    assert_taken_back(ready, "gh auth login", expected_builds=0)


def test_prep_when_the_release_has_no_description_fails_before_the_build(ready):
    changes = ready.read("src/changes/changes.xml")
    ready.write("src/changes/changes.xml", changes.replace("Move rows.\">", "\">"))
    ready.commit("Remove the description")
    ready.git("push", "--quiet", "origin", "main")
    assert_taken_back(ready, "the description is empty", expected_builds=0)


def test_prep_when_a_build_of_main_ends_during_the_build_takes_the_changes_back(ready):
    build_with(ready, """sed -i "s/2026-12-24T15:00:00Z/2099-01-01T00:00:00Z/" "${ANSWERS}/runs.json"\n""")
    assert_taken_back(ready, "is not later than the build of main that ended at 2099-01-01T00:00:00Z", expected_builds=1)


@pytest.mark.parametrize(
    ("end_of_build", "message"),
    [("", "main got another commit during the build."), ("exit 1\n", "Taking back the changes of this script.")],
)
def test_prep_when_main_gets_a_commit_during_the_build_keeps_only_that_commit(ready, end_of_build, message):
    build_with(ready, COMMIT_DURING_THE_BUILD + end_of_build)
    assert_taken_back(ready, message, expected_builds=1, expected_subjects=["docs: Add a note"])


def test_prep_when_main_on_github_gets_a_commit_during_the_build_takes_the_changes_back(ready):
    build_with(ready, COMMIT_ON_GITHUB_DURING_THE_BUILD)
    assert_taken_back(ready, "main on GitHub got another commit during the build.", expected_builds=1)


def test_prep_when_another_branch_is_checked_out_during_the_build_takes_the_changes_back(ready):
    build_with(ready, "git switch --quiet --create topic\n")
    assert_taken_back(ready, "main is not checked out any more.", expected_builds=1)


@pytest.mark.parametrize(
    ("end_of_build", "message"),
    [
        ("", "src/changes/changes.xml got another change during the build."),
        ("exit 1\n", "Taking back the changes of this script."),
    ],
)
def test_prep_when_a_file_is_edited_during_the_build_keeps_only_that_file(ready, end_of_build, message):
    build_with(ready, EDIT_DURING_THE_BUILD + end_of_build)
    code, output = ready.run(SCRIPT)
    actual = (code, subjects(ready), ready.git("tag"), ready.git("status", "--short"))
    assert actual == (1, [], "", "M src/changes/changes.xml"), output
    assert "Move rows and tables.<" in ready.read("src/changes/changes.xml")
    assert message in output
    assert "Keeping src/changes/changes.xml" in output


def test_prep_when_main_is_not_level_with_github_fails(ready):
    ready.write("notes.txt", "A note.\n")
    ready.commit("docs: Add a note")
    assert_taken_back(
        ready, "main is not level with main on GitHub.", expected_builds=0, expected_subjects=["docs: Add a note"]
    )


def test_prep_when_another_branch_is_checked_out_fails(ready):
    ready.git("switch", "--quiet", "--create", "topic")
    assert_taken_back(ready, "Switch to main first.", expected_builds=0)


def test_prep_when_a_file_is_changed_fails_and_keeps_the_change(ready):
    ready.write("META-INF/MANIFEST.MF", "Changed\n")
    code, output = ready.run(SCRIPT)
    assert (code, ready.read("META-INF/MANIFEST.MF"), subjects(ready)) == (1, "Changed\n", []), output
    assert "The working copy has changes that are not committed." in output


def test_prep_when_the_tag_exists_fails(ready):
    ready.git("tag", TAG)
    code, output = ready.run(SCRIPT)
    assert (code, ready.git("status", "--short"), subjects(ready), builds(ready)) == (1, "", [], 0), output
    assert f"The tag {TAG} exists." in output


def test_prep_when_the_argument_is_unknown_fails(ready):
    code, output = ready.run(SCRIPT, "--skip-tests")
    assert (code, "Usage: " in output, builds(ready)) == (2, True, 0), output
