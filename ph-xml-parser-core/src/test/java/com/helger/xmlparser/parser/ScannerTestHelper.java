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

import static org.junit.Assert.fail;

import java.io.FilterReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Helpers for the tests of the scanner: creating scanners and describing token streams as lists of
 * strings, so that tests can compare complete token sequences.
 * <p>
 * Token descriptions: <code>&lt;qname a="v"&gt;</code> for a start tag (an attribute defaulted from
 * the DTD as <code>a=[v]</code>), <code>&lt;/qname&gt;</code>, <code>T[text]</code> for character
 * data, <code>W[text]</code> for ignorable white space, <code>C[text]</code>, <code>PI[target|data]</code>,
 * <code>&lt;![CDATA[</code>, <code>]]&gt;</code>, <code>DOCTYPE</code>, <code>START_ENTITY(name)</code>,
 * <code>END_ENTITY(name)</code>, <code>SKIP(name)</code> and <code>EOD</code>.
 *
 * @author Philip Helger
 */
final class ScannerTestHelper
{
  /** A reader that returns at most n characters per call */
  static final class ChunkedReader extends FilterReader
  {
    private final int m_nMax;

    ChunkedReader (@NonNull final Reader aIn, final int nMax)
    {
      super (aIn);
      m_nMax = nMax;
    }

    @Override
    public int read (final char [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      return super.read (aBuf, nOfs, Math.min (nLen, m_nMax));
    }
  }

  private ScannerTestHelper ()
  {}

  @NonNull
  static XmlScanner createScanner (@NonNull final XmlParserSettings aSettings)
  {
    return new XmlScanner (aSettings, new SymbolTable (16, 1024));
  }

  @NonNull
  static InputSource source (@NonNull final String sXml)
  {
    return new InputSource (new NonBlockingStringReader (sXml));
  }

  @NonNull
  static String describe (@NonNull final XmlScanner aScanner, final int nToken)
  {
    switch (nToken)
    {
      case XmlScanner.START_ELEMENT:
      {
        final StringBuilder aSB = new StringBuilder ("<").append (aScanner.getElementName ().getQName ());
        for (int i = 0; i < aScanner.getAttributeCount (); i++)
        {
          aSB.append (' ').append (aScanner.getAttributeName (i).getQName ()).append ('=');
          if (aScanner.isAttributeSpecified (i))
            aSB.append ('"').append (aScanner.getAttributeValue (i)).append ('"');
          else
            aSB.append ('[').append (aScanner.getAttributeValue (i)).append (']');
        }
        return aSB.append ('>').toString ();
      }
      case XmlScanner.END_ELEMENT:
        return "</" + aScanner.getElementName ().getQName () + ">";
      case XmlScanner.CHARACTERS:
        return (aScanner.isIgnorableWhitespace () ? "W[" : "T[") + aScanner.getText () + "]";
      case XmlScanner.COMMENT:
        return "C[" + aScanner.getText () + "]";
      case XmlScanner.PROCESSING_INSTRUCTION:
        return "PI[" + aScanner.getPITarget ().getQName () + "|" + aScanner.getPIData () + "]";
      case XmlScanner.START_CDATA:
        return "<![CDATA[";
      case XmlScanner.END_CDATA:
        return "]]>";
      case XmlScanner.DOCTYPE:
        return "DOCTYPE";
      case XmlScanner.START_ENTITY:
        return "START_ENTITY(" + aScanner.getEntityName () + ")";
      case XmlScanner.END_ENTITY:
        return "END_ENTITY(" + aScanner.getEntityName () + ")";
      case XmlScanner.SKIPPED_ENTITY:
        return "SKIP(" + aScanner.getEntityName () + ")";
      case XmlScanner.END_DOCUMENT:
        return "EOD";
      default:
        throw new IllegalStateException ("Unknown token " + nToken);
    }
  }

  /**
   * Parses a document completely.
   *
   * @param aScanner
   *        The scanner to use
   * @param aSrc
   *        The input
   * @return The description of every token, the last one is always "EOD".
   */
  @NonNull
  static List <String> tokens (@NonNull final XmlScanner aScanner, @NonNull final InputSource aSrc) throws IOException,
                                                                                                    SAXException
  {
    aScanner.setInput (aSrc);
    final List <String> ret = new ArrayList <> ();
    while (true)
    {
      final int nToken = aScanner.next ();
      ret.add (describe (aScanner, nToken));
      if (nToken == XmlScanner.END_DOCUMENT)
        return ret;
    }
  }

  @NonNull
  static List <String> tokens (@NonNull final XmlParserSettings aSettings, @NonNull final String sXml) throws IOException,
                                                                                                       SAXException
  {
    return tokens (createScanner (aSettings), source (sXml));
  }

  @NonNull
  static List <String> tokens (@NonNull final String sXml) throws IOException, SAXException
  {
    return tokens (new XmlParserSettings (), sXml);
  }

  /**
   * @param aTokens
   *        Token descriptions
   * @return The same list with adjacent character data tokens of the same kind merged, because text
   *         may be split into several chunks.
   */
  @NonNull
  static List <String> merge (@NonNull final List <String> aTokens)
  {
    final List <String> ret = new ArrayList <> ();
    for (final String s : aTokens)
    {
      if (!ret.isEmpty ())
      {
        final String sLast = ret.get (ret.size () - 1);
        final boolean bText = s.startsWith ("T[") || s.startsWith ("W[");
        if (bText && sLast.substring (0, 2).equals (s.substring (0, 2)))
        {
          ret.set (ret.size () - 1, sLast.substring (0, sLast.length () - 1) + s.substring (2));
          continue;
        }
      }
      ret.add (s);
    }
    return ret;
  }

  @NonNull
  static SAXParseException parseError (@NonNull final XmlParserSettings aSettings, @NonNull final String sXml) throws IOException
  {
    try
    {
      final List <String> aTokens = tokens (aSettings, sXml);
      fail ("Expected a fatal error for " + sXml + " but got " + aTokens);
      return null;
    }
    catch (final SAXParseException ex)
    {
      return ex;
    }
    catch (final SAXException ex)
    {
      throw new IllegalStateException ("Expected a SAXParseException for " + sXml, ex);
    }
  }

  @NonNull
  static SAXParseException parseError (@NonNull final String sXml) throws IOException
  {
    return parseError (new XmlParserSettings (), sXml);
  }
}
