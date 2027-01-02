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
package com.helger.xmlparser.fuzz;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.ext.DefaultHandler2;

/**
 * Records the SAX events of a parse as strings, so that two parses can be compared. Adjacent
 * character events are merged, as their chunking is no property of the document.
 *
 * @author Philip Helger
 */
final class SaxEventRecorder extends DefaultHandler2
{
  private final List <String> m_aEvents = new ArrayList <> ();
  private final StringBuilder m_aText = new StringBuilder ();
  private String m_sTextKind;

  private void _flushText ()
  {
    if (m_sTextKind != null)
    {
      m_aEvents.add (m_sTextKind + m_aText);
      m_aText.setLength (0);
      m_sTextKind = null;
    }
  }

  private void _add (@NonNull final String sEvent)
  {
    _flushText ();
    m_aEvents.add (sEvent);
  }

  private void _text (@NonNull final String sKind, final char [] aCh, final int nStart, final int nLength)
  {
    if (m_sTextKind != null && !m_sTextKind.equals (sKind))
      _flushText ();
    m_sTextKind = sKind;
    m_aText.append (aCh, nStart, nLength);
  }

  @Override
  public void startDocument ()
  {
    _add ("startDocument");
  }

  @Override
  public void endDocument ()
  {
    _add ("endDocument");
  }

  @Override
  public void startPrefixMapping (final String sPrefix, final String sURI)
  {
    _add ("startPrefixMapping " + sPrefix + "=" + sURI);
  }

  @Override
  public void endPrefixMapping (final String sPrefix)
  {
    _add ("endPrefixMapping " + sPrefix);
  }

  @Override
  public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
  {
    final StringBuilder aSB = new StringBuilder ("startElement {").append (sURI)
                                                                  .append ('}')
                                                                  .append (sLocalName)
                                                                  .append (' ')
                                                                  .append (sQName);
    for (int i = 0; i < aAttrs.getLength (); i++)
      aSB.append (" [{")
         .append (aAttrs.getURI (i))
         .append ('}')
         .append (aAttrs.getLocalName (i))
         .append (' ')
         .append (aAttrs.getQName (i))
         .append (' ')
         .append (aAttrs.getType (i))
         .append ("=")
         .append (aAttrs.getValue (i))
         .append (']');
    _add (aSB.toString ());
  }

  @Override
  public void endElement (final String sURI, final String sLocalName, final String sQName)
  {
    _add ("endElement {" + sURI + "}" + sLocalName + " " + sQName);
  }

  @Override
  public void characters (final char [] aCh, final int nStart, final int nLength)
  {
    _text ("characters ", aCh, nStart, nLength);
  }

  @Override
  public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
  {
    _text ("ignorableWhitespace ", aCh, nStart, nLength);
  }

  @Override
  public void processingInstruction (final String sTarget, final String sData)
  {
    _add ("processingInstruction " + sTarget + " " + sData);
  }

  @Override
  public void skippedEntity (final String sName)
  {
    _add ("skippedEntity " + sName);
  }

  @Override
  public void comment (final char [] aCh, final int nStart, final int nLength)
  {
    _add ("comment " + new String (aCh, nStart, nLength));
  }

  @Override
  public void startCDATA ()
  {
    _add ("startCDATA");
  }

  @Override
  public void endCDATA ()
  {
    _add ("endCDATA");
  }

  @Override
  public void startDTD (final String sName, final String sPublicID, final String sSystemID)
  {
    _add ("startDTD " + sName + " " + sPublicID + " " + sSystemID);
  }

  @Override
  public void endDTD ()
  {
    _add ("endDTD");
  }

  @Override
  public void startEntity (final String sName)
  {
    _add ("startEntity " + sName);
  }

  @Override
  public void endEntity (final String sName)
  {
    _add ("endEntity " + sName);
  }

  @Override
  public void elementDecl (final String sName, final String sModel)
  {
    _add ("elementDecl " + sName + " " + sModel);
  }

  @Override
  public void attributeDecl (final String sElementName,
                             final String sAttributeName,
                             final String sType,
                             final String sMode,
                             final String sValue)
  {
    _add ("attributeDecl " + sElementName + " " + sAttributeName + " " + sType + " " + sMode + " " + sValue);
  }

  @Override
  public void internalEntityDecl (final String sName, final String sValue)
  {
    _add ("internalEntityDecl " + sName + " " + sValue);
  }

  @Override
  public void externalEntityDecl (final String sName, final String sPublicID, final String sSystemID)
  {
    _add ("externalEntityDecl " + sName + " " + sPublicID + " " + sSystemID);
  }

  @Override
  public void notationDecl (final String sName, final String sPublicID, final String sSystemID)
  {
    _add ("notationDecl " + sName + " " + sPublicID + " " + sSystemID);
  }

  @Override
  public void unparsedEntityDecl (final String sName,
                                  final String sPublicID,
                                  final String sSystemID,
                                  final String sNotationName)
  {
    _add ("unparsedEntityDecl " + sName + " " + sPublicID + " " + sSystemID + " " + sNotationName);
  }

  @Override
  public InputSource resolveEntity (final String sName,
                                    final String sPublicID,
                                    final String sBaseURI,
                                    final String sSystemID)
  {
    // the recorder is never the entity resolver: the fuzz test sets its own
    throw new AssertionError ("Unexpected call of resolveEntity");
  }

  /**
   * Ends the recording with the outcome of the parse.
   *
   * @param sOutcome
   *        <code>ok</code> or the class and message of the exception
   * @return The events, the outcome last. Never <code>null</code>.
   */
  @NonNull
  List <String> getEvents (@NonNull final String sOutcome)
  {
    _add ("outcome " + sOutcome);
    return m_aEvents;
  }
}
