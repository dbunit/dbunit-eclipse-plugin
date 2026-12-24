"""Tests of check_site_links.py."""

import pytest

import check_site_links


@pytest.fixture
def site(tmp_path):
    """A site of two pages, an image, and a page in a folder."""
    write(tmp_path, "index.html", '<h2 id="start">Start</h2>')
    write(tmp_path, "install.html", '<a name="old_name"></a><h2 id="with_ümlaut">Install</h2>')
    write(tmp_path, "images/tables-page.png", "")
    write(tmp_path, "reports/index.html", "<h1>Reports</h1>")
    return tmp_path


def write(site, name, text):
    file = site / name
    file.parent.mkdir(exist_ok=True)
    file.write_text(text, encoding="utf-8")


@pytest.mark.parametrize(
    "element",
    [
        '<a href="install.html">',
        '<a href="./install.html?a=b#old_name">',
        '<a href="install.html#with_%C3%BCmlaut">',
        '<a href="#start">',
        '<a href="#">',
        '<a href="#top">',
        '<a href="install.html#Top">',
        '<a href="reports/">',
        '<a href="reports">',
        '<img src="images/tables-page.png">',
        '<a href="https://www.eclipse.org/no-such-page.html#none">',
        '<a href="//www.eclipse.org/no-such-page.html">',
        '<a href="mailto:somebody@example.invalid">',
        '<!-- <a href="no-such-page.html"> -->',
    ],
)
def test_problems_when_the_target_exists_or_is_not_in_the_site_finds_nothing(site, element):
    write(site, "index.html", '<h2 id="start">Start</h2>' + element)
    assert check_site_links.problems(site) == []


@pytest.mark.parametrize(
    ("element", "link"),
    [
        ('<a href="no-such-page.html">', "no-such-page.html"),
        ('<a href="#no-such-anchor">', "#no-such-anchor"),
        ('<a href="install.html#start">', "install.html#start"),
        ('<a href="Install.html">', "Install.html"),
        ('<a href="/install.html">', "/install.html"),
        ('<a href="../install.html">', "../install.html"),
        ('<a href="images/">', "images/"),
        ('<a href="install.html/">', "install.html/"),
        ('<img src="images/no-such.png"/>', "images/no-such.png"),
        ('<link rel="stylesheet" href="css/no-such.css">', "css/no-such.css"),
    ],
)
def test_problems_when_the_target_is_missing_names_the_page_and_the_link(site, element, link):
    write(site, "index.html", '<h2 id="start">Start</h2>' + element)
    assert check_site_links.problems(site) == [f"index.html: the site does not have {link}"]


def test_problems_when_the_page_is_in_a_folder_follows_the_link_from_there(site):
    write(site, "reports/index.html", '<a href="../install.html"></a><a href="install.html"></a>')
    assert check_site_links.problems(site) == ["reports/index.html: the site does not have install.html"]


def test_main_when_the_links_are_right_passes(site):
    check_site_links.main([str(site)])


def test_main_when_a_link_is_wrong_fails_and_prints_it(site, capsys):
    write(site, "index.html", '<a href="no-such-page.html">')
    with pytest.raises(SystemExit, match="ERROR: The site has 1 link"):
        check_site_links.main([str(site)])
    assert capsys.readouterr().out == "index.html: the site does not have no-such-page.html\n"


def test_main_when_the_folder_has_no_pages_fails(tmp_path):
    with pytest.raises(SystemExit, match="has no pages"):
        check_site_links.main([str(tmp_path / "no-such-folder")])
