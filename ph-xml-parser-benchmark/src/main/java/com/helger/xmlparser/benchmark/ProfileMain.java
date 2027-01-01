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
import javax.xml.stream.XMLInputFactory;

import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.benchmark.TreeModels.ITreeModel;

/**
 * A plain loop for profiling with JFR: <code>java -XX:StartFlightRecording=... ProfileMain
 * &lt;document&gt; &lt;parser&gt; &lt;seconds&gt; [sax|stax|dom]</code>. With <code>stax</code> the parser is a name of
 * {@link StaxParseBenchmark} (cursor loop of {@link Workloads#parseStax}), with <code>dom</code> a tree model name of
 * {@link TreeModels} and only the tree is built (no traversal).
 *
 * @author Philip Helger
 */
@Immutable
public final class ProfileMain
{
  private ProfileMain ()
  {}

  private static void _profileSax (final byte [] aBytes, final String sParser, final long nEnd) throws Exception
  {
    final SAXParserFactory aSPF = SaxParseBenchmark.createFactory (sParser);
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final Workloads.CountingHandler aHandler = new Workloads.CountingHandler ();
    aReader.setContentHandler (aHandler);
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

  private static void _profileStax (final byte [] aBytes, final String sParser, final long nEnd) throws Exception
  {
    final XMLInputFactory aFactory = StaxParseBenchmark.createFactory (sParser);
    aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
    aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.TRUE);
    final ParseCounts aCounts = new ParseCounts ();
    long nCount = 0;
    long nParses = 0;
    while (System.nanoTime () < nEnd)
    {
      nCount += Workloads.parseStax (aFactory, aBytes, null, aCounts);
      nParses++;
    }
    System.err.println (nParses + " parses, checksum " + nCount);
  }

  private static void _profileDom (final byte [] aBytes, final String sParser, final long nEnd) throws Exception
  {
    final ITreeModel aModel = TreeModels.create (sParser);
    long nCount = 0;
    long nParses = 0;
    while (System.nanoTime () < nEnd)
    {
      nCount += aModel.build (aBytes).hashCode () & 1;
      nParses++;
    }
    System.err.println (nParses + " builds, checksum " + nCount);
  }

  public static void main (final String [] aArgs) throws Exception
  {
    final byte [] aBytes = BenchData.getBytes (aArgs[0]);
    final long nEnd = System.nanoTime () + Long.parseLong (aArgs[2]) * 1_000_000_000L;
    final String sApi = aArgs.length > 3 ? aArgs[3] : "sax";
    switch (sApi)
    {
      case "sax" -> _profileSax (aBytes, aArgs[1], nEnd);
      case "stax" -> _profileStax (aBytes, aArgs[1], nEnd);
      case "dom" -> _profileDom (aBytes, aArgs[1], nEnd);
      default -> throw new IllegalArgumentException ("Unknown API " + sApi);
    }
  }
}
