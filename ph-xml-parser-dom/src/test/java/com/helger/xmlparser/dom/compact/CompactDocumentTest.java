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
package com.helger.xmlparser.dom.compact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.StringReader;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;

import com.helger.xmlparser.dom.PhXmlCompactDocumentBuilderFactory;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;

/**
 * Tests of the read-only compact DOM.
 *
 * @author Philip Helger
 */
public final class CompactDocumentTest
{
  @NonNull
  private static Document _parse (@NonNull final String s) throws Exception
  {
    final PhXmlDocumentBuilderFactory aDBF = new PhXmlCompactDocumentBuilderFactory ();
    aDBF.setNamespaceAware (true);
    return aDBF.newDocumentBuilder ().parse (new InputSource (new StringReader (s)));
  }

  private static void _assertReadOnly (@NonNull final Runnable r)
  {
    try
    {
      r.run ();
      fail ("Expected a DOMException");
    }
    catch (final DOMException ex)
    {
      assertTrue (ex.code == DOMException.NO_MODIFICATION_ALLOWED_ERR || ex.code == DOMException.NOT_SUPPORTED_ERR);
    }
  }

  @Test
  public void testReadOnly () throws Exception
  {
    final Document aDoc = _parse ("<a x='1'>t<b/></a>");
    assertTrue (aDoc instanceof CompactDocument);
    final Element aRoot = aDoc.getDocumentElement ();
    _assertReadOnly ( () -> aRoot.setAttribute ("y", "2"));
    _assertReadOnly ( () -> aRoot.appendChild (aRoot.getFirstChild ()));
    _assertReadOnly ( () -> aRoot.removeChild (aRoot.getFirstChild ()));
    _assertReadOnly ( () -> aRoot.setTextContent ("x"));
    _assertReadOnly ( () -> ((Text) aRoot.getFirstChild ()).setData ("x"));
    _assertReadOnly ( () -> aRoot.getAttributeNode ("x").setValue ("2"));
    _assertReadOnly ( () -> aDoc.createElement ("c"));
    _assertReadOnly ( () -> aRoot.cloneNode (true));
  }

  @Test
  public void testIdentityAndNavigation () throws Exception
  {
    final Document aDoc = _parse ("<?pi d?><a><b id='1'/>text<c><!--x--></c></a>");
    final Element aRoot = aDoc.getDocumentElement ();
    assertSame (aRoot, aDoc.getDocumentElement ());
    final Node aB = aRoot.getFirstChild ();
    assertSame (aB, aRoot.getChildNodes ().item (0));
    assertSame (aRoot, aB.getParentNode ());
    assertSame (aB, aB.getNextSibling ().getPreviousSibling ());
    assertSame (aRoot.getLastChild (), aRoot.getChildNodes ().item (2));
    assertEquals ("c", aRoot.getLastChild ().getNodeName ());
    assertEquals (Node.PROCESSING_INSTRUCTION_NODE, aDoc.getFirstChild ().getNodeType ());
    assertSame (((Element) aB).getAttributeNode ("id"), aB.getAttributes ().item (0));
    assertSame (aB, ((Attr) aB.getAttributes ().item (0)).getOwnerElement ());
    assertEquals ("text", aRoot.getTextContent ());
    assertEquals (Node.DOCUMENT_POSITION_FOLLOWING, aB.compareDocumentPosition (aRoot.getLastChild ()));
    assertEquals (Node.DOCUMENT_POSITION_CONTAINS | Node.DOCUMENT_POSITION_PRECEDING, aB.compareDocumentPosition (aRoot));
    assertNull (aRoot.getLastChild ().getNextSibling ());
  }

  @Test
  public void testIDsNamespacesAndUserData () throws Exception
  {
    final Document aDoc = _parse ("<!DOCTYPE a [<!ATTLIST b id ID #IMPLIED d CDATA 'def'>]><a xmlns='urn:d' xmlns:p='urn:p'><b id='i1'/><p:b id='i2'/></a>");
    final Element aB = aDoc.getElementById ("i1");
    assertEquals ("b", aB.getTagName ());
    assertTrue (aB.getAttributeNode ("id").isId ());
    assertFalse (aB.getAttributeNode ("d").getSpecified ());
    assertEquals ("def", aB.getAttribute ("d"));
    assertNull (aDoc.getElementById ("i2"));
    assertEquals ("urn:d", aB.getNamespaceURI ());
    assertEquals ("urn:p", aB.lookupNamespaceURI ("p"));
    assertEquals ("p", aB.lookupPrefix ("urn:p"));
    assertEquals (1, aDoc.getElementsByTagNameNS ("urn:p", "b").getLength ());
    assertEquals (2, aDoc.getElementsByTagNameNS ("*", "b").getLength ());
    assertNull (aB.setUserData ("k", "v", null));
    assertEquals ("v", aDoc.getElementById ("i1").getUserData ("k"));
  }

  @Test
  public void testImportIntoMutableDocument () throws Exception
  {
    final Document aCompact = _parse ("<a xmlns='urn:d' x='1'><b>t</b><![CDATA[c]]></a>");
    final Document aMutable = aCompact.getImplementation ().createDocument (null, null, null);
    final Node aCopy = aMutable.importNode (aCompact.getDocumentElement (), true);
    aMutable.appendChild (aCopy);
    assertTrue (aCopy.isEqualNode (aCompact.getDocumentElement ()));
    ((Element) aCopy).setAttribute ("y", "2");
    assertEquals ("2", aMutable.getDocumentElement ().getAttribute ("y"));
  }

  @Test
  public void testLatin1AndNonLatin1Text () throws Exception
  {
    final Document aDoc = _parse ("<a v='äÿ'>xé<b>€😀</b>y</a>");
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals ("äÿ", aRoot.getAttribute ("v"));
    assertEquals ("xé€😀y", aRoot.getTextContent ());
    assertEquals ("xé", aRoot.getFirstChild ().getNodeValue ());
  }
}
