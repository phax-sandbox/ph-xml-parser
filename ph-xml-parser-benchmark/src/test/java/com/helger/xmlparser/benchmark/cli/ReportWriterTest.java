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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.junit.Test;

import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.ParseTargets;
import com.helger.xmlparser.benchmark.cli.BenchReport.ETargetStatus;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * Golden file tests of the four report writers with a fixed report. On a difference the actual
 * output is in <code>target/report-actual.*</code>.
 *
 * @author Philip Helger
 */
public final class ReportWriterTest
{
  private static BenchReport _createReport ()
  {
    final BenchReport aReport = new BenchReport ();
    aReport.getEnvironment ().put ("Tool", "ph-xml-parser-bench test");
    aReport.getEnvironment ().put ("Java", "Test JDK 21");
    aReport.getSettings ().put ("Preset", "quick");
    aReport.getSettings ().put ("JVM arguments", "-Xms2g -Xmx2g");

    final FileResult aFile = new FileResult ("/data/invoice.xml", 2 * 1024 * 1024, "UTF-8", Boolean.FALSE);
    TargetResult r = new TargetResult (ParseTargets.getFromIDOrNull ("sax:jdk"), "JDK 21");
    r.setCounts (new ParseCounts (100, 20, 5000));
    r.setTime (Double.valueOf (4_000_000), Double.valueOf (40_000));
    r.setAllocBytes (Double.valueOf (123456));
    aFile.addResult (r);
    r = new TargetResult (ParseTargets.getFromIDOrNull ("sax:ph-xml-parser-fast"), "0.1.0");
    r.setCounts (new ParseCounts (100, 20, 5000));
    r.setTime (Double.valueOf (2_000_000), null);
    r.setAllocBytes (Double.valueOf (2048));
    aFile.addResult (r);
    r = new TargetResult (ParseTargets.getFromIDOrNull ("sax:aalto"), "1.4.0");
    r.setStatus (ETargetStatus.ERROR, "WFCException: \"quoted\" <tag> & more\nsecond line");
    aFile.addResult (r);
    r = new TargetResult (ParseTargets.getFromIDOrNull ("sax:woodstox"), "7.3.0");
    r.setCounts (new ParseCounts (100, 19, 5000));
    r.setCountsMismatchReferenceID ("sax:jdk");
    r.setTime (Double.valueOf (850), Double.valueOf (12.5));
    aFile.addResult (r);
    r = new TargetResult (ParseTargets.getFromIDOrNull ("dom:ph-xml-parser-compact"), "0.1.0");
    r.setCounts (new ParseCounts (100, 20, 5000));
    r.setTime (Double.valueOf (6_500_000), Double.valueOf (100_000));
    r.setRetainedBytes (Long.valueOf (3 * 1024 * 1024));
    aFile.addResult (r);
    r = new TargetResult (ParseTargets.getFromIDOrNull ("sax:bfo"), "-");
    r.setStatus (ETargetStatus.NOT_AVAILABLE, "Not on the class path");
    aFile.addResult (r);
    aReport.addFile (aFile);
    aReport.addFile (new FileResult ("/data/broken | file.xml", 10, null, null));
    return aReport;
  }

  private static String _readExpected (final String sName) throws IOException
  {
    try (final InputStream aIS = ReportWriterTest.class.getResourceAsStream ("/report/" + sName))
    {
      assertNotNull ("Missing golden file " + sName, aIS);
      return new String (aIS.readAllBytes (), StandardCharsets.UTF_8);
    }
  }

  private static String _write (final EOutputFormat eFormat) throws IOException
  {
    final StringWriter aSW = new StringWriter ();
    eFormat.createWriter ().write (_createReport (), aSW);
    final String ret = aSW.toString ();
    Files.writeString (Path.of ("target", "report-actual." + eFormat.getFileExtension ()), ret, StandardCharsets.UTF_8);
    return ret;
  }

  @Test
  public void testGoldenFiles () throws IOException
  {
    // write all first, so that every actual output is available on a difference
    final Map <EOutputFormat, String> aActual = new EnumMap <> (EOutputFormat.class);
    for (final EOutputFormat eFormat : EOutputFormat.values ())
      aActual.put (eFormat, _write (eFormat));
    for (final EOutputFormat eFormat : EOutputFormat.values ())
      assertEquals (eFormat.getID (), _readExpected ("expected." + eFormat.getFileExtension ()), aActual.get (eFormat));
  }

  @Test
  public void testXmlMatchesSchema () throws Exception
  {
    final SchemaFactory aSF = SchemaFactory.newDefaultInstance ();
    aSF.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    final Schema aSchema;
    try (final InputStream aIS = XmlReportWriter.class.getClassLoader ().getResourceAsStream (XmlReportWriter.XSD_PATH))
    {
      assertNotNull (aIS);
      aSchema = aSF.newSchema (new StreamSource (aIS));
    }
    aSchema.newValidator ().validate (new StreamSource (new StringReader (_write (EOutputFormat.XML))));
  }
}
