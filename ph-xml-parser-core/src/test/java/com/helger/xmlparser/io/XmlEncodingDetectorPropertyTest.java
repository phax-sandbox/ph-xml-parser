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
package com.helger.xmlparser.io;

import static com.helger.xmlparser.io.ReaderTestHelper.bytes;
import static com.helger.xmlparser.io.ReaderTestHelper.concat;
import static com.helger.xmlparser.io.ReaderTestHelper.hex;
import static com.helger.xmlparser.io.ReaderTestHelper.readAll;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of {@link XmlEncodingDetector}. The reference model is XML 1.0 section
 * 4.3.3 and Appendix F, applied to documents the test encodes itself with the JDK encoder: an entity
 * without byte order mark and without encoding declaration is UTF-8, a UTF-16 byte order mark
 * gives UTF-16, otherwise the declared name applies. The detected encoding name must be the
 * declared name exactly as written (or the default name), and the decoded characters must be
 * exactly the characters the test encoded (without the byte order mark). Only characters that the
 * charset can encode and decode again are used; encodings other than UTF-8 and UTF-16 always carry
 * an encoding declaration, as section 4.3.3 requires.
 *
 * @author Philip Helger
 */
public final class XmlEncodingDetectorPropertyTest
{
  /** One encoding with the rules of section 4.3.3 / Appendix F for it */
  private static final class EncodingCase
  {
    private final Charset m_aCharset;
    private final String [] m_aDeclNames;
    private final byte [] m_aBOM;
    private final boolean m_bDeclRequired;
    private final String m_sDefaultName;
    private final String [] m_aAlphabet;

    EncodingCase (@NonNull final Charset aCharset,
                  @NonNull final String [] aDeclNames,
                  final byte @Nullable [] aBOM,
                  final boolean bDeclRequired,
                  @Nullable final String sDefaultName)
    {
      m_aCharset = aCharset;
      m_aDeclNames = aDeclNames;
      m_aBOM = aBOM;
      m_bDeclRequired = bDeclRequired;
      m_sDefaultName = sDefaultName;
      m_aAlphabet = _representable (aCharset);
    }

    @Override
    public String toString ()
    {
      return m_aCharset.name ();
    }
  }

  /** A generated document */
  private static final class Sample
  {
    private final EncodingCase m_aCase;
    private final boolean m_bBOM;
    private final String m_sDeclName;
    private final String m_sText;
    private final int m_nChunk;

    Sample (@NonNull final EncodingCase aCase,
            final boolean bBOM,
            @Nullable final String sDeclName,
            @NonNull final String sText,
            final int nChunk)
    {
      m_aCase = aCase;
      m_bBOM = bBOM;
      m_sDeclName = sDeclName;
      m_sText = sText;
      m_nChunk = nChunk;
    }

    @Override
    public String toString ()
    {
      return m_aCase +
             (m_bBOM ? " with BOM" : " without BOM") +
             ", declared " +
             m_sDeclName +
             ", chunk " +
             m_nChunk +
             ": " +
             m_sText.replace ("\r", "\\r").replace ("\n", "\\n");
    }
  }

  /** Candidate characters; each encoding uses those it can represent */
  private static final String [] CANDIDATES = { "a",
                                                "Z",
                                                "0",
                                                " ",
                                                "\t",
                                                "\n",
                                                "\r",
                                                "<",
                                                ">",
                                                "&",
                                                "\"",
                                                "'",
                                                "?",
                                                "\\",
                                                "~",
                                                "[",
                                                "]",
                                                "@",
                                                "\u0085",
                                                " ",
                                                "£",
                                                "ä",
                                                "é",
                                                "ÿ",
                                                "Œ",
                                                "Š",
                                                "€",
                                                "™",
                                                "“",
                                                "Ж",
                                                "я",
                                                "ё",
                                                "α",
                                                "中",
                                                "文",
                                                "日",
                                                "あ",
                                                "カ",
                                                "ｶ",
                                                "한",
                                                "�",
                                                "😀",
                                                "𠀀" };

  /** Characters of the declaration's white space */
  private static final String DECL_WS = " \t\r\n";

  private static final List <EncodingCase> CASES = _createCases ();

  /**
   * @return The candidate characters that the charset can encode and that decode to themselves
   */
  private static String @NonNull [] _representable (@NonNull final Charset aCharset)
  {
    final List <String> ret = new ArrayList <> ();
    for (final String s : CANDIDATES)
    {
      final CharsetEncoder aEnc = aCharset.newEncoder ()
                                          .onMalformedInput (CodingErrorAction.REPORT)
                                          .onUnmappableCharacter (CodingErrorAction.REPORT);
      try
      {
        final ByteBuffer aBB = aEnc.encode (CharBuffer.wrap (s));
        final byte [] aBytes = new byte [aBB.remaining ()];
        aBB.get (aBytes);
        if (new String (aBytes, aCharset).equals (s))
          ret.add (s);
      }
      catch (final CharacterCodingException ex)
      {
        // not representable
      }
    }
    return ret.toArray (new String [0]);
  }

  /**
   * @return <code>true</code> if the name matches the production EncName of XML 1.0 section 4.3.3
   *         ([A-Za-z] ([A-Za-z0-9._] | '-')*)
   */
  private static boolean _isEncName (@NonNull final String sName)
  {
    if (sName.isEmpty ())
      return false;
    for (int i = 0; i < sName.length (); i++)
    {
      final char c = sName.charAt (i);
      final boolean bLetter = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
      if (i == 0 ? !bLetter : !(bLetter || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-'))
        return false;
    }
    return true;
  }

  /**
   * @return The canonical name and all aliases of the charset that are valid encoding names
   */
  private static String @NonNull [] _allNames (@NonNull final Charset aCharset)
  {
    final TreeSet <String> aNames = new TreeSet <> ();
    aNames.add (aCharset.name ());
    for (final String sAlias : aCharset.aliases ())
      if (_isEncName (sAlias))
        aNames.add (sAlias);
    final List <String> ret = new ArrayList <> ();
    // canonical name first, so that it is what failures shrink to
    ret.add (aCharset.name ());
    for (final String s : aNames)
      if (!s.equals (aCharset.name ()))
        ret.add (s);
    return ret.toArray (new String [0]);
  }

  private static void _addDeclRequired (@NonNull final List <EncodingCase> aList, @NonNull final String sCharset)
  {
    if (Charset.isSupported (sCharset))
    {
      final Charset aCharset = Charset.forName (sCharset);
      aList.add (new EncodingCase (aCharset, _allNames (aCharset), null, true, null));
    }
  }

  @NonNull
  private static List <EncodingCase> _createCases ()
  {
    final List <EncodingCase> ret = new ArrayList <> ();
    ret.add (new EncodingCase (StandardCharsets.UTF_8,
                               _allNames (StandardCharsets.UTF_8),
                               bytes (0xEF, 0xBB, 0xBF),
                               false,
                               "UTF-8"));
    // Entities in UTF-16 start with a byte order mark; Appendix F also describes the detection of
    // "<?xml" without it, which needs the declaration
    ret.add (new EncodingCase (StandardCharsets.UTF_16BE, new String [] { "UTF-16" }, bytes (0xFE, 0xFF), false, "UTF-16"));
    ret.add (new EncodingCase (StandardCharsets.UTF_16LE, new String [] { "UTF-16" }, bytes (0xFF, 0xFE), false, "UTF-16"));
    if (Charset.isSupported ("UTF-32BE"))
      ret.add (new EncodingCase (Charset.forName ("UTF-32BE"),
                                 new String [] { "UTF-32", "UTF-32BE" },
                                 bytes (0, 0, 0xFE, 0xFF),
                                 true,
                                 null));
    if (Charset.isSupported ("UTF-32LE"))
      ret.add (new EncodingCase (Charset.forName ("UTF-32LE"),
                                 new String [] { "UTF-32", "UTF-32LE" },
                                 bytes (0xFF, 0xFE, 0, 0),
                                 true,
                                 null));
    _addDeclRequired (ret, "ISO-8859-1");
    _addDeclRequired (ret, "US-ASCII");
    _addDeclRequired (ret, "windows-1252");
    _addDeclRequired (ret, "Shift_JIS");
    _addDeclRequired (ret, "EUC-JP");
    _addDeclRequired (ret, "GB18030");
    _addDeclRequired (ret, "KOI8-R");
    _addDeclRequired (ret, "IBM037");
    _addDeclRequired (ret, "IBM500");
    _addDeclRequired (ret, "IBM1047");
    return ret;
  }

  /**
   * Changes the case of the letters of the name for every set bit of the mask (encoding names are
   * case insensitive).
   */
  @NonNull
  private static String _mixCase (@NonNull final String sName, final int nMask)
  {
    final StringBuilder aSB = new StringBuilder (sName.length ());
    for (int i = 0; i < sName.length (); i++)
    {
      final char c = sName.charAt (i);
      if ((nMask & (1 << (i % 31))) != 0)
        aSB.append (Character.isUpperCase (c) ? Character.toLowerCase (c) : Character.toUpperCase (c));
      else
        aSB.append (c);
    }
    return aSB.toString ();
  }

  @NonNull
  private static String _join (@NonNull final List <String> aParts)
  {
    return String.join ("", aParts);
  }

  /**
   * Generates a document following the rules of section 4.3.3 for the chosen encoding.
   */
  @NonNull
  private static Sample _sample (@NonNull final ChoiceSequence aCS)
  {
    final EncodingCase aCase = CASES.get (Generators.ints (0, CASES.size () - 1).generate (aCS).intValue ());
    // Spec: without BOM and declaration the entity is UTF-8; UTF-16 needs the BOM or (Appendix F)
    // the declaration
    final boolean bDecl = aCase.m_bDeclRequired || Generators.booleans ().generate (aCS).booleanValue ();
    final boolean bBOM;
    if (aCase.m_aBOM == null)
      bBOM = false;
    else
      if (aCase.m_aCharset.equals (StandardCharsets.UTF_8) || bDecl)
        bBOM = Generators.booleans ().generate (aCS).booleanValue ();
      else
        bBOM = true;
    final StringBuilder aSB = new StringBuilder ();
    String sDeclName = null;
    if (bDecl)
    {
      aSB.append ("<?xml");
      aSB.append (Generators.strings (DECL_WS, 1, 3).generate (aCS));
      aSB.append ("version=\"1.0\"");
      // without encoding pseudo attribute only where the default applies
      final boolean bEncodingAttr = aCase.m_sDefaultName == null || !Generators.booleans ().generate (aCS).booleanValue ();
      if (bEncodingAttr)
      {
        // long white space to move the encoding name across the detector's read steps
        final int nPadding = Generators.ints (1, 600).generate (aCS).intValue ();
        aSB.append (Generators.strings (DECL_WS, nPadding, nPadding).generate (aCS));
        aSB.append ("encoding");
        aSB.append (Generators.strings (DECL_WS, 0, 2).generate (aCS));
        aSB.append ('=');
        aSB.append (Generators.strings (DECL_WS, 0, 2).generate (aCS));
        final String sName = Generators.of (aCase.m_aDeclNames).generate (aCS);
        sDeclName = _mixCase (sName, Generators.ints (0, Integer.MAX_VALUE).generate (aCS).intValue ());
        final char cQuote = Generators.booleans ().generate (aCS).booleanValue () ? '\'' : '"';
        aSB.append (cQuote).append (sDeclName).append (cQuote);
      }
      if (Generators.booleans ().generate (aCS).booleanValue ())
        aSB.append (" standalone='yes'");
      aSB.append (Generators.strings (DECL_WS, 0, 2).generate (aCS));
      aSB.append ("?>");
    }
    aSB.append ("<r>");
    aSB.append (_join (Generators.lists (Generators.of (aCase.m_aAlphabet), 0, 300).generate (aCS)));
    aSB.append ("</r>");
    return new Sample (aCase, bBOM, sDeclName, aSB.toString (), Generators.ints (1, 9).generate (aCS).intValue ());
  }

  @Test
  public void testDetectedEncodingAndDecodedText ()
  {
    new PropertyChecker ().setTries (1000).forAll (XmlEncodingDetectorPropertyTest::_sample, aSample -> {
      final EncodingCase aCase = aSample.m_aCase;
      final byte [] aEncoded = aSample.m_sText.getBytes (aCase.m_aCharset);
      final byte [] aBytes = aSample.m_bBOM ? concat (aCase.m_aBOM, aEncoded) : aEncoded;
      // Reference: the declared name, else the default of the family (section 4.3.3)
      final String sExpectedName = aSample.m_sDeclName != null ? aSample.m_sDeclName : aCase.m_sDefaultName;
      assertNotNull (sExpectedName);

      final XmlEncodingDetector.Result aRes = XmlEncodingDetector.detect (stream (aBytes, aSample.m_nChunk), null, new byte [512]);
      assertNull (aRes.getError (), aRes.getError ());
      assertEquals (sExpectedName, aRes.getEncoding ());
      assertEquals (hex (aSample.m_sText), hex (readAll (aRes.getReader (), 17)));
    });
  }
}
