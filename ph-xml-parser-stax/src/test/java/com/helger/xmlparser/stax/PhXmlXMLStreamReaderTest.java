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

import static com.helger.xmlparser.stax.StaxTestHelper.events;
import static com.helger.xmlparser.stax.StaxTestHelper.factories;
import static com.helger.xmlparser.stax.StaxTestHelper.list;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.NotationDeclaration;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link PhXmlXMLStreamReader}: every event type, the reader properties, text modes,
 * namespaces, locations and errors. The expected behaviour where the StAX javadoc leaves it open is
 * the JDK's (determined by a probe of the JDK 21 StAX implementation).
 *
 * @author Philip Helger
 */
public final class PhXmlXMLStreamReaderTest
{
  private static final String DOC_SPACE = "<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]><a> <b/>\n</a>";
  private static final String DOC_ENTITY = "<!DOCTYPE a [<!ENTITY j 'x<b/>y'>]><a>1&j;2</a>";

  @SuppressWarnings ("unchecked")
  private static List <EntityDeclaration> _entities (final XMLStreamReader aReader)
  {
    return (List <EntityDeclaration>) aReader.getProperty (PhXmlXMLStreamReader.PROPERTY_ENTITIES);
  }

  @SuppressWarnings ("unchecked")
  private static List <NotationDeclaration> _notations (final XMLStreamReader aReader)
  {
    return (List <NotationDeclaration>) aReader.getProperty (PhXmlXMLStreamReader.PROPERTY_NOTATIONS);
  }

  @Test
  public void testBasicEvents () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      assertEquals (list ("SD",
                          "CO:c",
                          "PI:pi|data",
                          "SE:a",
                          "C:t",
                          "SE:b",
                          "EE:b",
                          "C:u",
                          "EE:a",
                          "CO:e",
                          "PI:z|",
                          "ED"),
                    events (aFactory,
                            "<?xml version='1.0'?>\n<!--c--><?pi data?>\n<a x='1'>t<b/>u</a>\n<!--e--><?z?>\n"));
    }
  }

  @Test
  public void testStartDocument () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      // no XML declaration, character stream
      XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a/>"));
      assertEquals (XMLStreamConstants.START_DOCUMENT, aReader.getEventType ());
      assertNull (aReader.getVersion ());
      assertNull (aReader.getEncoding ());
      assertNull (aReader.getCharacterEncodingScheme ());
      assertFalse (aReader.standaloneSet ());
      assertFalse (aReader.isStandalone ());
      assertFalse (aReader.hasName ());
      assertFalse (aReader.hasText ());
      aReader.close ();

      // full XML declaration, byte stream
      final byte [] aBytes = "<?xml version='1.0' encoding='ISO-8859-1' standalone='yes'?><a>\u00e4</a>".getBytes (StandardCharsets.ISO_8859_1);
      aReader = aFactory.createXMLStreamReader (new NonBlockingByteArrayInputStream (aBytes));
      assertEquals ("1.0", aReader.getVersion ());
      assertEquals ("ISO-8859-1", aReader.getEncoding ());
      assertEquals ("ISO-8859-1", aReader.getCharacterEncodingScheme ());
      assertTrue (aReader.standaloneSet ());
      assertTrue (aReader.isStandalone ());
      aReader.next ();
      // the declaration stays available at every event
      assertEquals ("1.0", aReader.getVersion ());
      assertTrue (aReader.isStandalone ());
      assertEquals ("\u00e4", aReader.getElementText ());
      aReader.close ();

      // detected encoding of a byte stream without declaration
      aReader = aFactory.createXMLStreamReader (new NonBlockingByteArrayInputStream ("<a/>".getBytes (StandardCharsets.UTF_8)));
      assertEquals ("UTF-8", aReader.getEncoding ());
      assertNull (aReader.getCharacterEncodingScheme ());
      aReader.close ();

      // standalone='no'
      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<?xml version='1.0' standalone='no'?><a/>"));
      assertTrue (aReader.standaloneSet ());
      assertFalse (aReader.isStandalone ());
      aReader.close ();
    }
  }

  @Test
  public void testEndOfDocument () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a/>"));
      assertTrue (aReader.hasNext ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.next ());
      assertEquals (XMLStreamConstants.END_DOCUMENT, aReader.next ());
      assertFalse (aReader.hasNext ());
      final Location aLoc = aReader.getLocation ();
      assertEquals (-1, aLoc.getLineNumber ());
      assertEquals (-1, aLoc.getColumnNumber ());
      assertNull (aLoc.getSystemId ());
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
  public void testCData () throws Exception
  {
    final String sXml = "<a>x<![CDATA[y<]]>z<![CDATA[]]></a>";
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      // by default a CDATA section is character data, as with the JDK; an empty one is an empty
      // event (JDK)
      assertEquals (list ("SD", "SE:a", "C:x", "C:y<", "C:z", "C:", "EE:a", "ED"), events (aFactory, sXml));

      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT, Boolean.TRUE);
      assertEquals (list ("SD", "SE:a", "C:x", "CD:y<", "C:z", "CD:", "EE:a", "ED"), events (aFactory, sXml));

      // coalescing takes precedence over CDATA events
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      assertEquals (list ("SD", "SE:a", "C:xy<z", "EE:a", "ED"), events (aFactory, sXml));
    }
  }

  @Test
  public void testEmptyCData () throws Exception
  {
    // as with the JDK: an empty CDATA section is an empty text event; when coalescing it joins the
    // text around it, and alone it is an empty CHARACTERS event
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      assertEquals (list ("SD", "SE:a", "C:", "C:y", "EE:a", "ED"), events (aFactory, "<a><![CDATA[]]>y</a>"));
      assertEquals (list ("SD", "SE:a", "C:", "CO:c", "C:", "C:x", "EE:a", "ED"),
                    events (aFactory, "<a><![CDATA[]]><!--c--><![CDATA[]]>x</a>"));

      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      assertEquals (list ("SD", "SE:a", "C:y", "EE:a", "ED"), events (aFactory, "<a><![CDATA[]]>y</a>"));
      assertEquals (list ("SD", "SE:a", "C:", "EE:a", "ED"), events (aFactory, "<a><![CDATA[]]><![CDATA[]]></a>"));
      assertEquals (list ("SD", "SE:a", "C:", "CO:c", "C:x", "EE:a", "ED"),
                    events (aFactory, "<a><![CDATA[]]><!--c--><![CDATA[]]>x</a>"));
    }
  }

  @Test
  public void testCoalescingReplacesEntityReferences () throws Exception
  {
    // as with the JDK: coalescing replaces entity references although
    // IS_REPLACING_ENTITY_REFERENCES
    // is off, and the property keeps the value set
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'x<b/>'>]><a>t&e;</a>";
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      final List <String> aEvents = events (aFactory, sXml);
      assertEquals (list ("SE:a", "C:tx", "SE:b", "EE:b", "EE:a", "ED"), aEvents.subList (2, aEvents.size ()));
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
      assertEquals (Boolean.FALSE, aReader.getProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES));
      aReader.close ();
    }
  }

  @Test
  public void testCDataSplitAtBufferEnd () throws Exception
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 5000; i++)
      aSB.append ((char) ('a' + i % 26));
    final String sText = aSB.toString ();
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT, Boolean.TRUE);
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><![CDATA[" +
                                                                                                   sText +
                                                                                                   "]]></a>"));
      aReader.next ();
      final StringBuilder aRead = new StringBuilder ();
      while (aReader.next () == XMLStreamConstants.CDATA)
        aRead.append (aReader.getText ());
      assertEquals (sText, aRead.toString ());
      aReader.close ();
    }
  }

  @Test
  public void testCoalescing () throws Exception
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 20000; i++)
      aSB.append ((char) ('a' + i % 26));
    final String sLong = aSB.toString ();
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      // text, character and entity references and CDATA become one event
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ENTITY e 'x'>]>",
                          "SE:a",
                          "C:1&x<2z3",
                          "SE:b",
                          "EE:b",
                          "C:4",
                          "EE:a",
                          "ED"),
                    events (aFactory, "<!DOCTYPE a [<!ENTITY e 'x'>]><a>1&amp;&e;&#60;2<![CDATA[z]]>3<b/>4</a>"));
      // a comment ends the text
      assertEquals (list ("SD", "SE:a", "C:1", "CO:c", "C:2", "EE:a", "ED"), events (aFactory, "<a>1<!--c-->2</a>"));
      // longer than every buffer
      assertEquals (list ("SD", "SE:a", "C:" + sLong, "EE:a", "ED"), events (aFactory, "<a>" + sLong + "</a>"));
      // element content white space stays apart from character data
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]>",
                          "SE:a",
                          "S: ",
                          "SE:b",
                          "EE:b",
                          "S:\n",
                          "EE:a",
                          "ED"), events (aFactory, DOC_SPACE));

      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x&amp;y</a>"));
      aReader.next ();
      aReader.next ();
      assertEquals ("x&y",
                    new String (aReader.getTextCharacters (), aReader.getTextStart (), aReader.getTextLength ()));
      aReader.close ();
    }
  }

  @Test
  public void testNonCoalescingGivesAllText () throws Exception
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 20000; i++)
      aSB.append ((char) ('a' + i % 26));
    final String sLong = aSB.toString ();
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>" + sLong + "</a>"));
      aReader.next ();
      final StringBuilder aRead = new StringBuilder ();
      while (aReader.next () == XMLStreamConstants.CHARACTERS)
      {
        // zero copy: a range of the reader's buffer
        aRead.append (aReader.getTextCharacters (), aReader.getTextStart (), aReader.getTextLength ());
      }
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.getEventType ());
      assertEquals (sLong, aRead.toString ());
      aReader.close ();
    }
  }

  @Test
  public void testSpace () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      // element content white space is SPACE also without validation, as with the JDK
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]>",
                          "SE:a",
                          "S: ",
                          "SE:b",
                          "EE:b",
                          "S:\n",
                          "EE:a",
                          "ED"), events (aFactory, DOC_SPACE));

      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_SPACE));
      aReader.next ();
      aReader.next ();
      assertEquals (XMLStreamConstants.SPACE, aReader.next ());
      assertTrue (aReader.isWhiteSpace ());
      assertFalse (aReader.isCharacters ());
      aReader.close ();

      // white space in mixed content is CHARACTERS
      final XMLStreamReader aReader2 = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a> <b/>x</a>"));
      aReader2.next ();
      assertEquals (XMLStreamConstants.CHARACTERS, aReader2.next ());
      assertTrue (aReader2.isWhiteSpace ());
      assertTrue (aReader2.isCharacters ());
      aReader2.next ();
      aReader2.next ();
      assertEquals (XMLStreamConstants.CHARACTERS, aReader2.next ());
      assertFalse (aReader2.isWhiteSpace ());
      aReader2.close ();
    }
  }

  @Test
  public void testEntityReferencesReplaced () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ENTITY j 'x<b/>y'>]>",
                          "SE:a",
                          "C:1",
                          "C:x",
                          "SE:b",
                          "EE:b",
                          "C:y",
                          "C:2",
                          "EE:a",
                          "ED"), events (aFactory, DOC_ENTITY));
    }
  }

  @Test
  public void testEntityReferencesNotReplaced () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      // the text is the replacement text, the content is not reported (as with the JDK)
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ENTITY j 'x<b/>y'>]>",
                          "SE:a",
                          "C:1",
                          "ER:j=x<b/>y",
                          "C:2",
                          "EE:a",
                          "ED"), events (aFactory, DOC_ENTITY));
      // nested references are inside the outer one
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ENTITY i 'z'><!ENTITY j '&i;&i;'>]>",
                          "SE:a",
                          "ER:j=&i;&i;",
                          "C:.",
                          "EE:a",
                          "ED"), events (aFactory, "<!DOCTYPE a [<!ENTITY i 'z'><!ENTITY j '&i;&i;'>]><a>&j;.</a>"));
      // the predefined entities and character references are always replaced
      assertEquals (list ("SD", "SE:a", "C:&", "C:<", "EE:a", "ED"), events (aFactory, "<a>&amp;&#60;</a>"));
      // in attribute values all references are replaced
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<!DOCTYPE a [<!ENTITY i 'z'>]><a x='&i;'/>"));
      aReader.next ();
      aReader.next ();
      assertEquals ("z", aReader.getAttributeValue (null, "x"));
      aReader.close ();

      // the content of the entity must still be well-formed
      try
      {
        events (aFactory, "<!DOCTYPE a [<!ENTITY j '<b>'>]><a>&j;</a>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }

      // coalescing replaces the references, as with the JDK
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ENTITY j 'x<b/>y'>]>",
                          "SE:a",
                          "C:1x",
                          "SE:b",
                          "EE:b",
                          "C:y2",
                          "EE:a",
                          "ED"), events (aFactory, DOC_ENTITY));
    }
  }

  @Test
  public void testUndeclaredEntity () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      for (final Boolean aReplacing : new Boolean [] { Boolean.TRUE, Boolean.FALSE })
      {
        aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, aReplacing);
        try
        {
          // WFC Entity Declared: fatal also when references are not replaced (the JDK reports it)
          events (aFactory, "<a>&u;</a>");
          fail ();
        }
        catch (final XMLStreamException ex)
        {
          assertTrue (ex.getMessage (), ex.getMessage ().contains ("'u'"));
        }
      }
    }
  }

  @Test
  public void testUnparsedEntityInContent () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      try
      {
        events (aFactory, "<!DOCTYPE a [<!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u' NDATA n>]><a>&u;</a>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testDtd () throws Exception
  {
    final String sDoctype = "<!DOCTYPE a [\n" +
                            "<!ENTITY i 'iv'>\n" +
                            "<!ENTITY % p 'pv'>\n" +
                            "<!ENTITY x SYSTEM 'x.xml'>\n" +
                            "<!NOTATION n PUBLIC 'pn' 'n.sys'>\n" +
                            "<!ENTITY u PUBLIC 'pu' 'u.bin' NDATA n>\n" +
                            "<!ATTLIST a d CDATA 'dv'>\n" +
                            "]>";
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader ("urn:doc", new NonBlockingStringReader (sDoctype + "<a/>"));
      assertNull (_entities (aReader));
      assertEquals (XMLStreamConstants.DTD, aReader.next ());
      assertEquals (sDoctype, aReader.getText ());
      assertTrue (aReader.hasText ());

      final List <EntityDeclaration> aEntities = _entities (aReader);
      assertEquals (4, aEntities.size ());
      assertEquals ("i", aEntities.get (0).getName ());
      assertEquals ("iv", aEntities.get (0).getReplacementText ());
      assertNull (aEntities.get (0).getSystemId ());
      assertNull (aEntities.get (0).getBaseURI ());
      assertEquals ("%p", aEntities.get (1).getName ());
      assertEquals ("pv", aEntities.get (1).getReplacementText ());
      assertEquals ("x", aEntities.get (2).getName ());
      assertNull (aEntities.get (2).getReplacementText ());
      // as written, with the base URI apart
      assertEquals ("x.xml", aEntities.get (2).getSystemId ());
      assertEquals ("urn:doc", aEntities.get (2).getBaseURI ());
      assertEquals ("u", aEntities.get (3).getName ());
      assertEquals ("pu", aEntities.get (3).getPublicId ());
      assertEquals ("n", aEntities.get (3).getNotationName ());

      final List <NotationDeclaration> aNotations = _notations (aReader);
      assertEquals (1, aNotations.size ());
      assertEquals ("n", aNotations.get (0).getName ());
      assertEquals ("pn", aNotations.get (0).getPublicId ());
      assertEquals ("n.sys", aNotations.get (0).getSystemId ());

      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      // the attribute default applies
      assertEquals (1, aReader.getAttributeCount ());
      assertEquals ("dv", aReader.getAttributeValue (null, "d"));
      assertFalse (aReader.isAttributeSpecified (0));
      aReader.close ();

      // no declarations at all
      final XMLStreamReader aReader2 = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<!DOCTYPE a><a/>"));
      assertEquals (XMLStreamConstants.DTD, aReader2.next ());
      assertEquals ("<!DOCTYPE a>", aReader2.getText ());
      assertNull (_entities (aReader2));
      assertTrue (_notations (aReader2).isEmpty ());
      aReader2.close ();
    }
  }

  @Test
  public void testNoDtdSupport () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
      final String sDoctype = "<!DOCTYPE a [<!ENTITY i 'iv'><!ATTLIST a d CDATA 'dv'>]>";
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sDoctype + "<a/>"));
      // the DTD event is still reported, with the text as written
      assertEquals (XMLStreamConstants.DTD, aReader.next ());
      assertEquals (sDoctype, aReader.getText ());
      assertNull (_entities (aReader));
      assertTrue (_notations (aReader).isEmpty ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      // the declarations do not apply
      assertEquals (0, aReader.getAttributeCount ());
      aReader.close ();

      // a reference to an entity of the internal subset is not declared
      try
      {
        events (aFactory, sDoctype + "<a>&i;</a>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("'i'"));
      }

      // the internal subset must still be well-formed
      try
      {
        events (aFactory, "<!DOCTYPE a [<!ENTITY i>]><a/>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testNamespaces () throws Exception
  {
    final String sXml = "<p:a xmlns:p='urn:1' xmlns='urn:2' p:x='1' y='2'><b xmlns=''><p:c/></b></p:a>";
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals (new QName ("urn:1", "a", "p"), aReader.getName ());
      assertEquals ("a", aReader.getLocalName ());
      assertEquals ("p", aReader.getPrefix ());
      assertEquals ("urn:1", aReader.getNamespaceURI ());
      // namespace declarations are no attributes
      assertEquals (2, aReader.getAttributeCount ());
      assertEquals (2, aReader.getNamespaceCount ());
      assertEquals ("p", aReader.getNamespacePrefix (0));
      assertEquals ("urn:1", aReader.getNamespaceURI (0));
      // the default namespace has the prefix null
      assertNull (aReader.getNamespacePrefix (1));
      assertEquals ("urn:2", aReader.getNamespaceURI (1));
      assertNull (aReader.getNamespacePrefix (2));

      assertEquals (new QName ("urn:1", "x", "p"), aReader.getAttributeName (0));
      assertEquals ("urn:1", aReader.getAttributeNamespace (0));
      assertEquals ("p", aReader.getAttributePrefix (0));
      assertEquals ("x", aReader.getAttributeLocalName (0));
      assertEquals ("CDATA", aReader.getAttributeType (0));
      assertTrue (aReader.isAttributeSpecified (0));
      // unprefixed attributes have no namespace
      assertEquals (new QName ("y"), aReader.getAttributeName (1));
      assertNull (aReader.getAttributeNamespace (1));
      assertEquals ("", aReader.getAttributePrefix (1));
      // null matches any namespace, "" no namespace
      assertEquals ("1", aReader.getAttributeValue (null, "x"));
      assertEquals ("1", aReader.getAttributeValue ("urn:1", "x"));
      assertNull (aReader.getAttributeValue ("", "x"));
      assertEquals ("2", aReader.getAttributeValue ("", "y"));
      assertNull (aReader.getAttributeValue ("urn:2", "y"));
      // out of range
      assertNull (aReader.getAttributeName (5));
      assertNull (aReader.getAttributeValue (-1));
      assertFalse (aReader.isAttributeSpecified (2));

      assertEquals ("urn:1", aReader.getNamespaceURI ("p"));
      assertEquals ("urn:2", aReader.getNamespaceURI (""));
      assertNull (aReader.getNamespaceURI ("q"));
      assertEquals (XMLConstants.XML_NS_URI, aReader.getNamespaceURI ("xml"));

      final NamespaceContext aCtxA = aReader.getNamespaceContext ();

      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals (new QName ("b"), aReader.getName ());
      assertNull (aReader.getNamespaceURI ());
      assertEquals ("", aReader.getPrefix ());
      assertEquals (1, aReader.getNamespaceCount ());
      assertNull (aReader.getNamespacePrefix (0));
      // xmlns='' gives null, as with the JDK
      assertNull (aReader.getNamespaceURI (0));
      assertNull (aReader.getNamespaceURI (""));

      final NamespaceContext aCtxB = aReader.getNamespaceContext ();
      assertEquals ("urn:1", aCtxB.getNamespaceURI ("p"));
      assertNull (aCtxB.getNamespaceURI (""));
      assertEquals ("p", aCtxB.getPrefix ("urn:1"));
      assertNull (aCtxB.getPrefix ("urn:2"));
      assertEquals ("xml", aCtxB.getPrefix (XMLConstants.XML_NS_URI));
      assertEquals (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, aCtxB.getNamespaceURI ("xmlns"));
      final Iterator <String> it = aCtxB.getPrefixes ("urn:1");
      assertEquals ("p", it.next ());
      assertFalse (it.hasNext ());
      try
      {
        aCtxB.getNamespaceURI (null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }

      // the context of a is a snapshot
      assertEquals ("urn:2", aCtxA.getNamespaceURI (""));
      assertEquals ("", aCtxA.getPrefix ("urn:2"));

      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals (new QName ("urn:1", "c", "p"), aReader.getName ());
      assertEquals (0, aReader.getNamespaceCount ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.next ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.next ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.next ());
      // the declarations are still readable at the end element
      assertEquals (new QName ("urn:1", "a", "p"), aReader.getName ());
      assertEquals (2, aReader.getNamespaceCount ());
      assertEquals ("urn:1", aReader.getNamespaceURI (0));
      aReader.close ();
    }
  }

  @Test
  public void testNotNamespaceAware () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.FALSE);
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<p:a xmlns:p='urn:1' p:x='1'/>"));
      aReader.next ();
      assertEquals (new QName ("p:a"), aReader.getName ());
      assertEquals ("p:a", aReader.getLocalName ());
      assertEquals ("", aReader.getPrefix ());
      assertNull (aReader.getNamespaceURI ());
      assertEquals (0, aReader.getNamespaceCount ());
      // the declaration is an attribute
      assertEquals (2, aReader.getAttributeCount ());
      assertEquals (new QName ("xmlns:p"), aReader.getAttributeName (0));
      assertEquals ("p:x", aReader.getAttributeLocalName (1));
      assertEquals ("", aReader.getAttributePrefix (1));
      assertEquals ("1", aReader.getAttributeValue (null, "p:x"));
      aReader.close ();
    }
  }

  @Test
  public void testStateChecks () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x</a>"));
      aReader.next ();
      try
      {
        aReader.getText ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      try
      {
        aReader.getPITarget ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      aReader.next ();
      try
      {
        aReader.getAttributeCount ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      try
      {
        aReader.getName ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      assertNull (aReader.getPrefix ());
      assertNull (aReader.getNamespaceURI ());
      aReader.close ();
    }
  }

  @Test
  public void testTextCharacters () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>hello</a>"));
      aReader.next ();
      aReader.next ();
      final char [] aTarget = new char [10];
      assertEquals (3, aReader.getTextCharacters (1, aTarget, 2, 3));
      assertArrayEquals ("ell".toCharArray (), new char [] { aTarget[2], aTarget[3], aTarget[4] });
      // fewer than requested at the end
      assertEquals (2, aReader.getTextCharacters (3, aTarget, 0, 10));
      assertEquals (0, aReader.getTextCharacters (5, aTarget, 0, 10));
      try
      {
        aReader.getTextCharacters (6, aTarget, 0, 1);
        fail ();
      }
      catch (final IndexOutOfBoundsException ex)
      {
        // expected
      }
      assertEquals ("hello", aReader.getText ());
      aReader.close ();
    }
  }

  @Test
  public void testGetElementText () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x<!--c-->y<?p?><![CDATA[z]]>&amp;</a>"));
      aReader.next ();
      assertEquals ("xyz&", aReader.getElementText ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.getEventType ());
      aReader.close ();

      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a></a>"));
      aReader.next ();
      assertEquals ("", aReader.getElementText ());
      aReader.close ();

      // entity references not replaced: their replacement text
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<!DOCTYPE a [<!ENTITY e 'v'>]><a>x&e;y</a>"));
      aReader.next ();
      aReader.next ();
      assertEquals ("xvy", aReader.getElementText ());
      aReader.close ();

      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x<b/></a>"));
      aReader.next ();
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

      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x</a>"));
      try
      {
        // not on a start element
        aReader.getElementText ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  @Test
  public void testNextTag () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<?p?><a>\n <!--c--><?p?> <b/>  </a>"));
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("a", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("b", aReader.getLocalName ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.nextTag ());
      assertEquals (XMLStreamConstants.END_ELEMENT, aReader.nextTag ());
      assertEquals ("a", aReader.getLocalName ());
      aReader.close ();

      aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a>x</a>"));
      aReader.nextTag ();
      try
      {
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
  public void testRequire () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<p:a xmlns:p='urn:1'>x</p:a>"));
      aReader.require (XMLStreamConstants.START_DOCUMENT, null, null);
      aReader.next ();
      aReader.require (XMLStreamConstants.START_ELEMENT, null, null);
      aReader.require (XMLStreamConstants.START_ELEMENT, "urn:1", "a");
      for (final Runnable aCheck : new Runnable [] { () -> _require (aReader,
                                                                     XMLStreamConstants.END_ELEMENT,
                                                                     null,
                                                                     null),
                                                     () -> _require (aReader,
                                                                     XMLStreamConstants.START_ELEMENT,
                                                                     "urn:2",
                                                                     null),
                                                     () -> _require (aReader,
                                                                     XMLStreamConstants.START_ELEMENT,
                                                                     null,
                                                                     "b"),
                                                     () -> _require (aReader,
                                                                     XMLStreamConstants.START_ELEMENT,
                                                                     "",
                                                                     null) })
        aCheck.run ();
      aReader.next ();
      try
      {
        // text has no local name
        aReader.require (XMLStreamConstants.CHARACTERS, null, "a");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  private static void _require (final XMLStreamReader aReader, final int nType, final String sNS, final String sLocal)
  {
    try
    {
      aReader.require (nType, sNS, sLocal);
      fail ("require (" + nType + ", " + sNS + ", " + sLocal + ") passed");
    }
    catch (final XMLStreamException ex)
    {
      // expected
    }
  }

  @Test
  public void testLocation () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader ("urn:doc",
                                                                      new NonBlockingStringReader ("<a>\n  <b/>\n</a>"));
      aReader.nextTag ();
      aReader.nextTag ();
      final Location aLoc = aReader.getLocation ();
      assertEquals (2, aLoc.getLineNumber ());
      assertTrue (aLoc.getColumnNumber () > 0);
      assertEquals (-1, aLoc.getCharacterOffset ());
      assertEquals ("urn:doc", aLoc.getSystemId ());
      assertNull (aLoc.getPublicId ());
      aReader.close ();
      // closed: no location
      assertEquals (-1, aReader.getLocation ().getLineNumber ());
    }
  }

  @Test
  public void testFatalError () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader ("urn:doc", new NonBlockingStringReader ("<a>\n<b></a>"));
      aReader.next ();
      aReader.next ();
      aReader.next ();
      try
      {
        aReader.next ();
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertNotNull (ex.getLocation ());
        assertEquals (2, ex.getLocation ().getLineNumber ());
        assertEquals ("urn:doc", ex.getLocation ().getSystemId ());
        // the message has the location, as with the JDK
        assertTrue (ex.getMessage (), ex.getMessage ().startsWith ("ParseError at [row,col]:[2,"));
        assertNotNull (ex.getNestedException ());
      }
      // the reader cannot go on
      assertFalse (aReader.hasNext ());
      try
      {
        aReader.next ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  @Test
  public void testFatalErrorInXmlDeclaration () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      try
      {
        aFactory.createXMLStreamReader (new NonBlockingStringReader ("<?xml version='1.0' encoding='&'?><a/>"));
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertEquals (1, ex.getLocation ().getLineNumber ());
      }
    }
  }

  @Test
  public void testValidation () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ELEMENT a (b)><!ELEMENT b EMPTY>]><a><c/></a>";
    for (final XMLInputFactory aFactory : factories ())
    {
      // not validating: no validity errors
      assertEquals (list ("SD",
                          "DTD:<!DOCTYPE a [<!ELEMENT a (b)><!ELEMENT b EMPTY>]>",
                          "SE:a",
                          "SE:c",
                          "EE:c",
                          "EE:a",
                          "ED"), events (aFactory, sXml));

      aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.TRUE);
      // without reporter, the first validity error is thrown
      try
      {
        events (aFactory, sXml);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertNotNull (ex.getLocation ());
      }

      // with a reporter, the validity errors go there and the parse goes on
      final List <String> aReports = new ArrayList <> ();
      aFactory.setXMLReporter ((sMsg, sType, aInfo, aLoc) -> {
        assertNotNull (aLoc);
        aReports.add (sType + ":" + sMsg);
      });
      assertEquals (7, events (aFactory, sXml).size ());
      assertFalse (aReports.isEmpty ());
      for (final String s : aReports)
        assertTrue (s, s.startsWith ("ERROR:"));

      // a reporter that throws ends the parse with its exception
      final XMLStreamException aOwn = new XMLStreamException ("stop");
      aFactory.setXMLReporter ((sMsg, sType, aInfo, aLoc) -> { throw aOwn; });
      try
      {
        events (aFactory, sXml);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertSame (aOwn, ex);
      }
    }
  }

  @Test
  public void testReaderProperties () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.TRUE);
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a/>"));
      // the reader keeps the configuration it was created with
      aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.FALSE);
      assertEquals (Boolean.TRUE, aReader.getProperty (XMLInputFactory.IS_COALESCING));
      assertEquals (Boolean.TRUE, aReader.getProperty (XMLInputFactory.IS_NAMESPACE_AWARE));
      assertEquals (Boolean.FALSE, aReader.getProperty (XMLInputFactory.IS_VALIDATING));
      assertEquals (Boolean.TRUE, aReader.getProperty (XMLInputFactory.SUPPORT_DTD));
      assertNull (aReader.getProperty ("urn:unknown"));
      try
      {
        aReader.getProperty (null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  @Test
  public void testClose () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><b/></a>"));
      aReader.next ();
      aReader.close ();
      assertFalse (aReader.hasNext ());
      // closing twice is fine
      aReader.close ();
      try
      {
        aReader.next ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testToString () throws Exception
  {
    final XMLStreamReader aReader = new PhXmlXMLInputFactory ().createXMLStreamReader (new NonBlockingStringReader ("<a/>"));
    assertTrue (aReader.toString ().contains ("START_DOCUMENT"));
    assertEquals ("ENTITY_REFERENCE", PhXmlXMLStreamReader.getEventTypeName (XMLStreamConstants.ENTITY_REFERENCE));
    assertEquals ("99", PhXmlXMLStreamReader.getEventTypeName (99));
    aReader.close ();
  }

  @Test
  public void testWarningsGoToReporter () throws Exception
  {
    // a second declaration of an entity is no error; the first one is binding (XML 1.0 section 4.2)
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'x'><!ENTITY e 'y'>]><a>&e;</a>";
    for (final XMLInputFactory aFactory : factories ())
    {
      // without reporter the warning is dropped
      assertEquals (list ("SD", "DTD:<!DOCTYPE a [<!ENTITY e 'x'><!ENTITY e 'y'>]>", "SE:a", "C:x", "EE:a", "ED"),
                    events (aFactory, sXml));

      final List <String> aReports = new ArrayList <> ();
      aFactory.setXMLReporter ((sMsg, sType, aInfo, aLoc) -> aReports.add (sType));
      assertEquals (6, events (aFactory, sXml).size ());
      assertEquals (list ("WARNING"), aReports);
    }
  }

  @Test
  public void testSkippedExternalEntity () throws Exception
  {
    // not replacing and no external entities: the text of the reference is the absolute system ID,
    // as with the JDK
    final String sXml = "<!DOCTYPE a [<!ENTITY ext SYSTEM 'ext.xml'>]><a>&ext;</a>";
    final List <XMLInputFactory> aFactories = new ArrayList <> (factories ());
    aFactories.add (XMLInputFactory.newDefaultFactory ());
    for (final XMLInputFactory aFactory : aFactories)
    {
      aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
      aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
      final XMLStreamReader aReader = aFactory.createXMLStreamReader ("file:/dir/doc.xml", new NonBlockingStringReader (sXml));
      assertEquals (XMLStreamConstants.DTD, aReader.next ());
      aReader.nextTag ();
      assertEquals (XMLStreamConstants.ENTITY_REFERENCE, aReader.next ());
      assertEquals ("ext", aReader.getLocalName ());
      assertEquals ("file:/dir/ext.xml", aReader.getText ());
      aReader.close ();
    }
  }

  @Test
  public void testRequireNamespaceMismatch () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<p:a xmlns:p='urn:1'><b/></p:a>"));
      aReader.nextTag ();
      aReader.require (XMLStreamConstants.START_ELEMENT, "urn:1", "a");
      try
      {
        aReader.require (XMLStreamConstants.START_ELEMENT, "urn:2", null);
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("urn:2"));
      }
      aReader.nextTag ();
      // no namespace is the empty string
      aReader.require (XMLStreamConstants.START_ELEMENT, "", "b");
      try
      {
        aReader.require (XMLStreamConstants.START_ELEMENT, "urn:1", "b");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }

  @Test
  public void testNextTagSkipsWhiteSpaceEvents () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setProperty (PhXmlXMLInputFactory.PROPERTY_REPORT_CDATA_EVENT, Boolean.TRUE);
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a><![CDATA[ \n]]><b/></a>"));
      aReader.nextTag ();
      // a CDATA section of only white space is white space as well
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
      assertEquals ("b", aReader.getLocalName ());
      aReader.close ();

      final XMLStreamReader aReader2 = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_SPACE));
      assertEquals (XMLStreamConstants.DTD, aReader2.next ());
      aReader2.nextTag ();
      // the ignorable white space (SPACE) before b is skipped
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader2.nextTag ());
      assertEquals ("b", aReader2.getLocalName ());
      aReader2.close ();
    }
  }

  @Test
  public void testEventTypeTests () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC_SPACE));
      // DTD
      aReader.next ();
      assertFalse (aReader.isWhiteSpace ());
      aReader.next ();
      assertTrue (aReader.isStartElement ());
      assertFalse (aReader.isCharacters ());
      assertFalse (aReader.isWhiteSpace ());
      assertEquals (XMLStreamConstants.SPACE, aReader.next ());
      // SPACE is white space, but no CHARACTERS event
      assertTrue (aReader.isWhiteSpace ());
      assertFalse (aReader.isCharacters ());
      aReader.close ();

      final XMLStreamReader aReader2 = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a> x</a>"));
      aReader2.nextTag ();
      assertEquals (XMLStreamConstants.CHARACTERS, aReader2.next ());
      assertTrue (aReader2.isCharacters ());
      assertFalse (aReader2.isWhiteSpace ());
      aReader2.close ();
    }
  }

  @Test
  public void testNamespaceURIByPrefix () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a xmlns:p='urn:1'/>"));
      aReader.nextTag ();
      assertEquals ("urn:1", aReader.getNamespaceURI ("p"));
      assertEquals (XMLConstants.XML_NS_URI, aReader.getNamespaceURI (XMLConstants.XML_NS_PREFIX));
      assertEquals (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, aReader.getNamespaceURI (XMLConstants.XMLNS_ATTRIBUTE));
      try
      {
        aReader.getNamespaceURI ((String) null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      while (aReader.hasNext ())
        aReader.next ();
      // at the end, as with the JDK: no bindings but xml and xmlns
      assertNull (aReader.getNamespaceURI ("p"));
      assertEquals (XMLConstants.XML_NS_URI, aReader.getNamespaceURI (XMLConstants.XML_NS_PREFIX));
      aReader.close ();
    }
  }

  @Test
  public void testIndexesOutOfRange () throws Exception
  {
    // as with the JDK: null for an index that does not exist
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<a x='1' xmlns:p='urn:1'><?pi d?>text</a>"));
      aReader.nextTag ();
      for (final int nIndex : new int [] { -1, 5 })
      {
        assertNull (aReader.getAttributeNamespace (nIndex));
        assertNull (aReader.getAttributeLocalName (nIndex));
        assertNull (aReader.getAttributePrefix (nIndex));
        assertNull (aReader.getAttributeType (nIndex));
        assertNull (aReader.getNamespaceURI (nIndex));
      }
      assertEquals ("CDATA", aReader.getAttributeType (0));
      assertEquals ("urn:1", aReader.getNamespaceURI (0));
      try
      {
        aReader.getPIData ();
        fail ();
      }
      catch (final IllegalStateException ex)
      {
        // expected
      }
      assertEquals (XMLStreamConstants.PROCESSING_INSTRUCTION, aReader.next ());
      assertEquals ("d", aReader.getPIData ());
      assertEquals (XMLStreamConstants.CHARACTERS, aReader.next ());
      try
      {
        // the source start is behind the text
        aReader.getTextCharacters (50, new char [10], 0, 2);
        fail ();
      }
      catch (final IndexOutOfBoundsException ex)
      {
        // expected
      }
      aReader.close ();
    }
  }
}
