/*
 *
 * The DbUnit Database Testing Framework
 * Copyright (C)2002-2026, DbUnit.org
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package org.dbunit.eclipse.dataset.core.flatxml;

import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.jface.text.Document;
import org.eclipse.jface.text.IRegion;
import org.eclipse.text.edits.TextEdit;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link FlatXmlTextLayout} against the indentation and line-extent rules of the Edit Engine
 * specification.
 */
class FlatXmlTextLayoutTest
{
    @Test
    void testIndentOf_whenElementIsIndentedWithSpaces_returnsTheSpaces()
    {
        final String text = "<dataset>\n    <USERS ID=\"1\"/>\n</dataset>\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        assertThat(layout.indentOf(element))
                .as("The indentation must be the four spaces before the element.").isEqualTo("    ");
    }

    @Test
    void testIndentOf_whenElementIsIndentedWithATab_returnsTheTab()
    {
        final String text = "<dataset>\n\t<USERS ID=\"1\"/>\n</dataset>\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        assertThat(layout.indentOf(element)).as("The indentation must be the tab before the element.")
                .isEqualTo("\t");
    }

    @Test
    void testIndentOf_whenIdeographicSpacesPrecedeTheElement_returnsEmpty()
    {
        final String text = "<dataset>\n\u3000\u3000<USERS ID=\"1\"/>\n</dataset>\n";
        final FlatXmlElement element = FlatXmlParser.parse(text).elements().get(0);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        assertThat(layout.indentOf(element))
                .as("The ideographic space is not white space to the XML parser, so it is not an "
                        + "indentation that new rows may copy.")
                .isEmpty();
    }

    @Test
    void testIndentOf_whenElementIsInline_returnsEmpty()
    {
        final String text = "<dataset><USERS ID=\"1\"/></dataset>\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        assertThat(layout.indentOf(element))
                .as("Non-whitespace precedes the element on its line, so there is no indentation.")
                .isEqualTo("");
    }

    @Test
    void testChildIndentation_whenRootHasChildren_returnsTheFirstChildsIndentation()
    {
        final String text = "<dataset>\n    <USERS ID=\"1\"/>\n</dataset>\n";
        final FlatXmlParseResult parse = FlatXmlParser.parse(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final String indentation = layout.childIndentation(parse.root(), parse.elements());

        assertThat(indentation).as("Without an explicit new child, indentation must match the first one.")
                .isEqualTo("    ");
    }

    @Test
    void testChildIndentation_whenRootHasNoChildren_returnsTheRootsIndentationPlusTwoSpaces()
    {
        final String text = "  <dataset>\n</dataset>\n";
        final FlatXmlParseResult parse = FlatXmlParser.parse(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final String indentation = layout.childIndentation(parse.root(), parse.elements());

        assertThat(indentation).as("Without children, the indentation must be the root's indentation "
                + "plus two spaces.")
                .isEqualTo("    ");
    }

    @Test
    void testLineExtent_whenElementIsAloneOnItsLine_returnsTheWholeLineWithItsDelimiter()
    {
        final String text = "<dataset>\n    <USERS ID=\"1\"/>\n</dataset>\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region)).as("The whole line, including its delimiter, must be removed.")
                .isEqualTo("    <USERS ID=\"1\"/>\n");
    }

    @Test
    void testLineExtent_whenWhitespacePrecedesTheElementButSomethingFollowsIt_returnsTheElementAlone()
    {
        final String text = "<dataset>\n    <USERS ID=\"1\"/>  <ORDERS ID=\"2\"/>\n</dataset>\n";
        final FlatXmlElement element = FlatXmlParser.parse(text).elements().get(0);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region))
                .as("An element that something follows on its line must be removed alone, not with the line.")
                .isEqualTo("<USERS ID=\"1\"/>");
    }

    @Test
    void testLineExtent_whenWhitespaceSurroundsTheElementOnItsLine_returnsTheWholeLine()
    {
        final String text = "<dataset>\n  \t<USERS ID=\"1\"/>  \t\n</dataset>\n";
        final FlatXmlElement element = FlatXmlParser.parse(text).elements().get(0);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region)).as("The whitespace around the element belongs to its line.")
                .isEqualTo("  \t<USERS ID=\"1\"/>  \t\n");
    }

    @Test
    void testLineExtent_whenAnIdeographicSpaceFollowsTheElement_returnsTheElementAlone()
    {
        final String text = "<dataset>\n  <USERS ID=\"1\"/>\u3000\n</dataset>\n";
        final FlatXmlElement element = FlatXmlParser.parse(text).elements().get(0);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region))
                .as("An ideographic space is something else on the line to the XML parser, so the line "
                        + "does not belong to the element.")
                .isEqualTo("<USERS ID=\"1\"/>");
    }

    @Test
    void testLineExtent_whenElementSharesItsLineWithOtherContent_returnsTheElementAlone()
    {
        final String text = "<dataset><USERS ID=\"1\"/><ORDERS ID=\"2\"/></dataset>\n";
        final FlatXmlParseResult parse = FlatXmlParser.parse(text);
        final FlatXmlElement element = parse.elements().get(0);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region))
                .as("An inline element must be removed alone, keeping its neighbors.")
                .isEqualTo("<USERS ID=\"1\"/>");
    }

    @Test
    void testIndentOf_whenLineEndsAreCrLf_stillFindsTheLineStart()
    {
        final String text = "<dataset>\r\n    <USERS ID=\"1\"/>\r\n</dataset>\r\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\r\n");

        assertThat(layout.indentOf(element)).as("CR LF line ends must not affect indentation detection.")
                .isEqualTo("    ");
    }

    @Test
    void testLineExtent_whenLineEndsAreCrLf_includesTheWholeDelimiter()
    {
        final String text = "<dataset>\r\n    <USERS ID=\"1\"/>\r\n</dataset>\r\n";
        final FlatXmlElement element = onlyElement(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\r\n");

        final IRegion region = layout.lineExtent(element);

        assertThat(substringOf(text, region))
                .as("The CR LF delimiter must be included whole, not split.")
                .isEqualTo("    <USERS ID=\"1\"/>\r\n");
    }

    @Test
    void testInsertAsLastChildOfRoot_whenTheRootIsSelfClosing_opensAndClosesTheRootAroundTheText()
            throws Exception
    {
        final String text = "<dataset/>\n";

        final String result = insertAsLastChildOfRoot(text, "\n", "<T/>");

        assertThat(result).as("The self-closing root must become an open and a close tag around the child.")
                .isEqualTo("<dataset>\n  <T/>\n</dataset>\n");
    }

    @Test
    void testInsertAsLastChildOfRoot_whenTheEndTagIsAloneOnItsLine_insertsAtTheStartOfThatLine()
            throws Exception
    {
        final String text = "<dataset>\n    <USERS ID=\"1\"/>\n</dataset>\n";

        final String result = insertAsLastChildOfRoot(text, "\n", "<T/>");

        assertThat(result).as("The new child must get its own line with the indentation of its siblings.")
                .isEqualTo("<dataset>\n    <USERS ID=\"1\"/>\n    <T/>\n</dataset>\n");
    }

    @Test
    void testInsertAsLastChildOfRoot_whenTheEndTagFollowsContentOnItsLine_insertsOnNewLines()
            throws Exception
    {
        final String text = "<dataset><USERS ID=\"1\"/></dataset>";

        final String result = insertAsLastChildOfRoot(text, "\n", "<T/>");

        assertThat(result).as("The child must go between two line breaks before the end tag.")
                .isEqualTo("<dataset><USERS ID=\"1\"/>\n<T/>\n</dataset>");
    }

    @Test
    void testInsertAsLastChildOfRoot_whenTheRootHasNoChildren_indentsTheChildTwoSpacesDeeperThanTheRoot()
            throws Exception
    {
        final String text = "  <dataset>\n  </dataset>\n";

        final String result = insertAsLastChildOfRoot(text, "\n", "<T/>");

        assertThat(result).as("Without siblings, the child is indented like the root plus two spaces.")
                .isEqualTo("  <dataset>\n    <T/>\n  </dataset>\n");
    }

    @Test
    void testInsertAsLastChildOfRoot_whenTheDelimiterIsCrLf_usesItForTheNewLines() throws Exception
    {
        final String text = "<dataset/>\r\n";

        final String result = insertAsLastChildOfRoot(text, "\r\n", "<T/>");

        assertThat(result).as("The new lines must end with the layout's delimiter.")
                .isEqualTo("<dataset>\r\n  <T/>\r\n</dataset>\r\n");
    }

    @Test
    void testNextLineStartWhenOnlyCommentsFollow_whenOnlyWhitespaceFollows_returnsTheNextLineStart()
    {
        assertThat(nextLineStartAfterTheElement("<dataset>\n  <T/> \t\n</dataset>\n"))
                .as("The next line starts after the line feed.").isEqualTo("</dataset>\n");
        assertThat(nextLineStartAfterTheElement("<dataset>\r\n  <T/>\r\n</dataset>\r\n"))
                .as("The next line starts after both characters of the delimiter.")
                .isEqualTo("</dataset>\r\n");
    }

    @Test
    void testNextLineStartWhenOnlyCommentsFollow_whenCommentsFollow_returnsTheLineStartAfterTheLastOne()
    {
        assertThat(nextLineStartAfterTheElement("<dataset>\n  <T/> <!-- a --><!-- b --> \n</dataset>\n"))
                .as("The next line starts after both comments.").isEqualTo("</dataset>\n");
        assertThat(nextLineStartAfterTheElement("<dataset>\n  <T/> <!-- a\n b -->\n</dataset>\n"))
                .as("The line that starts inside the comment does not count.").isEqualTo("</dataset>\n");
    }

    @Test
    void testNextLineStartWhenOnlyCommentsFollow_whenAnElementFollows_returnsMinusOne()
    {
        assertThat(nextLineStartAfterTheElement("<dataset>\n  <T/> <T/>\n</dataset>\n"))
                .as("Another element follows on the line.").isNull();
        assertThat(nextLineStartAfterTheElement("<dataset>\n  <T/> <!-- a\n b --> <T/>\n</dataset>\n"))
                .as("Another element follows on the last line of the comment.").isNull();
    }

    @Test
    void testNextLineStartWhenOnlyCommentsFollow_whenNoDelimiterEndsTheLine_returnsMinusOne()
    {
        final String text = "<dataset/>  ";
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");

        assertThat(layout.nextLineStartWhenOnlyCommentsFollow("<dataset/>".length()))
                .as("The text ends without another line.").isEqualTo(-1);
    }

    @Test
    void testEndIncludingTrailingComments_whenOnlyCommentsFollow_returnsTheEndOfTheLastOne()
    {
        assertThat(textAfterTheTrailingComments("<dataset>\n  <T/> <!-- a --><!-- b --> \n</dataset>"))
                .as("Both comments belong to the element, and the whitespace after them does not.")
                .isEqualTo(" \n</dataset>");
        assertThat(textAfterTheTrailingComments("<dataset>\n  <T/> <!-- a\n b -->\n</dataset>"))
                .as("A comment that starts on the line of the element belongs to it as a whole.")
                .isEqualTo("\n</dataset>");
    }

    @Test
    void testEndIncludingTrailingComments_whenNoCommentOrMoreThanCommentsFollow_returnsTheEndOfTheElement()
    {
        assertThat(textAfterTheTrailingComments("<dataset>\n  <T/> \n  <!-- a -->\n</dataset>"))
                .as("A comment on the next line does not belong to the element.")
                .isEqualTo(" \n  <!-- a -->\n</dataset>");
        assertThat(textAfterTheTrailingComments("<dataset><T/><!-- a --><T/></dataset>"))
                .as("The comment may belong to the element after it.").isEqualTo("<!-- a --><T/></dataset>");
    }

    @Test
    void testEndIncludingTrailingComments_whenTheEndTagFollowsTheComment_returnsTheEndOfTheComment()
    {
        assertThat(textAfterTheTrailingComments("<dataset><T/> <!-- a --></dataset>"))
                .as("The comment cannot belong to the end tag.").isEqualTo("</dataset>");
        assertThat(textAfterTheTrailingComments("<dataset>\n  <T/><!-- a --> <!-- b\n c -->  </dataset>"))
                .as("Neither comment can belong to the end tag, and the whitespace after them stays.")
                .isEqualTo("  </dataset>");
        assertThat(textAfterTheTrailingComments("<dataset><T/>  </dataset>"))
                .as("Without a comment, the element must end where its text ends.")
                .isEqualTo("  </dataset>");
    }

    private static String textAfterTheTrailingComments(final String text)
    {
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");
        return text.substring(layout.endIncludingTrailingComments(onlyElement(text)));
    }

    /**
     * Returns the text from the start of the line after the first element, or null when there is no such
     * start.
     */
    private static String nextLineStartAfterTheElement(final String text)
    {
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, "\n");
        final int nextLineStart =
                layout.nextLineStartWhenOnlyCommentsFollow(onlyElement(text).endOffset());
        return nextLineStart == -1 ? null : text.substring(nextLineStart);
    }

    private static String insertAsLastChildOfRoot(final String text, final String delimiter,
            final String childrenText) throws Exception
    {
        final FlatXmlParseResult parse = FlatXmlParser.parse(text);
        final FlatXmlTextLayout layout = new FlatXmlTextLayout(text, delimiter);
        final TextEdit edit = layout.insertAsLastChildOfRoot(parse.root(), parse.elements(), childrenText);
        final Document document = new Document(text);
        edit.apply(document);
        return document.get();
    }

    private static String substringOf(final String text, final IRegion region)
    {
        return text.substring(region.getOffset(), region.getOffset() + region.getLength());
    }

    private static FlatXmlElement onlyElement(final String text)
    {
        return FlatXmlParser.parse(text).elements().get(0);
    }
}
