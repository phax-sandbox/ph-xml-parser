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
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Parses documents with the SAX reader for the property tests of this package and describes the
 * events as strings: <code>&lt;qname a="v"&gt;</code>, <code>&lt;/qname&gt;</code>,
 * <code>T[text]</code> (adjacent character data merged) and <code>PI[target|data]</code>.
 *
 * @author Philip Helger
 */
final class SaxParseHelper
{
  /** Records the events; validity errors are ignored, fatal errors are thrown */
  private static final class Recorder extends DefaultHandler
  {
    private final List <String> m_aEvents = new ArrayList <> ();

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      final StringBuilder aSB = new StringBuilder ("<").append (sQName);
      for (int i = 0; i < aAttrs.getLength (); i++)
        aSB.append (' ').append (aAttrs.getQName (i)).append ("=\"").append (aAttrs.getValue (i)).append ('"');
      m_aEvents.add (aSB.append ('>').toString ());
    }

    @Override
    public void endElement (final String sURI, final String sLocalName, final String sQName)
    {
      m_aEvents.add ("</" + sQName + ">");
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_aEvents.add ("T[" + new String (aCh, nStart, nLength) + "]");
    }

    @Override
    public void processingInstruction (final String sTarget, final String sData)
    {
      m_aEvents.add ("PI[" + sTarget + "|" + sData + "]");
    }

    @Override
    public void fatalError (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }
  }

  private SaxParseHelper ()
  {}

  /**
   * Parses the document from a reader that delivers at most <code>nChunk</code> characters per
   * call.
   *
   * @param sXml
   *        The document
   * @param eFlavour
   *        The parser flavour
   * @param nCharBufferSize
   *        The initial size of the character buffer
   * @param nChunk
   *        The maximum number of characters per read call
   * @param aSettings
   *        Further settings (limits etc.)
   * @return The events, adjacent character data merged
   * @throws SAXException
   *         on a fatal error
   * @throws IOException
   *         on read error
   */
  @NonNull
  static List <String> parse (@NonNull final String sXml,
                              @NonNull final EParserFlavour eFlavour,
                              final int nCharBufferSize,
                              final int nChunk,
                              @NonNull final Consumer <XmlParserSettings> aSettings) throws SAXException, IOException
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.getSettings ().setCharBufferSize (nCharBufferSize);
    aSettings.accept (aReader.getSettings ());
    final Recorder aRecorder = new Recorder ();
    aReader.setContentHandler (aRecorder);
    aReader.setErrorHandler (aRecorder);
    aReader.parse (new InputSource (new ScannerTestHelper.ChunkedReader (new NonBlockingStringReader (sXml), nChunk)));
    return ScannerTestHelper.merge (aRecorder.m_aEvents);
  }
}
