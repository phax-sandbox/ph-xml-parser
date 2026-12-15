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

import org.junit.Ignore;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Entity;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests live lists, IDs, default attributes, the DOM configuration and the DOM implementation of
 * the fast DOM.
 *
 * @author Philip Helger
 */
public final class FastDomDocumentTest
{
  @Test
  public void testLiveElementList ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    final NodeList aItems = aDoc.getElementsByTagName ("item");
    final NodeList aAll = aRoot.getElementsByTagName ("*");
    assertEquals (0, aItems.getLength ());
    assertEquals (0, aAll.getLength ());
    final Element aItem1 = aDoc.createElement ("item");
    aRoot.appendChild (aItem1);
    assertEquals (1, aItems.getLength ());
    assertSame (aItem1, aItems.item (0));
    final Element aGroup = aDoc.createElement ("group");
    aRoot.insertBefore (aGroup, aItem1);
    final Element aItem2 = aDoc.createElement ("item");
    aGroup.appendChild (aItem2);
    // document order
    assertSame (aItem2, aItems.item (0));
    assertSame (aItem1, aItems.item (1));
    assertNull (aItems.item (2));
    assertEquals (3, aAll.getLength ());
    aRoot.removeChild (aGroup);
    assertEquals (1, aItems.getLength ());
    assertEquals (1, aAll.getLength ());
    // renaming is visible as well
    ((FastDocument) aDoc).renameNode (aItem1, null, "other");
    assertEquals (0, aItems.getLength ());
    assertEquals (1, aDoc.getElementsByTagName ("other").getLength ());
  }

  @Test
  public void testGetElementById () throws Exception
  {
    final String sXml = "<!DOCTYPE r [<!ATTLIST e id ID #IMPLIED>]><r><e id='a'/><e id='b'><e id='c'/></e><x id='d'/></r>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml);
    final Element aA = aDoc.getElementById ("a");
    assertNotNull (aA);
    assertEquals ("e", aA.getTagName ());
    assertTrue (aA.getAttributeNode ("id").isId ());
    assertEquals ("ID", aA.getAttributeNode ("id").getSchemaTypeInfo ().getTypeName ());
    assertEquals (FastTypeInfo.DTD_TYPE_NAMESPACE, aA.getAttributeNode ("id").getSchemaTypeInfo ().getTypeNamespace ());
    assertNotNull (aDoc.getElementById ("c"));
    // not declared as ID
    assertNull (aDoc.getElementById ("d"));
    assertNull (aDoc.getElementById (null));
    final Element aX = (Element) aDoc.getDocumentElement ().getLastChild ();
    assertFalse (aX.getAttributeNode ("id").isId ());
    aX.setIdAttribute ("id", true);
    assertSame (aX, aDoc.getElementById ("d"));
    aX.setIdAttributeNode (aX.getAttributeNode ("id"), false);
    assertNull (aDoc.getElementById ("d"));
    // value changes are visible
    aA.setAttribute ("id", "a2");
    assertNull (aDoc.getElementById ("a"));
    assertSame (aA, aDoc.getElementById ("a2"));
    // detached elements are not found
    aDoc.getDocumentElement ().removeChild (aA);
    assertNull (aDoc.getElementById ("a2"));

    final Element aNS = aDoc.createElementNS ("urn:x", "p:n");
    aDoc.getDocumentElement ().appendChild (aNS);
    aNS.setAttributeNS ("urn:y", "q:key", "k1");
    aNS.setIdAttributeNS ("urn:y", "key", true);
    assertSame (aNS, aDoc.getElementById ("k1"));
  }

  @Test
  public void testDefaultAttributes () throws Exception
  {
    final String sXml = "<!DOCTYPE r [<!ATTLIST e def CDATA 'dv' fixed CDATA #FIXED 'fv' xml:lang CDATA 'en'>]>" +
                        "<r><e def='given'/><e/></r>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml);
    final Element aE1 = (Element) aDoc.getDocumentElement ().getFirstChild ();
    final Element aE2 = (Element) aE1.getNextSibling ();
    assertTrue (aE1.getAttributeNode ("def").getSpecified ());
    assertFalse (aE2.getAttributeNode ("def").getSpecified ());
    assertEquals ("dv", aE2.getAttribute ("def"));
    assertEquals ("en", aE2.getAttributeNS ("http://www.w3.org/XML/1998/namespace", "lang"));

    // removing restores the default
    aE1.removeAttribute ("def");
    assertTrue (aE1.hasAttribute ("def"));
    assertEquals ("dv", aE1.getAttribute ("def"));
    assertFalse (aE1.getAttributeNode ("def").getSpecified ());
    final Attr aOld = aE2.getAttributeNode ("fixed");
    assertSame (aOld, aE2.removeAttributeNode (aOld));
    assertEquals ("fv", aE2.getAttribute ("fixed"));
    aE2.removeAttributeNS ("http://www.w3.org/XML/1998/namespace", "lang");
    assertEquals ("en", aE2.getAttributeNode ("xml:lang").getValue ());
    assertEquals ("http://www.w3.org/XML/1998/namespace", aE2.getAttributeNode ("xml:lang").getNamespaceURI ());
    aE2.getAttributes ().removeNamedItem ("def");
    assertEquals ("dv", aE2.getAttribute ("def"));
    // undeclared attributes are just removed
    aE2.setAttribute ("other", "x");
    aE2.removeAttribute ("other");
    assertFalse (aE2.hasAttribute ("other"));
    // changing a default makes it specified
    aE2.getAttributeNode ("def").setValue ("changed");
    assertTrue (aE2.getAttributeNode ("def").getSpecified ());

    // new elements get the defaults
    final Element aNew = aDoc.createElement ("e");
    assertEquals (3, aNew.getAttributes ().getLength ());
    assertFalse (aNew.getAttributeNode ("fixed").getSpecified ());
    final Element aNewNS = aDoc.createElementNS (null, "e");
    assertEquals ("dv", aNewNS.getAttributeNS (null, "def"));
    assertEquals (0, aDoc.createElement ("other").getAttributes ().getLength ());
  }

  @Test
  public void testDomConfiguration () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<!DOCTYPE r [<!ENTITY e 'ent<b/>'>]>" +
                                                       "<r><!--c--><![CDATA[cd]]>text&e;</r>",
                                                       new DomBuildOptions ().setNamespaceAware (true)
                                                                             .setExpandEntityReferences (false));
    final DOMConfiguration aCfg = aDoc.getDomConfig ();
    assertSame (aCfg, aDoc.getDomConfig ());
    assertEquals (Boolean.TRUE, aCfg.getParameter ("comments"));
    assertEquals (Boolean.TRUE, aCfg.getParameter ("COMMENTS"));
    assertEquals (Boolean.FALSE, aCfg.getParameter ("infoset"));
    assertTrue (aCfg.canSetParameter ("comments", Boolean.FALSE));
    assertFalse (aCfg.canSetParameter ("validate", Boolean.TRUE));
    assertTrue (aCfg.canSetParameter ("validate", Boolean.FALSE));
    assertFalse (aCfg.canSetParameter ("unknown", Boolean.FALSE));
    assertFalse (aCfg.canSetParameter ("comments", "yes"));
    assertTrue (aCfg.getParameterNames ().contains ("well-formed"));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.setParameter ("unknown", Boolean.TRUE));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.getParameter ("unknown"));
    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aCfg.setParameter ("canonical-form", Boolean.TRUE));
    assertDOMException (DOMException.TYPE_MISMATCH_ERR, () -> aCfg.setParameter ("comments", "no"));
    assertDOMException (DOMException.TYPE_MISMATCH_ERR, () -> aCfg.setParameter ("error-handler", "no"));

    aCfg.setParameter ("infoset", Boolean.TRUE);
    assertEquals (Boolean.TRUE, aCfg.getParameter ("infoset"));
    assertEquals (Boolean.FALSE, aCfg.getParameter ("cdata-sections"));
    assertEquals (Boolean.FALSE, aCfg.getParameter ("entities"));
    aCfg.setParameter ("comments", Boolean.FALSE);
    assertEquals (Boolean.FALSE, aCfg.getParameter ("infoset"));
    aDoc.normalizeDocument ();
    final Element aRoot = aDoc.getDocumentElement ();
    // comment removed, CDATA converted and merged, entity reference replaced by its content
    assertEquals (2, aRoot.getChildNodes ().getLength ());
    assertEquals (Node.TEXT_NODE, aRoot.getFirstChild ().getNodeType ());
    assertEquals ("cdtextent", aRoot.getFirstChild ().getNodeValue ());
    assertEquals ("b", aRoot.getLastChild ().getNodeName ());
    // the copied content is writable
    aRoot.getLastChild ().appendChild (aDoc.createTextNode ("x"));
    aCfg.setParameter ("comments", null);
    assertEquals (Boolean.TRUE, aCfg.getParameter ("comments"));
  }

  @Test
  public void testDOMImplementation ()
  {
    final DOMImplementation aImpl = FastDOMImplementation.getInstance ();
    assertTrue (aImpl.hasFeature ("Core", null));
    assertTrue (aImpl.hasFeature ("core", "3.0"));
    assertTrue (aImpl.hasFeature ("XML", "2.0"));
    assertTrue (aImpl.hasFeature ("+XML", ""));
    assertFalse (aImpl.hasFeature ("XML", "4.0"));
    assertFalse (aImpl.hasFeature ("LS", "3.0"));
    assertSame (aImpl, aImpl.getFeature ("Core", "3.0"));
    assertNull (aImpl.getFeature ("Events", "3.0"));

    final DocumentType aDT = aImpl.createDocumentType ("p:root", "pub", "sys");
    assertNull (aDT.getOwnerDocument ());
    assertEquals ("p:root", aDT.getName ());
    assertEquals ("pub", aDT.getPublicId ());
    assertEquals ("sys", aDT.getSystemId ());
    assertNull (aDT.getInternalSubset ());
    assertEquals (0, aDT.getEntities ().getLength ());
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aImpl.createDocumentType ("p:", null, null));

    final Document aDoc = aImpl.createDocument ("urn:x", "p:root", aDT);
    assertSame (aDT, aDoc.getDoctype ());
    assertSame (aDoc, aDT.getOwnerDocument ());
    assertSame (aDT, aDoc.getFirstChild ());
    assertEquals ("urn:x", aDoc.getDocumentElement ().getNamespaceURI ());
    assertSame (aImpl, aDoc.getImplementation ());
    // the document type is in use now
    assertDOMException (DOMException.WRONG_DOCUMENT_ERR, () -> aImpl.createDocument (null, "r", aDT));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aImpl.createDocument ("urn:x", null, null));
    final Document aEmpty = aImpl.createDocument (null, null, null);
    assertNull (aEmpty.getDocumentElement ());

    assertTrue (aDoc.isSupported ("XML", "3.0"));
    assertSame (aDoc, aDoc.getFeature ("Core", null));
    assertNull (aDoc.getFeature ("HTML", null));
  }

  @Test
  public void testDocumentProperties () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<?xml version='1.0' encoding='UTF-8' standalone='yes'?><r/>");
    assertEquals ("1.0", aDoc.getXmlVersion ());
    assertTrue (aDoc.getXmlStandalone ());
    assertEquals ("UTF-8", aDoc.getXmlEncoding ());
    assertNull (aDoc.getDocumentURI ());
    aDoc.setDocumentURI ("http://example.org/dir/doc.xml");
    assertEquals ("http://example.org/dir/doc.xml", aDoc.getBaseURI ());
    aDoc.setXmlVersion ("1.1");
    assertEquals ("1.1", aDoc.getXmlVersion ());
    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aDoc.setXmlVersion ("2.0"));
    aDoc.setXmlStandalone (false);
    assertFalse (aDoc.getXmlStandalone ());

    final FastDocument aNoDecl = FastDomTestHelper.parse ("<r/>");
    assertEquals ("1.0", aNoDecl.getXmlVersion ());
    assertNull (aNoDecl.getXmlEncoding ());
    assertFalse (aNoDecl.getXmlStandalone ());
  }

  @Test
  public void testBaseURI () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<r xml:base='sub/'><a xml:base='x/y.xml'><?pi?>t</a><b xml:base='http://other.org/'/><c/></r>");
    aDoc.setDocumentURI ("http://example.org/dir/doc.xml");
    final Element aRoot = aDoc.getDocumentElement ();
    final Element aA = (Element) aRoot.getFirstChild ();
    assertEquals ("http://example.org/dir/sub/", aRoot.getBaseURI ());
    assertEquals ("http://example.org/dir/sub/x/y.xml", aA.getBaseURI ());
    assertEquals ("http://example.org/dir/sub/x/y.xml", aA.getFirstChild ().getBaseURI ());
    assertEquals ("http://other.org/", aA.getNextSibling ().getBaseURI ());
    assertEquals ("http://example.org/dir/sub/", aRoot.getLastChild ().getBaseURI ());
    assertNull (aA.getLastChild ().getBaseURI ());
    assertNull (aRoot.getAttributeNode ("xml:base").getBaseURI ());
  }

  @Test
  @Ignore ("FastUriHelper resolves xml:base by RFC 2396 (java.net.URI), not RFC 3986")
  public void testBaseURIResolvedByRfc3986 () throws Exception
  {
    // RFC 3986 section 5.4.1: normal examples that RFC 2396 (java.net.URI) resolves differently
    final FastDocument aDoc = FastDomTestHelper.parse ("<r><e xml:base=''/><e xml:base='?y'/><e xml:base='../../../g'/></r>");
    aDoc.setDocumentURI ("http://a/b/c/d;p?q");
    final NodeList aList = aDoc.getElementsByTagName ("e");
    assertEquals ("http://a/b/c/d;p?q", aList.item (0).getBaseURI ());
    assertEquals ("http://a/b/c/d;p?y", aList.item (1).getBaseURI ());
    assertEquals ("http://a/g", aList.item (2).getBaseURI ());
  }

  @Test
  public void testNodeNamesAndTypes () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<!DOCTYPE r [<!NOTATION n SYSTEM 's'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><r/>");
    assertEquals ("#document", aDoc.getNodeName ());
    assertEquals ("#document-fragment", aDoc.createDocumentFragment ().getNodeName ());
    assertEquals ("#text", aDoc.createTextNode ("x").getNodeName ());
    assertEquals ("#cdata-section", aDoc.createCDATASection ("x").getNodeName ());
    assertEquals ("#comment", aDoc.createComment ("x").getNodeName ());
    final DocumentType aDT = aDoc.getDoctype ();
    assertEquals ("r", aDT.getNodeName ());
    assertNull (aDT.getNodeValue ());
    assertNull (aDT.getTextContent ());
    final Node aNotation = aDT.getNotations ().getNamedItem ("n");
    assertEquals (Node.NOTATION_NODE, aNotation.getNodeType ());
    assertNull (aNotation.getParentNode ());
    final Entity aEntity = (Entity) aDT.getEntities ().item (0);
    assertEquals ("n", aEntity.getNotationName ());
    assertEquals ("u.bin", aEntity.getSystemId ());
    assertNull (aEntity.getXmlVersion ());
    assertNull (aDT.getEntities ().getNamedItemNS (null, "u"));
  }
}
