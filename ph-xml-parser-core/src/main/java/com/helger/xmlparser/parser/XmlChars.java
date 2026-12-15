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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;

/**
 * Character classes of XML 1.0 (Fifth Edition) and Namespaces in XML 1.0 (Third Edition). The
 * checks of the hot loops use the ASCII flag table {@link #ASCII_FLAGS}; everything else is a
 * range check or a bit set lookup for the Basic Multilingual Plane.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlChars
{
  /** ASCII flag: the character may start a name (without the colon) */
  public static final byte F_NAME_START = 0x01;
  /** ASCII flag: the character may occur in a name (without the colon) */
  public static final byte F_NAME = 0x02;
  /** ASCII flag: white space (#x20, #x9, #xD, #xA) */
  public static final byte F_WS = 0x04;
  /**
   * ASCII flag: the character ends or interrupts a run of plain character data in content
   * (<code>&lt;</code>, <code>&amp;</code>, <code>]</code>, CR, LF and every invalid control
   * character)
   */
  public static final byte F_TEXT_SPECIAL = 0x08;
  /**
   * ASCII flag: the character interrupts a run of plain characters in an attribute value
   * (<code>&lt;</code>, <code>&amp;</code>, both quotes, TAB, CR, LF and every invalid control
   * character)
   */
  public static final byte F_ATTR_SPECIAL = 0x10;
  /** ASCII flag: a public ID character */
  public static final byte F_PUBID = 0x20;
  /** ASCII flag: not an XML character at all */
  public static final byte F_INVALID = 0x40;

  /** The flags of all ASCII characters */
  public static final byte [] ASCII_FLAGS = new byte [128];

  /**
   * For every UTF-16 code unit: non-zero if it ends a run of plain character data in content:
   * markup characters (<code>&lt; &amp; ]</code>), CR and LF, every character that is not allowed
   * (controls, U+FFFE, U+FFFF) and all surrogates (which need a pair check). One table lookup per
   * character in the hottest loop of the scanner.
   */
  public static final byte [] TEXT_STOP = new byte [65536];
  /**
   * For every UTF-16 code unit: non-zero if it ends a run of plain characters in an attribute
   * value: <code>&lt; &amp;</code>, both quotes, TAB, CR, LF, everything not allowed and all
   * surrogates.
   */
  public static final byte [] ATTR_STOP = new byte [65536];

  // One bit per BMP character
  private static final long [] BMP_NAME_START = new long [1024];
  private static final long [] BMP_NAME = new long [1024];

  private static void _setRange (final long @NonNull [] aBits, final int nFrom, final int nToInclusive)
  {
    for (int i = nFrom; i <= nToInclusive; i++)
      aBits[i >>> 6] |= 1L << (i & 63);
  }

  static
  {
    for (int i = 0; i < 0x20; i++)
      ASCII_FLAGS[i] = F_INVALID | F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    // TAB is plain text in content, but becomes a space in attribute values (section 3.3.3)
    ASCII_FLAGS['\t'] = F_WS | F_ATTR_SPECIAL;
    ASCII_FLAGS['\n'] = F_WS | F_TEXT_SPECIAL | F_ATTR_SPECIAL | F_PUBID;
    ASCII_FLAGS['\r'] = F_WS | F_TEXT_SPECIAL | F_ATTR_SPECIAL | F_PUBID;
    ASCII_FLAGS[' '] = F_WS | F_PUBID;
    for (int c = 'a'; c <= 'z'; c++)
      ASCII_FLAGS[c] = F_NAME_START | F_NAME | F_PUBID;
    for (int c = 'A'; c <= 'Z'; c++)
      ASCII_FLAGS[c] = F_NAME_START | F_NAME | F_PUBID;
    for (int c = '0'; c <= '9'; c++)
      ASCII_FLAGS[c] = F_NAME | F_PUBID;
    ASCII_FLAGS['_'] = F_NAME_START | F_NAME | F_PUBID;
    ASCII_FLAGS['-'] = F_NAME | F_PUBID;
    ASCII_FLAGS['.'] = F_NAME | F_PUBID;
    for (final char c : "'()+,/:=?;!*#@$%".toCharArray ())
      ASCII_FLAGS[c] |= F_PUBID;
    ASCII_FLAGS['<'] |= F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    ASCII_FLAGS['&'] |= F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    // ']' only to detect "]]>", which is not allowed in content (section 2.4)
    ASCII_FLAGS[']'] |= F_TEXT_SPECIAL;
    ASCII_FLAGS['"'] |= F_ATTR_SPECIAL;
    ASCII_FLAGS['\''] |= F_ATTR_SPECIAL;

    for (int c = 0; c < 128; c++)
    {
      if ((ASCII_FLAGS[c] & F_TEXT_SPECIAL) != 0)
        TEXT_STOP[c] = 1;
      if ((ASCII_FLAGS[c] & F_ATTR_SPECIAL) != 0)
        ATTR_STOP[c] = 1;
    }
    for (int c = 0xD800; c <= 0xDFFF; c++)
    {
      TEXT_STOP[c] = 1;
      ATTR_STOP[c] = 1;
    }
    TEXT_STOP[0xFFFE] = 1;
    TEXT_STOP[0xFFFF] = 1;
    ATTR_STOP[0xFFFE] = 1;
    ATTR_STOP[0xFFFF] = 1;

    // NameStartChar without ":" (XML 1.0 5th edition, production [4])
    for (int c = 0; c < 128; c++)
      if ((ASCII_FLAGS[c] & F_NAME_START) != 0)
        _setRange (BMP_NAME_START, c, c);
    _setRange (BMP_NAME_START, 0xC0, 0xD6);
    _setRange (BMP_NAME_START, 0xD8, 0xF6);
    _setRange (BMP_NAME_START, 0xF8, 0x2FF);
    _setRange (BMP_NAME_START, 0x370, 0x37D);
    _setRange (BMP_NAME_START, 0x37F, 0x1FFF);
    _setRange (BMP_NAME_START, 0x200C, 0x200D);
    _setRange (BMP_NAME_START, 0x2070, 0x218F);
    _setRange (BMP_NAME_START, 0x2C00, 0x2FEF);
    _setRange (BMP_NAME_START, 0x3001, 0xD7FF);
    _setRange (BMP_NAME_START, 0xF900, 0xFDCF);
    _setRange (BMP_NAME_START, 0xFDF0, 0xFFFD);
    // NameChar without ":" (production [4a])
    System.arraycopy (BMP_NAME_START, 0, BMP_NAME, 0, BMP_NAME.length);
    for (int c = 0; c < 128; c++)
      if ((ASCII_FLAGS[c] & F_NAME) != 0)
        _setRange (BMP_NAME, c, c);
    _setRange (BMP_NAME, 0xB7, 0xB7);
    _setRange (BMP_NAME, 0x300, 0x36F);
    _setRange (BMP_NAME, 0x203F, 0x2040);
  }

  private XmlChars ()
  {}

  /**
   * @param c
   *        The character to check. May be any UTF-16 code unit.
   * @return <code>true</code> if it is white space as defined by production [3].
   */
  public static boolean isWS (final int c)
  {
    return c == 0x20 || c == 0x0A || c == 0x09 || c == 0x0D;
  }

  /**
   * @param c
   *        A BMP character (not a surrogate)
   * @return <code>true</code> if the character may start an NCName (a name without colon).
   */
  public static boolean isNCNameStartChar (final int c)
  {
    return (BMP_NAME_START[c >>> 6] & (1L << (c & 63))) != 0;
  }

  /**
   * @param c
   *        A BMP character (not a surrogate)
   * @return <code>true</code> if the character may occur in an NCName (a name without colon).
   */
  public static boolean isNCNameChar (final int c)
  {
    return (BMP_NAME[c >>> 6] & (1L << (c & 63))) != 0;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if the code point may start a name (colon included).
   */
  public static boolean isNameStartCodePoint (final int nCodePoint)
  {
    if (nCodePoint < 0x10000)
      return nCodePoint == ':' || isNCNameStartChar (nCodePoint);
    // [#x10000-#xEFFFF] of production [4]
    return nCodePoint <= 0xEFFFF;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if the code point may occur in a name (colon included).
   */
  public static boolean isNameCodePoint (final int nCodePoint)
  {
    if (nCodePoint < 0x10000)
      return nCodePoint == ':' || isNCNameChar (nCodePoint);
    return nCodePoint <= 0xEFFFF;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if it is a legal XML 1.0 character (production [2]).
   */
  public static boolean isXmlChar (final int nCodePoint)
  {
    if (nCodePoint < 0x20)
      return nCodePoint == 0x9 || nCodePoint == 0xA || nCodePoint == 0xD;
    if (nCodePoint < 0xD800)
      return true;
    if (nCodePoint < 0xE000)
      return false;
    if (nCodePoint < 0x10000)
      return nCodePoint != 0xFFFE && nCodePoint != 0xFFFF;
    return nCodePoint <= 0x10FFFF;
  }

  /**
   * @param c
   *        The character to check
   * @return <code>true</code> if it is a public ID character (production [13]).
   */
  public static boolean isPubidChar (final int c)
  {
    return c < 128 && (ASCII_FLAGS[c] & F_PUBID) != 0;
  }

  /**
   * Checks a string against the production Name (colons allowed).
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @return <code>true</code> if it is a name.
   */
  public static boolean isName (@Nullable final String s)
  {
    if (s == null || s.isEmpty ())
      return false;
    final int nLen = s.length ();
    int i = 0;
    while (i < nLen)
    {
      final int cp = s.codePointAt (i);
      // a lone surrogate (a valid pair is one supplementary code point)
      if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE)
        return false;
      if (i == 0 ? !isNameStartCodePoint (cp) : !isNameCodePoint (cp))
        return false;
      i += Character.charCount (cp);
    }
    return true;
  }

  /**
   * Checks a string against the production NCName (a name without colon).
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @return <code>true</code> if it is an NCName.
   */
  public static boolean isNCName (@Nullable final String s)
  {
    return isName (s) && s.indexOf (':') < 0;
  }

  /**
   * Checks a string against the production Nmtoken.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @return <code>true</code> if it is a name token.
   */
  public static boolean isNmtoken (@Nullable final String s)
  {
    if (s == null || s.isEmpty ())
      return false;
    final int nLen = s.length ();
    int i = 0;
    while (i < nLen)
    {
      final int cp = s.codePointAt (i);
      if ((cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) || !isNameCodePoint (cp))
        return false;
      i += Character.charCount (cp);
    }
    return true;
  }

  /**
   * Checks a string against the production QName of Namespaces in XML: either an NCName or two
   * NCNames separated by one colon.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @return <code>true</code> if it is a qualified name.
   */
  public static boolean isQName (@Nullable final String s)
  {
    if (!isName (s))
      return false;
    final int nColon = s.indexOf (':');
    if (nColon < 0)
      return true;
    if (nColon == 0 || nColon == s.length () - 1 || s.indexOf (':', nColon + 1) >= 0)
      return false;
    // the local part must start with a name start character
    return isNameStartCodePoint (s.codePointAt (nColon + 1));
  }

  /**
   * @param s
   *        The string to check
   * @return <code>true</code> if it consists of white space only (also when empty)
   */
  public static boolean isAllWS (@NonNull final String s)
  {
    for (int i = 0; i < s.length (); i++)
      if (!isWS (s.charAt (i)))
        return false;
    return true;
  }

  /**
   * @param aBuf
   *        The buffer
   * @param nOfs
   *        The start offset
   * @param nLen
   *        The number of characters
   * @return <code>true</code> if the characters are white space only (also when empty)
   */
  public static boolean isAllWS (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    final int nEnd = nOfs + nLen;
    for (int i = nOfs; i < nEnd; i++)
    {
      final char c = aBuf[i];
      if (c > 0x20 || (c != 0x20 && c != 0x0A && c != 0x09 && c != 0x0D))
        return false;
    }
    return true;
  }
}
