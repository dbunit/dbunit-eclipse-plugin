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

import java.util.List;

import org.eclipse.jface.text.IRegion;
import org.eclipse.jface.text.Region;
import org.eclipse.text.edits.InsertEdit;
import org.eclipse.text.edits.ReplaceEdit;
import org.eclipse.text.edits.TextEdit;

/**
 * The layout facts the edit engine needs to keep new and moved text looking like the rest of the
 * document: line delimiters, indentation, and whether an element is alone on its line.
 */
final class FlatXmlTextLayout
{
    private static final String COMMENT_START = "<!--";

    private static final String COMMENT_END = "-->";

    private static final String END_TAG_START = "</";

    private final String text;

    private final String lineDelimiter;

    FlatXmlTextLayout(final String text, final String lineDelimiter)
    {
        this.text = text;
        this.lineDelimiter = lineDelimiter;
    }

    String getLineDelimiter()
    {
        return lineDelimiter;
    }

    /**
     * Returns the whitespace between the start of the element's line and the element.
     *
     * @return That whitespace, or the empty string when non-whitespace precedes the element on its line.
     */
    String indentOf(final FlatXmlElement element)
    {
        return leadingWhitespaceOf(element.offset());
    }

    /**
     * Returns the indentation new children of the root should use.
     *
     * @param root The root element.
     * @param children The root's current children, in document order.
     * @return The indentation of the first child, or, without children, the indentation of the root's line
     *         plus two spaces.
     */
    String childIndentation(final FlatXmlRoot root, final List<FlatXmlElement> children)
    {
        if (!children.isEmpty())
        {
            return indentOf(children.get(0));
        }
        return leadingWhitespaceOf(root.offset()) + "  ";
    }

    /**
     * Returns the range to remove so that deleting an element leaves no blank line behind.
     *
     * @return The whole line, including its delimiter, when only whitespace precedes the element on its
     *         line and only whitespace follows it there; otherwise the element alone.
     */
    IRegion lineExtent(final FlatXmlElement element)
    {
        return lineExtent(element.offset(), element.endOffset());
    }

    /**
     * Returns the range to remove so that moving an element, together with the comments that belong to it,
     * leaves no blank line behind.
     *
     * @return The whole line, including its delimiter, when only whitespace precedes the element on its
     *         line and only whitespace follows the element and its comments there; otherwise the element and
     *         its comments alone.
     */
    IRegion lineExtentIncludingTrailingComments(final FlatXmlElement element)
    {
        return lineExtent(element.offset(), endIncludingTrailingComments(element));
    }

    private IRegion lineExtent(final int start, final int end)
    {
        final int lineStart = lineStartWhenOnlyWhitespacePrecedes(start);
        final int lineEnd = lineEndWhenOnlyWhitespaceFollows(end);
        if (lineStart < 0 || lineEnd < 0)
        {
            return new Region(start, end - start);
        }
        final int delimiterEnd = lineEnd + delimiterLengthAt(lineEnd);
        return new Region(lineStart, delimiterEnd - lineStart);
    }

    /**
     * Returns the start of the line containing a position.
     */
    int startOfLineContaining(final int offset)
    {
        return lineStartOffset(offset);
    }

    /**
     * Returns the start of the line after the line that holds an offset, when only whitespace and comments
     * follow the offset on its line. When one of the comments spans lines, its last line counts as the line
     * of the offset, so the returned offset is never inside a comment.
     *
     * @param offset The offset, such as the end of an element.
     * @return The offset just after the delimiter that ends the line, or -1 when something other than
     *         whitespace and comments follows the offset on its line or no delimiter ends it.
     */
    int nextLineStartWhenOnlyCommentsFollow(final int offset)
    {
        final int lineEnd = lineEndWhenOnlyWhitespaceFollows(endOfCommentsAfter(offset));
        final int delimiterLength = lineEnd < 0 ? 0 : delimiterLengthAt(lineEnd);
        return delimiterLength == 0 ? -1 : lineEnd + delimiterLength;
    }

    /**
     * Returns where new lines that go after an element start: behind the comments that follow the element on
     * its line, which belong to it. A comment that something else follows on the line, such as another
     * element, may belong to that instead, so then the new lines go right after the element. A comment cannot
     * belong to the end tag of the root, so one before the end tag belongs to the element.
     *
     * @param element The element.
     * @return The end of the last comment when only whitespace and comments follow the element on its line,
     *         up to the end of the line or an end tag; otherwise the end of the element.
     */
    int endIncludingTrailingComments(final FlatXmlElement element)
    {
        final int commentsEnd = endOfCommentsAfter(element.endOffset());
        final boolean lineEndFollows = lineEndWhenOnlyWhitespaceFollows(commentsEnd) >= 0;
        final boolean endTagFollows = text.startsWith(END_TAG_START, endOfWhitespaceOnLine(commentsEnd));
        return lineEndFollows || endTagFollows ? commentsEnd : element.endOffset();
    }

    /**
     * Returns whether only whitespace precedes a position on its line.
     */
    boolean isAtStartOfItsLine(final int offset)
    {
        return lineStartWhenOnlyWhitespacePrecedes(offset) >= 0;
    }

    /**
     * Returns the edit that inserts text as the last child of the root: before the root's end tag (at the
     * start of its line when only whitespace precedes it there), or, when the root is self-closing, by
     * replacing it with an open and close tag around the new text.
     *
     * @param root The root element.
     * @param children The root's current children, in document order.
     * @param childrenText The text of the new child or children.
     * @return The edit.
     */
    TextEdit insertAsLastChildOfRoot(final FlatXmlRoot root, final List<FlatXmlElement> children,
            final String childrenText)
    {
        final String delimiter = getLineDelimiter();
        final String childIndentation = childIndentation(root, children);
        if (root.selfClosing())
        {
            final String replacement =
                    ">" + delimiter + childIndentation + childrenText + delimiter + "</dataset>";
            return new ReplaceEdit(root.startTagEndOffset() - 2, 2, replacement);
        }
        if (isAtStartOfItsLine(root.endTagOffset()))
        {
            final int lineStart = startOfLineContaining(root.endTagOffset());
            return new InsertEdit(lineStart, childIndentation + childrenText + delimiter);
        }
        return new InsertEdit(root.endTagOffset(), delimiter + childIndentation + childrenText + delimiter);
    }

    private String leadingWhitespaceOf(final int offset)
    {
        final int lineStart = lineStartWhenOnlyWhitespacePrecedes(offset);
        return lineStart < 0 ? "" : text.substring(lineStart, offset);
    }

    /**
     * Returns the start of the line that holds an offset when only whitespace precedes the offset on it, or
     * -1 when something else does. It reads back only as far as the whitespace reaches, so that an element
     * on a line of many elements, which the character before it already rules out, costs nothing.
     */
    private int lineStartWhenOnlyWhitespacePrecedes(final int offset)
    {
        int index = offset;
        while (index > 0 && !isLineBreakChar(text.charAt(index - 1)))
        {
            if (!XmlNames.isWhitespace(text.charAt(index - 1)))
            {
                return -1;
            }
            index--;
        }
        return index;
    }

    /**
     * Returns the end of the line that holds an offset when only whitespace follows the offset on it, or -1
     * when something else does. It reads on only as far as the whitespace reaches.
     */
    private int lineEndWhenOnlyWhitespaceFollows(final int offset)
    {
        int index = offset;
        while (index < text.length() && !isLineBreakChar(text.charAt(index)))
        {
            if (!XmlNames.isWhitespace(text.charAt(index)))
            {
                return -1;
            }
            index++;
        }
        return index;
    }

    /**
     * Returns the end of the last of the comments that follow an offset with only whitespace, and no line
     * break, before each of them, or the offset when no comment follows it so.
     */
    private int endOfCommentsAfter(final int offset)
    {
        int end = offset;
        int commentStart = endOfWhitespaceOnLine(end);
        while (text.startsWith(COMMENT_START, commentStart))
        {
            final int commentEnd = text.indexOf(COMMENT_END, commentStart + COMMENT_START.length());
            if (commentEnd < 0)
            {
                return end;
            }
            end = commentEnd + COMMENT_END.length();
            commentStart = endOfWhitespaceOnLine(end);
        }
        return end;
    }

    private int endOfWhitespaceOnLine(final int offset)
    {
        int index = offset;
        while (index < text.length() && !isLineBreakChar(text.charAt(index))
                && XmlNames.isWhitespace(text.charAt(index)))
        {
            index++;
        }
        return index;
    }

    private int lineStartOffset(final int offset)
    {
        int index = offset;
        while (index > 0 && !isLineBreakChar(text.charAt(index - 1)))
        {
            index--;
        }
        return index;
    }

    private int delimiterLengthAt(final int offset)
    {
        if (offset >= text.length())
        {
            return 0;
        }
        if (text.charAt(offset) == '\r')
        {
            return offset + 1 < text.length() && text.charAt(offset + 1) == '\n' ? 2 : 1;
        }
        return isLineBreakChar(text.charAt(offset)) ? 1 : 0;
    }

    private static boolean isLineBreakChar(final char ch)
    {
        return ch == '\n' || ch == '\r';
    }
}
