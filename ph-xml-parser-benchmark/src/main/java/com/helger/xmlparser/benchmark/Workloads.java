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
package com.helger.xmlparser.benchmark;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.plexus.util.xml.pull.MXParser;
import org.codehaus.plexus.util.xml.pull.XmlPullParser;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The work done per parse, shared by the JMH benchmarks and the command line tool: element local
 * names, every attribute value and local name, and the text length are read (so that lazy work is
 * not skipped). The return value is a checksum; the {@link ParseCounts} are filled on the way.
 *
 * @author Philip Helger
 */
@Immutable
public final class Workloads
{
  private Workloads ()
  {}

  /** Touches all data a typical SAX handler would use */
  @NotThreadSafe
  public static final class CountingHandler extends DefaultHandler
  {
    long m_nCount;
    final ParseCounts m_aCounts = new ParseCounts ();

    public void reset ()
    {
      m_nCount = 0;
      m_aCounts.reset ();
    }

    public long getCount ()
    {
      return m_nCount;
    }

    @NonNull
    public ParseCounts getCounts ()
    {
      return m_aCounts;
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      m_nCount += sLocalName.length ();
      final int nAttrs = aAttrs.getLength ();
      for (int i = 0; i < nAttrs; i++)
        m_nCount += aAttrs.getValue (i).length () + aAttrs.getLocalName (i).length ();
      m_aCounts.m_nElements++;
      m_aCounts.m_nAttributes += nAttrs;
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_nCount += nLength;
      m_aCounts.m_nTextChars += nLength;
    }

    @Override
    public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
    {
      m_nCount += nLength;
      m_aCounts.m_nTextChars += nLength;
    }
  }

  /**
   * MXParser has no SAX API: the same work as {@link CountingHandler} with its pull API.
   *
   * @param aParser
   *        The reused parser (namespace processing on)
   * @param aBytes
   *        The document
   * @param aCounts
   *        The counters to fill (reset first)
   * @return The checksum
   * @throws Exception
   *         on parse errors
   */
  public static long parsePull (@NonNull final MXParser aParser,
                                final byte @NonNull [] aBytes,
                                @NonNull final ParseCounts aCounts) throws Exception
  {
    long n = 0;
    aCounts.reset ();
    aParser.setInput (new ByteArrayInputStream (aBytes), null);
    int nEvent = aParser.next ();
    while (nEvent != XmlPullParser.END_DOCUMENT)
    {
      if (nEvent == XmlPullParser.START_TAG)
      {
        n += aParser.getName ().length ();
        final int nAttrs = aParser.getAttributeCount ();
        for (int i = 0; i < nAttrs; i++)
          n += aParser.getAttributeValue (i).length () + aParser.getAttributeName (i).length ();
        aCounts.m_nElements++;
        aCounts.m_nAttributes += nAttrs;
      }
      else
        if (nEvent == XmlPullParser.TEXT)
        {
          final int nLen = aParser.getText ().length ();
          n += nLen;
          aCounts.m_nTextChars += nLen;
        }
      nEvent = aParser.next ();
    }
    return n;
  }

  /**
   * The StAX cursor loop: the same work as {@link CountingHandler}.
   *
   * @param aFactory
   *        The reused factory
   * @param aBytes
   *        The document
   * @param sSystemID
   *        The system ID of the document (for relative references). May be <code>null</code>.
   * @param aCounts
   *        The counters to fill (reset first)
   * @return The checksum
   * @throws XMLStreamException
   *         on parse errors
   */
  public static long parseStax (@NonNull final XMLInputFactory aFactory,
                                final byte @NonNull [] aBytes,
                                @Nullable final String sSystemID,
                                @NonNull final ParseCounts aCounts) throws XMLStreamException
  {
    long n = 0;
    aCounts.reset ();
    final InputStream aIS = new ByteArrayInputStream (aBytes);
    final XMLStreamReader aReader = sSystemID == null ? aFactory.createXMLStreamReader (aIS)
                                                      : aFactory.createXMLStreamReader (sSystemID, aIS);
    try
    {
      while (aReader.hasNext ())
      {
        switch (aReader.next ())
        {
          case XMLStreamConstants.START_ELEMENT:
          {
            n += aReader.getLocalName ().length ();
            final int nAttrs = aReader.getAttributeCount ();
            for (int i = 0; i < nAttrs; i++)
              n += aReader.getAttributeValue (i).length () + aReader.getAttributeLocalName (i).length ();
            aCounts.m_nElements++;
            aCounts.m_nAttributes += nAttrs;
            break;
          }
          case XMLStreamConstants.CHARACTERS:
          case XMLStreamConstants.CDATA:
          case XMLStreamConstants.SPACE:
          {
            // no string: like the SAX characters callback
            final int nLen = aReader.getTextLength ();
            n += nLen;
            aCounts.m_nTextChars += nLen;
            break;
          }
          default:
            break;
        }
      }
    }
    finally
    {
      aReader.close ();
    }
    return n;
  }
}
