"""Tests of changes_release.py. Run them from the repository root: pytest .github/scripts"""

import datetime

import pytest

import changes_release
from changes_release import ChangesError

RELEASED = """<?xml version="1.0"?>
<document xmlns="http://maven.apache.org/changes/2.0.0">
  <body>
    <release version="1.1.0" date="Dec 24, 2026" description="Move rows &gt; columns -> tables.">
      <action dev="jeffjensen" type="add" issue="18" system="github">Move columns.</action>
    </release>
    <release version="1.0.1" date="Oct 9, 2026" description="Add an icon.">
      <action dev="jeffjensen" type="add" issue="8" system="github">Add the icon.</action>
    </release>
  </body>
</document>
"""
ENTRY = """    <release version="1.2.0-SNAPSHOT" date="TBD" description="">
    </release>
"""
FIRST_RELEASE = '    <release version="1.1.0"'
UNRELEASED = RELEASED.replace(FIRST_RELEASE, ENTRY + FIRST_RELEASE)


def with_crlf(text):
    return text.replace("\n", "\r\n")


def test_add_when_all_versions_are_released_inserts_the_entry_first():
    assert changes_release.add(RELEASED, "1.2.0") == UNRELEASED


def test_add_when_the_file_has_crlf_line_ends_keeps_them():
    assert changes_release.add(with_crlf(RELEASED), "1.2.0") == with_crlf(UNRELEASED)


def test_add_when_a_version_is_unreleased_fails():
    with pytest.raises(ChangesError, match="already has the unreleased version 1.2.0-SNAPSHOT"):
        changes_release.add(UNRELEASED, "1.3.0")


def test_add_when_the_version_is_released_fails():
    with pytest.raises(ChangesError, match="already has the release 1.1.0"):
        changes_release.add(RELEASED, "1.1.0")


def test_add_when_the_file_is_not_xml_fails():
    with pytest.raises(ChangesError, match="not valid XML"):
        changes_release.add(RELEASED.replace("</body>", ""), "1.2.0")


def test_rename_when_the_version_is_unreleased_changes_only_its_name():
    expected = UNRELEASED.replace("1.2.0-SNAPSHOT", "1.3.0-SNAPSHOT")
    assert changes_release.rename(UNRELEASED, "1.2.0", "1.3.0") == expected


def test_rename_when_the_new_version_is_released_fails():
    with pytest.raises(ChangesError, match="already has the release 1.1.0"):
        changes_release.rename(UNRELEASED, "1.2.0", "1.1.0")


def test_rename_when_a_comment_has_the_same_release_fails():
    commented = UNRELEASED.replace("  <body>", '  <!-- <release version="1.2.0-SNAPSHOT" date="TBD"> -->\n  <body>')
    with pytest.raises(ChangesError, match="The edit gave the releases"):
        changes_release.rename(commented, "1.2.0", "1.3.0")


def test_rename_when_the_version_is_released_fails():
    with pytest.raises(ChangesError, match="no release 1.1.0-SNAPSHOT"):
        changes_release.rename(RELEASED, "1.1.0", "1.2.0")


def test_prep_when_the_release_is_complete_sets_its_version_and_date():
    unreleased = RELEASED.replace('"1.1.0" date="Dec 24, 2026"', '"1.1.0-SNAPSHOT" date="TBD"')
    expected = RELEASED.replace("Dec 24, 2026", "Jan 5, 2027")
    assert changes_release.prep(unreleased, "1.1.0", datetime.date(2027, 1, 5)) == expected


def test_prep_when_an_earlier_prep_set_the_version_sets_the_date():
    expected = RELEASED.replace("Dec 24, 2026", "Dec 25, 2026")
    assert changes_release.prep(RELEASED, "1.1.0", datetime.date(2026, 12, 25)) == expected


def test_prep_when_the_release_is_empty_fails():
    with pytest.raises(ChangesError, match="the description is empty, it has no actions"):
        changes_release.prep(UNRELEASED, "1.2.0", datetime.date(2027, 1, 5))


def test_check_when_the_release_is_complete_passes():
    changes_release.check(RELEASED, "1.1.0")


def test_check_when_the_release_is_incomplete_names_every_problem():
    incomplete = UNRELEASED.replace("1.2.0-SNAPSHOT", "1.2.0")
    with pytest.raises(ChangesError) as raised:
        changes_release.check(incomplete, "1.2.0")
    assert str(raised.value) == (
        "The release 1.2.0 is not complete: the date 'TBD' is not one like 'Oct 9, 2026', "
        "the description is empty, it has no actions."
    )


def test_check_when_an_action_has_an_unknown_type_fails():
    with pytest.raises(ChangesError, match="an action has the type 'added', not one of add, update, fix, remove"):
        changes_release.check(RELEASED.replace('type="add" issue="18"', 'type="added" issue="18"'), "1.1.0")


@pytest.mark.parametrize("text", ["", " \n      "])
def test_check_when_an_action_has_no_text_fails(text):
    with pytest.raises(ChangesError, match="an action has no text"):
        changes_release.check(RELEASED.replace(">Move columns.<", f">{text}<"), "1.1.0")


def test_check_when_the_version_is_still_a_snapshot_fails():
    with pytest.raises(ChangesError, match="no release 1.2.0, only 1.2.0-SNAPSHOT, 1.1.0, 1.0.1"):
        changes_release.check(UNRELEASED, "1.2.0")


def test_notes_when_the_actions_have_several_types_groups_them():
    actions = """      <action type="fix" issue="21, 22">Keep a comment
        behind &lt;row&gt; and *_x_*.</action>
      <action type="add" issue="20">Move tables.</action>
      <action type="fix">Fix without an issue.</action>
"""
    text = RELEASED.replace('      <action dev="jeffjensen" type="add" issue="18"', actions + '      <action type="add" issue="18"')
    assert changes_release.notes(text, "1.1.0") == """Move rows > columns -> tables.

## Added

* Move tables. (#20)
* Move columns. (#18)

## Fixed

* Keep a comment behind \\<row> and \\*\\_x\\_\\*. (#21, #22)
* Fix without an issue.
"""


def test_notes_when_an_action_has_characters_of_markdown_escapes_them():
    text = RELEASED.replace("Move columns.", r"Support @Test, ~~a~~, \&amp;lt;, `b`, and [c](d).")
    assert changes_release.notes(text, "1.1.0") == r"""Move rows > columns -> tables.

## Added

* Support @<!-- -->Test, \~\~a\~\~, \\\&lt;, \`b\`, and \[c\](d). (#18)
"""


def test_main_when_the_file_has_crlf_line_ends_writes_them(tmp_path):
    file = tmp_path / "changes.xml"
    file.write_bytes(with_crlf(RELEASED).encode("utf-8"))
    changes_release.main(["--file", str(file), "add", "1.2.0"])
    assert file.read_bytes() == with_crlf(UNRELEASED).encode("utf-8")


def test_main_when_the_step_does_not_fit_fails_and_keeps_the_file(tmp_path):
    file = tmp_path / "changes.xml"
    file.write_bytes(UNRELEASED.encode("utf-8"))
    with pytest.raises(SystemExit, match="ERROR: .*already has the unreleased version"):
        changes_release.main(["--file", str(file), "add", "1.3.0"])
    assert file.read_bytes() == UNRELEASED.encode("utf-8")


def test_main_when_the_version_is_a_snapshot_fails():
    with pytest.raises(SystemExit) as error:
        changes_release.main(["add", "1.2.0-SNAPSHOT"])
    # The exit code of a wrong argument; an error in changes.xml gives a text.
    assert error.value.code == 2
