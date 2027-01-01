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
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxNamespaceContext}: the rules of {@link NamespaceContext} for xml and xmlns,
 * hidden bindings and <code>null</code> arguments; an unbound prefix gives <code>null</code> as
 * with the JDK's reader.
 *
 * @author Philip Helger
 */
public final class StaxNamespaceContextTest
{
  private static final String DOC = "<a xmlns='urn:d' xmlns:p='urn:1' xmlns:q='urn:1'><b xmlns:p='urn:2'><c/></b></a>";

  /**
   * @return A reader of the document on the element <code>c</code>
   */
  @NonNull
  private static XMLStreamReader _moveToC (@NonNull final XMLInputFactory aFactory) throws XMLStreamException
  {
    final XMLStreamReader ret = aFactory.createXMLStreamReader (new NonBlockingStringReader (DOC));
    while (!(ret.isStartElement () && ret.getLocalName ().equals ("c")))
      ret.next ();
    return ret;
  }

  /**
   * @return The namespace context of the reader on the element <code>c</code>
   */
  @NonNull
  private static NamespaceContext _getContextOfC (@NonNull final XMLInputFactory aFactory) throws XMLStreamException
  {
    final XMLStreamReader aReader = _moveToC (aFactory);
    // a snapshot: valid after the reader moved on
    final NamespaceContext ret = aReader.getNamespaceContext ();
    while (aReader.hasNext ())
      aReader.next ();
    aReader.close ();
    return ret;
  }

  @NonNull
  private static List <String> _list (@NonNull final Iterator <String> aIt)
  {
    final List <String> ret = new ArrayList <> ();
    aIt.forEachRemaining (ret::add);
    return ret;
  }

  @Test
  public void testSameAsJdk () throws Exception
  {
    // the JDK's context is a live view, so compare while both readers are on c
    final XMLStreamReader aJdkReader = _moveToC (XMLInputFactory.newDefaultFactory ());
    final NamespaceContext aJdk = aJdkReader.getNamespaceContext ();
    for (final XMLInputFactory aFactory : factories ())
    {
      final XMLStreamReader aReader = _moveToC (aFactory);
      final NamespaceContext aCtx = aReader.getNamespaceContext ();
      // not "" and urn:d: for the default namespace the JDK gives null, NamespaceContext says the URI
      // and "" (checked in testHiddenBindings)
      for (final String sPrefix : new String [] { "p", "q", "x", XMLConstants.XML_NS_PREFIX, XMLConstants.XMLNS_ATTRIBUTE })
        assertEquals (sPrefix, aJdk.getNamespaceURI (sPrefix), aCtx.getNamespaceURI (sPrefix));
      for (final String sURI : new String [] { "urn:1",
                                               "urn:2",
                                               "urn:x",
                                               XMLConstants.XML_NS_URI,
                                               XMLConstants.XMLNS_ATTRIBUTE_NS_URI })
        assertEquals (sURI, aJdk.getPrefix (sURI), aCtx.getPrefix (sURI));
      aReader.close ();
    }
    aJdkReader.close ();
  }

  @Test
  public void testFixedBindings () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final NamespaceContext aCtx = _getContextOfC (aFactory);
      // NamespaceContext: xml and xmlns are always bound to their fixed URIs
      assertEquals (XMLConstants.XML_NS_URI, aCtx.getNamespaceURI (XMLConstants.XML_NS_PREFIX));
      assertEquals (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, aCtx.getNamespaceURI (XMLConstants.XMLNS_ATTRIBUTE));
      assertEquals (XMLConstants.XML_NS_PREFIX, aCtx.getPrefix (XMLConstants.XML_NS_URI));
      assertEquals (XMLConstants.XMLNS_ATTRIBUTE, aCtx.getPrefix (XMLConstants.XMLNS_ATTRIBUTE_NS_URI));
      assertEquals (List.of (XMLConstants.XML_NS_PREFIX), _list (aCtx.getPrefixes (XMLConstants.XML_NS_URI)));
      assertEquals (List.of (XMLConstants.XMLNS_ATTRIBUTE), _list (aCtx.getPrefixes (XMLConstants.XMLNS_ATTRIBUTE_NS_URI)));
    }
  }

  @Test
  public void testHiddenBindings () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      final NamespaceContext aCtx = _getContextOfC (aFactory);
      assertEquals ("urn:d", aCtx.getNamespaceURI (XMLConstants.DEFAULT_NS_PREFIX));
      assertEquals (XMLConstants.DEFAULT_NS_PREFIX, aCtx.getPrefix ("urn:d"));
      // the inner p hides the outer one: urn:1 is only bound to q
      assertEquals ("urn:2", aCtx.getNamespaceURI ("p"));
      assertEquals (List.of ("q"), _list (aCtx.getPrefixes ("urn:1")));
      assertEquals (List.of ("p"), _list (aCtx.getPrefixes ("urn:2")));
      assertFalse (aCtx.getPrefixes ("urn:unbound").hasNext ());
      assertNull (aCtx.getPrefix ("urn:unbound"));
      // the empty URI (no namespace) has no prefix
      assertFalse (aCtx.getPrefixes (XMLConstants.NULL_NS_URI).hasNext ());
    }
  }

  @Test
  public void testEmptyContext ()
  {
    final NamespaceContext aCtx = StaxNamespaceContext.EMPTY;
    assertNull (aCtx.getNamespaceURI ("p"));
    assertNull (aCtx.getNamespaceURI (XMLConstants.DEFAULT_NS_PREFIX));
    assertEquals (XMLConstants.XML_NS_URI, aCtx.getNamespaceURI (XMLConstants.XML_NS_PREFIX));
    assertNull (aCtx.getPrefix ("urn:1"));
  }

  @Test
  public void testNullArguments () throws Exception
  {
    final NamespaceContext aCtx = _getContextOfC (new PhXmlXMLInputFactory ());
    // NamespaceContext: IllegalArgumentException for null
    try
    {
      aCtx.getNamespaceURI (null);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    try
    {
      aCtx.getPrefix (null);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    try
    {
      aCtx.getPrefixes (null);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
  }
}
