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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * XML 1.1 with the DOM factories: version, line ends, prefix undeclaration and the feature
 * {@link PhXmlXMLReader#FEATURE_XML11}.
 *
 * @author Philip Helger
 */
public final class Xml11DomTest
{
  private static final byte [] DOC = "<?xml version='1.1'?><a xmlns:p='urn:p'>x\u0085y<b xmlns:p=''>&#x1;</b></a>".getBytes (StandardCharsets.UTF_8);

  @Test
  public void testXml11 () throws Exception
  {
    for (final DocumentBuilderFactory aFactory : new DocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                 new PhXmlCompactDocumentBuilderFactory () })
    {
      aFactory.setNamespaceAware (true);
      assertTrue (aFactory.getFeature (PhXmlXMLReader.FEATURE_XML11));
      final Document aDoc = aFactory.newDocumentBuilder ().parse (new NonBlockingByteArrayInputStream (DOC));
      assertEquals ("1.1", aDoc.getXmlVersion ());
      final Element aRoot = aDoc.getDocumentElement ();
      assertEquals ("x\ny", aRoot.getFirstChild ().getNodeValue ());
      final Element aB = (Element) aRoot.getLastChild ();
      assertEquals ("\u0001", aB.getTextContent ());
      assertEquals ("urn:p", aRoot.lookupNamespaceURI ("p"));
      assertNull (aB.lookupNamespaceURI ("p"));
      assertTrue (aB.hasAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "p"));
      assertEquals ("", aB.getAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "p"));
    }
  }

  @Test
  public void testFeatureOff () throws Exception
  {
    final byte [] aXml = "<?xml version='1.1'?><a>x\u0085y</a>".getBytes (StandardCharsets.UTF_8);
    for (final DocumentBuilderFactory aFactory : new DocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                 new PhXmlCompactDocumentBuilderFactory () })
    {
      aFactory.setFeature (PhXmlXMLReader.FEATURE_XML11, false);
      assertFalse (aFactory.getFeature (PhXmlXMLReader.FEATURE_XML11));
      final Document aDoc = aFactory.newDocumentBuilder ().parse (new NonBlockingByteArrayInputStream (aXml));
      // parsed as XML 1.0, the version is still reported as written
      assertEquals ("1.1", aDoc.getXmlVersion ());
      assertEquals ("x\u0085y", aDoc.getDocumentElement ().getTextContent ());
    }
  }
}
