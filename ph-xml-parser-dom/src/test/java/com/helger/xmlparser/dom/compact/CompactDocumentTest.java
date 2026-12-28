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

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.w3c.dom.UserDataHandler;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.PhXmlCompactDocumentBuilderFactory;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.dom.PhXmlFastDocumentBuilderFactory;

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
    return aDBF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader (s)));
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
  public void testEmptyAttributeChildren () throws Exception
  {
    // like the fast DOM: an empty attribute has no text child, and all child accessors agree
    final Attr aAttr = _parse ("<a x=''/>").getDocumentElement ().getAttributeNode ("x");
    assertNull (aAttr.getFirstChild ());
    assertNull (aAttr.getLastChild ());
    assertFalse (aAttr.hasChildNodes ());
    assertEquals (0, aAttr.getChildNodes ().getLength ());
  }

  @Test
  public void testImportCallsUserDataHandler () throws Exception
  {
    // DOM Level 3 Core, Document.importNode: the handlers of the source node are called with
    // NODE_IMPORTED
    final Document aCompact = _parse ("<a/>");
    final Element aSrc = aCompact.getDocumentElement ();
    final StringBuilder aLog = new StringBuilder ();
    aSrc.setUserData ("k",
                      "v",
                      (nOperation, sKey, aData, aSrcNode, aDstNode) -> aLog.append (nOperation)
                                                                           .append (' ')
                                                                           .append (sKey)
                                                                           .append (' ')
                                                                           .append (aSrcNode == aSrc)
                                                                           .append (' ')
                                                                           .append (aDstNode != null));
    final Document aMutable = aCompact.getImplementation ().createDocument (null, null, null);
    aMutable.importNode (aSrc, true);
    assertEquals (UserDataHandler.NODE_IMPORTED + " k true true", aLog.toString ());
  }

  @Test
  public void testCoalescingEmptyCData () throws Exception
  {
    // like the JDK: with coalescing, an empty CDATA section alone gives no text node
    final PhXmlDocumentBuilderFactory aDBF = new PhXmlCompactDocumentBuilderFactory ();
    aDBF.setCoalescing (true);
    final Document aDoc = aDBF.newDocumentBuilder ().parse (new InputSource (new NonBlockingStringReader ("<a><![CDATA[]]></a>")));
    assertNull (aDoc.getDocumentElement ().getFirstChild ());
  }

  @Test
  public void testInlinedIndentation () throws Exception
  {
    final String sXml = "<a>\n  <b/>\n\n\t\t<c x='1' y='2'/>\n<d/>   <e/> \n <f/>\r\n  </a>";
    final CompactDocument aDoc = (CompactDocument) _parse (sXml);
    final Element aRoot = aDoc.getDocumentElement ();
    final String [] aExpected = { "\n  ", "b", "\n\n\t\t", "c", "\n", "d", "   ", "e", " \n ", "f", "\n  " };
    Node aChild = aRoot.getFirstChild ();
    for (final String sExpected : aExpected)
    {
      assertEquals (sExpected, aChild.getNodeType () == Node.TEXT_NODE ? aChild.getNodeValue () : aChild.getNodeName ());
      if (aChild.getNodeType () == Node.TEXT_NODE)
        assertEquals (sExpected.length (), ((Text) aChild).getLength ());
      aChild = aChild.getNextSibling ();
    }
    assertNull (aChild);
    assertEquals ("\n  " + "\n\n\t\t" + "\n" + "   " + " \n " + "\n  ", aRoot.getTextContent ());
    // only " \n " (mixed) is in the character store, besides the two attribute values
    assertEquals (3 + 2, aDoc.getCharacterCount ());
    assertEquals (2, aRoot.getElementsByTagName ("c").item (0).getAttributes ().getLength ());
  }

  @Test
  public void testInlinedElementContentWhitespace () throws Exception
  {
    final PhXmlDocumentBuilderFactory aDBF = new PhXmlCompactDocumentBuilderFactory ();
    aDBF.setValidating (true);
    final Document aDoc = aDBF.newDocumentBuilder ()
                              .parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a [<!ELEMENT a (b)*><!ELEMENT b EMPTY>]><a>\n  <b/>\n</a>")));
    final Text aWS = (Text) aDoc.getDocumentElement ().getFirstChild ();
    assertEquals ("\n  ", aWS.getData ());
    assertTrue (aWS.isElementContentWhitespace ());
  }

  @Test
  public void testParentWithoutNavigation () throws Exception
  {
    final StringBuilder aSB = new StringBuilder ("<r>");
    for (int i = 0; i < 1000; i++)
      aSB.append ("<i n='").append (i).append ("'/>\n");
    aSB.append ("<?p1 data one?><?p2?><?p3 x?></r>");
    final Document aDoc = _parse (aSB.toString ());
    final Element aRoot = aDoc.getDocumentElement ();
    final NodeList aItems = aDoc.getElementsByTagName ("i");
    // reached without the parent: found by following the next links
    assertSame (aRoot, aItems.item (500).getParentNode ());
    assertEquals ("499", ((Element) aItems.item (500).getPreviousSibling ().getPreviousSibling ()).getAttribute ("n"));
    assertNull (aItems.item (0).getPreviousSibling ());
    final Node aPI1 = aItems.item (999).getNextSibling ().getNextSibling ();
    assertEquals ("data one", aPI1.getNodeValue ());
    assertEquals ("", aPI1.getNextSibling ().getNodeValue ());
    assertEquals ("x", aRoot.getLastChild ().getNodeValue ());
    assertSame (aRoot, aRoot.getLastChild ().getParentNode ());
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

  @NonNull
  private static Document _parseWithBase (@NonNull final PhXmlDocumentBuilderFactory aDBF, @NonNull final String s) throws Exception
  {
    aDBF.setNamespaceAware (true);
    aDBF.setExpandEntityReferences (false);
    final InputSource aSrc = new InputSource (new NonBlockingStringReader (s));
    aSrc.setSystemId ("http://example.org/dir/doc.xml");
    return aDBF.newDocumentBuilder ().parse (aSrc);
  }

  private static void _assertSameBaseURIsRecursive (@NonNull final Node aFast, @NonNull final Node aCompact)
  {
    final String sNode = aFast.getNodeName ();
    assertEquals (sNode, aFast.getBaseURI (), aCompact.getBaseURI ());
    if (aFast.getAttributes () != null)
      for (int i = 0; i < aFast.getAttributes ().getLength (); i++)
        assertEquals (sNode + "/@" + i,
                      aFast.getAttributes ().item (i).getBaseURI (),
                      aCompact.getAttributes ().item (i).getBaseURI ());
    Node aF = aFast.getFirstChild ();
    Node aC = aCompact.getFirstChild ();
    while (aF != null)
    {
      _assertSameBaseURIsRecursive (aF, aC);
      aF = aF.getNextSibling ();
      aC = aC.getNextSibling ();
    }
    assertNull (sNode, aC);
  }

  @Test
  public void testBaseURI () throws Exception
  {
    // xml:base on elements as in the fast DOM (DOM Level 3 Core Node.baseURI), not the document URI
    // for every node
    final String sXml = "<!DOCTYPE r [<!ENTITY e '<i>x</i>'>]>" +
                        "<r xml:base='sub/'><a xml:base='x/y.xml'><?pi?>t&e;</a><b xml:base='http://other.org/'/><c/></r>";
    final Document aDoc = _parseWithBase (new PhXmlCompactDocumentBuilderFactory (), sXml);
    final Element aRoot = aDoc.getDocumentElement ();
    final Element aA = (Element) aRoot.getFirstChild ();
    assertEquals ("http://example.org/dir/doc.xml", aDoc.getBaseURI ());
    assertEquals ("http://example.org/dir/sub/", aRoot.getBaseURI ());
    assertEquals ("http://example.org/dir/sub/x/y.xml", aA.getBaseURI ());
    // processing instruction and entity reference: the base URI of the parent
    assertEquals ("http://example.org/dir/sub/x/y.xml", aA.getFirstChild ().getBaseURI ());
    assertEquals ("http://example.org/dir/sub/x/y.xml", aA.getLastChild ().getBaseURI ());
    assertEquals ("http://other.org/", aA.getNextSibling ().getBaseURI ());
    assertEquals ("http://example.org/dir/sub/", aRoot.getLastChild ().getBaseURI ());
    // text and attributes: none
    assertNull (aA.getFirstChild ().getNextSibling ().getBaseURI ());
    assertNull (aRoot.getAttributeNode ("xml:base").getBaseURI ());
    // every node as in the fast DOM
    _assertSameBaseURIsRecursive (_parseWithBase (new PhXmlFastDocumentBuilderFactory (), sXml), aDoc);
  }
}
