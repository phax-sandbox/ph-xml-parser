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

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.AttributesImpl;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlSAXParserFactory;

/**
 * Runs the W3C XInclude test suite (XIncl20060927) against ph-xml-parser with XInclude enabled:
 * through SAX and through the DOM, each in both flavours. Both fix-ups (base URI and language) are
 * on, as by default.
 * <p>
 * A <code>success</code> test must be parsed without a fatal error, and its result must equal the
 * expected output of the suite. Both are turned into an {@link XIncludeResultForm} (the expected
 * output parsed with the JDK parser, namespace aware, without XInclude), which compares the element
 * tree by namespace URI and local name, with sorted attributes, merged character data, comments and
 * processing instructions, and without namespace declarations and everything outside the document
 * element. No further normalisation is applied: <code>xml:base</code> values and white space are
 * compared as they are.
 * <p>
 * An <code>error</code> test must be rejected: the parse must end with an exception
 * (<code>SAXException</code>, or <code>IOException</code> for a resource error without fallback,
 * which XInclude 1.0 section 4.4 makes a fatal error). Any other exception is a crash.
 * <p>
 * Not applicable (counted, not run), as the suite's <code>features</code> attribute allows for
 * optional features: tests requiring the <code>xpointer()</code> scheme (not supported: only
 * shorthand pointers and the <code>element()</code> scheme, which XInclude requires), unexpanded
 * entity references (the parser expands all external entities) and unparsed entities (unparsed
 * entities and notations of included documents are not merged into the result). The
 * <code>lang-fixup</code> test is run, as the language fix-up is supported. The tests harold-87 to
 * harold-90 load their resource from www.ibiblio.org (content negotiation needs HTTP); they only
 * run with the system property <code>xmlparser.xinclude.network=true</code>, so that the result
 * does not depend on a remote server.
 *
 * @author Philip Helger
 */
public final class XIncludeConformanceIT
{
  private static final Pattern WHITESPACE = Pattern.compile ("\\s+");

  /** One test of the catalogue */
  record TestCase (String id, String type, File file, @Nullable File output, String features, String description)
  {}

  /** Result of one run: the form, or the reason of a rejection or crash */
  record Outcome (@Nullable String sForm, @Nullable String sRejected, @Nullable Throwable aCrash, boolean bTimeout)
  {}

  private static final List <String> UNSUPPORTED_FEATURES = Arrays.asList ("xpointer-scheme",
                                                                          "unexpanded-entities",
                                                                          "unparsed-entities");

  private static final List <String> NETWORK_TESTS = Arrays.asList ("harold-87", "harold-88", "harold-89", "harold-90");

  private static List <TestCase> s_aTests;
  private static ExecutorService s_aExecutor;

  /**
   * Errors and warnings are only recorded: fatal errors end the parse with the exception anyway.
   */
  private static final class SilentErrorHandler implements ErrorHandler
  {
    public void warning (final SAXParseException ex)
    {}

    public void error (final SAXParseException ex)
    {}

    public void fatalError (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }
  }

  @NonNull
  static File getSuiteDir ()
  {
    final String sDir = System.getProperty ("xmlparser.xinclude.dir", "../../../git-thirdparty/XIncl20060927");
    return new File (sDir).getAbsoluteFile ();
  }

  @NonNull
  private static List <TestCase> _loadCatalogue (@NonNull final File aCatalogue) throws Exception
  {
    // The catalogue is read with the JDK parser: the harness must not depend on the parser under test
    final List <TestCase> ret = new ArrayList <> ();
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final File aSuiteDir = aCatalogue.getParentFile ();
    aSPF.newSAXParser ().parse (aCatalogue, new DefaultHandler ()
    {
      private File m_aBaseDir;
      private Attributes m_aCurrent;
      private StringBuilder m_aText;
      private String m_sOutput;
      private String m_sDescription;

      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        switch (sQName)
        {
          case "testcases" -> m_aBaseDir = new File (aSuiteDir, aAttrs.getValue ("basedir"));
          case "testcase" -> {
            m_aCurrent = new AttributesImpl (aAttrs);
            m_sOutput = null;
            m_sDescription = "";
          }
          case "output", "description" -> m_aText = new StringBuilder ();
          default -> {
            // not needed
          }
        }
      }

      @Override
      public void characters (final char [] aCh, final int nStart, final int nLength)
      {
        if (m_aText != null)
          m_aText.append (aCh, nStart, nLength);
      }

      @Override
      public void endElement (final String sURI, final String sLocalName, final String sQName)
      {
        switch (sQName)
        {
          case "output" -> {
            m_sOutput = m_aText.toString ().trim ();
            m_aText = null;
          }
          case "description" -> {
            m_sDescription = WHITESPACE.matcher (m_aText.toString ().trim ()).replaceAll (" ");
            m_aText = null;
          }
          case "testcase" -> {
            final String sFeatures = m_aCurrent.getValue ("features");
            ret.add (new TestCase (m_aCurrent.getValue ("id"),
                                   m_aCurrent.getValue ("type"),
                                   new File (m_aBaseDir, m_aCurrent.getValue ("href")),
                                   m_sOutput == null ? null : new File (m_aBaseDir, m_sOutput),
                                   sFeatures == null ? "" : sFeatures,
                                   m_sDescription));
            m_aCurrent = null;
          }
          default -> {
            // not needed
          }
        }
      }
    });
    return ret;
  }

  @BeforeClass
  public static void beforeClass () throws Exception
  {
    final File aCatalogue = new File (getSuiteDir (), "testdescr.xml");
    assertTrue ("The W3C XInclude test suite is missing: " + aCatalogue, aCatalogue.isFile ());
    s_aTests = _loadCatalogue (aCatalogue);
    s_aExecutor = Executors.newSingleThreadExecutor (r -> {
      final Thread t = new Thread (r, "xinclude");
      t.setDaemon (true);
      return t;
    });
  }

  @AfterClass
  public static void afterClass ()
  {
    s_aExecutor.shutdownNow ();
  }

  @Nullable
  static String getUnsupportedFeature (@NonNull final TestCase aTC)
  {
    if (NETWORK_TESTS.contains (aTC.id ()) && !Boolean.getBoolean ("xmlparser.xinclude.network"))
      return "network";
    for (final String sFeature : WHITESPACE.split (aTC.features ()))
      if (UNSUPPORTED_FEATURES.contains (sFeature))
        return sFeature;
    return null;
  }

  /**
   * @param aFile
   *        The expected output of the suite
   * @return Its form, parsed with the JDK parser
   * @throws Exception
   *         on error
   */
  @NonNull
  static String getExpectedForm (@NonNull final File aFile) throws Exception
  {
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final XIncludeResultForm aForm = new XIncludeResultForm ();
    aReader.setContentHandler (aForm);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aForm);
    aReader.setErrorHandler (new SilentErrorHandler ());
    aReader.parse (new InputSource (aFile.toURI ().toString ()));
    return aForm.getResult ();
  }

  @NonNull
  static Outcome runOne (@NonNull final TestCase aTC, @NonNull final EParserFlavour eFlavour, final boolean bDom)
  {
    try
    {
      final XIncludeResultForm aForm = new XIncludeResultForm ();
      final InputSource aSrc = new InputSource (aTC.file ().toURI ().toString ());
      if (bDom)
      {
        final PhXmlDocumentBuilderFactory aDBF = new PhXmlDocumentBuilderFactory (eFlavour);
        aDBF.setNamespaceAware (true);
        aDBF.setXIncludeAware (true);
        final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
        aDB.setErrorHandler (new SilentErrorHandler ());
        final Document aDoc = aDB.parse (aSrc);
        aForm.addDocumentElement (aDoc.getDocumentElement ());
      }
      else
      {
        final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory (eFlavour);
        aSPF.setNamespaceAware (true);
        aSPF.setXIncludeAware (true);
        final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
        aReader.setContentHandler (aForm);
        aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aForm);
        aReader.setErrorHandler (new SilentErrorHandler ());
        aReader.parse (aSrc);
      }
      return new Outcome (aForm.getResult (), null, null, false);
    }
    catch (final SAXParseException ex)
    {
      return new Outcome (null, ex.getMessage () + " [" + ex.getLineNumber () + ":" + ex.getColumnNumber () + "]", null, false);
    }
    catch (final SAXException | IOException ex)
    {
      return new Outcome (null, ex.getClass ().getSimpleName () + ": " + ex.getMessage (), null, false);
    }
    catch (final Throwable t)
    {
      return new Outcome (null, null, t, false);
    }
  }

  @NonNull
  private static Outcome _runWithTimeout (@NonNull final TestCase aTC,
                                          @NonNull final EParserFlavour eFlavour,
                                          final boolean bDom) throws Exception
  {
    final Future <Outcome> aFuture = s_aExecutor.submit ( () -> runOne (aTC, eFlavour, bDom));
    try
    {
      return aFuture.get (20, TimeUnit.SECONDS);
    }
    catch (final TimeoutException ex)
    {
      aFuture.cancel (true);
      // the hanging thread cannot be stopped - use a new one
      s_aExecutor.shutdownNow ();
      s_aExecutor = Executors.newSingleThreadExecutor ();
      return new Outcome (null, null, null, true);
    }
  }

  private static void _runSuite (@NonNull final EParserFlavour eFlavour, final boolean bDom) throws Exception
  {
    final String sMode = (bDom ? "dom-" : "sax-") + eFlavour.getDisplayName ();
    final List <String> aFailures = new ArrayList <> ();
    final List <String> aNotApplicable = new ArrayList <> ();
    int nRun = 0;
    int nPassed = 0;
    for (final TestCase aTC : s_aTests)
    {
      final String sFeature = getUnsupportedFeature (aTC);
      if (sFeature != null)
      {
        aNotApplicable.add (aTC.id () + " (" + sFeature + ")");
        continue;
      }
      nRun++;
      final Outcome aOut = _runWithTimeout (aTC, eFlavour, bDom);
      String sProblem = null;
      if (aOut.bTimeout ())
        sProblem = "timeout";
      else
        if (aOut.aCrash () != null)
        {
          final StringWriter aSW = new StringWriter ();
          aOut.aCrash ().printStackTrace (new PrintWriter (aSW));
          sProblem = "crash: " + aSW.toString ().lines ().limit (8).reduce ("", (a, b) -> a + "\n      " + b);
        }
        else
          if ("error".equals (aTC.type ()))
          {
            if (aOut.sRejected () == null)
              sProblem = "error test was accepted";
          }
          else
            if (aOut.sRejected () != null)
              sProblem = "rejected: " + aOut.sRejected ();
            else
              if (aTC.output () == null)
                sProblem = "no expected output in the catalogue";
              else
              {
                final String sExpected = getExpectedForm (aTC.output ());
                if (!sExpected.equals (aOut.sForm ()))
                  sProblem = "result differs:\n      expected: " + sExpected + "\n      actual:   " + aOut.sForm ();
              }
      if (sProblem == null)
        nPassed++;
      else
        aFailures.add (aTC.id () + " [" + aTC.type () + "] " + aTC.file () + "\n    " + aTC.description () + "\n    -> " + sProblem);
    }
    final StringBuilder aReport = new StringBuilder ();
    aReport.append (sMode)
           .append (": run ")
           .append (nRun)
           .append (", passed ")
           .append (nPassed)
           .append (", failed ")
           .append (aFailures.size ())
           .append (", not applicable ")
           .append (aNotApplicable.size ())
           .append ('\n');
    for (final String s : aFailures)
      aReport.append (s).append ('\n');
    aReport.append ("Not applicable: ").append (aNotApplicable).append ('\n');
    final Path aReportPath = Path.of ("target/xinclude-conformance-" + sMode + ".txt");
    Files.createDirectories (aReportPath.getParent ());
    Files.writeString (aReportPath, aReport.toString (), StandardCharsets.UTF_8);
    if (!aFailures.isEmpty ())
      fail (aReport.toString ().lines ().limit (200).reduce ("", (a, b) -> a + "\n" + b));
  }

  @Test
  public void testSaxFast () throws Exception
  {
    _runSuite (EParserFlavour.FAST, false);
  }

  @Test
  public void testSaxCompact () throws Exception
  {
    _runSuite (EParserFlavour.COMPACT, false);
  }

  @Test
  public void testDomFast () throws Exception
  {
    _runSuite (EParserFlavour.FAST, true);
  }

  @Test
  public void testDomCompact () throws Exception
  {
    _runSuite (EParserFlavour.COMPACT, true);
  }
}
