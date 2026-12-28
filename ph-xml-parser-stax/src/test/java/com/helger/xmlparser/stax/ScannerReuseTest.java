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
package com.helger.xmlparser.stax;

import static com.helger.xmlparser.stax.StaxTestHelper.describe;
import static com.helger.xmlparser.stax.StaxTestHelper.events;
import static com.helger.xmlparser.stax.StaxTestHelper.factories;
import static com.helger.xmlparser.stax.StaxTestHelper.list;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.NamespaceContext;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of the reuse of scanners between the readers of one factory and thread: a reader gives its
 * scanner back at END_DOCUMENT, and the next reader must neither see nor disturb another reader's
 * state.
 *
 * @author Philip Helger
 */
public final class ScannerReuseTest
{
  private static final String DOC_A = "<?xml version='1.0'?><a xmlns='urn:a'><x>one</x></a>";
  private static final String DOC_B = "<b xmlns:p='urn:b'><p:y>two</p:y></b>";

  @NonNull
  private static List <String> _readRest (@NonNull final XMLStreamReader aReader) throws XMLStreamException
  {
    final List <String> ret = new ArrayList <> ();
    while (aReader.hasNext ())
    {
      aReader.next ();
      ret.add (describe (aReader));
    }
    return ret;
  }

  @Test
  public void testSequentialReaders () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
      for (int i = 0; i < 3; i++)
      {
        assertEquals (list ("SD", "SE:{urn:a}a", "SE:{urn:a}x", "C:one", "EE:{urn:a}x", "EE:{urn:a}a", "ED"),
                      events (aFactory, DOC_A));
        assertEquals (list ("SD", "SE:b", "SE:{urn:b}y", "C:two", "EE:{urn:b}y", "EE:b", "ED"),
                      events (aFactory, DOC_B));
      }
  }

  @Test
  public void testFinishedReaderDoesNotSeeTheNextDocument () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aFirst = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_A));
      _readRest (aFirst);
      // the second reader takes the scanner the first one gave back
      final XMLStreamReader aSecond = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_B));
      aSecond.nextTag ();
      aSecond.nextTag ();
      assertEquals ("y", aSecond.getLocalName ());
      // the first reader still answers for its own END_DOCUMENT state
      assertEquals (XMLStreamConstants.END_DOCUMENT, aFirst.getEventType ());
      assertFalse (aFirst.hasNext ());
      assertEquals ("1.0", aFirst.getVersion ());
      final Location aLocation = aFirst.getLocation ();
      assertEquals (-1, aLocation.getLineNumber ());
      final NamespaceContext aNsCtx = aFirst.getNamespaceContext ();
      assertNull (aNsCtx.getNamespaceURI ("p"));
      assertNull (aFirst.getNamespaceURI ("p"));
      try
      {
        aFirst.getLocalName ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected: no name at END_DOCUMENT
      }
      assertEquals (list ("C:two", "EE:{urn:b}y", "EE:b", "ED"), _readRest (aSecond));
    }
  }

  @Test
  public void testInterleavedReaders () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      // warm up: one idle scanner for this thread
      events (aFactory, DOC_A);
      final XMLStreamReader aFirst = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_A));
      final XMLStreamReader aSecond = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_B));
      aFirst.nextTag ();
      aSecond.nextTag ();
      // a third reader, while both others are in use, and read to the end in between
      assertEquals (list ("SD", "SE:b", "SE:{urn:b}y", "C:two", "EE:{urn:b}y", "EE:b", "ED"), events (aFactory, DOC_B));
      assertEquals ("{urn:a}a", aFirst.getName ().toString ());
      assertEquals ("b", aSecond.getName ().toString ());
      assertEquals (list ("SE:{urn:a}x", "C:one", "EE:{urn:a}x", "EE:{urn:a}a", "ED"), _readRest (aFirst));
      assertEquals (list ("SE:{urn:b}y", "C:two", "EE:{urn:b}y", "EE:b", "ED"), _readRest (aSecond));
    }
  }

  @Test
  public void testReaderClosedBeforeTheEnd () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aFirst = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_A));
      aFirst.nextTag ();
      aFirst.close ();
      assertEquals (list ("SD", "SE:b", "SE:{urn:b}y", "C:two", "EE:{urn:b}y", "EE:b", "ED"), events (aFactory, DOC_B));
    }
  }

  @Test
  public void testReaderAfterFatalError () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aBroken = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><b></a>"));
      try
      {
        _readRest (aBroken);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      assertEquals (list ("SD", "SE:b", "SE:{urn:b}y", "C:two", "EE:{urn:b}y", "EE:b", "ED"), events (aFactory, DOC_B));
    }
  }

  @Test
  public void testPropertyChangeAfterReuse () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      events (aFactory, DOC_B);
      // a scanner of the namespace aware configuration must not be used any more
      aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.FALSE);
      assertEquals (list ("SD", "SE:b", "SE:p:y", "C:two", "EE:p:y", "EE:b", "ED"), events (aFactory, DOC_B));
      aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      assertEquals (list ("SD", "SE:{urn:a}a", "SE:{urn:a}x", "C:onetwo", "EE:{urn:a}x", "EE:{urn:a}a", "ED"),
                    events (aFactory, "<a xmlns='urn:a'><x>one<![CDATA[two]]></x></a>"));
    }
  }

  @Test
  public void testReuseOnOtherThreads () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final List <Throwable> aErrors = new ArrayList <> ();
      final List <Thread> aThreads = new ArrayList <> ();
      for (int t = 0; t < 4; t++)
      {
        final Thread aThread = new Thread (() -> {
          try
          {
            for (int i = 0; i < 200; i++)
            {
              final String sXml = (i & 1) == 0 ? DOC_A : DOC_B;
              final List <String> aEvents = events (aFactory, sXml);
              if (aEvents.size () != 7)
                throw new IllegalStateException (aEvents.toString ());
            }
          }
          catch (final Throwable ex)
          {
            synchronized (aErrors)
            {
              aErrors.add (ex);
            }
          }
        });
        aThreads.add (aThread);
        aThread.start ();
      }
      for (final Thread aThread : aThreads)
        aThread.join ();
      assertEquals (aErrors.toString (), 0, aErrors.size ());
    }
  }
}
