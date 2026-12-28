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
package com.helger.xmlparser.jaxp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.sax.PhXmlSAXParserFactory;
import com.helger.xmlparser.stax.PhXmlXMLInputFactory;

/**
 * Checks that the ServiceLoader registration makes ph-xml-parser the JAXP default.
 *
 * @author Philip Helger
 */
public final class JaxpServicesTest
{
  @Test
  public void testDefaults () throws Exception
  {
    final SAXParserFactory aSPF = SAXParserFactory.newInstance ();
    assertTrue (aSPF.getClass ().getName (), aSPF instanceof PhXmlSAXParserFactory);
    final DocumentBuilderFactory aDBF = DocumentBuilderFactory.newInstance ();
    assertTrue (aDBF.getClass ().getName (), aDBF instanceof PhXmlDocumentBuilderFactory);
    aDBF.setNamespaceAware (true);
    final Document aDoc = aDBF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader ("<a xmlns='urn:x'/>")));
    assertEquals ("urn:x", aDoc.getDocumentElement ().getNamespaceURI ());

    final XMLInputFactory aXIF = XMLInputFactory.newInstance ();
    assertTrue (aXIF.getClass ().getName (), aXIF instanceof PhXmlXMLInputFactory);
    final XMLStreamReader aReader = aXIF.createXMLStreamReader (new NonBlockingStringReader ("<a xmlns='urn:x'/>"));
    assertEquals (XMLStreamConstants.START_ELEMENT, aReader.nextTag ());
    assertEquals ("urn:x", aReader.getNamespaceURI ());
    aReader.close ();
  }
}
