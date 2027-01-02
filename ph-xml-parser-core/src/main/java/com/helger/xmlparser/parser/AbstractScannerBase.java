/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.parser;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.CharacterCodingException;
import java.util.Arrays;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.EntityResolver2;
import org.xml.sax.ext.Locator2;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.io.XmlEncodingDetector;

/**
 * The input side of the scanner: the character buffer of the current entity, the entity stack, the
 * primitive reading operations, names, character references, the XML and text declarations, and
 * error reporting with locations. The scanner is its own {@link Locator2}.
 * <p>
 * Buffer handling: the current frame's buffer is held in {@link #m_aBuf}, {@link #m_nPos} and
 * {@link #m_nEnd}. {@link #fill()} moves the unread characters (from {@link #m_nMark} if it is set,
 * from {@link #m_nPos} otherwise) to the start of the buffer, grows it if it is full, and reads
 * more. Every index into the buffer that a caller keeps across a fill must be the mark.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractScannerBase implements Locator2
{
  /** The namespace of the "xml" prefix */
  public static final String XML_NS_URI = "http://www.w3.org/XML/1998/namespace";
  /** The namespace of namespace declarations */
  public static final String XMLNS_NS_URI = "http://www.w3.org/2000/xmlns/";

  // ASCII name characters including the colon
  /** Per ASCII character: <code>true</code> if it may start a name (the colon included) */
  protected static final boolean [] NAME_START_ASCII = new boolean [128];
  /** Per ASCII character: <code>true</code> if it may occur in a name (the colon included) */
  protected static final boolean [] NAME_ASCII = new boolean [128];
  static
  {
    for (int c = 0; c < 128; c++)
    {
      NAME_START_ASCII[c] = c == ':' || (XmlChars.ASCII_FLAGS[c] & XmlChars.F_NAME_START) != 0;
      NAME_ASCII[c] = c == ':' || (XmlChars.ASCII_FLAGS[c] & XmlChars.F_NAME) != 0;
    }
  }

  /** The parser settings (limits, features, buffer sizes) */
  protected final XmlParserSettings m_aSettings;
  /** The symbol table that interns all names */
  protected final SymbolTable m_aSymbols;
  /**
   * The name rules of the current document: those of the settings, in an XML 1.1 document always
   * {@link EXmlNameRules#FIFTH_EDITION} (the name rules of XML 1.1)
   */
  protected EXmlNameRules m_eNameRules;
  /** The receiver of warnings, errors and fatal errors, may be <code>null</code> */
  protected ErrorHandler m_aErrorHandler;

  // current buffer
  /** The character buffer of the current frame */
  protected char [] m_aBuf;
  /** The index of the next character to read in {@link #m_aBuf} */
  protected int m_nPos;
  /** The index after the last valid character in {@link #m_aBuf} */
  protected int m_nEnd;
  /** The index in {@link #m_aBuf} that {@link #fill()} keeps, -1 if no mark is set */
  protected int m_nMark = -1;
  /** The 1-based line number of the current position in the current frame */
  protected int m_nLine;
  /** The index in {@link #m_aBuf} of the first character of the current line (for the column) */
  protected int m_nLineStart;
  /** The current input frame (top of the entity stack), <code>null</code> if there is none */
  protected InputFrame m_aFrame;

  // buffers of the document entity, kept between parses
  private static final int MAX_RETAINED_CHAR_BUFFER = 1024 * 1024;
  private char [] m_aSpareChars;
  private byte [] m_aSpareBytes;
  /** The frame of the document entity, whose buffer is retained for the next parse */
  protected InputFrame m_aDocFrame;

  // token buffer for comments, PIs, literals etc.
  /** The token buffer, grown on demand by the <code>tokAppend</code> methods */
  protected char [] m_aTok = new char [256];
  /** The number of characters used in {@link #m_aTok} */
  protected int m_nTokLen;

  // limits
  /**
   * The number of entity expansions in the current document, checked against the expansion limit
   */
  protected int m_nEntityExpansions;
  /**
   * The accumulated size in characters of all expanded entities, checked against the total size
   * limit
   */
  protected long m_nTotalEntitySize;

  // the version and encoding of the document entity
  /** The version from the XML declaration of the document entity, <code>null</code> if none */
  protected String m_sXmlVersion;
  /**
   * <code>true</code> if the document is parsed by the rules of XML 1.1: version "1.1" in the XML
   * declaration and {@link XmlParserSettings#isXml11Enabled()}. The rules then apply to all
   * entities of the document (XML 1.1 section 4.3.4).
   */
  protected boolean m_bXml11;
  /**
   * The encoding of the document entity (declared or detected), <code>null</code> for a character
   * stream
   */
  protected String m_sDocEncoding;
  /** The encoding named in the XML declaration of the document entity, <code>null</code> if none */
  protected String m_sDeclaredEncoding;
  /** The value of the standalone declaration: 0 = none, 1 = yes, 2 = no */
  protected int m_nStandalone;

  /**
   * Constructor.
   *
   * @param aSettings
   *        The parser settings to use. May not be <code>null</code>.
   * @param aSymbols
   *        The symbol table to intern names in. May not be <code>null</code>.
   */
  protected AbstractScannerBase (@NonNull final XmlParserSettings aSettings, @NonNull final SymbolTable aSymbols)
  {
    m_aSettings = aSettings;
    m_eNameRules = aSettings.getNameRules ();
    m_aSymbols = aSymbols;
  }

  /**
   * @param aErrorHandler
   *        The receiver of warnings, errors and fatal errors. May be <code>null</code>.
   */
  public void setErrorHandler (@Nullable final ErrorHandler aErrorHandler)
  {
    m_aErrorHandler = aErrorHandler;
  }

  /**
   * @return The receiver of warnings, errors and fatal errors. May be <code>null</code>.
   */
  @Nullable
  public ErrorHandler getErrorHandler ()
  {
    return m_aErrorHandler;
  }

  /**
   * @return The parser settings used. Never <code>null</code>.
   */
  @NonNull
  public final XmlParserSettings getSettings ()
  {
    return m_aSettings;
  }

  /**
   * @return The symbol table names are interned in. Never <code>null</code>.
   */
  @NonNull
  public final SymbolTable getSymbolTable ()
  {
    return m_aSymbols;
  }

  @Nullable
  private InputFrame _getLocationFrame ()
  {
    // Locations refer to the innermost external entity: internal entities have no system ID and
    // their line numbers would mean nothing to the user
    InputFrame aFrame = m_aFrame;
    while (aFrame != null && !aFrame.m_bExternal)
      aFrame = aFrame.m_aParent;
    return aFrame;
  }

  public String getPublicId ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    return aFrame == null ? null : aFrame.m_sPublicID;
  }

  public String getSystemId ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    return aFrame == null ? null : aFrame.m_sSystemID;
  }

  public int getLineNumber ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    if (aFrame == null)
      return -1;
    // The current frame's state lives in the scanner fields; the frame object is only updated on
    // push
    return aFrame == m_aFrame ? m_nLine : aFrame.m_nLine;
  }

  public int getColumnNumber ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    if (aFrame == null)
      return -1;
    if (aFrame == m_aFrame)
      return m_nPos - m_nLineStart + 1;
    return aFrame.m_nPos - aFrame.m_nLineStart + 1;
  }

  public String getXMLVersion ()
  {
    return m_sXmlVersion == null ? "1.0" : m_sXmlVersion;
  }

  public String getEncoding ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    return aFrame == null ? null : aFrame.m_sEncoding;
  }

  /**
   * @return The base URI of the current entity (for xml:base processing and DOM baseURI).
   */
  @Nullable
  public String getCurrentBaseURI ()
  {
    final InputFrame aFrame = _getLocationFrame ();
    return aFrame == null ? null : aFrame.m_sBaseURI;
  }

  /**
   * @return <code>true</code> if the document declared standalone="yes"
   */
  public boolean isStandalone ()
  {
    return m_nStandalone == 1;
  }

  /**
   * @return <code>true</code> if the XML declaration of the document has a standalone declaration
   *         (StAX standaloneSet)
   */
  public boolean hasStandaloneDeclaration ()
  {
    return m_nStandalone != 0;
  }

  /**
   * Creates an exception with the current location (public ID, system ID, line and column).
   *
   * @param sMsg
   *        The message
   * @return The new exception. Never <code>null</code>.
   */
  @NonNull
  protected final SAXParseException createException (@NonNull final String sMsg)
  {
    return new SAXParseException (sMsg, getPublicId (), getSystemId (), getLineNumber (), getColumnNumber ());
  }

  /**
   * Reports a fatal error and throws it.
   *
   * @param sMsg
   *        The message
   * @return Never returns; the return type allows <code>throw fatal (...)</code>.
   * @throws SAXException
   *         always
   */
  @NonNull
  protected final SAXException fatal (@NonNull final String sMsg) throws SAXException
  {
    final SAXParseException ex = createException (sMsg);
    if (m_aErrorHandler != null)
      m_aErrorHandler.fatalError (ex);
    throw ex;
  }

  /**
   * Reports a recoverable error (a violated validity constraint).
   *
   * @param sMsg
   *        The message
   * @throws SAXException
   *         if the error handler throws
   */
  protected final void error (@NonNull final String sMsg) throws SAXException
  {
    if (m_aErrorHandler != null)
      m_aErrorHandler.error (createException (sMsg));
  }

  /**
   * Reports a warning.
   *
   * @param sMsg
   *        The message
   * @throws SAXException
   *         if the error handler throws
   */
  protected final void warning (@NonNull final String sMsg) throws SAXException
  {
    if (m_aErrorHandler != null)
      m_aErrorHandler.warning (createException (sMsg));
  }

  /**
   * Describes a character for error messages.
   *
   * @param c
   *        The character, or a negative value for the end of input
   * @return "end of input" for a negative value, the quoted character for printable ASCII (#x21 to
   *         #x7E), the upper case hexadecimal form "#x..." otherwise.
   */
  @NonNull
  protected static String charDesc (final int c)
  {
    if (c < 0)
      return "end of input";
    if (c >= 0x21 && c < 0x7F)
      return "'" + (char) c + "'";
    return "#x" + Integer.toHexString (c).toUpperCase (Locale.ROOT);
  }

  /**
   * Reads more characters into the current buffer. Moves the unread part (from the mark if set) to
   * the start and grows the buffer if needed.
   *
   * @return <code>false</code> if the current entity has no more characters.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on an encoding error
   */
  protected final boolean fill () throws IOException, SAXException
  {
    final InputFrame aFrame = m_aFrame;
    // An internal entity frame has no reader: its whole replacement text is already in the buffer,
    // which is the entity's own array and must never be shifted or written
    if (aFrame.m_aReader == null || aFrame.m_bEOF)
      return false;
    final int nKeep = m_nMark >= 0 ? Math.min (m_nMark, m_nPos) : m_nPos;
    if (nKeep > 0)
    {
      onBeforeBufferShift (nKeep);
      final int nRemaining = m_nEnd - nKeep;
      if (nRemaining > 0)
        System.arraycopy (m_aBuf, nKeep, m_aBuf, 0, nRemaining);
      m_nEnd = nRemaining;
      m_nPos -= nKeep;
      m_nLineStart -= nKeep;
      if (m_nMark >= 0)
        m_nMark -= nKeep;
    }
    // Still full after the shift (a long token from the mark on): grow; the frame must see the new
    // array too
    if (m_nEnd == m_aBuf.length)
    {
      m_aBuf = Arrays.copyOf (m_aBuf, m_aBuf.length * 2);
      aFrame.m_aBuf = m_aBuf;
    }
    try
    {
      while (true)
      {
        final int nRead = aFrame.m_aReader.read (m_aBuf, m_nEnd, m_aBuf.length - m_nEnd);
        if (nRead < 0)
        {
          aFrame.m_bEOF = true;
          return false;
        }
        if (nRead > 0)
        {
          if (aFrame.m_bXml11LineEnds)
          {
            // a chunk of only the LF or NEL after a CR of the previous chunk: read again
            final int nNewEnd = _normaliseXml11LineEnds (aFrame, m_nEnd, m_nEnd + nRead);
            if (nNewEnd == m_nEnd)
              continue;
            m_nEnd = nNewEnd;
          }
          else
            m_nEnd += nRead;
          return true;
        }
        // A reader may return 0 without being at the end: read again
      }
    }
    catch (final CharacterCodingException ex)
    {
      throw fatal ("Invalid byte sequence in the encoding of the entity: " + ex.getMessage ());
    }
  }

  /**
   * Normalises the line ends of XML 1.1 (section 2.11) in a range of the current buffer in place:
   * CR LF, CR NEL, CR, NEL and LSEP each become one LF. The range is compacted; a CR at its end is
   * remembered in the frame, so that an LF or NEL at the start of the next range is dropped.
   *
   * @param aFrame
   *        The current frame
   * @param nFrom
   *        The first index of the range
   * @param nTo
   *        The end index of the range (exclusive)
   * @return The new end index of the range
   */
  private int _normaliseXml11LineEnds (@NonNull final InputFrame aFrame, final int nFrom, final int nTo)
  {
    final char [] aBuf = m_aBuf;
    boolean bAfterCR = aFrame.m_bXml11AfterCR;
    int nW = nFrom;
    for (int nR = nFrom; nR < nTo; nR++)
    {
      final char c = aBuf[nR];
      if (bAfterCR)
      {
        bAfterCR = false;
        if (c == '\n' || c == 0x85)
          continue;
      }
      if (c == '\r')
      {
        aBuf[nW++] = '\n';
        bAfterCR = true;
      }
      else
        if (c == 0x85 || c == 0x2028)
          aBuf[nW++] = '\n';
        else
          aBuf[nW++] = c;
    }
    aFrame.m_bXml11AfterCR = bAfterCR;
    return nW;
  }

  /**
   * Called by {@link #fill()} before the characters before the given index are dropped from the
   * current buffer and the rest is moved to the start.
   *
   * @param nKeep
   *        The index of the first character that is kept
   */
  protected void onBeforeBufferShift (final int nKeep)
  {}

  /**
   * Makes sure at least n characters are available from the current position.
   *
   * @param n
   *        Number of characters
   * @return <code>false</code> if the entity ends before
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final boolean ensure (final int n) throws IOException, SAXException
  {
    while (m_nEnd - m_nPos < n)
      if (!fill ())
        return false;
    return true;
  }

  /**
   * @return The current character or -1 at the end of the current entity.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final int peek () throws IOException, SAXException
  {
    if (m_nPos < m_nEnd)
      return m_aBuf[m_nPos];
    if (fill ())
      return m_aBuf[m_nPos];
    return -1;
  }

  /**
   * @param s
   *        The ASCII string to look for at the current position
   * @return <code>true</code> if the input continues with it. Nothing is consumed.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final boolean lookingAt (@NonNull final String s) throws IOException, SAXException
  {
    final int nLen = s.length ();
    if (!ensure (nLen))
      return false;
    for (int i = 0; i < nLen; i++)
      if (m_aBuf[m_nPos + i] != s.charAt (i))
        return false;
    return true;
  }

  /**
   * Consumes the given string if the input continues with it.
   *
   * @param s
   *        The ASCII string
   * @return <code>true</code> if consumed
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final boolean skipString (@NonNull final String s) throws IOException, SAXException
  {
    if (!lookingAt (s))
      return false;
    m_nPos += s.length ();
    return true;
  }

  /**
   * Consumes one character, counting lines and normalising CR LF.
   *
   * @return The character (CR normalised to LF in external entities) or -1 at the end.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final int read () throws IOException, SAXException
  {
    if (m_nPos >= m_nEnd && !fill ())
      return -1;
    final char c = m_aBuf[m_nPos++];
    if (c == '\n')
    {
      m_nLine++;
      m_nLineStart = m_nPos;
    }
    else
      if (c == '\r' && m_aFrame.m_aReader != null)
      {
        // Line ends are normalised only where they are read from input (XML 1.0 section 2.11): a CR
        // in replacement text came from a character reference and is kept
        if (m_nPos < m_nEnd || fill ())
          if (m_aBuf[m_nPos] == '\n')
            m_nPos++;
        m_nLine++;
        m_nLineStart = m_nPos;
        return '\n';
      }
    return c;
  }

  /**
   * Skips white space within the current entity.
   *
   * @return <code>true</code> if at least one white space character was skipped.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on encoding error
   */
  protected final boolean skipWS () throws IOException, SAXException
  {
    boolean bSkipped = false;
    while (true)
    {
      if (m_nPos >= m_nEnd && !fill ())
        return bSkipped;
      final char c = m_aBuf[m_nPos];
      if (c == ' ' || c == '\t')
        m_nPos++;
      else
        if (c == '\n' || c == '\r')
          read ();
        else
          return bSkipped;
      bSkipped = true;
    }
  }

  /**
   * Empties the token buffer.
   */
  protected final void tokReset ()
  {
    m_nTokLen = 0;
  }

  /**
   * Appends a character to the token buffer, growing it if needed.
   *
   * @param c
   *        The character to append
   */
  protected final void tokAppend (final char c)
  {
    if (m_nTokLen == m_aTok.length)
      m_aTok = Arrays.copyOf (m_aTok, m_aTok.length * 2);
    m_aTok[m_nTokLen++] = c;
  }

  /**
   * Appends a range of characters to the token buffer, growing it if needed.
   *
   * @param aBuf
   *        The source array
   * @param nOfs
   *        The index of the first character to append
   * @param nLen
   *        The number of characters to append
   */
  protected final void tokAppend (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    if (m_nTokLen + nLen > m_aTok.length)
      m_aTok = Arrays.copyOf (m_aTok, Math.max (m_aTok.length * 2, m_nTokLen + nLen));
    System.arraycopy (aBuf, nOfs, m_aTok, m_nTokLen, nLen);
    m_nTokLen += nLen;
  }

  /**
   * Appends a code point to the token buffer, as a surrogate pair if it is outside the BMP.
   *
   * @param nCP
   *        The code point to append
   */
  protected final void tokAppendCodePoint (final int nCP)
  {
    if (nCP < 0x10000)
      tokAppend ((char) nCP);
    else
    {
      tokAppend (Character.highSurrogate (nCP));
      tokAppend (Character.lowSurrogate (nCP));
    }
  }

  /**
   * @return A new string with the current content of the token buffer. Never <code>null</code>.
   */
  @NonNull
  protected final String tokString ()
  {
    return new String (m_aTok, 0, m_nTokLen);
  }

  /**
   * Checks the character at the current position (which must be available) for being a legal XML
   * character, consuming a surrogate pair as a whole.
   *
   * @return The code point (pair combined).
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on an illegal character
   */
  protected final int readCheckedCodePoint () throws IOException, SAXException
  {
    final int c = read ();
    if (c < 0)
      return c;
    if (c < 0x20)
    {
      // XML 1.1: the replacement text of an internal entity may contain every control character
      // but #x0, as it can only come from a character reference
      if (c != '\n' && c != '\t' && c != '\r' && !(m_bXml11 && m_aFrame.m_aReader == null && c != 0))
        throw fatal ("Invalid XML character " + charDesc (c));
      return c;
    }
    if (c < 0xD800)
    {
      // XML 1.1: the restricted characters #x7F-#x9F (#x85 is a line end and never gets here) only
      // as character references, i.e. not in text read from an entity
      if (c >= 0x7F && c <= 0x9F && m_bXml11 && m_aFrame.m_aReader != null)
        throw fatal ("The restricted character " +
                     charDesc (c) +
                     " must be written as a character reference in XML 1.1");
      return c;
    }
    if (c <= 0xDBFF)
    {
      final int c2 = peek ();
      if (c2 < 0xDC00 || c2 > 0xDFFF)
        throw fatal ("Invalid surrogate pair (high surrogate " + charDesc (c) + " followed by " + charDesc (c2) + ")");
      m_nPos++;
      return Character.toCodePoint ((char) c, (char) c2);
    }
    if (c <= 0xDFFF || c == 0xFFFE || c == 0xFFFF)
      throw fatal ("Invalid XML character " + charDesc (c));
    return c;
  }

  /**
   * Slow path of name scanning: any characters, names across buffer boundaries.
   *
   * @param bNmtoken
   *        <code>true</code> to scan an Nmtoken (no special first character)
   * @return The name or <code>null</code> if there is no name at the current position.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  @Nullable
  protected final XmlName scanNameSlow (final boolean bNmtoken) throws IOException, SAXException
  {
    // The mark keeps the start of the name in the buffer across fills; the caller's mark is
    // restored afterwards
    final int nOldMark = m_nMark;
    m_nMark = m_nPos;
    try
    {
      int h = 0;
      boolean bFirst = true;
      final int nMaxLen = m_aSettings.getMaxNameLength ();
      while (true)
      {
        if (m_nPos >= m_nEnd && !fill ())
          break;
        final char c = m_aBuf[m_nPos];
        if (c < 0x80)
        {
          if (bFirst && !bNmtoken ? !NAME_START_ASCII[c] : !NAME_ASCII[c])
            break;
          h = SymbolTable.hashStep (h, c);
          m_nPos++;
        }
        else
          if (Character.isHighSurrogate (c))
          {
            if (m_nPos + 1 >= m_nEnd && !fill ())
              throw fatal ("Invalid surrogate pair at the end of the input");
            final char c2 = m_aBuf[m_nPos + 1];
            if (!Character.isLowSurrogate (c2))
              throw fatal ("Invalid surrogate pair (high surrogate " +
                           charDesc (c) +
                           " followed by " +
                           charDesc (c2) +
                           ")");
            final int nCP = Character.toCodePoint (c, c2);
            // NameStartChar and NameChar end at #xEFFFF (productions [4] and [4a]); the fourth
            // edition has no supplementary name characters at all
            if (!XmlChars.isNameCodePoint (nCP, m_eNameRules))
              break;
            h = SymbolTable.hashStep (SymbolTable.hashStep (h, c), c2);
            m_nPos += 2;
          }
          else
          {
            if (bFirst && !bNmtoken ? !XmlChars.isNCNameStartChar (c, m_eNameRules)
                                    : !XmlChars.isNCNameChar (c, m_eNameRules))
              break;
            h = SymbolTable.hashStep (h, c);
            m_nPos++;
          }
        bFirst = false;
        if (nMaxLen > 0 && m_nPos - m_nMark > nMaxLen)
          throw fatal ("The name is longer than the limit of " + nMaxLen + " characters");
      }
      if (bFirst)
        return null;
      return m_aSymbols.lookup (m_aBuf, m_nMark, m_nPos - m_nMark, h);
    }
    finally
    {
      m_nMark = nOldMark;
    }
  }

  /**
   * Scans a name. The common case (an ASCII name completely in the buffer) is handled inline.
   *
   * @return The name or <code>null</code> if there is no name at the current position.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  @Nullable
  protected final XmlName scanName () throws IOException, SAXException
  {
    final char [] aBuf = m_aBuf;
    final int nEnd = m_nEnd;
    final int nStart = m_nPos;
    int nPos = nStart;
    if (nPos < nEnd)
    {
      char c = aBuf[nPos];
      if (c < 0x80 && NAME_START_ASCII[c])
      {
        // Same hash as SymbolTable.hashStep, inlined
        int h = c;
        nPos++;
        while (nPos < nEnd)
        {
          c = aBuf[nPos];
          if (c < 0x80)
          {
            if (NAME_ASCII[c])
            {
              h = 31 * h + c;
              nPos++;
              continue;
            }
            final int nLen = nPos - nStart;
            final int nMaxLen = m_aSettings.getMaxNameLength ();
            // Too long: the slow path reports the error
            if (nMaxLen > 0 && nLen > nMaxLen)
              break;
            m_nPos = nPos;
            return m_aSymbols.lookup (aBuf, nStart, nLen, h);
          }
          break;
        }
      }
    }
    // A non-ASCII character or the end of the buffer: the slow path scans again from the start
    return scanNameSlow (false);
  }

  /**
   * Scans a name that is required here.
   *
   * @param sContext
   *        Description of where the name is expected, for the error message
   * @return The name
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         if there is no name
   */
  @NonNull
  protected final XmlName requireName (@NonNull final String sContext) throws IOException, SAXException
  {
    final XmlName ret = scanName ();
    if (ret == null)
      throw fatal ("A name is expected " + sContext + " but found " + charDesc (peek ()));
    return ret;
  }

  /**
   * Checks that a name has no colon when namespace processing is on (entity names, PI targets and
   * notation names, Namespaces in XML 1.0 section 7).
   *
   * @param aName
   *        The name
   * @param sWhat
   *        What it names
   * @throws SAXException
   *         if it contains a colon
   */
  protected final void checkNoColon (@NonNull final XmlName aName, @NonNull final String sWhat) throws SAXException
  {
    if (m_aSettings.isNamespaceAware () && aName.getQName ().indexOf (':') >= 0)
      throw fatal ("The " + sWhat + " '" + aName.getQName () + "' must not contain a colon");
  }

  /**
   * @param nCodePoint
   *        The value of a character reference
   * @return <code>true</code> if a character reference may refer to it: a character of XML 1.0, or
   *         of XML 1.1 in an XML 1.1 document (control characters but #x0 included).
   */
  protected final boolean isCharRefValue (final int nCodePoint)
  {
    return m_bXml11 ? XmlChars.isXml11Char (nCodePoint) : XmlChars.isXmlChar (nCodePoint);
  }

  /**
   * Scans a character reference after the leading <code>&amp;#</code>.
   *
   * @return The code point
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on syntax error or illegal character
   */
  protected final int scanCharRefAfterHash () throws IOException, SAXException
  {
    int c = read ();
    int nValue = 0;
    boolean bAny = false;
    if (c == 'x')
    {
      while (true)
      {
        c = read ();
        final int nDigit = Character.digit (c, 16);
        // Character.digit also accepts non-ASCII digits, which the grammar does not
        if (c >= 0x80 || nDigit < 0)
          break;
        bAny = true;
        nValue = nValue * 16 + nDigit;
        // Clamp to a value that is invalid anyway, so that long digit runs cannot overflow
        if (nValue > 0x10FFFF)
          nValue = 0x110000;
      }
    }
    else
    {
      while (c >= '0' && c <= '9')
      {
        bAny = true;
        nValue = nValue * 10 + (c - '0');
        if (nValue > 0x10FFFF)
          nValue = 0x110000;
        c = read ();
      }
    }
    if (!bAny)
      throw fatal ("Invalid character reference: digits expected");
    if (c != ';')
      throw fatal ("Invalid character reference: ';' expected but found " + charDesc (c));
    if (!isCharRefValue (nValue))
      throw fatal ("The character reference refers to an invalid XML character (#x" +
                   Integer.toHexString (nValue).toUpperCase (Locale.ROOT) +
                   ")");
    return nValue;
  }

  /**
   * @param aName
   *        An entity name
   * @return The character of a predefined entity, or -1 if it is not one.
   */
  protected static int getPredefinedEntityChar (@NonNull final XmlName aName)
  {
    // Names from the symbol table are interned, so identity comparison is correct
    final String s = aName.getQName ();
    switch (s.length ())
    {
      case 2:
        if (s == "lt")
          return '<';
        if (s == "gt")
          return '>';
        break;
      case 3:
        if (s == "amp")
          return '&';
        break;
      case 4:
        if (s == "apos")
          return '\'';
        if (s == "quot")
          return '"';
        break;
    }
    return -1;
  }

  /**
   * Scans a quoted literal into the token buffer without interpretation (system literals). Line
   * ends are normalised.
   *
   * @return The content
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  @NonNull
  protected final String scanSystemLiteral () throws IOException, SAXException
  {
    final int cQuote = read ();
    if (cQuote != '"' && cQuote != '\'')
      throw fatal ("A quoted system literal is expected but found " + charDesc (cQuote));
    tokReset ();
    while (true)
    {
      final int c = readCheckedCodePoint ();
      if (c < 0)
        throw fatal ("Unterminated system literal");
      if (c == cQuote)
        break;
      tokAppendCodePoint (c);
    }
    return tokString ();
  }

  /**
   * Scans a quoted public ID literal and normalises its white space.
   *
   * @return The normalised public ID
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  @NonNull
  protected final String scanPubidLiteral () throws IOException, SAXException
  {
    final int cQuote = read ();
    if (cQuote != '"' && cQuote != '\'')
      throw fatal ("A quoted public ID literal is expected but found " + charDesc (cQuote));
    // White space runs become one space, leading and trailing white space is dropped (XML 1.0
    // section 4.2.2); a tab is no PubidChar and is rejected below
    final StringBuilder aSB = new StringBuilder ();
    boolean bPendingSpace = false;
    while (true)
    {
      final int c = read ();
      if (c < 0)
        throw fatal ("Unterminated public ID literal");
      if (c == cQuote)
        break;
      if (!XmlChars.isPubidChar (c))
        throw fatal ("Invalid character " + charDesc (c) + " in public ID literal");
      if (c == ' ' || c == '\n' || c == '\r')
      {
        if (aSB.length () > 0)
          bPendingSpace = true;
      }
      else
      {
        if (bPendingSpace)
          aSB.append (' ');
        bPendingSpace = false;
        aSB.append ((char) c);
      }
    }
    return aSB.toString ();
  }

  /**
   * Scans a comment after the leading <code>&lt;!--</code> into the token buffer.
   *
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  protected final void scanCommentBody () throws IOException, SAXException
  {
    tokReset ();
    final boolean bNormEOL = m_aFrame.m_aReader != null;
    // XML 1.1: the fast run also stops at the restricted characters #x7F-#x9F, i.e. at everything
    // but ASCII, and readCheckedCodePoint decides
    final int nFastEnd = m_bXml11 ? 0x7F : 0xD800;
    while (true)
    {
      // fast run: stops at control characters and line ends, surrogates and #xFFFE/#xFFFF (all
      // need a check or normalisation) and at '-'
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      int nPos = m_nPos;
      final int nRunStart = nPos;
      while (nPos < nEnd)
      {
        final char c = aBuf[nPos];
        if ((c < 0x20) || (c >= nFastEnd) || (c == '-'))
          break;
        nPos++;
      }
      if (nPos > nRunStart)
        tokAppend (aBuf, nRunStart, nPos - nRunStart);
      m_nPos = nPos;
      if (!ensure (1))
        throw fatal ("Unterminated comment");
      final char c = m_aBuf[m_nPos];
      if (c == '-')
      {
        if (!ensure (2))
          throw fatal ("Unterminated comment");
        if (m_aBuf[m_nPos + 1] == '-')
        {
          // Production [15]: '--' may only appear as part of the end '-->'
          if (!ensure (3) || m_aBuf[m_nPos + 2] != '>')
            throw fatal ("The string '--' is not allowed in comments");
          m_nPos += 3;
          return;
        }
        tokAppend ('-');
        m_nPos++;
      }
      else
        if (c == '\r' && !bNormEOL)
        {
          tokAppend ('\r');
          m_nPos++;
        }
        else
        {
          final int nCP = readCheckedCodePoint ();
          tokAppendCodePoint (nCP);
        }
    }
  }

  /**
   * Scans a processing instruction after the leading <code>&lt;?</code>. The target is returned,
   * the data is left in the token buffer.
   *
   * @return The target name
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error
   */
  @NonNull
  protected final XmlName scanPI () throws IOException, SAXException
  {
    final XmlName aTarget = requireName ("as processing instruction target");
    final String sTarget = aTarget.getQName ();
    // Production [17]: every case variant of "xml" is reserved; the exact "xml" is a misplaced
    // XML declaration
    if (sTarget.length () == 3 && sTarget.equalsIgnoreCase ("xml"))
    {
      if (sTarget.equals ("xml"))
        throw fatal ("The XML declaration is only allowed at the very beginning of an entity");
      throw fatal ("The processing instruction target '" + sTarget + "' is reserved");
    }
    checkNoColon (aTarget, "processing instruction target");
    tokReset ();
    if (skipString ("?>"))
      return aTarget;
    if (!skipWS ())
      throw fatal ("White space is required between the processing instruction target and its data");
    final boolean bNormEOL = m_aFrame.m_aReader != null;
    // as for comments
    final int nFastEnd = m_bXml11 ? 0x7F : 0xD800;
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      int nPos = m_nPos;
      final int nRunStart = nPos;
      while (nPos < nEnd)
      {
        final char c = aBuf[nPos];
        if ((c < 0x20) || (c >= nFastEnd) || (c == '?'))
          break;
        nPos++;
      }
      if (nPos > nRunStart)
        tokAppend (aBuf, nRunStart, nPos - nRunStart);
      m_nPos = nPos;
      if (!ensure (1))
        throw fatal ("Unterminated processing instruction");
      final char c = m_aBuf[m_nPos];
      if (c == '?')
      {
        if (ensure (2) && m_aBuf[m_nPos + 1] == '>')
        {
          m_nPos += 2;
          return aTarget;
        }
        tokAppend ('?');
        m_nPos++;
      }
      else
        if (c == '\r' && !bNormEOL)
        {
          tokAppend ('\r');
          m_nPos++;
        }
        else
          tokAppendCodePoint (readCheckedCodePoint ());
    }
  }

  private void _requireEq () throws IOException, SAXException
  {
    skipWS ();
    if (read () != '=')
      throw fatal ("'=' expected in the XML declaration");
    skipWS ();
  }

  @NonNull
  private String _scanDeclValue () throws IOException, SAXException
  {
    final int cQuote = read ();
    if (cQuote != '"' && cQuote != '\'')
      throw fatal ("A quoted value is expected in the XML declaration but found " + charDesc (cQuote));
    final StringBuilder aSB = new StringBuilder ();
    while (true)
    {
      final int c = read ();
      if (c < 0)
        throw fatal ("Unterminated value in the XML declaration");
      if (c == cQuote)
        return aSB.toString ();
      if (c == '<' || c == '>' || c == '?')
        throw fatal ("Unterminated value in the XML declaration");
      aSB.append ((char) c);
    }
  }

  /**
   * Scans an XML declaration or a text declaration if the current entity starts with one.
   *
   * @param bTextDecl
   *        <code>true</code> for a text declaration (external entity), <code>false</code> for the
   *        XML declaration of the document entity
   * @param aFrame
   *        The frame to store version and encoding in
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on syntax error
   */
  protected final void scanXmlDeclIfPresent (final boolean bTextDecl,
                                             @NonNull final InputFrame aFrame) throws IOException, SAXException
  {
    _scanXmlDeclIfPresent (bTextDecl, aFrame);
    if (!bTextDecl)
    {
      // the version of the document entity decides for the whole document (XML 1.1 section 4.3.4)
      m_bXml11 = m_aSettings.isXml11Enabled () && "1.1".equals (aFrame.m_sVersion);
      // the name rules of XML 1.1 are those of XML 1.0 (Fifth Edition)
      m_eNameRules = m_bXml11 ? EXmlNameRules.FIFTH_EDITION : m_aSettings.getNameRules ();
    }
    if (m_bXml11)
    {
      // NEL and LSEP are only recognised after the declaration (XML 1.1 section 2.11): normalise
      // what is already in the buffer, fill () does the rest
      aFrame.m_bXml11LineEnds = true;
      m_nEnd = _normaliseXml11LineEnds (aFrame, m_nPos, m_nEnd);
    }
  }

  private void _scanXmlDeclIfPresent (final boolean bTextDecl,
                                      @NonNull final InputFrame aFrame) throws IOException, SAXException
  {
    // The white space after "<?xml" distinguishes the declaration from a PI such as
    // "<?xml-stylesheet"
    if (!ensure (6) ||
        m_aBuf[m_nPos] != '<' ||
        m_aBuf[m_nPos + 1] != '?' ||
        m_aBuf[m_nPos + 2] != 'x' ||
        m_aBuf[m_nPos + 3] != 'm' ||
        m_aBuf[m_nPos + 4] != 'l' ||
        !XmlChars.isWS (m_aBuf[m_nPos + 5]))
      return;
    m_nPos += 5;
    final String sWhat = bTextDecl ? "text declaration" : "XML declaration";
    boolean bWS = skipWS ();
    String sVersion = null;
    if (skipString ("version"))
    {
      if (!bWS)
        throw fatal ("White space is required before 'version' in the " + sWhat);
      _requireEq ();
      sVersion = _scanDeclValue ();
      if (!_isValidVersion (sVersion))
        throw fatal ("Invalid XML version '" + sVersion + "'");
      bWS = skipWS ();
    }
    else
      if (!bTextDecl)
        throw fatal ("The version is required in the XML declaration");
    String sEncoding = null;
    if (skipString ("encoding"))
    {
      if (!bWS)
        throw fatal ("White space is required before 'encoding' in the " + sWhat);
      _requireEq ();
      sEncoding = _scanDeclValue ();
      if (!XmlEncodingDetector.isValidEncName (sEncoding))
        throw fatal ("Invalid encoding name '" + sEncoding + "'");
      bWS = skipWS ();
    }
    else
      if (bTextDecl)
        throw fatal ("The encoding is required in a text declaration");
    if (!bTextDecl && skipString ("standalone"))
    {
      if (!bWS)
        throw fatal ("White space is required before 'standalone' in the XML declaration");
      _requireEq ();
      final String sStandalone = _scanDeclValue ();
      if (sStandalone.equals ("yes"))
        m_nStandalone = 1;
      else
        if (sStandalone.equals ("no"))
          m_nStandalone = 2;
        else
          throw fatal ("The standalone declaration must be 'yes' or 'no' but is '" + sStandalone + "'");
      skipWS ();
    }
    if (!skipString ("?>"))
      throw fatal ("'?>' expected at the end of the " + sWhat + " but found " + charDesc (peek ()));
    if (bTextDecl &&
        sVersion != null &&
        !sVersion.equals ("1.0") &&
        (m_sXmlVersion == null || m_sXmlVersion.equals ("1.0")))
      throw fatal ("An XML 1.0 document must not refer to an entity of XML version " + sVersion);
    if (sVersion != null)
      aFrame.m_sVersion = sVersion;
    if (sEncoding != null && aFrame.m_sEncoding == null)
      aFrame.m_sEncoding = sEncoding;
    if (!bTextDecl)
      m_sDeclaredEncoding = sEncoding;
  }

  private static boolean _isValidVersion (@NonNull final String s)
  {
    // Production [26] VersionNum: '1.' [0-9]+
    if (s.length () < 3 || !s.startsWith ("1."))
      return false;
    for (int i = 2; i < s.length (); i++)
      if (s.charAt (i) < '0' || s.charAt (i) > '9')
        return false;
    return true;
  }

  /**
   * Makes the frame the current one, saving the state of the previous current frame.
   *
   * @param aFrame
   *        The new frame
   */
  protected final void pushFrame (@NonNull final InputFrame aFrame)
  {
    final InputFrame aOld = m_aFrame;
    // The current frame's state is held in the scanner fields while it is active: write it back
    if (aOld != null)
    {
      aOld.m_aBuf = m_aBuf;
      aOld.m_nPos = m_nPos;
      aOld.m_nEnd = m_nEnd;
      aOld.m_nLine = m_nLine;
      aOld.m_nLineStart = m_nLineStart;
      aFrame.m_nDepth = aOld.m_nDepth + 1;
    }
    aFrame.m_aParent = aOld;
    m_aFrame = aFrame;
    m_aBuf = aFrame.m_aBuf;
    m_nPos = aFrame.m_nPos;
    m_nEnd = aFrame.m_nEnd;
    m_nLine = aFrame.m_nLine;
    m_nLineStart = aFrame.m_nLineStart;
    // Marks the entity for the recursion check (WFC: No Recursion)
    if (aFrame.m_aEntity != null)
      aFrame.m_aEntity.setInUse (true);
  }

  /**
   * Removes the current frame and continues with its parent.
   *
   * @throws IOException
   *         on close error
   */
  protected final void popFrame () throws IOException
  {
    final InputFrame aOld = m_aFrame;
    if (aOld.m_aEntity != null)
      aOld.m_aEntity.setInUse (false);
    if (aOld.m_aReader != null)
      aOld.m_aReader.close ();
    final InputFrame aFrame = aOld.m_aParent;
    m_aFrame = aFrame;
    if (aFrame != null)
    {
      m_aBuf = aFrame.m_aBuf;
      m_nPos = aFrame.m_nPos;
      m_nEnd = aFrame.m_nEnd;
      m_nLine = aFrame.m_nLine;
      m_nLineStart = aFrame.m_nLineStart;
    }
  }

  /**
   * Keeps the buffer of the document entity for the next parse. Called when the parse is over and
   * before the frames are dropped.
   */
  protected final void retainDocumentBuffer ()
  {
    final InputFrame aDoc = m_aDocFrame;
    if (aDoc != null)
    {
      final char [] aBuf = aDoc == m_aFrame ? m_aBuf : aDoc.m_aBuf;
      // A buffer grown by a very long token is not kept, so a reused parser does not hold on to it
      if (aBuf != null && aBuf.length <= MAX_RETAINED_CHAR_BUFFER)
        m_aSpareChars = aBuf;
      m_aDocFrame = null;
    }
  }

  /**
   * Counts an entity expansion against the limits.
   *
   * @param aEntity
   *        The entity
   * @param nSize
   *        Its size in characters (if known, otherwise 0)
   * @throws SAXException
   *         if a limit is exceeded
   */
  protected final void countExpansion (@NonNull final DtdEntityDecl aEntity, final int nSize) throws SAXException
  {
    m_nEntityExpansions++;
    final int nLimit = m_aSettings.getEntityExpansionLimit ();
    if (nLimit > 0 && m_nEntityExpansions > nLimit)
      throw fatal ("The parser has encountered more than " +
                   nLimit +
                   " entity expansions in this document; this is the limit imposed by the application");
    m_nTotalEntitySize += nSize;
    final int nTotalLimit = m_aSettings.getTotalEntitySizeLimit ();
    if (nTotalLimit > 0 && m_nTotalEntitySize > nTotalLimit)
      throw fatal ("The accumulated size of entities exceeds the limit of " + nTotalLimit + " characters");
    final int nSizeLimit = aEntity.isParameter () ? m_aSettings.getMaxParameterEntitySize ()
                                                  : m_aSettings.getMaxGeneralEntitySize ();
    if (nSizeLimit > 0 && nSize > nSizeLimit)
      throw fatal ("The size of entity '" +
                   aEntity.getName () +
                   "' exceeds the limit of " +
                   nSizeLimit +
                   " characters");
  }

  /**
   * Creates the frame of an internal entity.
   *
   * @param aEntity
   *        The entity
   * @param sReportName
   *        Name for reporting
   * @return The new frame (not yet pushed)
   */
  @NonNull
  protected static InputFrame createInternalFrame (@NonNull final DtdEntityDecl aEntity,
                                                   @NonNull final String sReportName)
  {
    final InputFrame aFrame = new InputFrame ();
    aFrame.m_aEntity = aEntity;
    aFrame.m_sReportName = sReportName;
    // Scanned in place from the entity's own array (no copy): without a reader fill () never
    // shifts it and read () never normalises in it, so it stays unmodified for the next expansion
    aFrame.m_aBuf = aEntity.getValue ();
    aFrame.m_nPos = 0;
    aFrame.m_nEnd = aFrame.m_aBuf.length;
    aFrame.m_bEOF = true;
    return aFrame;
  }

  /**
   * Asks the entity resolver for a resource.
   *
   * @param sName
   *        The name for an {@link EntityResolver2} ("[dtd]", "%name" or "name"). May be
   *        <code>null</code> (XInclude, as in the JDK).
   * @param sPublicID
   *        Public ID. May be <code>null</code>.
   * @param sSystemID
   *        System ID as written. May not be <code>null</code>.
   * @param sBaseURI
   *        Base URI to resolve against. May be <code>null</code>.
   * @param sAbsolute
   *        The system ID resolved against the base URI. May not be <code>null</code>.
   * @return The input source of the resolver, with public and system ID set, or <code>null</code>
   *         if there is no resolver or it supplied nothing.
   * @throws IOException
   *         from the resolver, or if the resolver returned an empty input source
   * @throws SAXException
   *         from the resolver
   */
  @Nullable
  protected final InputSource resolveByEntityResolver (@Nullable final String sName,
                                                       @Nullable final String sPublicID,
                                                       @NonNull final String sSystemID,
                                                       @Nullable final String sBaseURI,
                                                       @NonNull final String sAbsolute) throws IOException, SAXException
  {
    InputSource aSrc = null;
    final EntityResolver aResolver = m_aSettings.getEntityResolver ();
    // EntityResolver2 gets the system ID as written plus the base URI, the SAX1 resolver the
    // absolute one
    if (aResolver instanceof final EntityResolver2 aResolver2)
      aSrc = aResolver2.resolveEntity (sName, sPublicID, sBaseURI, sSystemID);
    else
      if (aResolver != null)
        aSrc = aResolver.resolveEntity (sPublicID, sAbsolute);
    if (aSrc == null)
      return null;

    if (aSrc.getCharacterStream () == null && aSrc.getByteStream () == null && aSrc.getSystemId () == null)
    {
      // like the JDK: an input source the resolver left empty is an error, never a reason to open
      // the declared system ID, which would bypass the accessExternalDTD check
      throw new IOException ("The entity resolver returned an input source with neither a stream nor a system ID for '" +
                             sAbsolute +
                             "'");
    }

    if (aSrc.getPublicId () == null)
      aSrc.setPublicId (sPublicID);
    if (aSrc.getSystemId () == null)
      aSrc.setSystemId (sAbsolute);
    return aSrc;
  }

  /**
   * Resolves a resource to an input source: through the entity resolver if there is one, otherwise
   * an input source with the absolute system ID.
   *
   * @param sName
   *        The name for an {@link EntityResolver2} ("[dtd]", "%name" or "name").
   * @param sPublicID
   *        Public ID. May be <code>null</code>.
   * @param sSystemID
   *        System ID as written. May not be <code>null</code>.
   * @param sBaseURI
   *        Base URI to resolve against. May be <code>null</code>.
   * @param sAllowedProtocols
   *        The protocols that may be opened when the resolver supplies nothing, in the form of
   *        {@link javax.xml.XMLConstants#ACCESS_EXTERNAL_DTD}. <code>null</code> for no check.
   * @return The input source, with public and system ID set. Never <code>null</code>.
   * @throws IOException
   *         from the resolver, or if the resolver returned an empty input source
   * @throws SAXException
   *         from the resolver, or if the access is not allowed
   */
  @NonNull
  private InputSource _resolveExternal (@NonNull final String sName,
                                        @Nullable final String sPublicID,
                                        @NonNull final String sSystemID,
                                        @Nullable final String sBaseURI,
                                        @Nullable final String sAllowedProtocols) throws IOException, SAXException
  {
    final String sAbsolute = UriHelper.resolve (sSystemID, sBaseURI);
    final InputSource aSrc = resolveByEntityResolver (sName, sPublicID, sSystemID, sBaseURI, sAbsolute);
    if (aSrc != null)
      return aSrc;

    // The access restriction applies to what the parser opens itself, not to what the resolver
    // supplies
    if (sAllowedProtocols != null && !UriHelper.isAccessAllowed (sAbsolute, sAllowedProtocols))
      throw fatal ("External access to '" +
                   sAbsolute +
                   "' is not allowed due to the restriction set by the accessExternalDTD property");

    final InputSource ret = new InputSource (sAbsolute);
    ret.setPublicId (sPublicID);
    return ret;
  }

  /**
   * Opens a resource as input source: through the entity resolver if there is one, otherwise by
   * opening the URL.
   *
   * @param sName
   *        The name for the entity resolver ("[dtd]", "%name" or "name")
   * @param sPublicID
   *        Public ID. May be <code>null</code>.
   * @param sSystemID
   *        System ID as written. May not be <code>null</code>.
   * @param sBaseURI
   *        Base URI to resolve against. May be <code>null</code>.
   * @return The opened frame (not yet pushed); its text declaration is not yet scanned.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         from the resolver or on encoding errors
   */
  @NonNull
  protected final InputFrame openExternal (@NonNull final String sName,
                                           @Nullable final String sPublicID,
                                           @NonNull final String sSystemID,
                                           @Nullable final String sBaseURI) throws IOException, SAXException
  {
    final InputSource aSrc = _resolveExternal (sName,
                                               sPublicID,
                                               sSystemID,
                                               sBaseURI,
                                               m_aSettings.getAccessExternalDtd ());
    return openInputSource (aSrc, null, false);
  }

  /**
   * Opens an input source.
   *
   * @param aSrc
   *        The input source
   * @param sBaseURI
   *        The base URI to make a relative system ID absolute. May be <code>null</code>.
   * @param bDocument
   *        <code>true</code> for the document entity: its buffers are reused between parses
   * @return The frame (not yet pushed)
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         if the encoding cannot be decoded
   */
  @SuppressWarnings ("resource")
  @NonNull
  protected final InputFrame openInputSource (@NonNull final InputSource aSrc,
                                              @Nullable final String sBaseURI,
                                              final boolean bDocument) throws IOException, SAXException
  {
    final InputFrame aFrame = new InputFrame ();
    aFrame.m_bExternal = true;
    aFrame.m_sPublicID = aSrc.getPublicId ();
    var sSystemID = aSrc.getSystemId ();
    if (sSystemID != null)
      sSystemID = UriHelper.resolve (sSystemID, sBaseURI);
    aFrame.m_sSystemID = sSystemID;
    aFrame.m_sBaseURI = sSystemID;
    aFrame.m_nLine = 1;

    final int nBufSize = m_aSettings.getCharBufferSize ();
    Reader aReader = aSrc.getCharacterStream ();
    if (aReader != null)
      aFrame.m_sEncoding = null;
    else
    {
      InputStream aIS = aSrc.getByteStream ();
      if (aIS == null)
      {
        if (sSystemID == null)
          throw new IOException ("The input source has neither a stream nor a system ID");
        aIS = openURL (sSystemID);
      }

      byte [] aBytes = bDocument ? m_aSpareBytes : null;
      if (aBytes == null)
      {
        aBytes = new byte [Math.max (512, m_aSettings.getFlavour ().getByteBufferSize ())];
        if (bDocument)
          m_aSpareBytes = aBytes;
      }

      final XmlEncodingDetector.Result aRes;
      try
      {
        aRes = XmlEncodingDetector.detect (aIS, aSrc.getEncoding (), aBytes);
      }
      catch (final IOException | RuntimeException ex)
      {
        // there is no frame yet that would close the stream
        try
        {
          aIS.close ();
        }
        catch (final IOException ex2)
        {
          ex.addSuppressed (ex2);
        }
        throw ex;
      }

      if (aRes.getError () != null)
      {
        aIS.close ();
        // report at the start of the entity
        final SAXParseException ex = new SAXParseException (aRes.getError (), aFrame.m_sPublicID, sSystemID, 1, 1);
        if (m_aErrorHandler != null)
          m_aErrorHandler.fatalError (ex);
        throw ex;
      }

      aReader = aRes.getReader ();
      aFrame.m_sEncoding = aRes.getEncoding ();
    }
    aFrame.m_aReader = aReader;
    char [] aChars = null;
    if (bDocument)
    {
      aChars = m_aSpareChars;
      m_aSpareChars = null;
      m_aDocFrame = aFrame;
    }
    if (aChars == null || aChars.length < nBufSize)
      aChars = new char [nBufSize];
    aFrame.m_aBuf = aChars;
    aFrame.m_nPos = 0;
    aFrame.m_nEnd = 0;
    return aFrame;
  }

  /**
   * Opens a URL for reading.
   *
   * @param sSystemID
   *        The absolute URL. May not be <code>null</code>.
   * @return The stream. Never <code>null</code>.
   * @throws IOException
   *         if the URL is invalid or cannot be opened
   */
  @NonNull
  protected static InputStream openURL (@NonNull final String sSystemID) throws IOException
  {
    try
    {
      final URL aURL = new URI (sSystemID).toURL ();
      return aURL.openStream ();
    }
    catch (final URISyntaxException | IllegalArgumentException ex)
    {
      throw new IOException ("Invalid system ID '" + sSystemID + "'", ex);
    }
  }
}
