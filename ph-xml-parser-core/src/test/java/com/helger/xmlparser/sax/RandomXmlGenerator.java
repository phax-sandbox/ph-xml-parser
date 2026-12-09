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
package com.helger.xmlparser.sax;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;

/**
 * Generates random well-formed XML documents as text, with as much lexical variety as possible:
 * XML declaration, internal DTD subset with element, attribute-list and entity declarations,
 * namespaces, attributes with both quotes and white space around '=', character and entity
 * references in content and attribute values, CDATA sections, comments, processing instructions,
 * CR LF and CR line ends, non-ASCII and supplementary characters, empty element tags.
 * <p>
 * All choices come from the {@link ChoiceSequence}, so failing documents shrink.
 *
 * @author Philip Helger
 */
public final class RandomXmlGenerator implements IGenerator <String>
{
  // Names valid in all editions of XML 1.0 (the JDK parser implements the 4th edition name rules)
  private static final String [] LOCAL_NAMES = { "a", "b", "item", "x-y", "z.1", "_u", "élément", "中文", "A9" };
  private static final String [] PREFIXES = { "", "p", "q" };
  private static final String [] URIS = { "urn:default", "urn:p", "urn:q" };
  // Text characters that need no escaping; '>' alone is fine
  private static final String TEXT_ALPHABET = "abc xyz>\tä€ \u0085\"'=/?!-]";
  private static final String [] SUPPLEMENTARY = { "😀", "𐀀", "􏿽" };
  private static final String [] LINE_ENDS = { "\n", "\r\n", "\r" };
  private static final String [] WS = { " ", "  ", "\t", "\n", "\r\n", " \n " };

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if it is ASCII or one of the non-ASCII characters this generator
   *         uses. Mutated documents with other characters may differ between the 4th edition name
   *         rules of the JDK parser and the 5th edition rules of ph-xml-parser.
   */
  public static boolean isKnownCodePoint (final int nCodePoint)
  {
    if (nCodePoint < 0x80)
      return true;
    final String sAll = String.join ("", LOCAL_NAMES) + TEXT_ALPHABET + String.join ("", SUPPLEMENTARY) + "\u00e4\u00e9";
    return sAll.codePoints ().anyMatch (n -> n == nCodePoint);
  }

  private final boolean m_bNamespaces;
  private final boolean m_bDtd;
  private final int m_nMaxDepth;
  private boolean m_bParameterEntities = true;

  /**
   * @param bNamespaces
   *        Generate prefixed names and namespace declarations
   * @param bDtd
   *        Generate an internal DTD subset with declarations and entity references
   * @param nMaxDepth
   *        Maximum element depth
   */
  public RandomXmlGenerator (final boolean bNamespaces, final boolean bDtd, final int nMaxDepth)
  {
    m_bNamespaces = bNamespaces;
    m_bDtd = bDtd;
    m_nMaxDepth = nMaxDepth;
  }

  /**
   * @param b
   *        <code>false</code> to leave parameter entity references out of the DTD (an undeclared
   *        entity is then a fatal error in every parser)
   * @return this
   */
  @NonNull
  public RandomXmlGenerator setParameterEntities (final boolean b)
  {
    m_bParameterEntities = b;
    return this;
  }

  private static <T> T _pick (@NonNull final ChoiceSequence aCS, final T @NonNull [] aArray)
  {
    return aArray[(int) aCS.draw (aArray.length - 1)];
  }

  private static boolean _chance (@NonNull final ChoiceSequence aCS, final int nPercent)
  {
    return aCS.draw (99) >= 100 - nPercent;
  }

  @NonNull
  private static String _ws (@NonNull final ChoiceSequence aCS)
  {
    return _pick (aCS, WS);
  }

  @NonNull
  private String _qname (@NonNull final ChoiceSequence aCS, final boolean bAttr)
  {
    final String sLocal = _pick (aCS, LOCAL_NAMES);
    if (!m_bNamespaces)
      return _chance (aCS, 10) ? "m:" + sLocal : sLocal;
    final String sPrefix = _pick (aCS, PREFIXES);
    if (bAttr && sPrefix.isEmpty ())
      return sLocal;
    return sPrefix.isEmpty () ? sLocal : sPrefix + ":" + sLocal;
  }

  private void _appendText (@NonNull final ChoiceSequence aCS, @NonNull final StringBuilder aSB, final boolean bInAttr)
  {
    final int nParts = (int) aCS.draw (6);
    for (int i = 0; i < nParts; i++)
    {
      switch ((int) aCS.draw (11))
      {
        case 0:
          aSB.append (bInAttr ? "&amp;" : "&lt;");
          break;
        case 1:
          aSB.append ("&#").append (aCS.draw (1) == 0 ? "60" : "x26").append (';');
          break;
        case 2:
          aSB.append ("&#x").append (Integer.toHexString (0x1F600 + (int) aCS.draw (5))).append (';');
          break;
        case 3:
          aSB.append (_pick (aCS, SUPPLEMENTARY));
          break;
        case 4:
          aSB.append (_pick (aCS, LINE_ENDS));
          break;
        case 5:
          aSB.append ("&#13;&#10;&#9;");
          break;
        case 6:
          if (m_bDtd)
            aSB.append ("&e1;");
          break;
        case 7:
          aSB.append (bInAttr ? "&gt;&apos;&quot;" : "]]x");
          break;
        default:
        {
          final int nLen = (int) aCS.draw (8);
          for (int j = 0; j < nLen; j++)
          {
            final char c = TEXT_ALPHABET.charAt ((int) aCS.draw (TEXT_ALPHABET.length () - 1));
            if (bInAttr && (c == '"' || c == '\''))
              aSB.append ("&quot;");
            else
              if (!bInAttr && c == ']')
                aSB.append ("]x");
              else
                aSB.append (c);
          }
        }
      }
    }
  }

  private void _appendMisc (@NonNull final ChoiceSequence aCS, @NonNull final StringBuilder aSB)
  {
    if (aCS.draw (1) == 0)
    {
      aSB.append ("<!--");
      final int n = (int) aCS.draw (5);
      for (int i = 0; i < n; i++)
        aSB.append (_pick (aCS, new String [] { "c", " ", "-x", "<&>", "ä", "\r\n", "😀" }));
      aSB.append ("-->");
    }
    else
    {
      aSB.append ("<?").append (_pick (aCS, new String [] { "pi", "x-y", "té" }));
      if (aCS.draw (1) == 1)
      {
        aSB.append (_ws (aCS));
        final int n = (int) aCS.draw (5);
        for (int i = 0; i < n; i++)
          aSB.append (_pick (aCS, new String [] { "d", " ", "?x", ">", "<&", "\r\n", "?ä" }));
      }
      aSB.append ("?>");
    }
  }

  private void _appendElement (@NonNull final ChoiceSequence aCS,
                               @NonNull final StringBuilder aSB,
                               final int nDepth,
                               final boolean bRoot)
  {
    final String sName = _qname (aCS, false);
    aSB.append ('<').append (sName);
    final List <String> aUsed = new ArrayList <> ();
    if (bRoot && m_bNamespaces)
    {
      aSB.append (" xmlns:p=\"urn:p\"").append (_ws (aCS)).append ("xmlns:q='urn:q'");
      if (aCS.draw (1) == 1)
        aSB.append (" xmlns=\"").append (URIS[0]).append ('"');
    }
    else
      if (m_bNamespaces && _chance (aCS, 15))
        aSB.append (" xmlns='").append (_chance (aCS, 50) ? "" : "urn:other").append ('\'');
    final int nAttrs = (int) aCS.draw (4);
    for (int i = 0; i < nAttrs; i++)
    {
      final String sAttr = _qname (aCS, true);
      // expanded names are unique as all prefixes are bound to different URIs
      if (aUsed.contains (sAttr) || sAttr.startsWith ("xmlns"))
        continue;
      aUsed.add (sAttr);
      aSB.append (_ws (aCS)).append (sAttr);
      if (aCS.draw (2) == 0)
        aSB.append (_ws (aCS));
      aSB.append ('=');
      if (aCS.draw (2) == 0)
        aSB.append (_ws (aCS));
      final char cQuote = aCS.draw (1) == 0 ? '"' : '\'';
      aSB.append (cQuote);
      _appendText (aCS, aSB, true);
      aSB.append (cQuote);
    }
    if (aCS.draw (3) == 0)
      aSB.append (_ws (aCS));
    if (nDepth >= m_nMaxDepth || aCS.draw (4) == 0)
    {
      if (aCS.draw (1) == 0)
      {
        aSB.append ("/>");
        return;
      }
      aSB.append ("></").append (sName).append ('>');
      return;
    }
    aSB.append ('>');
    final int nChildren = (int) aCS.draw (5);
    for (int i = 0; i < nChildren; i++)
    {
      switch ((int) aCS.draw (7))
      {
        case 0:
        case 1:
          _appendElement (aCS, aSB, nDepth + 1, false);
          break;
        case 2:
          _appendMisc (aCS, aSB);
          break;
        case 3:
        {
          aSB.append ("<![CDATA[");
          final int n = (int) aCS.draw (5);
          for (int j = 0; j < n; j++)
            aSB.append (_pick (aCS, new String [] { "x", "]]x", "]x", "<&>", "\r\n", "\r", "😀", ">" }));
          aSB.append ("]]>");
          break;
        }
        case 4:
          if (m_bDtd)
          {
            aSB.append (aCS.draw (1) == 0 ? "&e2;" : "&e3;");
            break;
          }
          //$FALL-THROUGH$
        default:
          _appendText (aCS, aSB, false);
      }
    }
    aSB.append ("</").append (sName);
    if (aCS.draw (3) == 0)
      aSB.append (_ws (aCS));
    aSB.append ('>');
  }

  @NonNull
  private String _dtd (@NonNull final ChoiceSequence aCS, @NonNull final String sRootName)
  {
    final StringBuilder aSB = new StringBuilder ("<!DOCTYPE ").append (sRootName).append (" [");
    aSB.append (_ws (aCS)).append ("<!ENTITY e1 \"one &#38;amp; &#xE9; two\">");
    aSB.append (_ws (aCS)).append ("<!ENTITY e2 '<item x=\"&e1;\">in &e1;<![CDATA[<cd>]]></item>'>");
    aSB.append (_ws (aCS)).append ("<!ENTITY e3 \"&#60;b>t&#60;/b>\">");
    if (m_bParameterEntities)
      aSB.append (_ws (aCS)).append ("<!ENTITY % pe \"<!ELEMENT z.1 ANY>\">%pe;");
    aSB.append (_ws (aCS)).append ("<!ATTLIST item tok NMTOKENS ' a  b ' en (one|two) 'two' fix CDATA #FIXED \"f&#9;v\">");
    aSB.append (_ws (aCS)).append ("<!ATTLIST b at NMTOKEN #IMPLIED>");
    if (aCS.draw (1) == 0)
      aSB.append ("<!--dtd comment-->");
    if (aCS.draw (1) == 0)
      aSB.append ("<?dtdpi x?>");
    aSB.append (_ws (aCS)).append ("]>");
    return aSB.toString ();
  }

  public String generate (@NonNull final ChoiceSequence aCS)
  {
    final StringBuilder aSB = new StringBuilder ();
    if (aCS.draw (1) == 1)
    {
      aSB.append ("<?xml version=").append (aCS.draw (1) == 0 ? "\"1.0\"" : "'1.0'");
      if (aCS.draw (1) == 1)
        aSB.append (" standalone='").append (aCS.draw (1) == 0 ? "yes" : "no").append ('\'');
      aSB.append (_ws (aCS)).append ("?>");
    }
    if (aCS.draw (1) == 1)
      aSB.append (_ws (aCS));
    if (aCS.draw (2) == 0)
      _appendMisc (aCS, aSB);
    final StringBuilder aBody = new StringBuilder ();
    _appendElement (aCS, aBody, 0, true);
    if (m_bDtd)
    {
      final int nEnd = aBody.indexOf (">");
      int nNameEnd = 1;
      while (nNameEnd < aBody.length () && " \t\r\n/>".indexOf (aBody.charAt (nNameEnd)) < 0)
        nNameEnd++;
      aSB.append (_dtd (aCS, aBody.substring (1, Math.min (nNameEnd, nEnd))));
    }
    if (aCS.draw (2) == 0)
      _appendMisc (aCS, aSB);
    aSB.append (aBody);
    if (aCS.draw (2) == 0)
      _appendMisc (aCS, aSB);
    if (aCS.draw (1) == 1)
      aSB.append (_ws (aCS));
    return aSB.toString ();
  }
}
