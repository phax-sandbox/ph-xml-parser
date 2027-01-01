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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * XML 1.1 on the StAX reader: the factory property {@link PhXmlXMLReader#FEATURE_XML11}, the
 * version, line ends and the undeclaration of prefixes.
 *
 * @author Philip Helger
 */
public final class Xml11StaxTest
{
  private static final String DOC = "<?xml version='1.1'?><a>x\u0085y\u2028z</a>";

  @Test
  public void testProperty () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      assertTrue (aFactory.isPropertySupported (PhXmlXMLReader.FEATURE_XML11));
      assertEquals (Boolean.TRUE, aFactory.getProperty (PhXmlXMLReader.FEATURE_XML11));
      assertEquals (list ("SD", "SE:a", "C:x\ny\nz", "EE:a", "ED"), events (aFactory, DOC));
      // switched off: parsed as XML 1.0
      aFactory.setProperty (PhXmlXMLReader.FEATURE_XML11, "false");
      assertEquals (Boolean.FALSE, aFactory.getProperty (PhXmlXMLReader.FEATURE_XML11));
      assertEquals (list ("SD", "SE:a", "C:x\u0085y\u2028z", "EE:a", "ED"), events (aFactory, DOC));
      aFactory.setProperty (PhXmlXMLReader.FEATURE_XML11, Boolean.TRUE);
      assertEquals (list ("SD", "SE:a", "C:x\ny\nz", "EE:a", "ED"), events (aFactory, DOC));
      try
      {
        aFactory.setProperty (PhXmlXMLReader.FEATURE_XML11, "maybe");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testVersionAndRestrictedCharacters () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<?xml version='1.1'?><a>&#x1;</a>"));
      assertEquals ("1.1", aReader.getVersion ());
      aReader.next ();
      aReader.next ();
      assertEquals ("\u0001", aReader.getText ());
      aReader.close ();
      try
      {
        events (aFactory, "<?xml version='1.1'?><a>\u0080</a>");
        fail ();
      }
      catch (final XMLStreamException ex)
      {
        // expected: a restricted character only as a character reference
      }
    }
  }

  @Test
  public void testPrefixUndeclaration () throws Exception
  {
    for (final PhXmlXMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader ("<?xml version='1.1'?><a xmlns:p='urn:p'><b xmlns:p=''/></a>"));
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals ("urn:p", aReader.getNamespaceURI ("p"));
      assertEquals (XMLStreamConstants.START_ELEMENT, aReader.next ());
      assertEquals (1, aReader.getNamespaceCount ());
      assertEquals ("p", aReader.getNamespacePrefix (0));
      assertNull (aReader.getNamespaceURI (0));
      assertNull (aReader.getNamespaceURI ("p"));
      assertNull (aReader.getNamespaceContext ().getNamespaceURI ("p"));
      assertNull (aReader.getNamespaceContext ().getPrefix ("urn:p"));
      aReader.close ();
    }
  }
}
