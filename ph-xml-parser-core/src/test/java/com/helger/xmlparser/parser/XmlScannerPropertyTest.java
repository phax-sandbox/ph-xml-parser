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

import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringReplace;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of {@link XmlScanner}: random character data and attribute values, read
 * with tiny buffers and in small chunks, must give exactly the normalised text of XML 1.0 sections
 * 2.11 and 3.3.3.
 *
 * @author Philip Helger
 */
public final class XmlScannerPropertyTest
{
  /** Building blocks of character data; "]" without ">" so that "]]>" cannot occur */
  private static final String [] TEXT_FRAGMENTS = { "a",
                                                    "b",
                                                    " ",
                                                    "\t",
                                                    "\n",
                                                    "\r",
                                                    "\r\n",
                                                    "]",
                                                    "\"",
                                                    "'",
                                                    "é",
                                                    "\u0085",
                                                    " ",
                                                    "�",
                                                    "😀",
                                                    "&lt;",
                                                    "&gt;",
                                                    "&amp;",
                                                    "&#13;",
                                                    "&#x9;",
                                                    "&#10;",
                                                    "&#x1F600;" };

  /** Building blocks of an attribute value in double quotes */
  private static final String [] ATTR_FRAGMENTS = { "a",
                                                    " ",
                                                    "\t",
                                                    "\n",
                                                    "\r",
                                                    "\r\n",
                                                    ">",
                                                    "]",
                                                    "'",
                                                    "é",
                                                    "\u0085",
                                                    "😀",
                                                    "&lt;",
                                                    "&quot;",
                                                    "&amp;",
                                                    "&#13;",
                                                    "&#x9;",
                                                    "&#10;",
                                                    "&#32;" };

  private static final IGenerator <String> TEXTS = Generators.lists (Generators.of (TEXT_FRAGMENTS), 0, 40)
                                                             .map (aParts -> String.join ("", aParts));
  private static final IGenerator <String> ATTR_VALUES = Generators.lists (Generators.of (ATTR_FRAGMENTS), 0, 40)
                                                                   .map (aParts -> String.join ("", aParts));

  @NonNull
  private static String _normaliseLineEnds (@NonNull final String s)
  {
    return StringReplace.replaceAll (s.replace ("\r\n", "\n"), '\r', '\n');
  }

  @NonNull
  private static String _expandReferences (@NonNull final String s)
  {
    // "&amp;" last, so that its result cannot form a new reference
    return s.replace ("&lt;", "<")
            .replace ("&gt;", ">")
            .replace ("&quot;", "\"")
            .replace ("&#13;", "\r")
            .replace ("&#x9;", "\t")
            .replace ("&#10;", "\n")
            .replace ("&#32;", " ")
            .replace ("&#x1F600;", "😀")
            .replace ("&amp;", "&");
  }

  @NonNull
  private static XmlScanner _scanner (final int nBufferSize, @NonNull final EParserFlavour eFlavour)
  {
    return ScannerTestHelper.createScanner (new XmlParserSettings ().setFlavour (eFlavour).setCharBufferSize (nBufferSize));
  }

  @NonNull
  private static InputSource _chunked (@NonNull final String sXml, final int nChunk)
  {
    return new InputSource (new ScannerTestHelper.ChunkedReader (new NonBlockingStringReader (sXml), nChunk));
  }

  @Test
  public void testCharacterData ()
  {
    new PropertyChecker ().forAll (TEXTS,
                                   Generators.ints (1, 16),
                                   Generators.ints (1, 7),
                                   Generators.of (EParserFlavour.values ()),
                                   (sText, aBufferSize, aChunk, eFlavour) -> {
                                     final String sExpected = _expandReferences (_normaliseLineEnds (sText));
                                     final List <String> aExpected = sExpected.isEmpty () ? Arrays.asList ("<r>", "</r>", "EOD")
                                                                                          : Arrays.asList ("<r>",
                                                                                                           "T[" + sExpected + "]",
                                                                                                           "</r>",
                                                                                                           "EOD");
                                     final XmlScanner aScanner = _scanner (aBufferSize.intValue (), eFlavour);
                                     final List <String> aTokens = ScannerTestHelper.tokens (aScanner,
                                                                                             _chunked ("<r>" + sText + "</r>",
                                                                                                       aChunk.intValue ()));
                                     assertEquals (aExpected, ScannerTestHelper.merge (aTokens));
                                   });
  }

  @Test
  public void testCDataSection ()
  {
    // in a CDATA section references are not recognised, only line ends are normalised
    new PropertyChecker ().forAll (TEXTS, Generators.ints (1, 16), Generators.ints (1, 7), (sText, aBufferSize, aChunk) -> {
      final String sExpected = _normaliseLineEnds (sText);
      final List <String> aExpected = sExpected.isEmpty () ? Arrays.asList ("<r>", "</r>", "EOD")
                                                           : Arrays.asList ("<r>", "T[" + sExpected + "]", "</r>", "EOD");
      final XmlScanner aScanner = _scanner (aBufferSize.intValue (), EParserFlavour.FAST);
      final List <String> aTokens = ScannerTestHelper.tokens (aScanner,
                                                              _chunked ("<r><![CDATA[" + sText + "]]></r>", aChunk.intValue ()));
      assertEquals (aExpected, ScannerTestHelper.merge (aTokens));
    });
  }

  @Test
  public void testAttributeValues ()
  {
    new PropertyChecker ().forAll (ATTR_VALUES,
                                   Generators.ints (1, 16),
                                   Generators.ints (1, 7),
                                   Generators.of (EParserFlavour.values ()),
                                   (sValue, aBufferSize, aChunk, eFlavour) -> {
                                     // line ends first, then literal white space to spaces, then references
                                     final String sExpected = _expandReferences (StringReplace.replaceAll (StringReplace.replaceAll (_normaliseLineEnds (sValue),
                                                                                                                                       '\t',
                                                                                                                                       ' '),
                                                                                                             '\n',
                                                                                                             ' '));
                                     final XmlScanner aScanner = _scanner (aBufferSize.intValue (), eFlavour);
                                     final List <String> aTokens = ScannerTestHelper.tokens (aScanner,
                                                                                             _chunked ("<r a=\"" +
                                                                                                       sValue +
                                                                                                       "\" b='x'/>",
                                                                                                       aChunk.intValue ()));
                                     assertEquals (Arrays.asList ("<r a=\"" + sExpected + "\" b=\"x\">", "</r>", "EOD"), aTokens);
                                   });
  }

  @Test
  public void testLineNumbers ()
  {
    // the line number at the end tag counts LF, CR LF and single CR as one line end each
    new PropertyChecker ().forAll (TEXTS, Generators.ints (1, 16), (sText, aBufferSize) -> {
      final String sNormalised = _normaliseLineEnds (sText);
      int nExpectedLine = 1;
      for (int i = 0; i < sNormalised.length (); i++)
        if (sNormalised.charAt (i) == '\n')
          nExpectedLine++;
      final XmlScanner aScanner = _scanner (aBufferSize.intValue (), EParserFlavour.FAST);
      aScanner.setInput (ScannerTestHelper.source ("<r>" + sText + "<e/></r>"));
      while (aScanner.next () != XmlScanner.START_ELEMENT || !aScanner.getElementName ().getQName ().equals ("e"))
      {
        // skip
      }
      assertEquals (nExpectedLine, aScanner.getLineNumber ());
    });
  }
}
