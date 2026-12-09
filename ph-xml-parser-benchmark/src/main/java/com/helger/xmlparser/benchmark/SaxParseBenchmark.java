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
import java.util.concurrent.TimeUnit;

import javax.xml.parsers.SAXParserFactory;

import org.codehaus.plexus.util.xml.pull.MXParser;
import org.codehaus.plexus.util.xml.pull.XmlPullParser;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlSAXParserFactory;

/**
 * SAX parse throughput: a reused namespace aware parser reads a document from a byte array; the
 * handler counts elements, reads every attribute value and sums the text length (so lazy work is
 * not skipped).
 *
 * @author Philip Helger
 */
@State (Scope.Thread)
@BenchmarkMode (Mode.AverageTime)
@OutputTimeUnit (TimeUnit.MICROSECONDS)
@Warmup (iterations = 4, time = 2)
@Measurement (iterations = 5, time = 2)
@Fork (value = 1, jvmArgs = { "-Xms2g", "-Xmx2g" })
public class SaxParseBenchmark
{
  @Param ({ "invoice", "records", "prose", "attributes", "cjk", "records-utf16", "records-latin1", "invoice-20mb", "nested-50mb" })
  public String document;

  @Param ({ "jdk", "xerces", "woodstox", "aalto", "celerxml", "bfo", "bfo-single", "mxparser", "ph-xml-parser-fast", "ph-xml-parser-compact" })
  public String parser;

  private byte [] m_aBytes;
  private MXParser m_aPullParser;
  private XMLReader m_aReader;
  private CountingHandler m_aHandler;

  /** Touches all data a typical handler would use */
  public static final class CountingHandler extends DefaultHandler
  {
    long m_nCount;

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      m_nCount += sLocalName.length ();
      for (int i = 0; i < aAttrs.getLength (); i++)
        m_nCount += aAttrs.getValue (i).length () + aAttrs.getLocalName (i).length ();
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_nCount += nLength;
    }
  }

  static SAXParserFactory createFactory (final String sParser) throws Exception
  {
    return switch (sParser)
    {
      case "jdk" -> SAXParserFactory.newDefaultInstance ();
      case "xerces" -> SAXParserFactory.newInstance ("org.apache.xerces.jaxp.SAXParserFactoryImpl", null);
      case "woodstox" -> SAXParserFactory.newInstance ("com.ctc.wstx.sax.WstxSAXParserFactory", null);
      case "aalto" -> SAXParserFactory.newInstance ("com.fasterxml.aalto.sax.SAXParserFactoryImpl", null);
      case "celerxml" -> SAXParserFactory.newInstance ("com.celerxml.SAXParserFactoryImpl", null);
      // BFO parses in a second thread by default
      case "bfo" -> SAXParserFactory.newInstance ("com.bfo.sax.BFOSAXParserFactory", null);
      case "bfo-single" ->
      {
        final SAXParserFactory ret = SAXParserFactory.newInstance ("com.bfo.sax.BFOSAXParserFactory", null);
        ret.setFeature ("http://bfo.com/sax/features/threads", false);
        yield ret;
      }
      case "ph-xml-parser-fast" -> new PhXmlSAXParserFactory (EParserFlavour.FAST);
      case "ph-xml-parser-compact" -> new PhXmlSAXParserFactory (EParserFlavour.COMPACT);
      default -> throw new IllegalArgumentException (sParser);
    };
  }

  @Setup (Level.Trial)
  public void setup () throws Exception
  {
    m_aBytes = BenchData.getBytes (document);
    if (parser.equals ("mxparser"))
    {
      m_aPullParser = new MXParser ();
      m_aPullParser.setFeature (XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
      return;
    }
    final SAXParserFactory aSPF = createFactory (parser);
    aSPF.setNamespaceAware (true);
    m_aReader = aSPF.newSAXParser ().getXMLReader ();
    m_aHandler = new CountingHandler ();
    m_aReader.setContentHandler (m_aHandler);
  }

  /**
   * MXParser has no SAX API: the same work as {@link CountingHandler} with its pull API.
   */
  private long _parsePull () throws Exception
  {
    long n = 0;
    m_aPullParser.setInput (new ByteArrayInputStream (m_aBytes), null);
    int nEvent = m_aPullParser.next ();
    while (nEvent != XmlPullParser.END_DOCUMENT)
    {
      if (nEvent == XmlPullParser.START_TAG)
      {
        n += m_aPullParser.getName ().length ();
        for (int i = 0; i < m_aPullParser.getAttributeCount (); i++)
          n += m_aPullParser.getAttributeValue (i).length () + m_aPullParser.getAttributeName (i).length ();
      }
      else
        if (nEvent == XmlPullParser.TEXT)
          n += m_aPullParser.getText ().length ();
      nEvent = m_aPullParser.next ();
    }
    return n;
  }

  @Benchmark
  public long parse () throws Exception
  {
    if (m_aPullParser != null)
      return _parsePull ();
    m_aHandler.m_nCount = 0;
    m_aReader.parse (new InputSource (new ByteArrayInputStream (m_aBytes)));
    return m_aHandler.m_nCount;
  }
}
