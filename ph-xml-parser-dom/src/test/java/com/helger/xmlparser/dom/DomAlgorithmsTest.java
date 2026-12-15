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
import static org.junit.Assume.assumeNotNull;

import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Ignore;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;

import com.helger.xmlparser.dom.fast.FastDOMImplementation;
import com.helger.xmlparser.dom.fast.FastDocument;

/**
 * Tests the generic algorithms of {@link DomAlgorithms} on the fast DOM and on the JDK DOM.
 *
 * @author Philip Helger
 */
public final class DomAlgorithmsTest
{
  private static final int PRECEDING = Node.DOCUMENT_POSITION_PRECEDING;
  private static final int FOLLOWING = Node.DOCUMENT_POSITION_FOLLOWING;
  private static final int CONTAINS = Node.DOCUMENT_POSITION_CONTAINS;
  private static final int CONTAINED_BY = Node.DOCUMENT_POSITION_CONTAINED_BY;
  private static final int DISCONNECTED = Node.DOCUMENT_POSITION_DISCONNECTED;
  private static final int IMPL = Node.DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC;

  private static Document _parseJdk (final String sXml) throws Exception
  {
    final DocumentBuilderFactory aDBF = DocumentBuilderFactory.newDefaultInstance ();
    aDBF.setNamespaceAware (true);
    aDBF.setFeature ("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    return aDBF.newDocumentBuilder ().parse (new InputSource (new StringReader (sXml)));
  }

  private static void _checkPositions (final Document aDoc)
  {
    final Element aRoot = aDoc.getDocumentElement ();
    final Element aA = (Element) aRoot.getFirstChild ();
    final Element aB = (Element) aA.getNextSibling ();
    final Node aAText = aA.getFirstChild ();
    final Node aBText = aB.getFirstChild ();
    final Attr aAttr1 = aA.getAttributeNode ("x");
    final Attr aAttr2 = aA.getAttributeNode ("y");

    assertEquals (0, DomAlgorithms.compareDocumentPosition (aA, aA));
    assertEquals (FOLLOWING, DomAlgorithms.compareDocumentPosition (aA, aB));
    assertEquals (PRECEDING, DomAlgorithms.compareDocumentPosition (aB, aA));
    assertEquals (CONTAINED_BY | FOLLOWING, DomAlgorithms.compareDocumentPosition (aRoot, aAText));
    assertEquals (CONTAINS | PRECEDING, DomAlgorithms.compareDocumentPosition (aAText, aRoot));
    assertEquals (CONTAINS | PRECEDING, DomAlgorithms.compareDocumentPosition (aAText, aDoc));
    assertEquals (FOLLOWING, DomAlgorithms.compareDocumentPosition (aAText, aBText));
    assertEquals (PRECEDING, DomAlgorithms.compareDocumentPosition (aBText, aA));
    // attributes
    assertEquals (CONTAINS | PRECEDING, DomAlgorithms.compareDocumentPosition (aAttr1, aA));
    assertEquals (CONTAINED_BY | FOLLOWING, DomAlgorithms.compareDocumentPosition (aA, aAttr1));
    assertEquals (CONTAINS | PRECEDING, DomAlgorithms.compareDocumentPosition (aAttr1, aRoot));
    assertEquals (FOLLOWING, DomAlgorithms.compareDocumentPosition (aAttr1, aAText));
    assertEquals (PRECEDING, DomAlgorithms.compareDocumentPosition (aAText, aAttr1));
    assertEquals (FOLLOWING, DomAlgorithms.compareDocumentPosition (aAttr1, aB));
    final int nAttrOrder = DomAlgorithms.compareDocumentPosition (aAttr1, aAttr2);
    assertTrue ((nAttrOrder & IMPL) != 0);
    assertEquals (nAttrOrder ^ (PRECEDING | FOLLOWING), DomAlgorithms.compareDocumentPosition (aAttr2, aAttr1));

    // disconnected: consistent and antisymmetric
    final Element aDetached = aDoc.createElement ("d");
    final int n1 = DomAlgorithms.compareDocumentPosition (aA, aDetached);
    final int n2 = DomAlgorithms.compareDocumentPosition (aDetached, aA);
    assertTrue ((n1 & DISCONNECTED) != 0);
    assertTrue ((n1 & IMPL) != 0);
    assertEquals (n1, DomAlgorithms.compareDocumentPosition (aA, aDetached));
    assertEquals (n1 & (PRECEDING | FOLLOWING), n2 & (PRECEDING | FOLLOWING) ^ (PRECEDING | FOLLOWING));
    final Attr aDetachedAttr = aDoc.createAttribute ("z");
    assertTrue ((DomAlgorithms.compareDocumentPosition (aA, aDetachedAttr) & DISCONNECTED) != 0);
  }

  private static final String POS_XML = "<!DOCTYPE r [<!NOTATION n SYSTEM 'n'><!ENTITY e1 'v'><!ENTITY e2 SYSTEM 'x' NDATA n>]>" +
                                        "<r><a x='1' y='2'>t1</a><b>t2</b></r>";

  @Test
  public void testCompareDocumentPositionFast () throws Exception
  {
    final FastDocument aDoc = (FastDocument) FastDOMImplementation.getInstance ().createDocument (null, "r", null);
    // build the same structure as POS_XML
    final Element aRoot = aDoc.getDocumentElement ();
    final Element aA = aDoc.createElement ("a");
    aA.setAttribute ("x", "1");
    aA.setAttribute ("y", "2");
    aA.appendChild (aDoc.createTextNode ("t1"));
    final Element aB = aDoc.createElement ("b");
    aB.appendChild (aDoc.createTextNode ("t2"));
    aRoot.appendChild (aA);
    aRoot.appendChild (aB);
    _checkPositions (aDoc);
    assertEquals (FOLLOWING, aA.compareDocumentPosition (aB));
  }

  @Test
  public void testCompareDocumentPositionJdk () throws Exception
  {
    final Document aDoc = _parseJdk (POS_XML);
    _checkPositions (aDoc);
    // entities and notations are contained in the document type
    final DocumentType aDT = aDoc.getDoctype ();
    final Node aE1 = aDT.getEntities ().getNamedItem ("e1");
    final Node aN = aDT.getNotations ().getNamedItem ("n");
    assertEquals (CONTAINS | PRECEDING, DomAlgorithms.compareDocumentPosition (aE1, aDT));
    assertEquals (FOLLOWING, DomAlgorithms.compareDocumentPosition (aE1, aDoc.getDocumentElement ()));
    final int nOrder = DomAlgorithms.compareDocumentPosition (aE1, aN);
    assertEquals (IMPL | FOLLOWING, nOrder);
    assertEquals (IMPL | PRECEDING, DomAlgorithms.compareDocumentPosition (aN, aE1));
  }

  @Test
  @Ignore ("Disconnected roots with the same identity hash code are PRECEDING in both directions")
  public void testCompareDocumentPositionDisconnectedSameIdentityHash ()
  {
    // Find two disconnected elements whose identity hash codes collide (birthday bound: a few
    // hundred thousand objects suffice in practice)
    final Document aDoc = new FastDocument ();
    final Map <Integer, Element> aByHash = new HashMap <> ();
    Element aFirst = null;
    Element aSecond = null;
    for (int i = 0; i < 5_000_000 && aSecond == null; i++)
    {
      final Element aElement = aDoc.createElement ("e");
      final Element aOld = aByHash.putIfAbsent (Integer.valueOf (System.identityHashCode (aElement)), aElement);
      if (aOld != null)
      {
        aFirst = aOld;
        aSecond = aElement;
      }
    }
    assumeNotNull (aSecond);
    // DOM Level 3 Core: the order of disconnected nodes is implementation specific but consistent,
    // so exactly one direction is PRECEDING
    final int nForward = aFirst.compareDocumentPosition (aSecond);
    final int nBackward = aSecond.compareDocumentPosition (aFirst);
    assertEquals (DISCONNECTED | IMPL, nForward & (DISCONNECTED | IMPL));
    assertEquals (DISCONNECTED | IMPL, nBackward & (DISCONNECTED | IMPL));
    assertEquals (PRECEDING | FOLLOWING, (nForward | nBackward) & (PRECEDING | FOLLOWING));
  }

  @Test
  public void testIsEqualNode () throws Exception
  {
    final Document aJdk1 = _parseJdk ("<r xmlns:p='urn:p'><p:a x='1' y='2'>t<!--c--></p:a></r>");
    final Document aJdk2 = _parseJdk ("<r xmlns:p='urn:p'><p:a y='2' x='1'>t<!--c--></p:a></r>");
    final Document aJdk3 = _parseJdk ("<r xmlns:p='urn:p'><p:a y='2' x='1'>t<!--d--></p:a></r>");
    final Document aJdk4 = _parseJdk ("<r xmlns:q='urn:p'><q:a y='2' x='1'>t<!--c--></q:a></r>");
    final Document aJdk5 = _parseJdk ("<r xmlns:p='urn:p'><p:a y='2' x='1'>t<!--c--><x/></p:a></r>");
    assertTrue (DomAlgorithms.isEqualNode (aJdk1, aJdk2));
    assertTrue (DomAlgorithms.isEqualNode (aJdk1.getDocumentElement (), aJdk2.getDocumentElement ()));
    assertFalse (DomAlgorithms.isEqualNode (aJdk1, aJdk3));
    assertFalse (DomAlgorithms.isEqualNode (aJdk1, aJdk4));
    assertFalse (DomAlgorithms.isEqualNode (aJdk1, aJdk5));
    assertFalse (DomAlgorithms.isEqualNode (aJdk5, aJdk1));
    assertFalse (DomAlgorithms.isEqualNode (aJdk1, null));
    assertTrue (DomAlgorithms.isEqualNode (null, null));
    // only the subtree is compared, not the siblings
    final Node aA1 = aJdk1.getDocumentElement ().getFirstChild ();
    final Node aA5 = aJdk5.getDocumentElement ().getFirstChild ();
    assertTrue (DomAlgorithms.isEqualNode (aA1.getFirstChild (), aA5.getFirstChild ()));

    final Document aDT1 = _parseJdk ("<!DOCTYPE r PUBLIC 'p' 's' [<!ENTITY e 'x'>]><r/>");
    final Document aDT2 = _parseJdk ("<!DOCTYPE r PUBLIC 'p' 's' [<!ENTITY e 'x'>]><r/>");
    final Document aDT3 = _parseJdk ("<!DOCTYPE r PUBLIC 'p' 's2' [<!ENTITY e 'x'>]><r/>");
    final Document aDT4 = _parseJdk ("<!DOCTYPE r PUBLIC 'p' 's' [<!ENTITY f 'x'>]><r/>");
    assertTrue (DomAlgorithms.isEqualNode (aDT1.getDoctype (), aDT2.getDoctype ()));
    assertFalse (DomAlgorithms.isEqualNode (aDT1.getDoctype (), aDT3.getDoctype ()));
    assertFalse (DomAlgorithms.isEqualNode (aDT1.getDoctype (), aDT4.getDoctype ()));

    // across implementations
    final FastDocument aFast = new FastDocument ();
    final Node aImported = aFast.importNode (aJdk1.getDocumentElement (), true);
    assertTrue (DomAlgorithms.isEqualNode (aImported, aJdk2.getDocumentElement ()));
    ((Element) aImported.getFirstChild ()).setAttribute ("x", "other");
    assertFalse (DomAlgorithms.isEqualNode (aImported, aJdk2.getDocumentElement ()));
  }

  @Test
  public void testTextContentAndWholeText () throws Exception
  {
    final DocumentBuilderFactory aDBF = DocumentBuilderFactory.newDefaultInstance ();
    aDBF.setExpandEntityReferences (false);
    final Document aDoc = aDBF.newDocumentBuilder ()
                              .parse (new InputSource (new StringReader ("<r>a<b>b<!--c--><?p d?></b><![CDATA[e]]>f</r>")));
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals ("abef", DomAlgorithms.getTextContent (aRoot));
    assertNull (DomAlgorithms.getTextContent (aDoc));
    assertEquals ("c", DomAlgorithms.getTextContent (aRoot.getFirstChild ().getNextSibling ().getFirstChild ().getNextSibling ()));
    final Text aE = (Text) aRoot.getLastChild ().getPreviousSibling ();
    assertEquals ("ef", DomAlgorithms.getWholeText (aE));
    assertEquals ("a", DomAlgorithms.getWholeText ((Text) aRoot.getFirstChild ()));
  }
}
