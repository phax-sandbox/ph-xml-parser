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
import static com.helger.xmlparser.stax.StaxTestHelper.list;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.Attribute;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.Comment;
import javax.xml.stream.events.DTD;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.EntityReference;
import javax.xml.stream.events.Namespace;
import javax.xml.stream.events.NotationDeclaration;
import javax.xml.stream.events.ProcessingInstruction;
import javax.xml.stream.events.StartDocument;
import javax.xml.stream.events.StartElement;
import javax.xml.stream.events.XMLEvent;
import javax.xml.stream.util.StreamReaderDelegate;
import javax.xml.stream.util.XMLEventAllocator;
import javax.xml.stream.util.XMLEventConsumer;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link PhXmlXMLEventReader}, {@link PhXmlXMLEventAllocator} and the filtered readers.
 *
 * @author Philip Helger
 */
public final class PhXmlXMLEventReaderTest
{
  @NonNull
  private static List <String> _types (@NonNull final XMLEventReader aReader) throws XMLStreamException
  {
    final List <String> ret = new ArrayList <> ();
    while (aReader.hasNext ())
      ret.add (PhXmlXMLStreamReader.getEventTypeName (aReader.nextEvent ().getEventType ()));
    return ret;
  }

  @Test
  public void testAllEvents () throws Exception
  {
    final String sXml = "<?xml version='1.0' standalone='yes'?>" +
                        "<!DOCTYPE p:a [<!ENTITY e 'ev'><!NOTATION n SYSTEM 'n'><!ATTLIST p:a d CDATA 'dv'>]>" +
                        "<!--c--><?pi data?>" +
                        "<p:a xmlns:p='urn:1' xmlns='urn:2' x='1'>t&e;<![CDATA[cd]]><b/></p:a>";
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT, Boolean.TRUE);
      final XMLEventReader aReader = aFactory.createXMLEventReader ("urn:doc", new NonBlockingStringReader (sXml));

      final StartDocument aSD = (StartDocument) aReader.nextEvent ();
      assertTrue (aSD.isStartDocument ());
      assertEquals ("1.0", aSD.getVersion ());
      assertFalse (aSD.encodingSet ());
      assertEquals ("UTF-8", aSD.getCharacterEncodingScheme ());
      assertTrue (aSD.standaloneSet ());
      assertTrue (aSD.isStandalone ());
      assertEquals ("urn:doc", aSD.getSystemId ());

      final DTD aDtd = (DTD) aReader.nextEvent ();
      assertTrue (aDtd.getDocumentTypeDeclaration ().startsWith ("<!DOCTYPE p:a ["));
      assertNull (aDtd.getProcessedDTD ());
      final List <EntityDeclaration> aEntities = aDtd.getEntities ();
      assertEquals (1, aEntities.size ());
      assertEquals ("ev", aEntities.get (0).getReplacementText ());
      final List <NotationDeclaration> aNotations = aDtd.getNotations ();
      assertEquals ("n", aNotations.get (0).getName ());

      assertEquals ("c", ((Comment) aReader.nextEvent ()).getText ());
      final ProcessingInstruction aPI = (ProcessingInstruction) aReader.nextEvent ();
      assertEquals ("pi", aPI.getTarget ());
      assertEquals ("data", aPI.getData ());

      final StartElement aSE = aReader.nextEvent ().asStartElement ();
      assertEquals (new QName ("urn:1", "a", "p"), aSE.getName ());
      assertEquals (1, aSE.getLocation ().getLineNumber ());
      final Attribute aX = aSE.getAttributeByName (new QName ("x"));
      assertEquals ("1", aX.getValue ());
      assertTrue (aX.isSpecified ());
      final Attribute aD = aSE.getAttributeByName (new QName ("d"));
      assertEquals ("dv", aD.getValue ());
      assertEquals ("CDATA", aD.getDTDType ());
      assertFalse (aD.isSpecified ());
      final List <String> aNS = new ArrayList <> ();
      for (final Iterator <Namespace> it = aSE.getNamespaces (); it.hasNext ();)
      {
        final Namespace aNs = it.next ();
        aNS.add (aNs.getPrefix () + "=" + aNs.getNamespaceURI () + (aNs.isDefaultNamespaceDeclaration () ? "!" : ""));
      }
      assertEquals (list ("p=urn:1", "=urn:2!"), aNS);
      assertEquals ("urn:1", aSE.getNamespaceURI ("p"));
      assertEquals ("urn:2", aSE.getNamespaceContext ().getNamespaceURI (""));

      final Characters aT = aReader.nextEvent ().asCharacters ();
      assertEquals ("t", aT.getData ());
      assertFalse (aT.isCData ());

      final EntityReference aER = (EntityReference) aReader.nextEvent ();
      assertEquals ("e", aER.getName ());
      assertEquals ("ev", aER.getDeclaration ().getReplacementText ());

      final Characters aCD = aReader.nextEvent ().asCharacters ();
      assertTrue (aCD.isCData ());
      assertEquals ("cd", aCD.getData ());

      assertEquals (new QName ("urn:2", "b"), aReader.nextEvent ().asStartElement ().getName ());
      assertEquals (new QName ("urn:2", "b"), aReader.nextEvent ().asEndElement ().getName ());
      assertEquals (new QName ("urn:1", "a", "p"), aReader.nextEvent ().asEndElement ().getName ());
      assertTrue (aReader.nextEvent ().isEndDocument ());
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
  public void testSpaceEvent () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]><a> <b/></a>"));
      aReader.nextEvent ();
      aReader.nextEvent ();
      aReader.nextEvent ();
      // as with the JDK's event reader: a CHARACTERS event that is ignorable white space
      final Characters aSpace = aReader.nextEvent ().asCharacters ();
      assertEquals (XMLStreamConstants.CHARACTERS, aSpace.getEventType ());
      assertTrue (aSpace.isIgnorableWhiteSpace ());
      assertTrue (aSpace.isWhiteSpace ());
      assertEquals (" ", aSpace.getData ());
      assertEquals (list ("START_ELEMENT", "END_ELEMENT", "END_ELEMENT", "END_DOCUMENT"), _types (aReader));
    }
  }

  @Test
  public void testStartDocumentWithoutXmlDeclaration () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a/>"));
      final StartDocument aSD = (StartDocument) aReader.nextEvent ();
      // as XMLStreamReader.getVersion () and the JDK: no version without an XML declaration
      assertNull (aSD.getVersion ());
      assertFalse (aSD.encodingSet ());
      assertFalse (aSD.standaloneSet ());
      // written with the default version
      final StringWriter aSW = new StringWriter ();
      aSD.writeAsEncodedUnicode (aSW);
      assertEquals ("<?xml version=\"1.0\"?>", aSW.toString ());
      aReader.close ();
    }
  }

  @Test
  public void testWriteAsEncodedUnicode () throws Exception
  {
    final XMLEventReader aReader = new PhXmlXMLInputFactory ().createXMLEventReader (new NonBlockingStringReader ("<?xml version='1.0' encoding='UTF-8'?>" +
                                                                                                        "<!DOCTYPE a [<!ENTITY e 'v'>]><a x='&lt;'/>"));
    final StringWriter aSW = new StringWriter ();
    while (aReader.hasNext ())
      aReader.nextEvent ().writeAsEncodedUnicode (aSW);
    assertEquals ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE a [<!ENTITY e 'v'>]><a x=\"&lt;\"></a>", aSW.toString ());
  }

  @Test
  public void testPeekAndIterator () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a>x</a>"));
      final XMLEvent aPeeked = aReader.peek ();
      assertTrue (aPeeked.isStartDocument ());
      assertSame (aPeeked, aReader.peek ());
      assertSame (aPeeked, aReader.next ());
      assertTrue (aReader.peek ().isStartElement ());
      assertTrue (aReader.nextEvent ().isStartElement ());
      // peeked, then read by getElementText
      assertTrue (aReader.peek ().isCharacters ());
      try
      {
        aReader.remove ();
        fail ();
      }
      catch (final UnsupportedOperationException ex)
      {
        // expected
      }
      assertEquals ("x", aReader.getElementText ());
      assertTrue (aReader.nextEvent ().isEndDocument ());
      aReader.close ();
    }
  }

  @Test
  public void testGetElementTextAndNextTag () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a> <!--c--><b>1<?p?>2<![CDATA[3]]></b><c><d/></c></a>"));
      try
      {
        // not after a start element
        aReader.getElementText ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      // START_DOCUMENT is skipped as well
      assertEquals ("a", aReader.nextTag ().asStartElement ().getName ().getLocalPart ());
      assertEquals ("b", aReader.nextTag ().asStartElement ().getName ().getLocalPart ());
      assertEquals ("123", aReader.getElementText ());
      assertEquals ("c", aReader.nextTag ().asStartElement ().getName ().getLocalPart ());
      try
      {
        aReader.getElementText ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      aReader.close ();

      final XMLEventReader aReader2 = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a>x</a>"));
      aReader2.nextTag ();
      try
      {
        aReader2.nextTag ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      aReader2.close ();
    }
  }

  @Test
  public void testFromStreamReader () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aSR = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><b/></a>"));
      aSR.next ();
      // the event reader starts with the current event of the stream reader
      final XMLEventReader aReader = aFactory.createXMLEventReader (aSR);
      assertEquals (list ("START_ELEMENT", "START_ELEMENT", "END_ELEMENT", "END_ELEMENT", "END_DOCUMENT"), _types (aReader));
      assertEquals (Boolean.TRUE, aReader.getProperty (XMLInputFactory.IS_NAMESPACE_AWARE));
    }
  }

  @Test
  public void testErrors () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a><b></a>"));
      aReader.nextEvent ();
      aReader.nextEvent ();
      aReader.nextEvent ();
      try
      {
        aReader.nextEvent ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertNotNull (ex.getLocation ());
      }

      // Iterator.next wraps the exception
      final XMLEventReader aReader2 = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a><b></a>"));
      aReader2.next ();
      aReader2.next ();
      aReader2.next ();
      try
      {
        aReader2.next ();
        fail ();
      }
      catch (final NoSuchElementException ex)
      {
        assertTrue (ex.getCause () instanceof XMLStreamException);
      }
    }
  }

  @Test
  public void testCustomAllocator () throws Exception
  {
    final List <Integer> aAllocated = new ArrayList <> ();
    final XMLEventAllocator aAllocator = new XMLEventAllocator ()
    {
      private final PhXmlXMLEventAllocator m_aDelegate = new PhXmlXMLEventAllocator ();

      public XMLEventAllocator newInstance ()
      {
        return this;
      }

      public XMLEvent allocate (final XMLStreamReader aReader) throws XMLStreamException
      {
        aAllocated.add (Integer.valueOf (aReader.getEventType ()));
        return m_aDelegate.allocate (aReader);
      }

      public void allocate (final XMLStreamReader aReader, final XMLEventConsumer aConsumer) throws XMLStreamException
      {
        aConsumer.add (allocate (aReader));
      }
    };
    for (final XMLInputFactory aFactory : factories ())
    {
      aAllocated.clear ();
      aFactory.setEventAllocator (aAllocator);
      _types (aFactory.createXMLEventReader (new NonBlockingStringReader ("<a/>")));
      assertEquals (List.of (Integer.valueOf (XMLStreamConstants.START_DOCUMENT),
                             Integer.valueOf (XMLStreamConstants.START_ELEMENT),
                             Integer.valueOf (XMLStreamConstants.END_ELEMENT),
                             Integer.valueOf (XMLStreamConstants.END_DOCUMENT)),
                    aAllocated);
    }
  }

  @Test
  public void testAllocatorWithJdkReader () throws Exception
  {
    // the allocator works on any stream reader
    final XMLStreamReader aSR = XMLInputFactory.newDefaultFactory ()
                                               .createXMLStreamReader (new NonBlockingStringReader ("<a xmlns='urn:x' y='1'>t</a>"));
    final PhXmlXMLEventAllocator aAllocator = new PhXmlXMLEventAllocator ();
    aSR.next ();
    final StartElement aSE = aAllocator.allocate (aSR).asStartElement ();
    assertEquals (new QName ("urn:x", "a"), aSE.getName ());
    assertEquals ("1", aSE.getAttributeByName (new QName ("y")).getValue ());
    aSR.next ();
    assertEquals ("t", aAllocator.allocate (aSR).asCharacters ().getData ());
    aSR.close ();
  }

  @Test
  public void testFilteredStreamReader () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x<b/>y<c/></a>")),
                                                                     r -> r.isStartElement ());
      // positioned on the first accepted event
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.getEventType ());
      assertEquals ("a", aReader.getLocalName ());
      final List <String> aNames = new ArrayList <> ();
      while (aReader.hasNext ())
      {
        // hasNext is repeatable
        assertTrue (aReader.hasNext ());
        assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
        aNames.add (aReader.getLocalName ());
      }
      assertEquals (list ("b", "c"), aNames);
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

      // nothing accepted
      final XMLStreamReader aReader2 = aFactory.createFilteredReader (aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a/>")),
                                                                      r -> false);
      assertFalse (aReader2.hasNext ());
      aReader2.close ();
    }
  }

  @Test
  public void testFilteredEventReader () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader ("<a>x<!--c--><b/>y</a>")),
                                                                    e -> !e.isCharacters ());
      assertEquals (list ("START_DOCUMENT", "START_ELEMENT", "COMMENT", "START_ELEMENT", "END_ELEMENT", "END_ELEMENT", "END_DOCUMENT"),
                    _types (aReader));
      assertNull (aReader.peek ());

      final XMLEventReader aReader2 = aFactory.createFilteredReader (aFactory.createXMLEventReader (new NonBlockingStringReader ("<a>x<!--c--><b/>y</a>")),
                                                                     e -> !e.isCharacters () && e.getEventType () != XMLStreamConstants.COMMENT);
      aReader2.nextEvent ();
      aReader2.nextEvent ();
      // the filtered events are skipped
      assertEquals ("b", aReader2.nextTag ().asStartElement ().getName ().getLocalPart ());
      assertTrue (aReader2.peek ().isEndElement ());
      aReader2.close ();
    }
  }

  @NonNull
  private static String _getElementTextOfA (@NonNull final XMLInputFactory aFactory, @NonNull final String sXml) throws XMLStreamException
  {
    aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
    final XMLEventReader aReader = aFactory.createXMLEventReader ("file:/dir/doc.xml", new NonBlockingStringReader (sXml));
    assertTrue (aReader.nextEvent ().isStartDocument ());
    // DTD is no tag
    assertEquals (XMLStreamConstants.DTD, aReader.nextEvent ().getEventType ());
    aReader.nextTag ();
    final String ret = aReader.getElementText ();
    aReader.close ();
    return ret;
  }

  @Test
  public void testGetElementTextWithEntityReferences () throws Exception
  {
    // not replacing: the replacement text of an internal entity is part of the element text, as
    // with the JDK
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'ev'>]><a>x&e;y</a>";
    final String sJdk = _getElementTextOfA (XMLInputFactory.newDefaultFactory (), sXml);
    assertEquals ("xevy", sJdk);
    for (final XMLInputFactory aFactory : factories ())
      assertEquals (sJdk, _getElementTextOfA (aFactory, sXml));
  }

  @Test
  public void testGetElementTextWithSkippedExternalEntity () throws Exception
  {
    // A deviation listed in docs/jdk-differences.md: a skipped external entity has no replacement
    // text, the JDK takes its absolute system ID instead
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'ev'><!ENTITY ext SYSTEM 'ext.xml'>]><a>x&e;y&ext;z</a>";
    assertEquals ("xevyfile:/dir/ext.xmlz", _getElementTextOfA (XMLInputFactory.newDefaultFactory (), sXml));
    for (final XMLInputFactory aFactory : factories ())
      assertEquals ("xevyz", _getElementTextOfA (aFactory, sXml));
  }

  @Test
  public void testGetElementTextAfterEndElement () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<a><b/></a>"));
      aReader.nextTag ();
      aReader.nextTag ();
      assertTrue (aReader.nextTag ().isEndElement ());
      try
      {
        // the precondition of getElementText is START_ELEMENT
        aReader.getElementText ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertNotNull (ex.getLocation ());
      }
      aReader.close ();
    }
  }

  @Test
  public void testNextTagRefusesOtherEvents () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLEventReader aReader = aFactory.createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE a><a/>"));
      try
      {
        // START_DOCUMENT is skipped, the DTD is neither white space, a comment nor a PI
        aReader.nextTag ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("DTD"));
      }
      aReader.close ();
    }
  }

  @Test
  public void testHasNextWithFailingStreamReader () throws Exception
  {
    final XMLStreamException aError = new XMLStreamException ("broken");
    final XMLStreamReader aSR = new StreamReaderDelegate (new PhXmlXMLInputFactory ().createXMLStreamReader (new NonBlockingStringReader ("<a/>")))
    {
      @Override
      public boolean hasNext () throws XMLStreamException
      {
        throw aError;
      }
    };
    final XMLEventReader aReader = new PhXmlXMLEventReader (aSR, new PhXmlXMLEventAllocator ());
    assertTrue (aReader.nextEvent ().isStartDocument ());
    // hasNext cannot throw: it answers true and the following nextEvent throws the error
    assertTrue (aReader.hasNext ());
    try
    {
      aReader.nextEvent ();
      fail ();
    }
    catch (final XMLStreamException ex)
    {
      assertSame (aError, ex);
    }
  }
}
