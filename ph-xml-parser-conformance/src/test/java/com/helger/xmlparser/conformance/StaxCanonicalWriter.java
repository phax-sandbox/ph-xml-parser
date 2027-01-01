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

import java.util.List;
import java.util.TreeMap;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.NotationDeclaration;

import org.jspecify.annotations.NonNull;

/**
 * Writes the "Second" or "Third Canonical Form" of James Clark's canonical XML (as used by the
 * OUTPUT and OUTPUT3 attributes of the W3C XML test suite) from the events of an
 * {@link XMLStreamReader}. The output is the same as that of {@link CanonicalWriter} for SAX.
 *
 * @author Philip Helger
 */
final class StaxCanonicalWriter
{
  private final StringBuilder m_aSB = new StringBuilder ();
  private final boolean m_bThirdForm;
  private final TreeMap <String, String> m_aNotations = new TreeMap <> ();
  private final TreeMap <String, String> m_aUnparsed = new TreeMap <> ();
  private boolean m_bRootStarted;
  private boolean m_bOutputStarted;
  private boolean m_bXml11;

  StaxCanonicalWriter (final boolean bThirdForm)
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

  @NonNull
  private static String _getName (@NonNull final String sPrefix, @NonNull final String sLocalName)
  {
    return sPrefix.isEmpty () ? sLocalName : sPrefix + ":" + sLocalName;
  }

  private static int _skipLiteral (@NonNull final String sText, final int nQuotePos)
  {
    final int nEnd = sText.indexOf (sText.charAt (nQuotePos), nQuotePos + 1);
    return nEnd < 0 ? sText.length () : nEnd + 1;
  }

  /**
   * StAX reports the whole DTD as one event, so processing instructions of the DTD (which SAX
   * reports as events and which are part of the expected output) are only available in the DOCTYPE
   * text as written. This takes them from the internal subset; PIs in the external subset or in
   * parameter entities cannot be reached through StAX.
   *
   * @param sDoctype
   *        The text of the DTD event. May not be <code>null</code>.
   */
  private void _writeInternalSubsetPIs (@NonNull final String sDoctype)
  {
    // the internal subset starts at the first '[' outside the literals of the external ID
    int i = 0;
    while (i < sDoctype.length () && sDoctype.charAt (i) != '[')
    {
      final char c = sDoctype.charAt (i);
      i = c == '"' || c == '\'' ? _skipLiteral (sDoctype, i) : i + 1;
    }
    i++;
    while (i < sDoctype.length () && sDoctype.charAt (i) != ']')
    {
      if (sDoctype.startsWith ("<!--", i))
      {
        final int nEnd = sDoctype.indexOf ("-->", i + 4);
        i = nEnd < 0 ? sDoctype.length () : nEnd + 3;
      }
      else
        if (sDoctype.startsWith ("<?", i))
        {
          final int nEnd = sDoctype.indexOf ("?>", i + 2);
          final String sPI = sDoctype.substring (i + 2, nEnd < 0 ? sDoctype.length () : nEnd);
          int nTargetEnd = 0;
          while (nTargetEnd < sPI.length () && " \t\r\n".indexOf (sPI.charAt (nTargetEnd)) < 0)
            nTargetEnd++;
          // as SAX reports it: the white space after the target is not part of the data
          int nDataStart = nTargetEnd;
          while (nDataStart < sPI.length () && " \t\r\n".indexOf (sPI.charAt (nDataStart)) >= 0)
            nDataStart++;
          m_aSB.append ("<?")
               .append (sPI, 0, nTargetEnd)
               .append (' ')
               .append (sPI, nDataStart, sPI.length ())
               .append ("?>");
          i = nEnd < 0 ? sDoctype.length () : nEnd + 2;
        }
        else
          if (sDoctype.startsWith ("<!", i))
          {
            // a markup declaration: up to the '>' outside its literals
            i += 2;
            while (i < sDoctype.length () && sDoctype.charAt (i) != '>')
            {
              final char c = sDoctype.charAt (i);
              i = c == '"' || c == '\'' ? _skipLiteral (sDoctype, i) : i + 1;
            }
            i++;
          }
          else
            i++;
    }
  }

  private void _collectDeclarations (@NonNull final XMLStreamReader aReader)
  {
    // the declarations of the DTD event, as the SAX DTDHandler reports them
    final Object aNotations = aReader.getProperty ("javax.xml.stream.notations");
    if (aNotations instanceof final List <?> aList)
      for (final Object aObj : aList)
      {
        final NotationDeclaration aDecl = (NotationDeclaration) aObj;
        final StringBuilder aSB = new StringBuilder ("<!NOTATION ").append (aDecl.getName ());
        if (aDecl.getPublicId () != null)
        {
          aSB.append (" PUBLIC ").append (_quote (aDecl.getPublicId ()));
          if (aDecl.getSystemId () != null)
            aSB.append (' ').append (_quote (aDecl.getSystemId ()));
        }
        else
          aSB.append (" SYSTEM ").append (_quote (aDecl.getSystemId ()));
        aSB.append ('>');
        m_aNotations.put (aDecl.getName (), aSB.toString ());
      }
    final Object aEntities = aReader.getProperty ("javax.xml.stream.entities");
    if (aEntities instanceof final List <?> aList)
      for (final Object aObj : aList)
      {
        final EntityDeclaration aDecl = (EntityDeclaration) aObj;
        if (aDecl.getNotationName () == null)
          continue;
        final StringBuilder aSB = new StringBuilder ("<!ENTITY ").append (aDecl.getName ());
        if (aDecl.getPublicId () != null)
          aSB.append (" PUBLIC ").append (_quote (aDecl.getPublicId ())).append (' ').append (_quote (aDecl.getSystemId ()));
        else
          aSB.append (" SYSTEM ").append (_quote (aDecl.getSystemId ()));
        aSB.append (" NDATA ").append (aDecl.getNotationName ()).append ('>');
        m_aUnparsed.put (aDecl.getName (), aSB.toString ());
      }
  }

  private void _writeDoctypeIfNeeded (@NonNull final String sRootName)
  {
    if (m_bRootStarted)
      return;
    m_bRootStarted = true;
    if (m_aNotations.isEmpty () && (!m_bThirdForm || m_aUnparsed.isEmpty ()))
      return;
    m_aSB.append ("<!DOCTYPE ").append (sRootName).append (" [\n");
    for (final String sDecl : m_aNotations.values ())
      m_aSB.append (sDecl).append ('\n');
    if (m_bThirdForm)
      for (final String sDecl : m_aUnparsed.values ())
        m_aSB.append (sDecl).append ('\n');
    m_aSB.append ("]>\n");
  }

  /**
   * Writes the current event of the reader.
   *
   * @param aReader
   *        The reader positioned on the event. May not be <code>null</code>.
   */
  public void write (@NonNull final XMLStreamReader aReader)
  {
    final int nEventType = aReader.getEventType ();
    if (nEventType == XMLStreamConstants.START_ELEMENT ||
        nEventType == XMLStreamConstants.PROCESSING_INSTRUCTION ||
        nEventType == XMLStreamConstants.DTD)
      _startOutput (aReader.getVersion ());
    switch (nEventType)
    {
      case XMLStreamConstants.DTD:
        _writeInternalSubsetPIs (aReader.getText ());
        _collectDeclarations (aReader);
        break;
      case XMLStreamConstants.START_ELEMENT:
      {
        final String sName = _getName (aReader.getPrefix (), aReader.getLocalName ());
        _writeDoctypeIfNeeded (sName);
        m_aSB.append ('<').append (sName);
        // namespace declarations are no attributes when namespace aware, as with SAX
        final TreeMap <String, String> aSorted = new TreeMap <> ();
        for (int i = 0; i < aReader.getAttributeCount (); i++)
          aSorted.put (_getName (aReader.getAttributePrefix (i), aReader.getAttributeLocalName (i)),
                       aReader.getAttributeValue (i));
        for (final var aEntry : aSorted.entrySet ())
        {
          m_aSB.append (' ').append (aEntry.getKey ()).append ("=\"");
          final char [] aChars = aEntry.getValue ().toCharArray ();
          _escape (m_aSB, aChars, 0, aChars.length);
          m_aSB.append ('"');
        }
        m_aSB.append ('>');
        break;
      }
      case XMLStreamConstants.END_ELEMENT:
        m_aSB.append ("</").append (_getName (aReader.getPrefix (), aReader.getLocalName ())).append ('>');
        break;
      case XMLStreamConstants.CHARACTERS:
      case XMLStreamConstants.CDATA:
        _escape (m_aSB, aReader.getTextCharacters (), aReader.getTextStart (), aReader.getTextLength ());
        break;
      case XMLStreamConstants.SPACE:
        // ignorable white space: not part of the third form
        if (!m_bThirdForm)
          _escape (m_aSB, aReader.getTextCharacters (), aReader.getTextStart (), aReader.getTextLength ());
        break;
      case XMLStreamConstants.PROCESSING_INSTRUCTION:
      {
        final String sData = aReader.getPIData ();
        m_aSB.append ("<?").append (aReader.getPITarget ()).append (' ').append (sData == null ? "" : sData).append ("?>");
        break;
      }
      default:
        // comments, document start and end are not part of the canonical form
        break;
    }
  }

  /**
   * @return The canonical form
   */
  @NonNull
  public String getResult ()
  {
    return m_aSB.toString ();
  }
}
