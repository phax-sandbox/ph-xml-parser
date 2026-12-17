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

import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

/**
 * A plain loop for profiling with JFR: <code>java -XX:StartFlightRecording=... ProfileMain
 * &lt;document&gt; &lt;parser&gt; &lt;seconds&gt;</code>.
 *
 * @author Philip Helger
 */
public final class ProfileMain
{
  private ProfileMain ()
  {}

  public static void main (final String [] aArgs) throws Exception
  {
    final byte [] aBytes = BenchData.getBytes (aArgs[0]);
    final SAXParserFactory aSPF = SaxParseBenchmark.createFactory (aArgs[1]);
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final Workloads.CountingHandler aHandler = new Workloads.CountingHandler ();
    aReader.setContentHandler (aHandler);
    final long nEnd = System.nanoTime () + Long.parseLong (aArgs[2]) * 1_000_000_000L;
    long nCount = 0;
    long nParses = 0;
    while (System.nanoTime () < nEnd)
    {
      aHandler.reset ();
      aReader.parse (new InputSource (new ByteArrayInputStream (aBytes)));
      nCount += aHandler.getCount ();
      nParses++;
    }
    System.err.println (nParses + " parses, checksum " + nCount);
  }
}
