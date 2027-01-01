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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.string.StringHelper;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;

/**
 * Tests of {@link XmlChars} against reference implementations written directly from the productions
 * of XML 1.0 (Fifth Edition), including exhaustive checks of all BMP characters.
 *
 * @author Philip Helger
 */
public final class XmlCharsTest
{
  /** Production [4] NameStartChar without ":" as inclusive ranges */
  private static final int [] [] NAME_START_RANGES = { { 'A', 'Z' },
                                                       { '_', '_' },
                                                       { 'a', 'z' },
                                                       { 0xC0, 0xD6 },
                                                       { 0xD8, 0xF6 },
                                                       { 0xF8, 0x2FF },
                                                       { 0x370, 0x37D },
                                                       { 0x37F, 0x1FFF },
                                                       { 0x200C, 0x200D },
                                                       { 0x2070, 0x218F },
                                                       { 0x2C00, 0x2FEF },
                                                       { 0x3001, 0xD7FF },
                                                       { 0xF900, 0xFDCF },
                                                       { 0xFDF0, 0xFFFD },
                                                       { 0x10000, 0xEFFFF } };
  /** Production [4a] NameChar additions to NameStartChar */
  private static final int [] [] NAME_EXTRA_RANGES = { { '-', '-' },
                                                       { '.', '.' },
                                                       { '0', '9' },
                                                       { 0xB7, 0xB7 },
                                                       { 0x300, 0x36F },
                                                       { 0x203F, 0x2040 } };
  /** Production [2] Char */
  private static final int [] [] CHAR_RANGES = { { 0x9, 0x9 },
                                                 { 0xA, 0xA },
                                                 { 0xD, 0xD },
                                                 { 0x20, 0xD7FF },
                                                 { 0xE000, 0xFFFD },
                                                 { 0x10000, 0x10FFFF } };
  /** Production [13] PubidChar */
  private static final String PUBID_CHARS = " \r\nabcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-'()+,./:=?;!*#@$_%";

  private static boolean _inRanges (final int [] [] aRanges, final int c)
  {
    for (final int [] aRange : aRanges)
      if (c >= aRange[0] && c <= aRange[1])
        return true;
    return false;
  }

  private static boolean _refNCNameStart (final int c)
  {
    return _inRanges (NAME_START_RANGES, c);
  }

  private static boolean _refNCName (final int c)
  {
    return _refNCNameStart (c) || _inRanges (NAME_EXTRA_RANGES, c);
  }

  private static boolean _refChar (final int c)
  {
    return _inRanges (CHAR_RANGES, c);
  }

  private static boolean _refName (@Nullable final String s)
  {
    if (s == null || s.isEmpty ())
      return false;
    int i = 0;
    while (i < s.length ())
    {
      final char c = s.charAt (i);
      if (Character.isLowSurrogate (c))
        return false;
      if (Character.isHighSurrogate (c) && (i + 1 >= s.length () || !Character.isLowSurrogate (s.charAt (i + 1))))
        return false;
      final int cp = s.codePointAt (i);
      final boolean bOK = cp == ':' || (i == 0 ? _refNCNameStart (cp) : _refNCName (cp));
      if (!bOK)
        return false;
      i += Character.charCount (cp);
    }
    return true;
  }

  private static boolean _refQName (@Nullable final String s)
  {
    if (!_refName (s))
      return false;
    final String [] aParts = StringHelper.getExplodedArray (':', s);
    if (aParts.length > 2)
      return false;
    for (final String sPart : aParts)
      if (sPart.isEmpty () || !_refNCNameStart (sPart.codePointAt (0)))
        return false;
    return true;
  }

  @NonNull
  private static String _cp (final int c)
  {
    return "U+" + Integer.toHexString (c).toUpperCase (Locale.ROOT);
  }

  @Test
  public void testNameRangeBoundaries ()
  {
    for (final int [] aRange : NAME_START_RANGES)
    {
      final int nLo = aRange[0];
      final int nHi = aRange[1];
      assertTrue (_cp (nLo), XmlChars.isNameStartCodePoint (nLo, EXmlNameRules.FIFTH_EDITION));
      assertTrue (_cp (nHi), XmlChars.isNameStartCodePoint (nHi, EXmlNameRules.FIFTH_EDITION));
      assertTrue (_cp (nLo), XmlChars.isNameCodePoint (nLo, EXmlNameRules.FIFTH_EDITION));
      assertTrue (_cp (nHi), XmlChars.isNameCodePoint (nHi, EXmlNameRules.FIFTH_EDITION));
      if (nLo < 0x10000)
      {
        assertTrue (_cp (nLo), XmlChars.isNCNameStartChar (nLo, EXmlNameRules.FIFTH_EDITION));
        assertTrue (_cp (nHi), XmlChars.isNCNameStartChar (nHi, EXmlNameRules.FIFTH_EDITION));
      }
      // the neighbours outside the range are no name start characters (except where ranges touch)
      if (!_refNCNameStart (nLo - 1) && nLo - 1 != ':')
        assertFalse (_cp (nLo - 1), XmlChars.isNameStartCodePoint (nLo - 1, EXmlNameRules.FIFTH_EDITION));
      if (!_refNCNameStart (nHi + 1) && nHi + 1 != ':')
        assertFalse (_cp (nHi + 1), XmlChars.isNameStartCodePoint (nHi + 1, EXmlNameRules.FIFTH_EDITION));
    }
    for (final int [] aRange : NAME_EXTRA_RANGES)
    {
      final int nLo = aRange[0];
      final int nHi = aRange[1];
      assertTrue (_cp (nLo), XmlChars.isNCNameChar (nLo, EXmlNameRules.FIFTH_EDITION));
      assertTrue (_cp (nHi), XmlChars.isNCNameChar (nHi, EXmlNameRules.FIFTH_EDITION));
      assertFalse (_cp (nLo), XmlChars.isNCNameStartChar (nLo, EXmlNameRules.FIFTH_EDITION));
      assertFalse (_cp (nHi), XmlChars.isNCNameStartChar (nHi, EXmlNameRules.FIFTH_EDITION));
      if (!_refNCName (nLo - 1) && nLo - 1 != ':')
        assertFalse (_cp (nLo - 1), XmlChars.isNameCodePoint (nLo - 1, EXmlNameRules.FIFTH_EDITION));
      if (!_refNCName (nHi + 1) && nHi + 1 != ':')
        assertFalse (_cp (nHi + 1), XmlChars.isNameCodePoint (nHi + 1, EXmlNameRules.FIFTH_EDITION));
    }
    // explicit gaps of production [4]
    for (final int c : new int [] { 0xD7, 0xF7, 0x37E, 0x2000, 0x200B, 0x200E, 0x206F, 0x2190, 0x2BFF, 0x2FF0, 0x3000,
                                    0xD800, 0xDFFF, 0xE000, 0xF8FF, 0xFDD0, 0xFDEF, 0xFFFE, 0xFFFF, 0xF0000, 0x10FFFF })
      assertFalse (_cp (c), XmlChars.isNameStartCodePoint (c, EXmlNameRules.FIFTH_EDITION));
    // the colon is a name character, but not an NCName character
    assertTrue (XmlChars.isNameStartCodePoint (':', EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNameCodePoint (':', EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCNameStartChar (':', EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCNameChar (':', EXmlNameRules.FIFTH_EDITION));
  }

  @Test
  public void testAllCodePointsAgainstReference ()
  {
    for (int c = 0; c <= 0x10FFFF; c++)
    {
      assertEquals (_cp (c), Boolean.valueOf (c == ':' || _refNCNameStart (c)), Boolean.valueOf (XmlChars.isNameStartCodePoint (c, EXmlNameRules.FIFTH_EDITION)));
      assertEquals (_cp (c), Boolean.valueOf (c == ':' || _refNCName (c)), Boolean.valueOf (XmlChars.isNameCodePoint (c, EXmlNameRules.FIFTH_EDITION)));
      assertEquals (_cp (c), Boolean.valueOf (_refChar (c)), Boolean.valueOf (XmlChars.isXmlChar (c)));
      if (c < 0x10000 && !Character.isSurrogate ((char) c))
      {
        assertEquals (_cp (c), Boolean.valueOf (_refNCNameStart (c)), Boolean.valueOf (XmlChars.isNCNameStartChar (c, EXmlNameRules.FIFTH_EDITION)));
        assertEquals (_cp (c), Boolean.valueOf (_refNCName (c)), Boolean.valueOf (XmlChars.isNCNameChar (c, EXmlNameRules.FIFTH_EDITION)));
      }
    }
    assertFalse (XmlChars.isXmlChar (-1));
    assertFalse (XmlChars.isXmlChar (0x110000));
    assertFalse (XmlChars.isXmlChar (Integer.MAX_VALUE));
  }

  @Test
  public void testXml11Char ()
  {
    // XML 1.1 production [2]: [#x1-#xD7FF] | [#xE000-#xFFFD] | [#x10000-#x10FFFF]
    for (int c = -1; c <= 0x110000; c++)
    {
      final boolean bExpected = (c >= 0x1 && c <= 0xD7FF) || (c >= 0xE000 && c <= 0xFFFD) || (c >= 0x10000 && c <= 0x10FFFF);
      assertEquals (_cp (c), Boolean.valueOf (bExpected), Boolean.valueOf (XmlChars.isXml11Char (c)));
    }
    assertFalse (XmlChars.isXml11Char (Integer.MIN_VALUE));
    assertFalse (XmlChars.isXml11Char (Integer.MAX_VALUE));
  }

  @Test
  public void testXmlCharBoundaries ()
  {
    assertFalse (XmlChars.isXmlChar (0));
    assertFalse (XmlChars.isXmlChar (0x8));
    assertTrue (XmlChars.isXmlChar (0x9));
    assertTrue (XmlChars.isXmlChar (0xA));
    assertFalse (XmlChars.isXmlChar (0xB));
    assertFalse (XmlChars.isXmlChar (0xC));
    assertTrue (XmlChars.isXmlChar (0xD));
    assertFalse (XmlChars.isXmlChar (0x1F));
    assertTrue (XmlChars.isXmlChar (0x20));
    assertTrue (XmlChars.isXmlChar (0x7F));
    assertTrue (XmlChars.isXmlChar (0x85));
    assertTrue (XmlChars.isXmlChar (0xD7FF));
    assertFalse (XmlChars.isXmlChar (0xD800));
    assertFalse (XmlChars.isXmlChar (0xDBFF));
    assertFalse (XmlChars.isXmlChar (0xDC00));
    assertFalse (XmlChars.isXmlChar (0xDFFF));
    assertTrue (XmlChars.isXmlChar (0xE000));
    assertTrue (XmlChars.isXmlChar (0xFFFD));
    assertFalse (XmlChars.isXmlChar (0xFFFE));
    assertFalse (XmlChars.isXmlChar (0xFFFF));
    assertTrue (XmlChars.isXmlChar (0x10000));
    assertTrue (XmlChars.isXmlChar (0x10FFFF));
    assertFalse (XmlChars.isXmlChar (0x110000));
  }

  @Test
  public void testWhiteSpace ()
  {
    for (int c = 0; c < 0x10000; c++)
      assertEquals (_cp (c), Boolean.valueOf (c == 0x20 || c == 0x9 || c == 0xA || c == 0xD), Boolean.valueOf (XmlChars.isWS (c)));
    // NEL and NBSP are no XML white space
    assertFalse (XmlChars.isWS (0x85));
    assertFalse (XmlChars.isWS (0xA0));
    assertTrue (XmlChars.isAllWS (""));
    assertTrue (XmlChars.isAllWS (" \t\r\n"));
    assertFalse (XmlChars.isAllWS (" x "));
    assertFalse (XmlChars.isAllWS ("\u00A0"));
    final char [] aBuf = "x \t\r\ny".toCharArray ();
    assertTrue (XmlChars.isAllWS (aBuf, 1, 4));
    assertTrue (XmlChars.isAllWS (aBuf, 1, 0));
    assertFalse (XmlChars.isAllWS (aBuf, 0, 2));
    assertFalse (XmlChars.isAllWS (aBuf, 1, 5));
    // characters that differ from white space only in the high byte
    assertFalse (XmlChars.isAllWS (new char [] { 0x120, 0x109, 0x10A, 0x10D }, 0, 1));
    assertFalse (XmlChars.isAllWS (new char [] { 0x109 }, 0, 1));
  }

  @Test
  public void testPubidChars ()
  {
    for (int c = 0; c < 0x10000; c++)
      assertEquals (_cp (c), Boolean.valueOf (PUBID_CHARS.indexOf (c) >= 0), Boolean.valueOf (XmlChars.isPubidChar (c)));
    // TAB is not a public ID character
    assertFalse (XmlChars.isPubidChar ('\t'));
    assertFalse (XmlChars.isPubidChar ('"'));
    assertFalse (XmlChars.isPubidChar ('&'));
  }

  @Test
  public void testAsciiFlagsAndStopTables ()
  {
    for (int c = 0; c < 128; c++)
    {
      final byte nFlags = XmlChars.ASCII_FLAGS[c];
      assertEquals (_cp (c), Boolean.valueOf (_refNCNameStart (c)), Boolean.valueOf ((nFlags & XmlChars.F_NAME_START) != 0));
      assertEquals (_cp (c), Boolean.valueOf (_refNCName (c)), Boolean.valueOf ((nFlags & XmlChars.F_NAME) != 0));
      assertEquals (_cp (c), Boolean.valueOf (XmlChars.isWS (c)), Boolean.valueOf ((nFlags & XmlChars.F_WS) != 0));
      assertEquals (_cp (c), Boolean.valueOf (PUBID_CHARS.indexOf (c) >= 0), Boolean.valueOf ((nFlags & XmlChars.F_PUBID) != 0));
      assertEquals (_cp (c), Boolean.valueOf (!_refChar (c)), Boolean.valueOf ((nFlags & XmlChars.F_INVALID) != 0));
      assertEquals (_cp (c),
                    Boolean.valueOf (c == '<' || c == '&' || c == ']' || c == '\r' || c == '\n' || !_refChar (c)),
                    Boolean.valueOf ((nFlags & XmlChars.F_TEXT_SPECIAL) != 0));
      assertEquals (_cp (c),
                    Boolean.valueOf (c == '<' || c == '&' || c == '"' || c == '\'' || c == '\t' || c == '\r' || c == '\n' || !_refChar (c)),
                    Boolean.valueOf ((nFlags & XmlChars.F_ATTR_SPECIAL) != 0));
      // the scanner's own ASCII tables (with the colon)
      assertEquals (_cp (c), Boolean.valueOf (c == ':' || _refNCNameStart (c)), Boolean.valueOf (AbstractScannerBase.NAME_START_ASCII[c]));
      assertEquals (_cp (c), Boolean.valueOf (c == ':' || _refNCName (c)), Boolean.valueOf (AbstractScannerBase.NAME_ASCII[c]));
    }
    assertEquals (65536, XmlChars.TEXT_STOP.length);
    assertEquals (65536, XmlChars.ATTR_STOP.length);
    for (int c = 0; c < 0x10000; c++)
    {
      // every surrogate stops, because it needs a pair check
      final boolean bSpecial = Character.isSurrogate ((char) c) || !_refChar (c);
      assertEquals (_cp (c),
                    Boolean.valueOf (bSpecial || c == '<' || c == '&' || c == ']' || c == '\r' || c == '\n'),
                    Boolean.valueOf (XmlChars.TEXT_STOP[c] != 0));
      assertEquals (_cp (c),
                    Boolean.valueOf (bSpecial || c == '<' || c == '&' || c == '"' || c == '\'' || c == '\t' || c == '\r' || c == '\n'),
                    Boolean.valueOf (XmlChars.ATTR_STOP[c] != 0));
      if (c < 128)
      {
        assertEquals (_cp (c),
                      Boolean.valueOf ((XmlChars.ASCII_FLAGS[c] & XmlChars.F_TEXT_SPECIAL) != 0),
                      Boolean.valueOf (XmlChars.TEXT_STOP[c] != 0));
        assertEquals (_cp (c),
                      Boolean.valueOf ((XmlChars.ASCII_FLAGS[c] & XmlChars.F_ATTR_SPECIAL) != 0),
                      Boolean.valueOf (XmlChars.ATTR_STOP[c] != 0));
      }
    }
  }

  @Test
  public void testIsName ()
  {
    assertFalse (XmlChars.isName (null, EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName ("a", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName (":", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName ("_a-b.c:d1\u00B7", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName ("\u00C0\u0300", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("1a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("-a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName (".a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("\u00B7", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("\u0300", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("a b", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("a\u00D7", EXmlNameRules.FIFTH_EDITION));
    // supplementary characters
    assertTrue (XmlChars.isName ("\uD800\uDC00", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName ("a\uDB7F\uDFFF", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("\uDB80\uDC00", EXmlNameRules.FIFTH_EDITION));
    // lone surrogates
    assertFalse (XmlChars.isName ("\uD800", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("a\uDC00", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isName ("a\uD800b", EXmlNameRules.FIFTH_EDITION));
  }

  @Test
  public void testIsNameSupplementaryWithSurrogateLowBits ()
  {
    // U+1D800 is in [#x10000-#xEFFFF], so a NameStartChar and a NameChar
    final String s = new String (Character.toChars (0x1D800));
    assertTrue (XmlChars.isName (s, EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNCName (s, EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isQName (s, EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNmtoken (s, EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isName ("a" + new String (Character.toChars (0x2DFFF)), EXmlNameRules.FIFTH_EDITION));
  }

  @Test
  public void testIsNCNameNmtokenQName ()
  {
    assertTrue (XmlChars.isNCName ("a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCName ("a:b", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCName (":", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCName (null, EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNCName ("", EXmlNameRules.FIFTH_EDITION));

    assertTrue (XmlChars.isNmtoken ("1a", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNmtoken ("-", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNmtoken (":", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNmtoken ("\u00B7", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNmtoken ("", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNmtoken (null, EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNmtoken ("a b", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isNmtoken ("\uD800", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isNmtoken ("\uD800\uDC00", EXmlNameRules.FIFTH_EDITION));

    assertTrue (XmlChars.isQName ("a", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isQName ("p:a", EXmlNameRules.FIFTH_EDITION));
    assertTrue (XmlChars.isQName ("p:\u00C0", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName (null, EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName (":", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName (":a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("a:", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("a:b:c", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("a::b", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("p:1a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("p:-a", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("p:\u0300", EXmlNameRules.FIFTH_EDITION));
    assertFalse (XmlChars.isQName ("1:a", EXmlNameRules.FIFTH_EDITION));
  }

  @Test
  public void testIsNameAgainstReferenceBmp ()
  {
    // random strings of BMP characters, biased towards name characters and their neighbours
    final String sAlphabet = "aZ_:-.09\u00B7\u00C0\u00D7\u0300\u037E\u037F\u2040\u2041\u3000\u3001\uD800\uDC00\uFFFD\uFFFE\t ";
    new PropertyChecker ().forAll (Generators.strings (sAlphabet, 0, 8), s -> {
      assertEquals (s, Boolean.valueOf (_refName (s)), Boolean.valueOf (XmlChars.isName (s, EXmlNameRules.FIFTH_EDITION)));
      assertEquals (s, Boolean.valueOf (_refName (s) && s.indexOf (':') < 0), Boolean.valueOf (XmlChars.isNCName (s, EXmlNameRules.FIFTH_EDITION)));
      assertEquals (s, Boolean.valueOf (_refQName (s)), Boolean.valueOf (XmlChars.isQName (s, EXmlNameRules.FIFTH_EDITION)));
    });
  }

  @Test
  public void testIsNameAgainstReferenceUnicode ()
  {
    new PropertyChecker ().forAll (Generators.unicodeStrings (1, 4), s -> {
      assertEquals (s, Boolean.valueOf (_refName (s)), Boolean.valueOf (XmlChars.isName (s, EXmlNameRules.FIFTH_EDITION)));
      assertEquals (s, Boolean.valueOf (_refQName (s)), Boolean.valueOf (XmlChars.isQName (s, EXmlNameRules.FIFTH_EDITION)));
    });
  }
}
