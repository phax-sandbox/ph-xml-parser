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
package com.helger.xmlparser.benchmark.cli;

import java.io.IOException;
import java.io.Writer;
import java.util.Map;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * Writes the report as XML with the JDK's {@link XMLStreamWriter}. The schema is
 * <code>ph-xml-parser-bench-report.xsd</code> in the jar. Missing values are left out. Times are in
 * nanoseconds per parse, sizes in bytes.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XmlReportWriter implements IReportWriter
{
  /** The namespace URI of the report */
  public static final String NAMESPACE_URI = "urn:com:helger:xmlparser:benchmark-report:1";
  /** The schema in the jar */
  public static final String XSD_PATH = "ph-xml-parser-bench-report.xsd";

  private XMLStreamWriter m_aXW;
  private int m_nDepth;

  /**
   * @param s
   *        A string
   * @return The string without characters that XML 1.0 does not allow
   */
  @NonNull
  private static String _clean (@NonNull final String s)
  {
    final StringBuilder aSB = new StringBuilder (s.length ());
    for (int i = 0; i < s.length (); i++)
    {
      final char c = s.charAt (i);
      if (c >= 0x20 && c != 0xfffe && c != 0xffff || c == '\t' || c == '\n' || c == '\r')
        aSB.append (c);
      else
        aSB.append ('?');
    }
    return aSB.toString ();
  }

  private void _indent () throws XMLStreamException
  {
    m_aXW.writeCharacters ("\n" + "  ".repeat (m_nDepth));
  }

  private void _start (@NonNull final String sName) throws XMLStreamException
  {
    _indent ();
    m_aXW.writeStartElement (NAMESPACE_URI, sName);
    m_nDepth++;
  }

  private void _empty (@NonNull final String sName) throws XMLStreamException
  {
    _indent ();
    m_aXW.writeEmptyElement (NAMESPACE_URI, sName);
  }

  private void _end (final boolean bHasChildElements) throws XMLStreamException
  {
    m_nDepth--;
    if (bHasChildElements)
      _indent ();
    m_aXW.writeEndElement ();
  }

  private void _attr (@NonNull final String sName, @Nullable final Object aValue) throws XMLStreamException
  {
    if (aValue == null || (aValue instanceof final Double aDouble && (aDouble.isNaN () || aDouble.isInfinite ())))
      return;
    m_aXW.writeAttribute (sName, _clean (aValue.toString ()));
  }

  private void _map (@NonNull final String sName, @NonNull final Map <String, String> aMap) throws XMLStreamException
  {
    _start (sName);
    for (final Map.Entry <String, String> aEntry : aMap.entrySet ())
    {
      _start ("entry");
      _attr ("key", aEntry.getKey ());
      m_aXW.writeCharacters (_clean (aEntry.getValue ()));
      _end (false);
    }
    _end (!aMap.isEmpty ());
  }

  private void _result (@NonNull final FileResult aFile, @NonNull final TargetResult aResult) throws XMLStreamException
  {
    _start ("result");
    _attr ("target", aResult.getTarget ().getID ());
    _attr ("api", aResult.getTarget ().api ().getID ());
    _attr ("implementation", aResult.getTarget ().impl ());
    _attr ("version", aResult.getVersion ());
    _attr ("status", aResult.getStatus ().getID ());
    _attr ("timeNs", aResult.getTimeNs ());
    _attr ("errorNs", aResult.getErrorNs ());
    _attr ("mibPerSecond", aFile.getMiBPerSecond (aResult));
    _attr ("factorToFastest", FileResult.getFactor (aResult, aFile.getFastestTimeNs (aResult.getTarget ().api ())));
    _attr ("factorToJdk", FileResult.getFactor (aResult, aFile.getJdkTimeNs (aResult.getTarget ().api ())));
    _attr ("allocBytesPerParse", aResult.getAllocBytes ());
    _attr ("retainedBytes", aResult.getRetainedBytes ());
    _attr ("countsMismatchWith", aResult.getCountsMismatchReferenceID ());
    boolean bChildren = false;
    final ParseCounts aCounts = aResult.getCounts ();
    if (aCounts != null)
    {
      _empty ("counts");
      _attr ("elements", Long.valueOf (aCounts.getElements ()));
      _attr ("attributes", Long.valueOf (aCounts.getAttributes ()));
      _attr ("textChars", Long.valueOf (aCounts.getTextChars ()));
      bChildren = true;
    }
    if (aResult.getMessage () != null)
    {
      _start ("message");
      m_aXW.writeCharacters (_clean (aResult.getMessage ()));
      _end (false);
      bChildren = true;
    }
    _end (bChildren);
  }

  public void write (@NonNull final BenchReport aReport, @NonNull final Writer aWriter) throws IOException
  {
    try
    {
      // not the factory of the service registration: Woodstox is on the class path
      m_aXW = XMLOutputFactory.newDefaultFactory ().createXMLStreamWriter (aWriter);
      m_nDepth = 0;
      m_aXW.writeStartDocument ("UTF-8", "1.0");
      m_aXW.setDefaultNamespace (NAMESPACE_URI);
      _start ("benchmarkReport");
      m_aXW.writeDefaultNamespace (NAMESPACE_URI);
      _map ("environment", aReport.getEnvironment ());
      _map ("settings", aReport.getSettings ());
      for (final FileResult aFile : aReport.getFiles ())
      {
        _start ("file");
        _attr ("path", aFile.getPath ());
        _attr ("size", Long.valueOf (aFile.getSize ()));
        _attr ("encoding", aFile.getEncoding ());
        _attr ("hasDoctype", aFile.getHasDoctype ());
        for (final TargetResult aResult : aFile.getResults ())
          _result (aFile, aResult);
        _end (!aFile.getResults ().isEmpty ());
      }
      _end (true);
      m_aXW.writeEndDocument ();
      m_aXW.writeCharacters ("\n");
      m_aXW.flush ();
    }
    catch (final XMLStreamException ex)
    {
      throw new IOException ("Failed to write the XML report", ex);
    }
  }
}
