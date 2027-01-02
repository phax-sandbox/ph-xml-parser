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
package com.helger.xmlparser.dom.fast;

import static com.helger.xmlparser.dom.fast.FastDomTestHelper.assertDOMException;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.UserDataHandler;

import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests namespace handling of the fast DOM.
 *
 * @author Philip Helger
 */
public final class FastDomNamespaceTest
{
  private static final String XML_NS = "http://www.w3.org/XML/1998/namespace";
  private static final String XMLNS_NS = "http://www.w3.org/2000/xmlns/";

  @Test
  public void testCreateNSErrors ()
  {
    final Document aDoc = new FastDocument ();
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS (null, "p:a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("", "p:a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("urn:x", "p:"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("urn:x", ":a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("urn:x", "a:b:c"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("urn:x", "xml:a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createAttributeNS ("urn:x", "xmlns"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createAttributeNS ("urn:x", "xmlns:a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createAttributeNS (XMLNS_NS, "a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createAttributeNS (XMLNS_NS, "p:a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createAttributeNS (null, "xmlns"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createAttributeNS ("urn:x", "a b"));

    final Element aXml = aDoc.createElementNS (XML_NS, "xml:a");
    assertEquals ("xml", aXml.getPrefix ());
    final Attr aXmlns = aDoc.createAttributeNS (XMLNS_NS, "xmlns");
    assertNull (aXmlns.getPrefix ());
    assertEquals ("xmlns", aXmlns.getLocalName ());
    final Attr aXmlnsP = aDoc.createAttributeNS (XMLNS_NS, "xmlns:p");
    assertEquals ("xmlns", aXmlnsP.getPrefix ());
    assertEquals ("p", aXmlnsP.getLocalName ());

    final Element aElement = aDoc.createElementNS ("urn:x", "p:local");
    assertEquals ("p:local", aElement.getNodeName ());
    assertEquals ("p:local", aElement.getTagName ());
    assertEquals ("p", aElement.getPrefix ());
    assertEquals ("local", aElement.getLocalName ());
    assertEquals ("urn:x", aElement.getNamespaceURI ());
    final Element aNoNS = aDoc.createElementNS ("", "local");
    assertNull (aNoNS.getNamespaceURI ());
    assertNull (aNoNS.getPrefix ());
    assertEquals ("local", aNoNS.getLocalName ());
  }

  @Test
  public void testNamespaceUnawareNodes () throws Exception
  {
    final Document aDoc = new FastDocument ();
    final Element aElement = aDoc.createElement ("p:a");
    assertNull (aElement.getLocalName ());
    assertNull (aElement.getNamespaceURI ());
    assertNull (aElement.getPrefix ());
    final Attr aAttr = aDoc.createAttribute ("q:b");
    assertNull (aAttr.getLocalName ());
    assertNull (aAttr.getNamespaceURI ());
    assertNull (aAttr.getPrefix ());
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aElement.setPrefix ("x"));

    final FastDocument aParsed = FastDomTestHelper.parse ("<a:r xmlns:a='urn:a' a:x='1'/>",
                                                          new DomBuildOptions ().setNamespaceAware (false));
    final Element aRoot = aParsed.getDocumentElement ();
    assertEquals ("a:r", aRoot.getNodeName ());
    assertNull (aRoot.getLocalName ());
    assertNull (aRoot.getNamespaceURI ());
    assertEquals ("urn:a", aRoot.getAttribute ("xmlns:a"));
    assertNull (aRoot.getAttributeNode ("a:x").getLocalName ());
  }

  @Test
  public void testSetPrefix ()
  {
    final Document aDoc = new FastDocument ();
    final Element aElement = aDoc.createElementNS ("urn:x", "p:a");
    aElement.setPrefix ("q");
    assertEquals ("q:a", aElement.getNodeName ());
    assertEquals ("q", aElement.getPrefix ());
    assertEquals ("a", aElement.getLocalName ());
    aElement.setPrefix (null);
    assertEquals ("a", aElement.getNodeName ());
    assertNull (aElement.getPrefix ());
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aElement.setPrefix ("1"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aElement.setPrefix ("a:b"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aElement.setPrefix ("xml"));
    final Element aNoNS = aDoc.createElementNS (null, "a");
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aNoNS.setPrefix ("p"));

    final Attr aAttr = aDoc.createAttributeNS ("urn:x", "p:b");
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aAttr.setPrefix ("xmlns"));
    aAttr.setPrefix ("r");
    assertEquals ("r:b", aAttr.getName ());
    final Attr aXmlns = aDoc.createAttributeNS (XMLNS_NS, "xmlns");
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aXmlns.setPrefix ("xmlns"));

    // other node types ignore the prefix
    final Node aText = aDoc.createTextNode ("x");
    aText.setPrefix ("p");
    assertNull (aText.getPrefix ());
  }

  @Test
  public void testLookups () throws Exception
  {
    final String sXml = "<root xmlns='urn:default' xmlns:a='urn:a'>" +
                        "<a:child xmlns:b='urn:b' b:attr='v'>" +
                        "<inner xmlns=''>text</inner>" +
                        "<b:x xmlns:a='urn:a2'/>" +
                        "</a:child></root>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml);
    final Element aRoot = aDoc.getDocumentElement ();
    final Element aChild = (Element) aRoot.getFirstChild ();
    final Element aInner = (Element) aChild.getFirstChild ();
    final Element aX = (Element) aChild.getLastChild ();
    final Node aText = aInner.getFirstChild ();
    final Attr aAttr = aChild.getAttributeNodeNS ("urn:b", "attr");

    assertEquals ("urn:default", aRoot.getNamespaceURI ());
    assertEquals ("urn:a", aChild.getNamespaceURI ());
    assertNull (aInner.getNamespaceURI ());
    assertEquals ("urn:b", aX.getNamespaceURI ());

    assertEquals ("urn:default", aRoot.lookupNamespaceURI (null));
    // DOM Level 3 Appendix B.4: only null stands for the default namespace
    assertNull (aRoot.lookupNamespaceURI (""));
    assertEquals ("urn:a", aRoot.lookupNamespaceURI ("a"));
    assertNull (aRoot.lookupNamespaceURI ("b"));
    assertEquals ("urn:b", aChild.lookupNamespaceURI ("b"));
    assertNull (aInner.lookupNamespaceURI (null));
    assertNull (aText.lookupNamespaceURI (null));
    assertEquals ("urn:a", aText.lookupNamespaceURI ("a"));
    assertEquals ("urn:a2", aX.lookupNamespaceURI ("a"));
    assertEquals ("urn:b", aAttr.lookupNamespaceURI ("b"));
    assertEquals ("urn:default", aDoc.lookupNamespaceURI (null));
    assertNull (aDoc.createElement ("x").lookupNamespaceURI ("a"));

    assertEquals ("a", aRoot.lookupPrefix ("urn:a"));
    assertEquals ("a", aChild.lookupPrefix ("urn:a"));
    assertNull (aRoot.lookupPrefix ("urn:default"));
    assertEquals ("b", aInner.lookupPrefix ("urn:b"));
    // urn:a is shadowed by urn:a2 on b:x
    assertNull (aX.lookupPrefix ("urn:a"));
    assertEquals ("a", aX.lookupPrefix ("urn:a2"));
    assertNull (aRoot.lookupPrefix (null));
    assertEquals ("a", aDoc.lookupPrefix ("urn:a"));

    assertTrue (aRoot.isDefaultNamespace ("urn:default"));
    assertFalse (aRoot.isDefaultNamespace ("urn:a"));
    assertTrue (aChild.isDefaultNamespace ("urn:default"));
    assertTrue (aInner.isDefaultNamespace (null));
    assertTrue (aText.isDefaultNamespace (null));
    assertTrue (aDoc.isDefaultNamespace ("urn:default"));
    assertFalse (aDoc.createDocumentFragment ().isDefaultNamespace (null));
  }

  @Test
  public void testGetElementsByTagNameNS () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<r xmlns:a='urn:a'><a:x/><x/><a:y><a:x/></a:y></r>");
    assertEquals (2, aDoc.getElementsByTagNameNS ("urn:a", "x").getLength ());
    assertEquals (3, aDoc.getElementsByTagNameNS ("urn:a", "*").getLength ());
    assertEquals (3, aDoc.getElementsByTagNameNS ("*", "x").getLength ());
    assertEquals (5, aDoc.getElementsByTagNameNS ("*", "*").getLength ());
    assertEquals (1, aDoc.getElementsByTagNameNS (null, "x").getLength ());
    assertEquals (1, aDoc.getElementsByTagNameNS ("", "x").getLength ());
    assertEquals (2, aDoc.getElementsByTagName ("a:x").getLength ());
    assertEquals (5, aDoc.getElementsByTagName ("*").getLength ());
    final NodeList aList = aDoc.getDocumentElement ().getElementsByTagNameNS ("urn:a", "x");
    assertEquals ("a:x", aList.item (0).getNodeName ());
    assertSame (aDoc.getDocumentElement ().getLastChild ().getFirstChild (), aList.item (1));
    assertNull (aList.item (2));
  }

  @Test
  public void testAttributeNS ()
  {
    final Document aDoc = new FastDocument ();
    final Element aElement = aDoc.createElementNS ("urn:e", "e");
    aElement.setAttributeNS ("urn:a", "p:attr", "1");
    aElement.setAttributeNS ("urn:a", "q:attr", "2");
    assertEquals (1, aElement.getAttributes ().getLength ());
    final Attr aAttr = aElement.getAttributeNodeNS ("urn:a", "attr");
    assertEquals ("q:attr", aAttr.getName ());
    assertEquals ("2", aAttr.getValue ());
    assertEquals ("2", aElement.getAttributeNS ("urn:a", "attr"));
    assertEquals ("", aElement.getAttributeNS ("urn:b", "attr"));
    assertTrue (aElement.hasAttributeNS ("urn:a", "attr"));
    aElement.setAttributeNS (null, "attr", "3");
    assertEquals (2, aElement.getAttributes ().getLength ());
    assertEquals ("3", aElement.getAttributeNS ("", "attr"));
    aElement.removeAttributeNS ("urn:a", "attr");
    assertFalse (aElement.hasAttributeNS ("urn:a", "attr"));
    assertEquals (1, aElement.getAttributes ().getLength ());

    final Attr aNew = aDoc.createAttributeNS ("urn:z", "z:n");
    assertNull (aElement.getAttributes ().setNamedItemNS (aNew));
    assertSame (aNew, aElement.getAttributes ().getNamedItemNS ("urn:z", "n"));
    assertSame (aNew, aElement.getAttributes ().removeNamedItemNS ("urn:z", "n"));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aElement.getAttributes ().removeNamedItemNS ("urn:z", "n"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aElement.setAttributeNS (null, "p:x", "v"));
  }

  @Test
  public void testRenameNode ()
  {
    final FastDocument aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    final List <String> aEvents = new ArrayList <> ();
    final UserDataHandler aHandler = (nOperation, sKey, aData, aSrc, aDst) -> aEvents.add (nOperation +
                                                                                           ":" +
                                                                                           sKey +
                                                                                           ":" +
                                                                                           (aSrc == aDst));
    aRoot.setUserData ("k", "v", aHandler);
    final Node aRenamed = aDoc.renameNode (aRoot, "urn:x", "p:newRoot");
    assertSame (aRoot, aRenamed);
    assertEquals ("p:newRoot", aRoot.getNodeName ());
    assertEquals ("urn:x", aRoot.getNamespaceURI ());
    assertEquals ("newRoot", aRoot.getLocalName ());
    assertEquals (List.of (UserDataHandler.NODE_RENAMED + ":k:true"), aEvents);
    assertSame (aRoot, aDoc.getElementsByTagNameNS ("urn:x", "newRoot").item (0));

    aRoot.setAttribute ("a", "1");
    final Attr aAttr = aRoot.getAttributeNode ("a");
    aDoc.renameNode (aAttr, "urn:y", "y:b");
    assertSame (aRoot, aAttr.getOwnerElement ());
    assertEquals ("1", aRoot.getAttributeNS ("urn:y", "b"));
    assertFalse (aRoot.hasAttribute ("a"));

    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aDoc.renameNode (aDoc.createTextNode ("x"), null, "a"));
    assertDOMException (DOMException.WRONG_DOCUMENT_ERR,
                        () -> aDoc.renameNode (new FastDocument ().createElement ("x"), null, "a"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.renameNode (aRoot, null, "p:a"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.renameNode (aRoot, null, "1"));
  }

  @Test
  public void testNormalizeDocumentNamespaces () throws Exception
  {
    final FastDocument aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElementNS ("urn:r", "p:root");
    aDoc.appendChild (aRoot);
    final Element aChild = aDoc.createElementNS ("urn:c", "child");
    aRoot.appendChild (aChild);
    aChild.setAttributeNS ("urn:attr", "q:a", "v");
    aDoc.normalizeDocument ();
    assertEquals ("urn:r", aRoot.getAttributeNS (XMLNS_NS, "p"));
    assertEquals ("urn:c", aChild.getAttributeNS (XMLNS_NS, "xmlns"));
    assertEquals ("urn:attr", aChild.getAttributeNS (XMLNS_NS, "q"));
    assertEquals ("urn:c", aChild.lookupNamespaceURI (null));

    // remove namespace declarations
    aDoc.getDomConfig ().setParameter ("namespace-declarations", Boolean.FALSE);
    aDoc.normalizeDocument ();
    assertFalse (aRoot.hasAttributes ());
    assertEquals (1, aChild.getAttributes ().getLength ());
    assertNotNull (aChild.getAttributeNodeNS ("urn:attr", "a"));
  }
}
