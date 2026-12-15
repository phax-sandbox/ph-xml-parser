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

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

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

import com.ctc.wstx.stax.WstxInputFactory;
import com.fasterxml.aalto.stax.InputFactoryImpl;
import com.helger.xmlparser.stax.PhXmlCompactXMLInputFactory;
import com.helger.xmlparser.stax.PhXmlFastXMLInputFactory;

/**
 * StAX parse throughput: a new {@link XMLStreamReader} from a reused factory pulls every event of a
 * document from a byte array. The same work as the handler of {@link SaxParseBenchmark}: element local
 * names, every attribute value and local name, and the text length. Settings: namespace aware,
 * not validating, not coalescing, entity references replaced, DTD support on (the factory defaults
 * of StAX).
 *
 * @author Philip Helger
 */
@State (Scope.Thread)
@BenchmarkMode (Mode.AverageTime)
@OutputTimeUnit (TimeUnit.MICROSECONDS)
@Warmup (iterations = 4, time = 2)
@Measurement (iterations = 5, time = 2)
@Fork (value = 1, jvmArgs = { "-Xms2g", "-Xmx2g" })
public class StaxParseBenchmark
{
  @Param ({ "invoice", "records", "prose", "attributes", "cjk", "records-utf16", "records-latin1", "invoice-20mb", "nested-50mb" })
  public String document;

  @Param ({ "jdk", "woodstox", "aalto", "ph-xml-parser-fast", "ph-xml-parser-compact" })
  public String parser;

  private byte [] m_aBytes;
  private XMLInputFactory m_aFactory;

  static XMLInputFactory createFactory (final String sParser)
  {
    return switch (sParser)
    {
      case "jdk" -> XMLInputFactory.newDefaultFactory ();
      case "woodstox" -> new WstxInputFactory ();
      case "aalto" -> new InputFactoryImpl ();
      case "ph-xml-parser-fast" -> new PhXmlFastXMLInputFactory ();
      case "ph-xml-parser-compact" -> new PhXmlCompactXMLInputFactory ();
      default -> throw new IllegalArgumentException (sParser);
    };
  }

  @Setup (Level.Trial)
  public void setup ()
  {
    m_aBytes = BenchData.getBytes (document);
    m_aFactory = createFactory (parser);
    // the StAX defaults, set explicitly so that every implementation runs with the same settings
    m_aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
    m_aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
    m_aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.FALSE);
    m_aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.TRUE);
  }

  @Benchmark
  public long parse () throws Exception
  {
    long n = 0;
    final XMLStreamReader aReader = m_aFactory.createXMLStreamReader (new ByteArrayInputStream (m_aBytes));
    try
    {
      while (aReader.hasNext ())
      {
        switch (aReader.next ())
        {
          case XMLStreamConstants.START_ELEMENT:
            n += aReader.getLocalName ().length ();
            for (int i = 0; i < aReader.getAttributeCount (); i++)
              n += aReader.getAttributeValue (i).length () + aReader.getAttributeLocalName (i).length ();
            break;
          case XMLStreamConstants.CHARACTERS:
          case XMLStreamConstants.CDATA:
          case XMLStreamConstants.SPACE:
            // no string: like the SAX characters callback
            n += aReader.getTextLength ();
            break;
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
