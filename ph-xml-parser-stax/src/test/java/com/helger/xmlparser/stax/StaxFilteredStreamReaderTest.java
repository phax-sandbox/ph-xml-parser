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
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.NoSuchElementException;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxFilteredStreamReader}: a reader of {@link XMLInputFactory#createFilteredReader
 * (XMLStreamReader, javax.xml.stream.StreamFilter)} only stops at the accepted events, also in
 * {@link XMLStreamReader#nextTag()}.
 *
 * @author Philip Helger
 */
public final class StaxFilteredStreamReaderTest
{
  @Test
  public void testNextWithoutHasNext () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x<b/>y<c/></a>")),
                                                                     r -> r.isStartElement ());
      assertEquals ("a", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals ("b", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals ("c", aReader.getLocalName ());
      try
      {
        // Iterator semantics: no further accepted event
        aReader.next ();
        fail ();
      }
      catch (final NoSuchElementException ex)
      {
        // expected
      }
      assertFalse (aReader.hasNext ());
      aReader.close ();
    }
  }

  @Test
  public void testNoAcceptedEventAtAll () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><b/></a>")),
                                                                     r -> false);
      // the underlying reader was read to its end
      assertEquals (XMLStreamConstants.END_DOCUMENT, aReader.getEventType ());
      assertFalse (aReader.hasNext ());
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
  public void testNextTagSkipsThroughFilter () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      // the filter drops the comment; white space, the processing instruction and white space CDATA are
      // skipped by nextTag itself
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT, Boolean.TRUE);
      final XMLStreamReader aReader = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a> <!--c--><?pi x?><![CDATA[ ]]><b/>t</a>")),
                                                                     r -> r.getEventType () != XMLStreamConstants.COMMENT);
      assertEquals (XMLStreamConstants.START_DOCUMENT, aReader.getEventType ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("a", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("b", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.nextTag ());
      assertEquals ("b", aReader.getLocalName ());
      try
      {
        // text other than white space
        aReader.nextTag ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("CHARACTERS"));
      }
      aReader.close ();
    }
  }

  @Test
  public void testNextTagSkipsIgnorableSpace () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]><a> <b/>\n</a>")),
                                                                     r -> r.getEventType () != XMLStreamConstants.DTD);
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      // element content white space (SPACE) is skipped
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("b", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.nextTag ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.nextTag ());
      assertEquals ("a", aReader.getLocalName ());
      try
      {
        // END_DOCUMENT is neither a tag nor skipped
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
}
