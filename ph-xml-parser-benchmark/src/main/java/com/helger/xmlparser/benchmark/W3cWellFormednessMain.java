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

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.xml.parsers.SAXParserFactory;

import org.codehaus.plexus.util.xml.pull.MXParser;
import org.codehaus.plexus.util.xml.pull.XmlPullParser;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;
import org.jspecify.annotations.NonNull;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.annotation.concurrent.Immutable;

/**
 * A rough well-formedness check of the SAX parsers of {@link SaxParseBenchmark} against the W3C XML
 * Conformance Test Suite: <code>java W3cWellFormednessMain [suite directory]</code>. Only the
 * applicable XML 1.0 (5th edition) tests are used, each parser runs non-validating with its default
 * settings (namespace processing as the test requires). A "valid" or "invalid" document must be
 * accepted, a "not-wf" document must be rejected with an exception; "error" tests are not counted.
 * This is not the ph-xml-parser conformance harness (which also compares the output): it only shows
 * whether a parser accepts and rejects the right documents.
 *
 * @author Philip Helger
 */
@Immutable
public final class W3cWellFormednessMain
{
  private static final String [] PARSERS = { "jdk",
                                             "xerces",
                                             "woodstox",
                                             "aalto",
                                             "celerxml",
                                             "bfo-single",
                                             "mxparser",
                                             "ph-xml-parser-fast" };

  /** Name of a parser whose wrongly rejected documents are printed (system property "verbose") */
  private static final String VERBOSE = System.getProperty ("verbose");

  @Immutable
  private record TestCase (String id, String type, URI uri, boolean namespace)
  {}

  private W3cWellFormednessMain ()
  {}

  private static boolean _isApplicable (@NonNull final Attributes a)
  {
    final String sRec = a.getValue ("RECOMMENDATION");
    if ("XML1.1".equals (sRec) || "NS1.1".equals (sRec))
      return false;
    final String sVersion = a.getValue ("VERSION");
    if (sVersion != null && !Arrays.asList (sVersion.split (" ")).contains ("1.0"))
      return false;
    final String sEdition = a.getValue ("EDITION");
    return sEdition == null || Arrays.asList (sEdition.split (" ")).contains ("5");
  }

  @NonNull
  private static List <TestCase> _loadCatalogue (@NonNull final File aCatalogue) throws Exception
  {
    final List <TestCase> ret = new ArrayList <> ();
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final DefaultHandler2 aHandler = new DefaultHandler2 ()
    {
      private final List <String> m_aEntityStack = new ArrayList <> ();
      private final Map <String, String> m_aEntityURIs = new HashMap <> ();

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
        if (sQName.equals ("TEST") && _isApplicable (aAttrs))
        {
          final String sEntity = m_aEntityStack.isEmpty () ? null : m_aEntityStack.get (m_aEntityStack.size () - 1);
          final URI aBase = URI.create (sEntity == null ? aCatalogue.toURI ().toString () : m_aEntityURIs.get (sEntity));
          ret.add (new TestCase (aAttrs.getValue ("ID"),
                                 aAttrs.getValue ("TYPE"),
                                 aBase.resolve (aAttrs.getValue ("URI")),
                                 !"no".equals (aAttrs.getValue ("NAMESPACE"))));
        }
      }
    };
    aReader.setContentHandler (aHandler);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aHandler);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aHandler);
    aReader.parse (new InputSource (aCatalogue.toURI ().toString ()));
    return ret;
  }

  /**
   * @return <code>true</code> if the document was accepted, <code>false</code> if it was rejected
   *         with a parse exception
   */
  private static boolean _parse (@NonNull final String sParser, @NonNull final TestCase aTC) throws Exception
  {
    try
    {
      if (sParser.equals ("mxparser"))
      {
        final MXParser aParser = new MXParser ();
        aParser.setFeature (XmlPullParser.FEATURE_PROCESS_NAMESPACES, aTC.namespace ());
        try (final InputStream aIS = aTC.uri ().toURL ().openStream ())
        {
          aParser.setInput (aIS, null);
          while (aParser.next () != XmlPullParser.END_DOCUMENT)
          {
            // just read
          }
        }
        return true;
      }
      final SAXParserFactory aSPF = SaxParseBenchmark.createFactory (sParser);
      aSPF.setNamespaceAware (aTC.namespace ());
      aSPF.setValidating (false);
      final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
      aReader.setContentHandler (new DefaultHandler ());
      aReader.setErrorHandler (new ErrorHandler ()
      {
        public void warning (final SAXParseException ex)
        {}

        public void error (final SAXParseException ex)
        {}

        public void fatalError (final SAXParseException ex) throws SAXException
        {
          throw ex;
        }
      });
      aReader.parse (new InputSource (aTC.uri ().toString ()));
      return true;
    }
    catch (final SAXException | XmlPullParserException ex)
    {
      if (VERBOSE != null && VERBOSE.equals (sParser) && aTC.type ().equals ("valid") | aTC.type ().equals ("invalid"))
        System.err.println (aTC.id () + ": " + ex.getMessage ());
      return false;
    }
  }

  public static void main (final String [] aArgs) throws Exception
  {
    final File aDir = new File (aArgs.length > 0 ? aArgs[0] : "../../../git-thirdparty/xmlconf");
    final List <TestCase> aTests = _loadCatalogue (new File (aDir, "xmlconf.xml"));
    final StringBuilder aOut = new StringBuilder ();
    aOut.append ("| Parser | must accept: ok | must reject: ok | other exceptions | timeouts |\n");
    aOut.append ("|---|--:|--:|--:|--:|\n");
    for (final String sParser : PARSERS)
    {
      int nAccept = 0;
      int nAcceptOK = 0;
      int nReject = 0;
      int nRejectOK = 0;
      int nOther = 0;
      int nTimeouts = 0;
      ExecutorService aExecutor = Executors.newSingleThreadExecutor (r -> {
        final Thread t = new Thread (r);
        t.setDaemon (true);
        return t;
      });
      for (final TestCase aTC : aTests)
      {
        final boolean bMustAccept = aTC.type ().equals ("valid") || aTC.type ().equals ("invalid");
        final boolean bMustReject = aTC.type ().equals ("not-wf");
        if (!bMustAccept && !bMustReject)
          continue;
        if (bMustAccept)
          nAccept++;
        else
          nReject++;
        final Future <Boolean> aFuture = aExecutor.submit ( () -> Boolean.valueOf (_parse (sParser, aTC)));
        try
        {
          final boolean bAccepted = aFuture.get (10, TimeUnit.SECONDS).booleanValue ();
          if (bAccepted == bMustAccept)
          {
            if (bMustAccept)
              nAcceptOK++;
            else
              nRejectOK++;
          }
          else
            if (sParser.equals (VERBOSE))
              System.err.println ("WRONG " + aTC.id () + " " + aTC.type () + " " + aTC.uri ());
        }
        catch (final TimeoutException ex)
        {
          nTimeouts++;
          aFuture.cancel (true);
          aExecutor.shutdownNow ();
          aExecutor = Executors.newSingleThreadExecutor (r -> {
            final Thread t = new Thread (r);
            t.setDaemon (true);
            return t;
          });
        }
        catch (final Exception ex)
        {
          // a runtime exception or error instead of a parse exception: counts as rejection
          nOther++;
          if (bMustReject)
            nRejectOK++;
        }
      }
      aExecutor.shutdownNow ();
      aOut.append ("| ")
          .append (sParser)
          .append (" | ")
          .append (nAcceptOK)
          .append (" / ")
          .append (nAccept)
          .append (" | ")
          .append (nRejectOK)
          .append (" / ")
          .append (nReject)
          .append (" | ")
          .append (nOther)
          .append (" | ")
          .append (nTimeouts)
          .append (" |\n");
      System.err.println ("Finished " + sParser);
    }
    System.out.print (aOut);
    System.exit (0);
  }
}
