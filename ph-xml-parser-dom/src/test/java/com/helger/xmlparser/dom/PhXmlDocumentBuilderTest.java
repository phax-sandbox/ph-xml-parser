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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import javax.xml.parsers.DocumentBuilder;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link PhXmlDocumentBuilder} as the JAXP javadoc of {@link DocumentBuilder} defines it.
 *
 * @author Philip Helger
 */
public final class PhXmlDocumentBuilderTest
{
  @Test
  public void testParseNull () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : new PhXmlDocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                       new PhXmlCompactDocumentBuilderFactory () })
    {
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      // JAXP: IllegalArgumentException when the InputSource is null
      try
      {
        aDB.parse ((InputSource) null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testNewDocumentIsMutable () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : new PhXmlDocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                       new PhXmlCompactDocumentBuilderFactory () })
    {
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      // Even the compact flavour creates new documents that can be changed
      final Document aDoc = aDB.newDocument ();
      assertNull (aDoc.getDocumentElement ());
      assertFalse (aDoc.hasChildNodes ());
      final Element aRoot = aDoc.createElement ("root");
      aDoc.appendChild (aRoot);
      assertSame (aRoot, aDoc.getDocumentElement ());
      assertSame (aDB.getDOMImplementation (), aDoc.getImplementation ());
      assertTrue (aDB.getDOMImplementation ().hasFeature ("Core", "3.0"));
      assertEquals (Node.DOCUMENT_NODE, aDB.getDOMImplementation ().createDocument (null, "x", null).getNodeType ());
    }
  }

  @Test
  public void testResetAndReuse () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : new PhXmlDocumentBuilderFactory [] { new PhXmlFastDocumentBuilderFactory (),
                                                                                       new PhXmlCompactDocumentBuilderFactory () })
    {
      aDBF.setNamespaceAware (true);
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      assertTrue (aDB.isNamespaceAware ());
      assertFalse (aDB.isValidating ());
      assertNull (aDB.getSchema ());
      assertFalse (aDB.isXIncludeAware ());

      // The entity resolver is used for the external DTD subset
      aDB.setEntityResolver ( (sPublicID, sSystemID) -> new InputSource (new NonBlockingStringReader ("<!ENTITY e 'resolved'>")));
      Document aDoc = aDB.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a SYSTEM 'urn:dtd'><a>&e;</a>")));
      assertEquals ("resolved", aDoc.getDocumentElement ().getTextContent ());

      // JAXP: after reset the builder is in the state it was created in, so the resolver is gone
      aDB.reset ();
      assertTrue (aDB.isNamespaceAware ());
      aDoc = aDB.parse (new InputSource (new NonBlockingStringReader ("<a xmlns='urn:x'>t</a>")));
      assertEquals ("urn:x", aDoc.getDocumentElement ().getNamespaceURI ());
      assertNotNull (aDoc.getDocumentElement ().getFirstChild ());
    }
  }
}
