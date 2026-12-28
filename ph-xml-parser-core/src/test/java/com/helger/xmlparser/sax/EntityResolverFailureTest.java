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
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FilterInputStream;
import java.io.FilterReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Tests of entity resolvers that throw or return an unusable {@link InputSource}, on every path that
 * uses the resolver: the external DTD subset, an external general entity in content, an external
 * parameter entity in the internal and in the external subset, and
 * {@link org.xml.sax.ext.EntityResolver2#getExternalSubset}. The expected behaviour follows the SAX2
 * javadoc (exceptions of the resolver are passed to the caller of parse), XML 1.0 (malformed entity
 * content is a fatal error) and the JDK parser.
 *
 * @author Philip Helger
 */
public final class EntityResolverFailureTest
{
  // a directory that does not exist: nothing is ever read from the declared system IDs
  private static final String BASE = "file:/nonexistent-ph-xml-parser-test/";
  // the external subset that refers to the parameter entity that fails
  private static final String OK_DTD = "ok.dtd";

  private static final String [] DOCS = { "<!DOCTYPE a SYSTEM '" + BASE + "a.dtd'><a/>",
                                          "<!DOCTYPE a [<!ENTITY e SYSTEM '" + BASE + "e.xml'>]><a>&e;</a>",
                                          "<!DOCTYPE a [<!ENTITY % p SYSTEM '" + BASE + "p.ent'>%p;]><a/>",
                                          "<!DOCTYPE a SYSTEM '" + BASE + OK_DTD + "'><a/>",
                                          "<a/>" };
  private static final String [] DOC_NAMES = { "external subset",
                                               "general entity",
                                               "parameter entity in the internal subset",
                                               "parameter entity in the external subset",
                                               "getExternalSubset" };
  private static final int DOC_GET_EXTERNAL_SUBSET = 4;

  @Rule
  public final TemporaryFolder m_aTmp = new TemporaryFolder ();

  /** What the resolver gives instead of the content */
  @FunctionalInterface
  private interface IAnswer
  {
    @Nullable
    InputSource get () throws IOException, SAXException;
  }

  /** An input stream that records whether it was closed and can fail after some bytes */
  private static final class TrackingInputStream extends FilterInputStream
  {
    private final int m_nFailAfter;
    private final IOException m_aFailure = new IOException ("read failure");
    private int m_nRead;
    private boolean m_bClosed;

    TrackingInputStream (final byte @NonNull [] aBytes, final int nFailAfter)
    {
      super (new NonBlockingByteArrayInputStream (aBytes));
      m_nFailAfter = nFailAfter;
    }

    @Override
    public int read () throws IOException
    {
      final byte [] aOne = new byte [1];
      final int n = read (aOne, 0, 1);
      return n < 0 ? -1 : aOne[0] & 0xff;
    }

    @Override
    public int read (final byte [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      if (m_nFailAfter >= 0 && m_nRead >= m_nFailAfter)
        throw m_aFailure;
      final int nMax = m_nFailAfter >= 0 ? Math.min (nLen, m_nFailAfter - m_nRead) : nLen;
      final int n = super.read (aBuf, nOfs, nMax);
      if (n > 0)
        m_nRead += n;
      return n;
    }

    @Override
    public void close () throws IOException
    {
      m_bClosed = true;
      super.close ();
    }
  }

  /** A reader that records whether it was closed and can fail on the first read */
  private static final class TrackingReader extends FilterReader
  {
    private final IOException m_aFailure;
    private boolean m_bClosed;

    TrackingReader (@NonNull final String sContent, @Nullable final IOException aFailure)
    {
      super (new NonBlockingStringReader (sContent));
      m_aFailure = aFailure;
    }

    @Override
    public int read (final char [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      if (m_aFailure != null)
        throw m_aFailure;
      return super.read (aBuf, nOfs, nLen);
    }

    @Override
    public void close () throws IOException
    {
      m_bClosed = true;
      super.close ();
    }
  }

  /**
   * Resolver and error handler: gives the answer under test for every resource except the external
   * subset that refers to the failing parameter entity; without an answer it gives empty content.
   * getExternalSubset gives the answer only for the document that tests it, as it is also called for
   * a DOCTYPE without external ID, before the entities of the other documents are resolved.
   */
  private static final class Handler extends DefaultHandler2
  {
    private IAnswer m_aAnswer;
    private final boolean m_bAnswerExternalSubset;
    private final List <SAXParseException> m_aFatals = new ArrayList <> ();

    Handler (@Nullable final IAnswer aAnswer, final int nDoc)
    {
      m_aAnswer = aAnswer;
      m_bAnswerExternalSubset = nDoc == DOC_GET_EXTERNAL_SUBSET;
    }

    @Override
    public InputSource resolveEntity (final String sName,
                                      final String sPublicID,
                                      final String sBaseURI,
                                      final String sSystemID) throws SAXException, IOException
    {
      if (sSystemID.endsWith (OK_DTD))
        return new InputSource (new NonBlockingStringReader ("<!ENTITY % q SYSTEM '" + BASE + "q.ent'>%q;"));
      if (m_aAnswer != null)
        return m_aAnswer.get ();
      return new InputSource (new NonBlockingStringReader (""));
    }

    @Override
    public InputSource resolveEntity (final String sPublicID, final String sSystemID) throws SAXException,
                                                                                            IOException
    {
      return resolveEntity (null, sPublicID, null, sSystemID);
    }

    @Override
    public InputSource getExternalSubset (final String sName, final String sBaseURI) throws SAXException,
                                                                                           IOException
    {
      return m_bAnswerExternalSubset && m_aAnswer != null ? m_aAnswer.get () : null;
    }

    @Override
    public void fatalError (final SAXParseException ex) throws SAXException
    {
      m_aFatals.add (ex);
      throw ex;
    }
  }

  /** One combination of flavour, validation and use-entity-resolver2 */
  private static final class Config
  {
    private final EParserFlavour m_eFlavour;
    private final boolean m_bValidating;
    private final boolean m_bResolver2;

    Config (@NonNull final EParserFlavour eFlavour, final boolean bValidating, final boolean bResolver2)
    {
      m_eFlavour = eFlavour;
      m_bValidating = bValidating;
      m_bResolver2 = bResolver2;
    }

    @NonNull
    PhXmlXMLReader createReader (@NonNull final Handler aHandler) throws SAXException
    {
      final PhXmlXMLReader ret = new PhXmlXMLReader (m_eFlavour);
      ret.setFeature ("http://xml.org/sax/features/validation", m_bValidating);
      ret.setFeature ("http://xml.org/sax/features/use-entity-resolver2", m_bResolver2);
      ret.setEntityResolver (aHandler);
      ret.setContentHandler (aHandler);
      ret.setErrorHandler (aHandler);
      return ret;
    }

    @Override
    public String toString ()
    {
      return m_eFlavour + (m_bValidating ? " validating" : " non-validating") + (m_bResolver2 ? " resolver2" : " resolver1");
    }
  }

  @NonNull
  private static List <Config> _configs ()
  {
    final List <Config> ret = new ArrayList <> ();
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final boolean bValidating : new boolean [] { false, true })
        for (final boolean bResolver2 : new boolean [] { true, false })
          ret.add (new Config (eFlavour, bValidating, bResolver2));
    return ret;
  }

  /**
   * @return <code>false</code> for a document that does not use the resolver in this configuration:
   *         getExternalSubset is only called on an EntityResolver2
   */
  private static boolean _usesResolver (@NonNull final Config aConfig, final int nDoc)
  {
    return nDoc != DOC_GET_EXTERNAL_SUBSET || aConfig.m_bResolver2;
  }

  @Nullable
  private static Exception _parse (@NonNull final PhXmlXMLReader aReader, @NonNull final String sXml)
  {
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
      return null;
    }
    catch (final IOException | SAXException | RuntimeException ex)
    {
      return ex;
    }
  }

  /**
   * The same reader parses the same document again with a resolver that gives empty content: no
   * state of the failed parse (open entities, entity in-use flags, the DTD) may remain.
   */
  private static void _assertReusable (@NonNull final String sContext,
                                       @NonNull final PhXmlXMLReader aReader,
                                       @NonNull final Handler aHandler,
                                       @NonNull final String sXml)
  {
    aHandler.m_aAnswer = null;
    aHandler.m_aFatals.clear ();
    final Exception ex = _parse (aReader, sXml);
    assertNull (sContext + ": reuse failed with " + ex, ex);
  }

  @Test
  public void testResolverExceptionsReachTheCallerUnchanged () throws Exception
  {
    // SAX2 EntityResolver: "Any SAX exception, possibly wrapping another exception" and IOExceptions
    // of the resolver are passed on; the JDK throws the same instance and does not report it to the
    // ErrorHandler; a RuntimeException is no parse error at all
    final Exception [] aFailures = { new IOException ("io"),
                                     new SAXException ("sax"),
                                     new SAXParseException ("sax-parse", "pub", "sys", 7, 8),
                                     new IllegalStateException ("runtime") };
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
          for (final Exception aFailure : aFailures)
          {
            final String sContext = aConfig + ", " + DOC_NAMES[nDoc] + ", " + aFailure;
            final Handler aHandler = new Handler ( () -> {
              if (aFailure instanceof final IOException aIOEx)
                throw aIOEx;
              if (aFailure instanceof final SAXException aSAXEx)
                throw aSAXEx;
              throw (RuntimeException) aFailure;
            }, nDoc);
            final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
            assertSame (sContext, aFailure, _parse (aReader, DOCS[nDoc]));
            assertEquals (sContext, 0, aHandler.m_aFatals.size ());
            _assertReusable (sContext, aReader, aHandler, DOCS[nDoc]);
          }
  }

  @Test
  public void testUnusableInputSourceIsAnIOException () throws Exception
  {
    // an InputSource the parser cannot open: an IOException as with the JDK (which gives a
    // MalformedURLException or FileNotFoundException), not reported to the ErrorHandler
    final IAnswer [] aAnswers = { InputSource::new, () -> {
      final InputSource ret = new InputSource ();
      ret.setPublicId ("-//Test//Only a public ID//EN");
      return ret;
    }, () -> new InputSource (BASE + "other.xml"), () -> new InputSource ("http://[::1") };
    final String [] aAnswerNames = { "nothing set", "only a public ID", "system ID that cannot be opened", "malformed system ID" };
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
          for (int nAnswer = 0; nAnswer < aAnswers.length; nAnswer++)
          {
            final String sContext = aConfig + ", " + DOC_NAMES[nDoc] + ", " + aAnswerNames[nAnswer];
            final Handler aHandler = new Handler (aAnswers[nAnswer], nDoc);
            final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
            final Exception ex = _parse (aReader, DOCS[nDoc]);
            assertTrue (sContext + ": " + ex, ex instanceof IOException);
            assertEquals (sContext, 0, aHandler.m_aFatals.size ());
            _assertReusable (sContext, aReader, aHandler, DOCS[nDoc]);
          }
  }

  @Test
  public void testFailingReaderIsPassedOnAndClosed () throws Exception
  {
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
        {
          final String sContext = aConfig + ", " + DOC_NAMES[nDoc];
          final IOException aFailure = new IOException ("reader failure");
          final List <TrackingReader> aReaders = new ArrayList <> ();
          final Handler aHandler = new Handler ( () -> {
            final TrackingReader ret = new TrackingReader ("", aFailure);
            aReaders.add (ret);
            return new InputSource (ret);
          }, nDoc);
          final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
          assertSame (sContext, aFailure, _parse (aReader, DOCS[nDoc]));
          assertEquals (sContext, 0, aHandler.m_aFatals.size ());
          assertEquals (sContext, 1, aReaders.size ());
          assertTrue (sContext, aReaders.get (0).m_bClosed);
          _assertReusable (sContext, aReader, aHandler, DOCS[nDoc]);
        }
  }

  @Test
  public void testMalformedEntityContentIsAFatalError () throws Exception
  {
    // XML 1.0: bytes not valid in the encoding (4.3.3), a malformed text declaration (4.3.1), an
    // unsupported encoding (4.3.3), a declaration contradicting the byte order mark (4.3.3, F) and
    // content that is no well-formed external entity (4.3.2, element nesting) are fatal errors.
    // Reported to the ErrorHandler once and thrown. (For an unsupported encoding the JDK throws an
    // UnsupportedEncodingException instead.)
    final byte [] [] aContents = { new byte [] { 0, 1, 2, (byte) 0xff, (byte) 0xfe, 0, '<' },
                                   new byte [] { 'x', (byte) 0xC3, 0x28, 'y' },
                                   "<?xml encoding=?>x".getBytes (StandardCharsets.US_ASCII),
                                   "<?xml encoding='no-such-encoding'?>x".getBytes (StandardCharsets.US_ASCII),
                                   "﻿<?xml encoding='UTF-8'?>x".getBytes (StandardCharsets.UTF_16LE),
                                   "</a>".getBytes (StandardCharsets.US_ASCII),
                                   "<a>".getBytes (StandardCharsets.US_ASCII) };
    final String [] aContentNames = { "random bytes",
                                      "invalid UTF-8",
                                      "malformed text declaration",
                                      "unsupported encoding",
                                      "UTF-16 byte order mark with UTF-8 declaration",
                                      "end tag only",
                                      "start tag only" };
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
          for (int nContent = 0; nContent < aContents.length; nContent++)
          {
            final String sContext = aConfig + ", " + DOC_NAMES[nDoc] + ", " + aContentNames[nContent];
            final byte [] aContent = aContents[nContent];
            final List <TrackingInputStream> aStreams = new ArrayList <> ();
            final Handler aHandler = new Handler ( () -> {
              final TrackingInputStream ret = new TrackingInputStream (aContent, -1);
              aStreams.add (ret);
              return new InputSource (ret);
            }, nDoc);
            final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
            final Exception ex = _parse (aReader, DOCS[nDoc]);
            assertTrue (sContext + ": " + ex, ex instanceof SAXParseException);
            assertEquals (sContext, 1, aHandler.m_aFatals.size ());
            assertSame (sContext, ex, aHandler.m_aFatals.get (0));
            assertEquals (sContext, 1, aStreams.size ());
            assertTrue (sContext, aStreams.get (0).m_bClosed);
            _assertReusable (sContext, aReader, aHandler, DOCS[nDoc]);
          }
  }

  @Test
  public void testEmptyEntityStream () throws Exception
  {
    // an empty external entity or subset is well-formed; its stream is closed
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
        {
          final String sContext = aConfig + ", " + DOC_NAMES[nDoc];
          final List <TrackingInputStream> aStreams = new ArrayList <> ();
          final Handler aHandler = new Handler ( () -> {
            final TrackingInputStream ret = new TrackingInputStream (new byte [0], -1);
            aStreams.add (ret);
            return new InputSource (ret);
          }, nDoc);
          final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
          final Exception ex = _parse (aReader, DOCS[nDoc]);
          assertNull (sContext + ": " + ex, ex);
          assertEquals (sContext, 1, aStreams.size ());
          assertTrue (sContext, aStreams.get (0).m_bClosed);
        }
  }

  private static void _assertStreamFailure (final int nFailAfter) throws Exception
  {
    // a comment is allowed in an external subset, a parameter entity and a general entity alike
    final byte [] aContent = ("<?xml encoding='UTF-8'?><!--" + "x".repeat (20_000) + "-->").getBytes (StandardCharsets.US_ASCII);
    for (final Config aConfig : _configs ())
      for (int nDoc = 0; nDoc < DOCS.length; nDoc++)
        if (_usesResolver (aConfig, nDoc))
        {
          final String sContext = aConfig + ", " + DOC_NAMES[nDoc];
          final List <TrackingInputStream> aStreams = new ArrayList <> ();
          final Handler aHandler = new Handler ( () -> {
            final TrackingInputStream ret = new TrackingInputStream (aContent, nFailAfter);
            aStreams.add (ret);
            return new InputSource (ret);
          }, nDoc);
          final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
          final Exception ex = _parse (aReader, DOCS[nDoc]);
          assertEquals (sContext, 1, aStreams.size ());
          // the stream's IOException is passed on as is, as with the JDK
          assertSame (sContext, aStreams.get (0).m_aFailure, ex);
          assertEquals (sContext, 0, aHandler.m_aFatals.size ());
          assertTrue (sContext + ": stream not closed", aStreams.get (0).m_bClosed);
          _assertReusable (sContext, aReader, aHandler, DOCS[nDoc]);
        }
  }

  @Test
  public void testStreamFailingAfterTheStartIsPassedOnAndClosed () throws Exception
  {
    // fails after the text declaration was read, while the entity is being scanned
    _assertStreamFailure (15_000);
  }

  @Test
  public void testStreamFailingDuringEncodingDetectionIsClosed () throws Exception
  {
    // the JDK closes it
    _assertStreamFailure (10);
  }

  @Test
  public void testEmptyInputSourceIsSubjectToAccessExternalDtd () throws Exception
  {
    // what the parser opens itself is subject to the access restriction; an InputSource with
    // neither stream nor system ID supplies nothing. The JDK fails with a MalformedURLException.
    final File aDtd = m_aTmp.newFile ("restricted.dtd");
    Files.writeString (aDtd.toPath (), "<!ENTITY x 'read despite the restriction'>");
    final String sXml = "<!DOCTYPE a SYSTEM '" + aDtd.toURI () + "'><a>&x;</a>";
    for (final Config aConfig : _configs ())
    {
      final Handler aHandler = new Handler (InputSource::new, 0);
      final PhXmlXMLReader aReader = aConfig.createReader (aHandler);
      aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      if (_parse (aReader, sXml) == null)
        fail (aConfig + ": the restricted DTD was read");
    }
  }
}
