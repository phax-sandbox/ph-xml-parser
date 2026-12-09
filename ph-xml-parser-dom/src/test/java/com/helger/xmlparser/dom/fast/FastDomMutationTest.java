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

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;

import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests the tree mutation operations of the fast DOM and their exceptions.
 *
 * @author Philip Helger
 */
public final class FastDomMutationTest
{
  @Test
  public void testAppendInsertRemove ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    assertSame (aRoot, aDoc.appendChild (aRoot));
    assertSame (aRoot, aDoc.getDocumentElement ());
    assertSame (aDoc, aRoot.getParentNode ());
    assertSame (aDoc, aRoot.getOwnerDocument ());
    assertNull (aDoc.getOwnerDocument ());

    final Element a = aDoc.createElement ("a");
    final Element b = aDoc.createElement ("b");
    final Element c = aDoc.createElement ("c");
    aRoot.appendChild (b);
    aRoot.insertBefore (a, b);
    aRoot.insertBefore (c, null);
    assertSame (a, aRoot.getFirstChild ());
    assertSame (c, aRoot.getLastChild ());
    assertNull (a.getPreviousSibling ());
    assertSame (b, a.getNextSibling ());
    assertSame (a, b.getPreviousSibling ());
    assertSame (c, b.getNextSibling ());
    assertNull (c.getNextSibling ());
    assertEquals (3, aRoot.getChildNodes ().getLength ());
    assertSame (b, aRoot.getChildNodes ().item (1));
    assertNull (aRoot.getChildNodes ().item (3));
    assertNull (aRoot.getChildNodes ().item (-1));

    // move the last child to the front
    aRoot.insertBefore (c, a);
    assertSame (c, aRoot.getFirstChild ());
    assertSame (b, aRoot.getLastChild ());
    assertNull (c.getPreviousSibling ());
    assertSame (a, c.getNextSibling ());
    assertNull (b.getNextSibling ());

    // insert a node before itself is a no-op
    aRoot.insertBefore (a, a);
    assertSame (a, aRoot.getChildNodes ().item (1));

    assertSame (a, aRoot.removeChild (a));
    assertNull (a.getParentNode ());
    assertNull (a.getNextSibling ());
    assertNull (a.getPreviousSibling ());
    assertSame (aDoc, a.getOwnerDocument ());
    assertEquals (2, aRoot.getChildNodes ().getLength ());
    assertSame (b, c.getNextSibling ());

    // replace
    assertSame (b, aRoot.replaceChild (a, b));
    assertSame (a, aRoot.getLastChild ());
    assertNull (b.getParentNode ());
    assertSame (c, aRoot.replaceChild (c, c));

    // remove all
    aRoot.removeChild (c);
    aRoot.removeChild (a);
    assertNull (aRoot.getFirstChild ());
    assertNull (aRoot.getLastChild ());
    assertFalse (aRoot.hasChildNodes ());
  }

  @Test
  public void testChildNodeListIndexCache ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    for (int i = 0; i < 100; i++)
      aRoot.appendChild (aDoc.createTextNode (Integer.toString (i)));
    final NodeList aList = aRoot.getChildNodes ();
    assertEquals (100, aList.getLength ());
    for (int i = 0; i < aList.getLength (); i++)
      assertEquals (Integer.toString (i), aList.item (i).getNodeValue ());
    for (int i = aList.getLength () - 1; i >= 0; i--)
      assertEquals (Integer.toString (i), aList.item (i).getNodeValue ());
    assertEquals ("50", aList.item (50).getNodeValue ());
    assertEquals ("3", aList.item (3).getNodeValue ());
    // the list is live
    aRoot.removeChild (aList.item (0));
    assertEquals (99, aList.getLength ());
    assertEquals ("1", aList.item (0).getNodeValue ());
    assertEquals ("51", aList.item (50).getNodeValue ());
    aRoot.insertBefore (aDoc.createTextNode ("x"), aList.item (50));
    assertEquals ("x", aList.item (50).getNodeValue ());
    assertEquals ("51", aList.item (51).getNodeValue ());
    assertEquals (100, aList.getLength ());
  }

  @Test
  public void testHierarchyErrors ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    final Element aChild = aDoc.createElement ("child");
    aRoot.appendChild (aChild);

    // cycles
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aChild.appendChild (aRoot));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aChild.appendChild (aChild));
    // a second document element
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aDoc.appendChild (aDoc.createElement ("x")));
    // text and attributes in the wrong place
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aDoc.appendChild (aDoc.createTextNode ("x")));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aRoot.appendChild (aDoc.createAttribute ("a")));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aRoot.appendChild (aDoc));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR,
                        () -> aDoc.createAttribute ("a").appendChild (aDoc.createElement ("x")));
    // leaves have no children
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR,
                        () -> aDoc.createTextNode ("t").appendChild (aDoc.createTextNode ("x")));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR,
                        () -> aDoc.createComment ("c").insertBefore (aDoc.createTextNode ("x"), null));
    // second document type
    final DocumentType aDT1 = FastDOMImplementation.getInstance ().createDocumentType ("root", null, null);
    final DocumentType aDT2 = FastDOMImplementation.getInstance ().createDocumentType ("root", null, null);
    aDoc.insertBefore (aDT1, aRoot);
    assertSame (aDT1, aDoc.getDoctype ());
    assertSame (aDoc, aDT1.getOwnerDocument ());
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aDoc.appendChild (aDT2));
    // a fragment with two elements cannot become the document content
    final Document aDoc2 = new FastDocument ();
    final DocumentFragment aFrag = aDoc2.createDocumentFragment ();
    aFrag.appendChild (aDoc2.createElement ("a"));
    aFrag.appendChild (aDoc2.createElement ("b"));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR, () -> aDoc2.appendChild (aFrag));
    assertEquals (2, aFrag.getChildNodes ().getLength ());
    // replacing the document element by another element is fine
    final Element aNewRoot = aDoc.createElement ("newRoot");
    aDoc.replaceChild (aNewRoot, aRoot);
    assertSame (aNewRoot, aDoc.getDocumentElement ());
  }

  @Test
  public void testWrongDocumentAndNotFound () throws Exception
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    final Document aOther = new FastDocument ();
    assertDOMException (DOMException.WRONG_DOCUMENT_ERR, () -> aRoot.appendChild (aOther.createElement ("x")));
    final Document aJdkDoc = DocumentBuilderFactory.newDefaultInstance ().newDocumentBuilder ().newDocument ();
    assertDOMException (DOMException.WRONG_DOCUMENT_ERR, () -> aRoot.appendChild (aJdkDoc.createElement ("x")));
    assertDOMException (DOMException.WRONG_DOCUMENT_ERR, () -> aRoot.setAttributeNode (aOther.createAttribute ("x")));

    final Element aNotChild = aDoc.createElement ("x");
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.insertBefore (aDoc.createElement ("y"), aNotChild));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.removeChild (aNotChild));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.replaceChild (aDoc.createElement ("y"), aNotChild));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.removeAttributeNode (aDoc.createAttribute ("a")));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.setIdAttribute ("missing", true));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aRoot.getAttributes ().removeNamedItem ("missing"));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aDoc.createTextNode ("x").removeChild (aNotChild));
  }

  @Test
  public void testDocumentFragment ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    aRoot.appendChild (aDoc.createElement ("last"));
    final DocumentFragment aFrag = aDoc.createDocumentFragment ();
    aFrag.appendChild (aDoc.createElement ("a"));
    aFrag.appendChild (aDoc.createTextNode ("t"));
    aFrag.appendChild (aDoc.createElement ("b"));
    assertSame (aFrag, aRoot.insertBefore (aFrag, aRoot.getFirstChild ()));
    assertFalse (aFrag.hasChildNodes ());
    assertEquals (4, aRoot.getChildNodes ().getLength ());
    assertEquals ("a", aRoot.getFirstChild ().getNodeName ());
    assertEquals ("#text", aRoot.getChildNodes ().item (1).getNodeName ());
    assertEquals ("b", aRoot.getChildNodes ().item (2).getNodeName ());
    assertEquals ("last", aRoot.getLastChild ().getNodeName ());
    assertSame (aRoot, aRoot.getFirstChild ().getParentNode ());
  }

  @Test
  public void testReadOnly () throws Exception
  {
    final String sXml = "<!DOCTYPE r [<!ENTITY e 'text<b>bold</b>'><!NOTATION n SYSTEM 'n'>]><r>&e;</r>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml,
                                                       new DomBuildOptions ().setNamespaceAware (true)
                                                                             .setExpandEntityReferences (false));
    final Element aRoot = aDoc.getDocumentElement ();
    final EntityReference aRef = (EntityReference) aRoot.getFirstChild ();
    assertEquals ("e", aRef.getNodeName ());
    assertEquals ("textbold", aRef.getTextContent ());
    final Text aText = (Text) aRef.getFirstChild ();
    final Element aBold = (Element) aRef.getLastChild ();
    assertEquals ("text", aText.getData ());
    assertEquals ("b", aBold.getTagName ());

    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aText.setData ("x"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aText.appendData ("x"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aText.setNodeValue ("x"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aText.splitText (1));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aBold.setAttribute ("a", "b"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aBold.appendChild (aDoc.createTextNode ("x")));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aBold.setTextContent ("x"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aRef.appendChild (aDoc.createTextNode ("x")));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aRef.removeChild (aText));
    // moving a child out of an entity reference is not allowed either
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aRoot.appendChild (aText));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aDoc.adoptNode (aText));

    // the entity reference itself can be removed from its writable parent
    aRoot.removeChild (aRef);
    assertNull (aRoot.getFirstChild ());

    // createEntityReference gets read-only copies of the entity content
    final EntityReference aNewRef = aDoc.createEntityReference ("e");
    assertEquals ("textbold", aNewRef.getTextContent ());
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR,
                        () -> ((Text) aNewRef.getFirstChild ()).setData ("x"));
    // a reference to an unknown entity has no children
    assertFalse (aDoc.createEntityReference ("unknown").hasChildNodes ());

    final DocumentType aDT = aDoc.getDoctype ();
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aDT.getEntities ().removeNamedItem ("e"));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR,
                        () -> aDT.getNotations ().setNamedItem (aDoc.createElement ("x")));
    final Node aEntity = aDT.getEntities ().getNamedItem ("e");
    assertNotNull (aEntity);
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aEntity.appendChild (aDoc.createTextNode ("x")));
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aEntity.setTextContent ("x"));
  }

  @Test
  public void testAttributes ()
  {
    final Document aDoc = new FastDocument ();
    final Element aElement = aDoc.createElement ("e");
    assertFalse (aElement.hasAttributes ());
    assertEquals ("", aElement.getAttribute ("a"));
    aElement.setAttribute ("a", "1");
    aElement.setAttribute ("b", "2");
    aElement.setAttribute ("a", "3");
    assertTrue (aElement.hasAttributes ());
    assertEquals (2, aElement.getAttributes ().getLength ());
    assertEquals ("3", aElement.getAttribute ("a"));
    final Attr aAttrA = aElement.getAttributeNode ("a");
    assertSame (aElement, aAttrA.getOwnerElement ());
    assertNull (aAttrA.getParentNode ());
    assertNull (aAttrA.getNextSibling ());
    assertTrue (aAttrA.getSpecified ());

    // INUSE
    final Element aOther = aDoc.createElement ("o");
    assertDOMException (DOMException.INUSE_ATTRIBUTE_ERR, () -> aOther.setAttributeNode (aAttrA));
    // setting the own attribute again is a no-op
    assertSame (aAttrA, aElement.setAttributeNode (aAttrA));

    // replace by node
    final Attr aNewA = aDoc.createAttribute ("a");
    aNewA.setValue ("new");
    assertSame (aAttrA, aElement.setAttributeNode (aNewA));
    assertNull (aAttrA.getOwnerElement ());
    assertEquals ("new", aElement.getAttribute ("a"));
    // now the old one can be used elsewhere
    assertNull (aOther.setAttributeNode (aAttrA));
    assertSame (aOther, aAttrA.getOwnerElement ());

    assertSame (aNewA, aElement.removeAttributeNode (aNewA));
    assertFalse (aElement.hasAttribute ("a"));
    aElement.removeAttribute ("nonexisting");
    aElement.removeAttribute ("b");
    assertFalse (aElement.hasAttributes ());

    // named node map
    aElement.getAttributes ().setNamedItem (aDoc.createAttribute ("x"));
    assertTrue (aElement.hasAttribute ("x"));
    assertDOMException (DOMException.HIERARCHY_REQUEST_ERR,
                        () -> aElement.getAttributes ().setNamedItem (aDoc.createElement ("x")));
    assertNotNull (aElement.getAttributes ().removeNamedItem ("x"));
    assertFalse (aElement.hasAttribute ("x"));

    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aElement.setAttribute ("1x", "v"));
  }

  @Test
  public void testInvalidCharacter ()
  {
    final FastDocument aDoc = new FastDocument ();
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createElement ("1a"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createElement (""));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createAttribute ("a b"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createProcessingInstruction ("a b", "x"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createEntityReference ("&x"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR, () -> aDoc.createElementNS ("urn:x", "1a:b"));
    assertDOMException (DOMException.NAMESPACE_ERR, () -> aDoc.createElementNS ("urn:x", "a:1b"));
    assertDOMException (DOMException.INVALID_CHARACTER_ERR,
                        () -> FastDOMImplementation.getInstance ().createDocumentType ("1x", null, null));
    // without strict error checking the names are not checked
    aDoc.setStrictErrorChecking (false);
    assertFalse (aDoc.getStrictErrorChecking ());
    assertEquals ("1a", aDoc.createElement ("1a").getTagName ());
    assertEquals ("a b", aDoc.createAttribute ("a b").getName ());
  }

  @Test
  public void testIndexSize ()
  {
    final Document aDoc = new FastDocument ();
    final Text aText = aDoc.createTextNode ("hello");
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (-1, 1));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (6, 1));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (1, -1));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.insertData (7, "x"));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.deleteData (-1, 1));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.replaceData (6, 1, "x"));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.splitText (6));
    assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.splitText (-1));
    assertEquals ("llo", aText.substringData (2, 100));
    assertEquals ("", aText.substringData (5, 1));
    aText.insertData (5, "!");
    aText.insertData (0, ">");
    assertEquals (">hello!", aText.getData ());
    aText.deleteData (1, 2);
    assertEquals (">llo!", aText.getData ());
    aText.replaceData (1, 100, "X");
    assertEquals (">X", aText.getData ());
    aText.appendData ("Y");
    assertEquals (">XY", aText.getData ());
    assertEquals (3, aText.getLength ());
  }
}
