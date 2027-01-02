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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLEventFactory;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.Attribute;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.Namespace;
import javax.xml.stream.events.StartElement;
import javax.xml.stream.events.XMLEvent;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;

/**
 * Test classes {@link StaxCharacters}, {@link StaxNamespace} and {@link StaxStartElement}: their
 * getters answer as those of the events of the JDK's {@link XMLEventFactory}, and they are written
 * as XML.
 *
 * @author Philip Helger
 */
public final class StaxOwnEventsTest
{
  private static final XMLEventFactory JDK = XMLEventFactory.newDefaultFactory ();

  private static void _assertSameCharacters (final Characters aJdk, final Characters aOwn)
  {
    assertEquals (aJdk.getEventType (), aOwn.getEventType ());
    assertEquals (aJdk.getData (), aOwn.getData ());
    assertEquals (Boolean.valueOf (aJdk.isCData ()), Boolean.valueOf (aOwn.isCData ()));
    assertEquals (Boolean.valueOf (aJdk.isWhiteSpace ()), Boolean.valueOf (aOwn.isWhiteSpace ()));
    assertEquals (Boolean.valueOf (aJdk.isIgnorableWhiteSpace ()), Boolean.valueOf (aOwn.isIgnorableWhiteSpace ()));
    assertEquals (Boolean.valueOf (aJdk.isCharacters ()), Boolean.valueOf (aOwn.isCharacters ()));
  }

  @Test
  public void testCharactersLikeJdk ()
  {
    new PropertyChecker ().forAll (Generators.strings (" \t\r\nx\u00a0<&>]", 0, 8), sData -> {
      _assertSameCharacters (JDK.createCharacters (sData), new StaxCharacters (sData, false, false, null));
      _assertSameCharacters (JDK.createIgnorableSpace (sData), new StaxCharacters (sData, false, true, null));
      _assertSameCharacters (JDK.createCData (sData), new StaxCharacters (sData, true, false, null));
    });
  }

  @Test
  public void testCharactersWritten ()
  {
    assertEquals ("a&lt;b&amp;c&gt;d]]&gt;e&#13;\tf\n", new StaxCharacters ("a<b&c>d]]>e\r\tf\n", false, false, null).toString ());
    assertEquals ("<![CDATA[x<&]]>", new StaxCharacters ("x<&", true, false, null).toString ());
  }

  private static void _assertSameNamespace (final Namespace aJdk, final Namespace aOwn)
  {
    assertEquals (aJdk.getEventType (), aOwn.getEventType ());
    assertEquals (aJdk.getName (), aOwn.getName ());
    assertEquals (aJdk.getValue (), aOwn.getValue ());
    assertEquals (aJdk.getDTDType (), aOwn.getDTDType ());
    assertEquals (Boolean.valueOf (aJdk.isSpecified ()), Boolean.valueOf (aOwn.isSpecified ()));
    assertEquals (aJdk.getPrefix (), aOwn.getPrefix ());
    assertEquals (aJdk.getNamespaceURI (), aOwn.getNamespaceURI ());
    assertEquals (Boolean.valueOf (aJdk.isDefaultNamespaceDeclaration ()),
                  Boolean.valueOf (aOwn.isDefaultNamespaceDeclaration ()));
    assertEquals (Boolean.valueOf (aJdk.isNamespace ()), Boolean.valueOf (aOwn.isNamespace ()));
    assertEquals (Boolean.valueOf (aJdk.isAttribute ()), Boolean.valueOf (aOwn.isAttribute ()));
  }

  @Test
  public void testNamespaceLikeJdk ()
  {
    _assertSameNamespace (JDK.createNamespace ("p", "urn:p"), new StaxNamespace ("p", "urn:p", null));
    _assertSameNamespace (JDK.createNamespace ("urn:d"), new StaxNamespace ("", "urn:d", null));
    _assertSameNamespace (JDK.createNamespace (null), new StaxNamespace ("", null, null));
  }

  @Test
  public void testNamespaceWritten ()
  {
    assertEquals ("xmlns:p=\"urn:p\"", new StaxNamespace ("p", "urn:p", null).toString ());
    assertEquals ("xmlns=\"urn:&quot;&lt;&amp;\"", new StaxNamespace ("", "urn:\"<&", null).toString ());
    assertEquals ("xmlns=\"\"", new StaxNamespace ("", null, null).toString ());
  }

  @Test
  public void testStartElement () throws Exception
  {
    final XMLEventReader aReader = new PhXmlXMLInputFactory ().createXMLEventReader (new NonBlockingStringReader ("<!DOCTYPE p:a [<!ATTLIST p:a d CDATA 'dv'>]>" +
                                                                                                          "<p:a xmlns:p='urn:p' xmlns='urn:d' x='1&#9;2' q:y='&quot;' xmlns:q='urn:q'/>"));
    XMLEvent aEvent = aReader.nextEvent ();
    while (!aEvent.isStartElement ())
      aEvent = aReader.nextEvent ();
    final StartElement aSE = aEvent.asStartElement ();
    assertTrue (aSE instanceof StaxStartElement);
    assertSame (aSE, aSE.asStartElement ());
    assertEquals (XMLStreamConstants.START_ELEMENT, aSE.getEventType ());
    assertEquals (new QName ("urn:p", "a", "p"), aSE.getName ());
    assertEquals ("urn:p", aSE.getNamespaceURI ("p"));
    assertEquals ("urn:q", aSE.getNamespaceURI ("q"));
    assertEquals ("urn:d", aSE.getNamespaceURI (""));
    assertNull (aSE.getNamespaceURI ("z"));
    assertEquals ("urn:q", aSE.getNamespaceContext ().getNamespaceURI ("q"));
    assertEquals ("1\t2", aSE.getAttributeByName (new QName ("x")).getValue ());
    assertEquals ("\"", aSE.getAttributeByName (new QName ("urn:q", "y")).getValue ());
    assertNull (aSE.getAttributeByName (null));
    assertNull (aSE.getAttributeByName (new QName ("z")));
    final List <String> aNames = new ArrayList <> ();
    for (final Iterator <Attribute> it = aSE.getAttributes (); it.hasNext ();)
      aNames.add (it.next ().getName ().toString ());
    // document order, the defaulted attribute last
    assertEquals (List.of ("x", "{urn:q}y", "d"), aNames);
    final List <String> aPrefixes = new ArrayList <> ();
    for (final Iterator <Namespace> it = aSE.getNamespaces (); it.hasNext ();)
      aPrefixes.add (it.next ().getPrefix ());
    assertEquals (List.of ("p", "", "q"), aPrefixes);
    // the defaulted attribute is not written
    assertEquals ("<p:a xmlns:p=\"urn:p\" xmlns=\"urn:d\" xmlns:q=\"urn:q\" x=\"1&#9;2\" q:y=\"&quot;\">", aSE.toString ());
    assertFalse (aSE.isEndElement ());
    aReader.close ();
  }

  @Test
  public void testSystemLiterals ()
  {
    assertEquals ("<!NOTATION n SYSTEM 'a\"b'>", new StaxNotationDeclaration ("n", null, "a\"b").toString ());
    assertEquals ("<!NOTATION n PUBLIC \"p\" \"s\">", new StaxNotationDeclaration ("n", "p", "s").toString ());
    assertEquals ("<!ENTITY e SYSTEM 'a\"b'>", new StaxEntityDeclaration ("e", null, null, "a\"b", null, null).toString ());
  }
}
