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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLReporter;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.helpers.AttributesImpl;

import com.helger.base.string.StringHelper;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlSAXParserFactory;
import com.helger.xmlparser.stax.PhXmlXMLInputFactory;

/**
 * Runs the W3C XML Conformance Test Suite (xmlts20130923) against the ph-xml-parser SAX parser and
 * StAX stream reader in both flavours, non-validating and validating. Tests for XML 1.0 (Fifth
 * Edition), XML 1.1, Namespaces in XML 1.0 and 1.1 are applicable; tests only for other editions of
 * XML 1.0 are not.
 *
 * @author Philip Helger
 */
public final class XmlConformanceIT
{
  private static final Pattern WHITESPACE = Pattern.compile ("\\s+");

  /** One test case of the catalogue */
  record TestCase (String id,
                   String type,
                   URI uri,
                   @Nullable URI output,
                   @Nullable URI output3,
                   String entities,
                   boolean namespace,
                   String recommendation,
                   @Nullable String version,
                   @Nullable String edition,
                   String description)
  {}

  /** Result of one run */
  record Outcome (int nErrors, @Nullable String sFatal, @Nullable String sCanonical, @Nullable Throwable aCrash, boolean bTimeout)
  {}

  private static List <TestCase> s_aTests;
  private static ExecutorService s_aExecutor;

  @NonNull
  static File getSuiteDir ()
  {
    final String sDir = System.getProperty ("xmlparser.xmlconf.dir", "../../../git-thirdparty/xmlconf");
    return new File (sDir).getAbsoluteFile ();
  }

  @BeforeClass
  public static void beforeClass () throws Exception
  {
    final File aCatalogue = new File (getSuiteDir (), "xmlconf.xml");
    assertTrue ("The W3C XML test suite is missing: " + aCatalogue, aCatalogue.isFile ());
    s_aTests = _loadCatalogue (aCatalogue);
    s_aExecutor = Executors.newSingleThreadExecutor (r -> {
      final Thread t = new Thread (r, "xmlconf");
      t.setDaemon (true);
      return t;
    });
  }

  @AfterClass
  public static void afterClass ()
  {
    s_aExecutor.shutdownNow ();
  }

  @NonNull
  private static List <TestCase> _loadCatalogue (@NonNull final File aCatalogue) throws Exception
  {
    // The catalogue is read with the JDK parser: the harness must not depend on the parser under test
    final List <TestCase> ret = new ArrayList <> ();
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final SAXParser aParser = aSPF.newSAXParser ();
    final XMLReader aReader = aParser.getXMLReader ();
    final DefaultHandler2 aHandler = new DefaultHandler2 ()
    {
      private final List <String> m_aEntityStack = new ArrayList <> ();
      private final Map <String, String> m_aEntityURIs = new HashMap <> ();
      private String m_sCurrentID;
      private Attributes m_aCurrentAttrs;
      private StringBuilder m_aDesc;

      @Override
      public void externalEntityDecl (final String sName, final String sPublicId, final String sSystemId)
      {
        m_aEntityURIs.put (sName, sSystemId);
      }

      @Override
      public void startEntity (final String sName)
      {
        m_aEntityStack.add (sName);
      }

      @Override
      public void endEntity (final String sName)
      {
        m_aEntityStack.remove (m_aEntityStack.size () - 1);
      }

      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        if (sQName.equals ("TEST"))
        {
          m_sCurrentID = aAttrs.getValue ("ID");
          m_aCurrentAttrs = new AttributesImpl (aAttrs);
          m_aDesc = new StringBuilder ();
        }
      }

      @Override
      public void characters (final char [] aCh, final int nStart, final int nLength)
      {
        if (m_aDesc != null)
          m_aDesc.append (aCh, nStart, nLength);
      }

      @Override
      public void endElement (final String sURI, final String sLocalName, final String sQName)
      {
        if (sQName.equals ("TEST"))
        {
          final String sEntity = m_aEntityStack.isEmpty () ? null : m_aEntityStack.get (m_aEntityStack.size () - 1);
          final URI aBase = URI.create (sEntity == null ? aCatalogue.toURI ().toString () : m_aEntityURIs.get (sEntity));
          final Attributes a = m_aCurrentAttrs;
          final String sOutput = a.getValue ("OUTPUT");
          final String sOutput3 = a.getValue ("OUTPUT3");
          ret.add (new TestCase (m_sCurrentID,
                                 a.getValue ("TYPE"),
                                 aBase.resolve (a.getValue ("URI")),
                                 sOutput == null ? null : aBase.resolve (sOutput),
                                 sOutput3 == null ? null : aBase.resolve (sOutput3),
                                 a.getValue ("ENTITIES") == null ? "none" : a.getValue ("ENTITIES"),
                                 !"no".equals (a.getValue ("NAMESPACE")),
                                 a.getValue ("RECOMMENDATION") == null ? "XML1.0" : a.getValue ("RECOMMENDATION"),
                                 a.getValue ("VERSION"),
                                 a.getValue ("EDITION"),
                                 WHITESPACE.matcher (m_aDesc.toString ().trim ()).replaceAll (" ")));
          m_aDesc = null;
        }
      }
    };
    aReader.setContentHandler (aHandler);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aHandler);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aHandler);
    aReader.parse (new InputSource (aCatalogue.toURI ().toString ()));
    return ret;
  }

  static boolean isApplicable (@NonNull final TestCase aTC)
  {
    if (aTC.version () != null)
    {
      final List <String> aVersions = StringHelper.getExploded (' ', aTC.version ());
      if (!aVersions.contains ("1.0") && !aVersions.contains ("1.1"))
        return false;
    }
    if (aTC.edition () != null && !StringHelper.getExploded (' ', aTC.edition ()).contains ("5"))
      return false;
    return true;
  }

  /** The API the suite is run through */
  enum EApi
  {
    SAX,
    STAX
  }

  /** Counts the validity errors reported to a StAX reader (fatal errors are thrown by the reader) */
  static final class CountingReporter implements XMLReporter
  {
    int m_nErrors;

    public void report (final String sMessage,
                        final String sErrorType,
                        final Object aRelatedInformation,
                        final Location aLocation)
    {
      if ("ERROR".equals (sErrorType))
        m_nErrors++;
    }
  }

  /** Counts the validity errors and throws fatal errors */
  static final class CountingErrorHandler implements ErrorHandler
  {
    int m_nErrors;
    String m_sFirstError;

    public void warning (final SAXParseException ex)
    {}

    public void error (final SAXParseException ex)
    {
      if (m_nErrors++ == 0)
        m_sFirstError = ex.getMessage ();
    }

    public void fatalError (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }
  }

  @NonNull
  static Outcome runOne (@NonNull final TestCase aTC,
                         @NonNull final EParserFlavour eFlavour,
                         final boolean bValidating,
                         final boolean bCanonical)
  {
    final CountingErrorHandler aEH = new CountingErrorHandler ();
    try
    {
      final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory (eFlavour);
      aSPF.setNamespaceAware (aTC.namespace ());
      aSPF.setValidating (bValidating);
      final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
      aReader.setErrorHandler (aEH);
      CanonicalWriter aCW = null;
      if (bCanonical)
      {
        aCW = new CanonicalWriter (bValidating);
        aReader.setContentHandler (aCW);
        aReader.setDTDHandler (aCW);
        aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aCW);
        // the expected output has the system IDs as written
        aReader.setFeature ("http://xml.org/sax/features/resolve-dtd-uris", false);
      }
      aReader.parse (new InputSource (aTC.uri ().toString ()));
      return new Outcome (aEH.m_nErrors, null, aCW == null ? null : aCW.getResult (), null, false);
    }
    catch (final SAXParseException ex)
    {
      return new Outcome (aEH.m_nErrors, ex.getMessage () + " [" + ex.getLineNumber () + ":" + ex.getColumnNumber () + "]", null, null, false);
    }
    catch (final SAXException | IOException ex)
    {
      return new Outcome (aEH.m_nErrors, ex.getClass ().getSimpleName () + ": " + ex.getMessage (), null, null, false);
    }
    catch (final Throwable t)
    {
      return new Outcome (aEH.m_nErrors, null, null, t, false);
    }
  }

  @NonNull
  static Outcome runOneStax (@NonNull final TestCase aTC,
                             @NonNull final EParserFlavour eFlavour,
                             final boolean bValidating,
                             final boolean bCanonical)
  {
    final CountingReporter aReporter = new CountingReporter ();
    XMLStreamReader aReader = null;
    try
    {
      final PhXmlXMLInputFactory aFactory = new PhXmlXMLInputFactory (eFlavour);
      aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.valueOf (aTC.namespace ()));
      aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.valueOf (bValidating));
      aFactory.setProperty (XMLInputFactory.REPORTER, aReporter);
      aReader = aFactory.createXMLStreamReader (new StreamSource (aTC.uri ().toString ()));
      final StaxCanonicalWriter aCW = bCanonical ? new StaxCanonicalWriter (bValidating) : null;
      // the whole document is read; a fatal error ends it with an XMLStreamException
      while (aReader.hasNext ())
      {
        aReader.next ();
        if (aCW != null)
          aCW.write (aReader);
      }
      return new Outcome (aReporter.m_nErrors, null, aCW == null ? null : aCW.getResult (), null, false);
    }
    catch (final XMLStreamException ex)
    {
      final Location aLoc = ex.getLocation ();
      final String sWhere = aLoc == null ? "" : " [" + aLoc.getLineNumber () + ":" + aLoc.getColumnNumber () + "]";
      return new Outcome (aReporter.m_nErrors, ex.getMessage () + sWhere, null, null, false);
    }
    catch (final Throwable t)
    {
      return new Outcome (aReporter.m_nErrors, null, null, t, false);
    }
    finally
    {
      if (aReader != null)
        try
        {
          aReader.close ();
        }
        catch (final XMLStreamException ex)
        {
          // already reported by the parse
        }
    }
  }

  @NonNull
  private static Outcome _runWithTimeout (@NonNull final EApi eApi,
                                          @NonNull final TestCase aTC,
                                          @NonNull final EParserFlavour eFlavour,
                                          final boolean bValidating,
                                          final boolean bCanonical) throws Exception
  {
    final Future <Outcome> aFuture = s_aExecutor.submit ( () -> eApi == EApi.SAX
                                                                ? runOne (aTC, eFlavour, bValidating, bCanonical)
                                                                : runOneStax (aTC, eFlavour, bValidating, bCanonical));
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
      return new Outcome (0, null, null, null, true);
    }
  }

  @NonNull
  private static Set <String> _readAccepted (@NonNull final String sMode)
  {
    final Set <String> ret = new HashSet <> ();
    final Path aPath = Path.of ("src/test/resources/accepted-failures-" + sMode + ".txt");
    if (Files.isRegularFile (aPath))
      try
      {
        for (final String sLine : Files.readAllLines (aPath, StandardCharsets.UTF_8))
        {
          final String s = sLine.trim ();
          if (!s.isEmpty () && !s.startsWith ("#"))
            ret.add (WHITESPACE.split (s)[0]);
        }
      }
      catch (final IOException ex)
      {
        throw new IllegalStateException (ex);
      }
    return ret;
  }

  private static void _runSuite (@NonNull final EApi eApi,
                                 @NonNull final EParserFlavour eFlavour,
                                 final boolean bValidating) throws Exception
  {
    // the SAX modes keep their original names
    final String sMode = (eApi == EApi.STAX ? "stax-" : "") +
                         eFlavour.getDisplayName () +
                         (bValidating ? "-validating" : "-nonvalidating");
    final Set <String> aAccepted = _readAccepted (bValidating ? "validating" : "nonvalidating");
    final List <String> aFailures = new ArrayList <> ();
    int nRun = 0;
    int nPassed = 0;
    int nSkipped = 0;
    for (final TestCase aTC : s_aTests)
    {
      if (!isApplicable (aTC))
      {
        nSkipped++;
        continue;
      }
      nRun++;
      final URI aOutputURI = bValidating ? aTC.output3 () : aTC.output ();
      final boolean bCanonical = aOutputURI != null && aTC.type ().equals ("valid");
      final Outcome aOut = _runWithTimeout (eApi, aTC, eFlavour, bValidating, bCanonical);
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
          switch (aTC.type ())
          {
            case "not-wf":
              if (aOut.sFatal () == null)
                sProblem = "not-wf document was accepted";
              break;
            case "valid":
              if (aOut.sFatal () != null)
                sProblem = "valid document rejected: " + aOut.sFatal ();
              else
                if (bValidating && aOut.nErrors () > 0)
                  sProblem = "valid document has " + aOut.nErrors () + " validity errors";
                else
                  if (bCanonical)
                  {
                    final String sExpected = Files.readString (Path.of (aOutputURI), StandardCharsets.UTF_8);
                    if (!sExpected.equals (aOut.sCanonical ()))
                      sProblem = "output differs:\n      expected: " +
                                 sExpected.replace ("\n", "\\n") +
                                 "\n      actual:   " +
                                 aOut.sCanonical ().replace ("\n", "\\n");
                  }
              break;
            case "invalid":
              if (aOut.sFatal () != null)
                sProblem = "invalid (but well-formed) document rejected: " + aOut.sFatal ();
              else
                if (bValidating && aOut.nErrors () == 0)
                  sProblem = "invalid document was not reported as invalid";
              break;
            default:
              // "error": everything is fine except a crash
              break;
          }
      if (sProblem == null)
        nPassed++;
      else
        if (!aAccepted.contains (aTC.id ()))
          aFailures.add (aTC.id () + " [" + aTC.type () + "] " + aTC.uri () + "\n    " + aTC.description () + "\n    -> " + sProblem);
        else
          nPassed++;
    }
    final StringBuilder aReport = new StringBuilder ();
    aReport.append (sMode).append (": run ").append (nRun).append (", passed ").append (nPassed).append (", failed ")
           .append (aFailures.size ()).append (", not applicable ").append (nSkipped).append ('\n');
    for (final String s : aFailures)
      aReport.append (s).append ('\n');
    final Path aReportPath = Path.of ("target/conformance-" + sMode + ".txt");
    Files.createDirectories (aReportPath.getParent ());
    Files.writeString (aReportPath, aReport.toString (), StandardCharsets.UTF_8);
    if (!aFailures.isEmpty ())
      fail (aReport.toString ().lines ().limit (200).reduce ("", (a, b) -> a + "\n" + b));
  }

  @Test
  public void testFastNonValidating () throws Exception
  {
    _runSuite (EApi.SAX, EParserFlavour.FAST, false);
  }

  @Test
  public void testFastValidating () throws Exception
  {
    _runSuite (EApi.SAX, EParserFlavour.FAST, true);
  }

  @Test
  public void testCompactNonValidating () throws Exception
  {
    _runSuite (EApi.SAX, EParserFlavour.COMPACT, false);
  }

  @Test
  public void testCompactValidating () throws Exception
  {
    _runSuite (EApi.SAX, EParserFlavour.COMPACT, true);
  }

  @Test
  public void testStaxFastNonValidating () throws Exception
  {
    _runSuite (EApi.STAX, EParserFlavour.FAST, false);
  }

  @Test
  public void testStaxFastValidating () throws Exception
  {
    _runSuite (EApi.STAX, EParserFlavour.FAST, true);
  }

  @Test
  public void testStaxCompactNonValidating () throws Exception
  {
    _runSuite (EApi.STAX, EParserFlavour.COMPACT, false);
  }

  @Test
  public void testStaxCompactValidating () throws Exception
  {
    _runSuite (EApi.STAX, EParserFlavour.COMPACT, true);
  }
}
