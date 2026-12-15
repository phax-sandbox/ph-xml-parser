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

import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;

import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests text related operations of the fast DOM.
 *
 * @author Philip Helger
 */
public final class FastDomTextTest
{
  @Test
  public void testTextContent ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    aRoot.appendChild (aDoc.createTextNode ("a"));
    final Element aChild = aDoc.createElement ("child");
    aRoot.appendChild (aChild);
    aChild.appendChild (aDoc.createTextNode ("b"));
    aChild.appendChild (aDoc.createCDATASection ("c"));
    aRoot.appendChild (aDoc.createComment ("comment"));
    aRoot.appendChild (aDoc.createProcessingInstruction ("pi", "data"));
    aRoot.appendChild (aDoc.createTextNode ("d"));
    assertEquals ("abcd", aRoot.getTextContent ());
    assertEquals ("bc", aChild.getTextContent ());
    assertNull (aDoc.getTextContent ());
    assertEquals ("comment", aRoot.getChildNodes ().item (2).getTextContent ());
    assertEquals ("data", aRoot.getChildNodes ().item (3).getTextContent ());
    assertEquals ("", aDoc.createElement ("empty").getTextContent ());

    aRoot.setTextContent ("new");
    assertEquals (1, aRoot.getChildNodes ().getLength ());
    assertEquals ("new", aRoot.getFirstChild ().getNodeValue ());
    assertNull (aChild.getParentNode ());
    aRoot.setTextContent ("");
    assertFalse (aRoot.hasChildNodes ());
    aRoot.setTextContent (null);
    assertFalse (aRoot.hasChildNodes ());

    // no effect on documents
    aDoc.setTextContent ("x");
    assertSame (aRoot, aDoc.getFirstChild ());

    final ProcessingInstruction aPI = aDoc.createProcessingInstruction ("t", "d");
    aPI.setTextContent ("d2");
    assertEquals ("d2", aPI.getData ());
    aPI.setNodeValue ("d3");
    assertEquals ("d3", aPI.getNodeValue ());
    assertEquals ("t", aPI.getTarget ());
  }

  @Test
  public void testAttrChildren ()
  {
    final Document aDoc = new FastDocument ();
    final Element aE = aDoc.createElement ("e");
    aE.setAttribute ("a", "value");
    final Attr aAttr = aE.getAttributeNode ("a");
    assertTrue (aAttr.hasChildNodes ());
    final Text aText = (Text) aAttr.getFirstChild ();
    assertEquals ("value", aText.getData ());
    assertSame (aAttr, aText.getParentNode ());
    assertSame (aText, aAttr.getLastChild ());
    assertEquals (1, aAttr.getChildNodes ().getLength ());
    // changing the child changes the value
    aText.setData ("changed");
    assertEquals ("changed", aAttr.getValue ());
    assertEquals ("changed", aE.getAttribute ("a"));
    aAttr.appendChild (aDoc.createTextNode ("+more"));
    assertEquals ("changed+more", aAttr.getValue ());
    aAttr.normalize ();
    assertEquals (1, aAttr.getChildNodes ().getLength ());
    assertEquals ("changed+more", aAttr.getFirstChild ().getNodeValue ());
    // setting the value replaces the children
    aAttr.setValue ("v2");
    assertNull (aText.getParentNode ());
    assertEquals ("v2", aAttr.getFirstChild ().getNodeValue ());
    aAttr.setTextContent ("v3");
    assertEquals ("v3", aAttr.getTextContent ());
    aAttr.setNodeValue ("v4");
    assertEquals ("v4", aAttr.getNodeValue ());
    aAttr.removeChild (aAttr.getFirstChild ());
    assertEquals ("", aAttr.getValue ());
    assertFalse (aAttr.hasChildNodes ());
    // an empty attribute has no child
    final Attr aEmpty = aDoc.createAttribute ("empty");
    assertNull (aEmpty.getFirstChild ());
    assertEquals (0, aEmpty.getChildNodes ().getLength ());
  }

  @Test
  public void testCoalescingEmptyCData () throws Exception
  {
    // like the JDK: with coalescing, an empty CDATA section alone gives no text node
    final Document aDoc = FastDomTestHelper.parse ("<a><![CDATA[]]></a>",
                                                   new DomBuildOptions ().setNamespaceAware (true).setCoalescing (true));
    assertNull (aDoc.getDocumentElement ().getFirstChild ());
  }

  @Test
  public void testNormalize ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    aDoc.appendChild (aRoot);
    aRoot.appendChild (aDoc.createTextNode ("a"));
    aRoot.appendChild (aDoc.createTextNode (""));
    aRoot.appendChild (aDoc.createTextNode ("b"));
    aRoot.appendChild (aDoc.createCDATASection ("c"));
    aRoot.appendChild (aDoc.createTextNode ("d"));
    final Element aChild = aDoc.createElement ("child");
    aRoot.appendChild (aChild);
    aChild.appendChild (aDoc.createTextNode (""));
    aChild.appendChild (aDoc.createTextNode ("x"));
    aChild.appendChild (aDoc.createTextNode ("y"));
    aRoot.appendChild (aDoc.createTextNode (""));
    aRoot.normalize ();
    assertEquals (4, aRoot.getChildNodes ().getLength ());
    assertEquals ("ab", aRoot.getFirstChild ().getNodeValue ());
    assertEquals (Node.CDATA_SECTION_NODE, aRoot.getChildNodes ().item (1).getNodeType ());
    assertEquals ("d", aRoot.getChildNodes ().item (2).getNodeValue ());
    assertEquals (1, aChild.getChildNodes ().getLength ());
    assertEquals ("xy", aChild.getFirstChild ().getNodeValue ());
  }

  @Test
  public void testSplitText ()
  {
    final Document aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElement ("root");
    final Text aText = aDoc.createTextNode ("hello world");
    aRoot.appendChild (aText);
    aRoot.appendChild (aDoc.createElement ("after"));
    final Text aSecond = aText.splitText (5);
    assertEquals ("hello", aText.getData ());
    assertEquals (" world", aSecond.getData ());
    assertSame (aSecond, aText.getNextSibling ());
    assertEquals ("after", aSecond.getNextSibling ().getNodeName ());
    assertEquals (3, aRoot.getChildNodes ().getLength ());
    final Text aEnd = aSecond.splitText (6);
    assertEquals ("", aEnd.getData ());
    assertSame (aEnd, aSecond.getNextSibling ());

    final CDATASection aCData = aDoc.createCDATASection ("abc");
    final Text aCDataRest = aCData.splitText (1);
    assertTrue (aCDataRest instanceof CDATASection);
    assertEquals ("bc", aCDataRest.getData ());
    assertNull (aCDataRest.getParentNode ());
  }

  @Test
  public void testWholeText () throws Exception
  {
    final String sXml = "<!DOCTYPE r [<!ENTITY e 'ent'><!ENTITY m 'm<x/>m'>]><r>a&e;b<![CDATA[c]]><!--x-->d<x/>e&m;f</r>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml,
                                                       new DomBuildOptions ().setNamespaceAware (true)
                                                                             .setExpandEntityReferences (false));
    final Element aRoot = aDoc.getDocumentElement ();
    final Text aA = (Text) aRoot.getFirstChild ();
    final EntityReference aRefE = (EntityReference) aA.getNextSibling ();
    final Text aB = (Text) aRefE.getNextSibling ();
    final Text aC = (Text) aB.getNextSibling ();
    assertEquals ("aentbc", aA.getWholeText ());
    assertEquals ("aentbc", aB.getWholeText ());
    assertEquals ("aentbc", aC.getWholeText ());
    assertEquals ("aentbc", ((Text) aRefE.getFirstChild ()).getWholeText ());
    final Text aD = (Text) aC.getNextSibling ().getNextSibling ();
    assertEquals ("d", aD.getWholeText ());
    final Text aE = (Text) aD.getNextSibling ().getNextSibling ();
    assertEquals ("em", aE.getWholeText ());
    final Text aF = (Text) aRoot.getLastChild ();
    assertEquals ("mf", aF.getWholeText ());

    // replaceWholeText removes the adjacent text and the text only entity reference
    final Text aRet = aB.replaceWholeText ("new");
    assertSame (aB, aRet);
    assertSame (aB, aRoot.getFirstChild ());
    assertEquals ("new", aB.getData ());
    assertEquals (Node.COMMENT_NODE, aB.getNextSibling ().getNodeType ());
    assertEquals ("new", aB.getWholeText ());
    // an entity reference with other content adjacent to the text cannot be removed
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> aE.replaceWholeText ("x"));
    // inside an entity reference everything is read-only
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR,
                        () -> ((Text) aRefE.getFirstChild ()).replaceWholeText ("x"));
    // empty content removes the node
    assertNull (aD.replaceWholeText (""));
    assertNull (aD.getParentNode ());
  }

  @Test
  public void testElementContentWhitespace () throws Exception
  {
    final String sXml = "<!DOCTYPE r [<!ELEMENT r (a)*><!ELEMENT a (#PCDATA)>]><r>\n  <a> x </a>\n</r>";
    final FastDocument aDoc = FastDomTestHelper.parse (sXml);
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals (3, aRoot.getChildNodes ().getLength ());
    final Text aWS = (Text) aRoot.getFirstChild ();
    assertTrue (aWS.isElementContentWhitespace ());
    assertFalse (((Text) aRoot.getFirstChild ().getNextSibling ().getFirstChild ()).isElementContentWhitespace ());

    final FastDocument aDoc2 = FastDomTestHelper.parse (sXml,
                                                        new DomBuildOptions ().setNamespaceAware (true)
                                                                              .setIgnoringElementContentWhitespace (true));
    assertEquals (1, aDoc2.getDocumentElement ().getChildNodes ().getLength ());

    // normalizeDocument can remove them as well
    aDoc.getDomConfig ().setParameter ("element-content-whitespace", Boolean.FALSE);
    aDoc.normalizeDocument ();
    assertEquals (1, aRoot.getChildNodes ().getLength ());
    assertNotNull (aRoot.getFirstChild ());
  }

  @Test
  public void testSharedWhitespaceStrings () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<r>\n  <a/>\n  <b/>\n  <c/>\n</r>");
    final Element aRoot = aDoc.getDocumentElement ();
    final String s1 = aRoot.getChildNodes ().item (0).getNodeValue ();
    final String s2 = aRoot.getChildNodes ().item (2).getNodeValue ();
    assertEquals ("\n  ", s1);
    assertSame (s1, s2);
  }
}
