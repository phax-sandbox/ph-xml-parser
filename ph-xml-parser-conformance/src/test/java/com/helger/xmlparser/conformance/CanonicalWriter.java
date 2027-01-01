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
package com.helger.xmlparser.conformance;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import org.jspecify.annotations.NonNull;
import org.xml.sax.Attributes;
import org.xml.sax.Locator;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.ext.Locator2;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Writes the "Second" or "Third Canonical Form" of James Clark's canonical XML (as used by the
 * OUTPUT and OUTPUT3 attributes of the W3C XML test suite) from SAX events.
 *
 * @author Philip Helger
 */
final class CanonicalWriter extends DefaultHandler implements LexicalHandler
{
  private final StringBuilder m_aSB = new StringBuilder ();
  private final boolean m_bThirdForm;
  private final TreeMap <String, String> m_aNotations = new TreeMap <> ();
  private final TreeMap <String, String> m_aUnparsed = new TreeMap <> ();
  private final List <String> m_aSystemIDs = new ArrayList <> ();
  private String m_sRootName;
  private boolean m_bRootStarted;
  private boolean m_bOutputStarted;
  private boolean m_bXml11;
  private Locator m_aLocator;

  CanonicalWriter (final boolean bThirdForm)
  {
    m_bThirdForm = bThirdForm;
  }

  private void _escape (@NonNull final StringBuilder aSB, final char [] aCh, final int nStart, final int nLen)
  {
    for (int i = nStart; i < nStart + nLen; i++)
    {
      final char c = aCh[i];
      switch (c)
      {
        case '&' -> aSB.append ("&amp;");
        case '<' -> aSB.append ("&lt;");
        case '>' -> aSB.append ("&gt;");
        case '"' -> aSB.append ("&quot;");
        case '\t' -> aSB.append ("&#9;");
        case '\n' -> aSB.append ("&#10;");
        case '\r' -> aSB.append ("&#13;");
        default ->
        {
          // XML 1.1: the control characters #x1-#x1F and #x7F-#x9F as character references
          if (m_bXml11 && (c < 0x20 || (c >= 0x7F && c <= 0x9F)))
            aSB.append ("&#").append ((int) c).append (';');
          else
            aSB.append (c);
        }
      }
    }
  }

  /**
   * Starts the output before the first event that is part of it: the canonical form of an XML 1.1
   * document starts with an XML declaration.
   *
   * @param sVersion
   *        The XML version of the document. May be <code>null</code>.
   */
  private void _startOutput (final String sVersion)
  {
    if (m_bOutputStarted)
      return;
    m_bOutputStarted = true;
    m_bXml11 = "1.1".equals (sVersion);
    if (m_bXml11)
      m_aSB.append ("<?xml version=\"1.1\"?>");
  }

  private static String _quote (final String s)
  {
    return s.indexOf ('\'') >= 0 ? "\"" + s + "\"" : "'" + s + "'";
  }

  private void _writeDoctypeIfNeeded ()
  {
    if (m_bRootStarted)
      return;
    m_bRootStarted = true;
    if (m_aNotations.isEmpty () && (!m_bThirdForm || m_aUnparsed.isEmpty ()))
      return;
    m_aSB.append ("<!DOCTYPE ").append (m_sRootName).append (" [\n");
    for (final String sDecl : m_aNotations.values ())
      m_aSB.append (sDecl).append ('\n');
    if (m_bThirdForm)
      for (final String sDecl : m_aUnparsed.values ())
        m_aSB.append (sDecl).append ('\n');
    m_aSB.append ("]>\n");
  }

  @Override
  public void notationDecl (final String sName, final String sPublicId, final String sSystemId)
  {
    final StringBuilder aSB = new StringBuilder ("<!NOTATION ").append (sName);
    if (sPublicId != null)
    {
      aSB.append (" PUBLIC ").append (_quote (sPublicId));
      if (sSystemId != null)
        aSB.append (' ').append (_quote (sSystemId));
    }
    else
      aSB.append (" SYSTEM ").append (_quote (sSystemId));
    aSB.append ('>');
    m_aNotations.put (sName, aSB.toString ());
    if (sSystemId != null)
      m_aSystemIDs.add (sSystemId);
  }

  @Override
  public void unparsedEntityDecl (final String sName,
                                  final String sPublicId,
                                  final String sSystemId,
                                  final String sNotationName)
  {
    final StringBuilder aSB = new StringBuilder ("<!ENTITY ").append (sName);
    if (sPublicId != null)
      aSB.append (" PUBLIC ").append (_quote (sPublicId)).append (' ').append (_quote (sSystemId));
    else
      aSB.append (" SYSTEM ").append (_quote (sSystemId));
    aSB.append (" NDATA ").append (sNotationName).append ('>');
    m_aUnparsed.put (sName, aSB.toString ());
  }

  @Override
  public void setDocumentLocator (final Locator aLocator)
  {
    m_aLocator = aLocator;
  }

  private void _startOutput ()
  {
    _startOutput (m_aLocator instanceof final Locator2 aLocator2 ? aLocator2.getXMLVersion () : null);
  }

  @Override
  public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
  {
    _startOutput ();
    if (m_sRootName == null)
    {
      m_sRootName = sQName;
      _writeDoctypeIfNeeded ();
    }
    m_aSB.append ('<').append (sQName);
    final TreeMap <String, String> aSorted = new TreeMap <> ();
    for (int i = 0; i < aAttrs.getLength (); i++)
      aSorted.put (aAttrs.getQName (i), aAttrs.getValue (i));
    for (final var aEntry : aSorted.entrySet ())
    {
      m_aSB.append (' ').append (aEntry.getKey ()).append ("=\"");
      final char [] aChars = aEntry.getValue ().toCharArray ();
      _escape (m_aSB, aChars, 0, aChars.length);
      m_aSB.append ('"');
    }
    m_aSB.append ('>');
  }

  @Override
  public void endElement (final String sURI, final String sLocalName, final String sQName)
  {
    m_aSB.append ("</").append (sQName).append ('>');
  }

  @Override
  public void characters (final char [] aCh, final int nStart, final int nLength)
  {
    _escape (m_aSB, aCh, nStart, nLength);
  }

  @Override
  public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
  {
    if (!m_bThirdForm)
      _escape (m_aSB, aCh, nStart, nLength);
  }

  @Override
  public void processingInstruction (final String sTarget, final String sData)
  {
    // PIs in the DTD are part of the canonical form of this test suite
    _startOutput ();
    m_aSB.append ("<?").append (sTarget).append (' ').append (sData).append ("?>");
  }

  public void startDTD (final String sName, final String sPublicId, final String sSystemId)
  {}

  public void endDTD ()
  {}

  public void startEntity (final String sName)
  {}

  public void endEntity (final String sName)
  {}

  public void startCDATA ()
  {}

  public void endCDATA ()
  {}

  public void comment (final char [] aCh, final int nStart, final int nLength)
  {}

  /**
   * @return The canonical form
   */
  @NonNull
  public String getResult ()
  {
    return m_aSB.toString ();
  }

  /**
   * @return The notation system IDs reported
   */
  @NonNull
  public List <String> getSystemIDs ()
  {
    return m_aSystemIDs;
  }
}
