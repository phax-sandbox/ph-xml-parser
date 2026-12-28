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
package com.helger.xmlparser.dom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link PhXmlDocumentBuilder} with entity resolvers that throw or return unusable input,
 * for the external DTD subset and for an external general entity, in both DOM flavours. The
 * expected behaviour is the one of the JDK DocumentBuilder (checked with the same inputs): the
 * exception of the resolver reaches the caller unchanged without an ErrorHandler call, unusable
 * content is a fatal error, and the builder can be used again afterwards.
 *
 * @author Philip Helger
 */
public final class DocumentBuilderEntityResolverTest
{
  @Rule
  public final TemporaryFolder m_aTmp = new TemporaryFolder ();

  /** Records the ErrorHandler calls; fatal errors are thrown again as SAX requires */
  private static final class ErrorRecorder implements ErrorHandler
  {
    private final List <SAXParseException> m_aWarnings = new ArrayList <> ();
    private final List <SAXParseException> m_aErrors = new ArrayList <> ();
    private final List <SAXParseException> m_aFatalErrors = new ArrayList <> ();

    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex);
    }

    public void error (final SAXParseException ex)
    {
      m_aErrors.add (ex);
    }

    public void fatalError (final SAXParseException ex) throws SAXParseException
    {
      m_aFatalErrors.add (ex);
      throw ex;
    }

    int getCount ()
    {
      return m_aWarnings.size () + m_aErrors.size () + m_aFatalErrors.size ();
    }
  }

  /** A byte stream that remembers whether it was closed */
  private static final class TrackedInputStream extends NonBlockingByteArrayInputStream
  {
    private boolean m_bClosed;

    TrackedInputStream (final byte @NonNull [] aBytes)
    {
      super (aBytes);
    }

    @Override
    public void close ()
    {
      m_bClosed = true;
      super.close ();
    }
  }

  /** A byte stream that fails on the first read */
  private static final class FailingInputStream extends InputStream
  {
    private final IOException m_aFailure;

    FailingInputStream (@NonNull final IOException aFailure)
    {
      m_aFailure = aFailure;
    }

    @Override
    public int read () throws IOException
    {
      throw m_aFailure;
    }

    @Override
    public int read (final byte [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      throw m_aFailure;
    }
  }

  @NonNull
  private static DocumentBuilderFactory [] _factories ()
  {
    return new DocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                           new PhXmlCompactDocumentBuilderFactory () };
  }

  @NonNull
  private String _missingURI (@NonNull final String sName)
  {
    // a file that does not exist: a fallback to the system ID never reaches the network
    return new File (m_aTmp.getRoot (), sName).toURI ().toString ();
  }

  @NonNull
  private String _docWithExternalDTD ()
  {
    return "<!DOCTYPE r SYSTEM '" + _missingURI ("r.dtd") + "'><r>t</r>";
  }

  @NonNull
  private String _docWithExternalEntity ()
  {
    return "<!DOCTYPE r [<!ENTITY e SYSTEM '" + _missingURI ("e.xml") + "'>]><r>&e;</r>";
  }

  @NonNull
  private static Document _parse (@NonNull final DocumentBuilder aDB, @NonNull final String sXml) throws SAXException,
                                                                                                     IOException
  {
    return aDB.parse (new InputSource (new NonBlockingStringReader (sXml)));
  }

  private static void _assertReusable (@NonNull final DocumentBuilder aDB) throws Exception
  {
    // the builder keeps its scanner between parses: a failed parse must leave it usable
    aDB.setEntityResolver (null);
    assertEquals ("ok", _parse (aDB, "<a>ok</a>").getDocumentElement ().getTextContent ());
  }

  /**
   * Parses the document with a builder of each flavour whose resolver throws the given exception,
   * and checks that exactly this exception reaches the caller without an ErrorHandler call.
   */
  private void _assertResolverExceptionPassedOn (@NonNull final String sXml, @NonNull final Exception aFailure) throws Exception
  {
    for (final DocumentBuilderFactory aDBF : _factories ())
    {
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      final ErrorRecorder aRec = new ErrorRecorder ();
      aDB.setErrorHandler (aRec);
      aDB.setEntityResolver ( (sPublicID, sSystemID) -> {
        if (aFailure instanceof final IOException aIOEx)
          throw aIOEx;
        if (aFailure instanceof final SAXException aSAXEx)
          throw aSAXEx;
        throw (RuntimeException) aFailure;
      });
      try
      {
        _parse (aDB, sXml);
        fail (aDBF.getClass ().getSimpleName ());
      }
      catch (final Exception ex)
      {
        assertSame (aDBF.getClass ().getSimpleName (), aFailure, ex);
      }
      assertEquals (0, aRec.getCount ());
      _assertReusable (aDB);
    }
  }

  @Test
  public void testResolverThrowsIOException () throws Exception
  {
    _assertResolverExceptionPassedOn (_docWithExternalDTD (), new IOException ("io"));
    _assertResolverExceptionPassedOn (_docWithExternalEntity (), new IOException ("io"));
  }

  @Test
  public void testResolverThrowsSAXException () throws Exception
  {
    _assertResolverExceptionPassedOn (_docWithExternalDTD (), new SAXException ("sax"));
    _assertResolverExceptionPassedOn (_docWithExternalEntity (), new SAXException ("sax"));
  }

  @Test
  public void testResolverThrowsRuntimeException () throws Exception
  {
    _assertResolverExceptionPassedOn (_docWithExternalDTD (), new IllegalStateException ("rt"));
    _assertResolverExceptionPassedOn (_docWithExternalEntity (), new IllegalStateException ("rt"));
  }

  /**
   * Parses the document with a builder of each flavour whose resolver returns the given content as
   * byte stream, and checks that the parse fails with a fatal error that went through the
   * ErrorHandler, and that the stream was closed.
   */
  private void _assertFatalForContent (@NonNull final String sXml, final byte @NonNull [] aContent) throws Exception
  {
    for (final DocumentBuilderFactory aDBF : _factories ())
    {
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      final ErrorRecorder aRec = new ErrorRecorder ();
      aDB.setErrorHandler (aRec);
      final List <TrackedInputStream> aStreams = new ArrayList <> ();
      final EntityResolver aResolver = (sPublicID, sSystemID) -> {
        final TrackedInputStream aIS = new TrackedInputStream (aContent);
        aStreams.add (aIS);
        return new InputSource (aIS);
      };
      aDB.setEntityResolver (aResolver);
      try
      {
        _parse (aDB, sXml);
        fail (aDBF.getClass ().getSimpleName ());
      }
      catch (final SAXParseException ex)
      {
        assertEquals (1, aRec.m_aFatalErrors.size ());
        assertSame (ex, aRec.m_aFatalErrors.get (0));
      }
      assertEquals (1, aStreams.size ());
      assertTrue ("stream not closed", aStreams.get (0).m_bClosed);
      _assertReusable (aDB);
    }
  }

  @Test
  public void testResolverReturnsGarbage () throws Exception
  {
    // not UTF-8 (the default without byte order mark and encoding declaration)
    final byte [] aGarbage = { 0, (byte) 0xff, 1, 2, '<', '<' };
    _assertFatalForContent (_docWithExternalDTD (), aGarbage);
    _assertFatalForContent (_docWithExternalEntity (), aGarbage);
  }

  @Test
  public void testResolverReturnsNoMarkupDeclarations () throws Exception
  {
    // an element is no markup declaration: not allowed in the external subset
    _assertFatalForContent (_docWithExternalDTD (), "<x>".getBytes (StandardCharsets.UTF_8));
  }

  @Test
  public void testResolverReturnsNotWellBalancedEntity () throws Exception
  {
    // WFC: Parsed Entity - an element must start and end in the same entity
    _assertFatalForContent (_docWithExternalEntity (), "<x>".getBytes (StandardCharsets.UTF_8));
  }

  @Test
  public void testResolverReturnsEmptyStream () throws Exception
  {
    // an empty external subset and an empty external entity are both well-formed
    for (final DocumentBuilderFactory aDBF : _factories ())
    {
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      final ErrorRecorder aRec = new ErrorRecorder ();
      aDB.setErrorHandler (aRec);
      final List <TrackedInputStream> aStreams = new ArrayList <> ();
      aDB.setEntityResolver ( (sPublicID, sSystemID) -> {
        final TrackedInputStream aIS = new TrackedInputStream (new byte [0]);
        aStreams.add (aIS);
        return new InputSource (aIS);
      });
      assertEquals ("t", _parse (aDB, _docWithExternalDTD ()).getDocumentElement ().getTextContent ());
      assertEquals ("", _parse (aDB, _docWithExternalEntity ()).getDocumentElement ().getTextContent ());
      assertEquals (0, aRec.getCount ());
      assertEquals (2, aStreams.size ());
      assertTrue (aStreams.get (0).m_bClosed);
      assertTrue (aStreams.get (1).m_bClosed);
    }
  }

  @Test
  public void testResolverReturnsFailingStream () throws Exception
  {
    // an IOException while reading the resolved stream reaches the caller unchanged
    for (final String sXml : new String [] { _docWithExternalDTD (), _docWithExternalEntity () })
      for (final DocumentBuilderFactory aDBF : _factories ())
      {
        final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
        final ErrorRecorder aRec = new ErrorRecorder ();
        aDB.setErrorHandler (aRec);
        final IOException aFailure = new IOException ("read failed");
        aDB.setEntityResolver ( (sPublicID, sSystemID) -> new InputSource (new FailingInputStream (aFailure)));
        try
        {
          _parse (aDB, sXml);
          fail (aDBF.getClass ().getSimpleName ());
        }
        catch (final IOException ex)
        {
          assertSame (aFailure, ex);
        }
        assertEquals (0, aRec.getCount ());
        _assertReusable (aDB);
      }
  }

  @Test
  public void testResolverReturnsEmptyInputSource () throws Exception
  {
    // an InputSource without stream and system ID: an IOException as with the JDK (which gives a
    // MalformedURLException); the original system ID is not opened
    for (final String sXml : new String [] { _docWithExternalDTD (), _docWithExternalEntity () })
      for (final DocumentBuilderFactory aDBF : _factories ())
      {
        final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
        aDB.setErrorHandler (new ErrorRecorder ());
        aDB.setEntityResolver ( (sPublicID, sSystemID) -> new InputSource ());
        try
        {
          _parse (aDB, sXml);
          fail (aDBF.getClass ().getSimpleName ());
        }
        catch (final IOException ex)
        {
          // expected
        }
        _assertReusable (aDB);
      }
  }
}
