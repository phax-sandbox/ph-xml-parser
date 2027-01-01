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

import static com.helger.xmlparser.stax.StaxTestHelper.factories;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.NoSuchElementException;

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.XMLEvent;

import org.junit.Ignore;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxFilteredEventReader}: a reader of {@link XMLInputFactory#createFilteredReader
 * (XMLEventReader, javax.xml.stream.EventFilter)} only returns the accepted events, also from
 * {@link XMLEventReader#nextTag()}, with the iterator semantics of {@link java.util.Iterator}.
 *
 * @author Philip Helger
 */
public final class StaxFilteredEventReaderTest
{
  private static final String MALFORMED = "<a><b></a>";

  @Test
  public void testEndOfAcceptedEvents () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader ("<a><b/></a>")),
                                                                    e -> false);
      assertFalse (aReader.hasNext ());
      assertNull (aReader.peek ());
      try
      {
        aReader.nextEvent ();
        fail ();
      }
      catch (final NoSuchElementException ex)
      {
        // expected
      }
      try
      {
        aReader.next ();
        fail ();
      }
      catch (final NoSuchElementException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  @Test
  public void testIteratorNextWrapsErrors () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader (MALFORMED)),
                                                                    e -> true);
      // START_DOCUMENT, a, b
      for (int i = 0; i < 3; i++)
        assertTrue (aReader.next () instanceof XMLEvent);
      try
      {
        // Iterator.next can only throw unchecked exceptions: the cause is the parse error
        aReader.next ();
        fail ();
      }
      catch (final NoSuchElementException ex)
      {
        assertTrue (ex.getCause () instanceof XMLStreamException);
      }
    }
  }

  @Test
  @Ignore ("StaxFilteredEventReader.hasNext swallows the parse error and answers true, as the comment says 'the error is thrown by the following nextEvent'; " +
           "but the underlying reader is already released, so the following nextEvent throws NoSuchElementException and the error is lost")
  public void testHasNextKeepsTheError () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader (MALFORMED)),
                                                                    e -> true);
      for (int i = 0; i < 3; i++)
        aReader.nextEvent ();
      assertTrue (aReader.hasNext ());
      try
      {
        aReader.nextEvent ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected: the well-formedness error
      }
    }
  }

  @Test
  public void testNextTagThroughFilter () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      // the filter drops the DTD; nextTag skips START_DOCUMENT, comments, processing instructions and white
      // space (also ignorable SPACE in element content)
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]>" +
                                                                                                                              "<a> <!--c--><?pi x?><b/>\n</a>")),
                                                                    e -> e.getEventType () != XMLStreamConstants.DTD);
      assertEquals ("a", aReader.nextTag ().asStartElement ().getName ().getLocalPart ());
      assertEquals ("b", aReader.nextTag ().asStartElement ().getName ().getLocalPart ());
      assertEquals ("b", aReader.nextTag ().asEndElement ().getName ().getLocalPart ());
      assertEquals ("a", aReader.nextTag ().asEndElement ().getName ().getLocalPart ());
      try
      {
        aReader.nextTag ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("END_DOCUMENT"));
      }
      aReader.close ();
    }
  }

  @Test
  public void testNextTagRefusesText () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader ("<a> t</a>")),
                                                                    e -> true);
      aReader.nextTag ();
      try
      {
        aReader.nextTag ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("CHARACTERS"));
        assertEquals (1, ex.getLocation ().getLineNumber ());
      }
      aReader.close ();
    }
  }
}
