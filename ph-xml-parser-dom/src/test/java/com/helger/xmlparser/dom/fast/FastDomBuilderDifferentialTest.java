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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Entity;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.Notation;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Builds a set of documents with {@link FastDomBuilder} and with the JDK DOM using the same options
 * and compares the results.
 *
 * @author Philip Helger
 */
public final class FastDomBuilderDifferentialTest
{
  private static final List <String> DOCS = List.of (
                                                     // namespaces
                                                     "<?xml version='1.0' encoding='UTF-8'?>\n" +
                                                     "<!-- prolog comment --><?pi data?>\n" +
                                                     "<a:root xmlns:a='urn:a' xmlns='urn:default' a:attr='1' plain='2'>\n" +
                                                     "  <child xmlns:b='urn:b' b:x='y'>text<b:sub/></child>\n" +
                                                     "  <a:child xmlns=''><inner/></a:child>\n" +
                                                     "  <x:y xmlns:x='urn:x' xmlns:a='urn:a2'><a:z/></x:y>\n" +
                                                     "</a:root>\n<!-- epilog --><?epi?>",
                                                     // DTD with defaults, IDs, entities, notations
                                                     "<?xml version='1.0' standalone='no'?>\n" +
                                                     "<!DOCTYPE doc [\n" +
                                                     "<!ELEMENT doc (item*, note?)>\n" +
                                                     "<!ELEMENT item (#PCDATA|b)*>\n" +
                                                     "<!ELEMENT b (#PCDATA)>\n" +
                                                     "<!ELEMENT note EMPTY>\n" +
                                                     "<!ATTLIST doc version CDATA '1.0' xmlns:p CDATA #FIXED 'urn:p'>\n" +
                                                     "<!ATTLIST item id ID #IMPLIED kind (a|b|c) 'b' p:extra CDATA 'e'>\n" +
                                                     "<!ATTLIST note src ENTITY #IMPLIED>\n" +
                                                     "<!ENTITY ent 'replacement &amp; <b>bold</b> text'>\n" +
                                                     "<!ENTITY plain 'just text'>\n" +
                                                     "<!ENTITY empty ''>\n" +
                                                     "<!NOTATION gif PUBLIC '-//GIF//EN' 'viewer.exe'>\n" +
                                                     "<!NOTATION png SYSTEM 'png.exe'>\n" +
                                                     "<!ENTITY pic SYSTEM 'pic.gif' NDATA gif>\n" +
                                                     "]>\n" +
                                                     "<doc>\n" +
                                                     "  <item id='i1'>before &ent; after</item>\n" +
                                                     "  <item id='i2' kind='c'>&plain;&plain;&empty;x&#65;&#x42;&lt;&gt;&amp;&apos;&quot;</item>\n" +
                                                     "  <item>a<![CDATA[<cdata> & stuff]]>b<![CDATA[]]><![CDATA[x]]><![CDATA[y]]></item>\n" +
                                                     "  <note src='pic'/>\n" +
                                                     "</doc>",
                                                     // indentation and comments in content
                                                     "<r>\n" +
                                                     "    <a>1</a>\n" +
                                                     "    <!-- c1 -->\n" +
                                                     "    <b>2<!--c2-->3</b>\n" +
                                                     "    <c><?target   some data ?></c>\n" +
                                                     "\t\t<d/>\r\n" +
                                                     "    <e attr='  spaced  value\twith&#9;tab '>  lead and trail  </e>\n" +
                                                     "</r>",
                                                     // element content white space with a DTD
                                                     "<!DOCTYPE list [<!ELEMENT list (entry+)><!ELEMENT entry (#PCDATA)>]>\n" +
                                                     "<list>\n  <entry>one</entry>\n  <entry> two </entry>\n</list>",
                                                     // unusual names and long text
                                                     "<?xml version='1.0'?><root:with:colons a:b:c='1'><_x-y.z>" +
                                                     "0123456789".repeat (2000) +
                                                     "</_x-y.z><e>&#x10000;&#xD7FF;</e></root:with:colons>");

  private static DocumentBuilder _createJdkBuilder (final DomBuildOptions aOptions) throws Exception
  {
    final DocumentBuilderFactory aDBF = DocumentBuilderFactory.newDefaultInstance ();
    aDBF.setNamespaceAware (aOptions.isNamespaceAware ());
    aDBF.setExpandEntityReferences (aOptions.isExpandEntityReferences ());
    aDBF.setCoalescing (aOptions.isCoalescing ());
    aDBF.setIgnoringComments (aOptions.isIgnoringComments ());
    aDBF.setIgnoringElementContentWhitespace (aOptions.isIgnoringElementContentWhitespace ());
    return aDBF.newDocumentBuilder ();
  }

  private static String _ctx (final String sCtx, final Node aNode)
  {
    return sCtx + "/" + aNode.getNodeName ();
  }

  private static void _assertEqualsAttr (final String sCtx, final Attr aExp, final Attr aAct)
  {
    assertNotNull (sCtx + ": attribute missing", aAct);
    assertEquals (sCtx + ": value", aExp.getValue (), aAct.getValue ());
    assertEquals (sCtx + ": namespace", aExp.getNamespaceURI (), aAct.getNamespaceURI ());
    assertEquals (sCtx + ": prefix", aExp.getPrefix (), aAct.getPrefix ());
    assertEquals (sCtx + ": local name", aExp.getLocalName (), aAct.getLocalName ());
    assertEquals (sCtx + ": specified", Boolean.valueOf (aExp.getSpecified ()), Boolean.valueOf (aAct.getSpecified ()));
    assertEquals (sCtx + ": isId", Boolean.valueOf (aExp.isId ()), Boolean.valueOf (aAct.isId ()));
  }

  private static void _assertSameTree (final String sCtx,
                                       final Node aExp,
                                       final Node aAct,
                                       final boolean bCheckERChildren,
                                       final boolean bCheckECW)
  {
    final String sMyCtx = _ctx (sCtx, aExp);
    assertEquals (sMyCtx + ": type", aExp.getNodeType (), aAct.getNodeType ());
    assertEquals (sMyCtx + ": name", aExp.getNodeName (), aAct.getNodeName ());
    assertEquals (sMyCtx + ": local name", aExp.getLocalName (), aAct.getLocalName ());
    assertEquals (sMyCtx + ": namespace", aExp.getNamespaceURI (), aAct.getNamespaceURI ());
    assertEquals (sMyCtx + ": prefix", aExp.getPrefix (), aAct.getPrefix ());
    assertEquals (sMyCtx + ": value", aExp.getNodeValue (), aAct.getNodeValue ());
    if (bCheckECW && aExp.getNodeType () == Node.TEXT_NODE)
      assertEquals (sMyCtx + ": element content white space",
                    Boolean.valueOf (((Text) aExp).isElementContentWhitespace ()),
                    Boolean.valueOf (((Text) aAct).isElementContentWhitespace ()));
    if (aExp.getNodeType () == Node.ELEMENT_NODE)
    {
      final NamedNodeMap aExpAttrs = aExp.getAttributes ();
      final NamedNodeMap aActAttrs = aAct.getAttributes ();
      assertEquals (sMyCtx + ": attribute count", aExpAttrs.getLength (), aActAttrs.getLength ());
      for (int i = 0; i < aExpAttrs.getLength (); i++)
      {
        final Attr aExpAttr = (Attr) aExpAttrs.item (i);
        final Attr aActAttr = (Attr) (aExpAttr.getLocalName () != null ? aActAttrs.getNamedItemNS (aExpAttr.getNamespaceURI (),
                                                                                                    aExpAttr.getLocalName ())
                                                                       : aActAttrs.getNamedItem (aExpAttr.getNodeName ()));
        _assertEqualsAttr (sMyCtx + "/@" + aExpAttr.getNodeName (), aExpAttr, aActAttr);
      }
    }
    if (aExp.getNodeType () == Node.DOCUMENT_TYPE_NODE)
    {
      _assertSameDoctype (sMyCtx, (DocumentType) aExp, (DocumentType) aAct);
      return;
    }
    if (aExp.getNodeType () == Node.ENTITY_REFERENCE_NODE && !bCheckERChildren)
      return;
    Node aExpChild = aExp.getFirstChild ();
    Node aActChild = aAct.getFirstChild ();
    int nIndex = 0;
    while (aExpChild != null && aActChild != null)
    {
      _assertSameTree (sMyCtx + "[" + nIndex + "]", aExpChild, aActChild, bCheckERChildren, bCheckECW);
      aExpChild = aExpChild.getNextSibling ();
      aActChild = aActChild.getNextSibling ();
      nIndex++;
    }
    assertEquals (sMyCtx + ": more expected children at index " + nIndex, null, aExpChild);
    assertEquals (sMyCtx + ": more actual children at index " + nIndex, null, aActChild);
  }

  private static void _assertSameDoctype (final String sCtx, final DocumentType aExp, final DocumentType aAct)
  {
    assertEquals (sCtx + ": name", aExp.getName (), aAct.getName ());
    assertEquals (sCtx + ": public ID", aExp.getPublicId (), aAct.getPublicId ());
    assertEquals (sCtx + ": system ID", aExp.getSystemId (), aAct.getSystemId ());
    assertNotNull (sCtx + ": internal subset", aAct.getInternalSubset ());
    final NamedNodeMap aExpEntities = aExp.getEntities ();
    final NamedNodeMap aActEntities = aAct.getEntities ();
    assertEquals (sCtx + ": entity count", aExpEntities.getLength (), aActEntities.getLength ());
    for (int i = 0; i < aExpEntities.getLength (); i++)
    {
      final Entity aExpEntity = (Entity) aExpEntities.item (i);
      final Entity aActEntity = (Entity) aActEntities.getNamedItem (aExpEntity.getNodeName ());
      assertNotNull (sCtx + ": entity " + aExpEntity.getNodeName (), aActEntity);
      assertEquals (aExpEntity.getPublicId (), aActEntity.getPublicId ());
      assertEquals (aExpEntity.getNotationName (), aActEntity.getNotationName ());
      if (aExpEntity.getSystemId () == null)
        assertEquals (null, aActEntity.getSystemId ());
      else
        assertTrue (aExpEntity.getSystemId () + " vs " + aActEntity.getSystemId (),
                    aExpEntity.getSystemId ().endsWith (aActEntity.getSystemId ()));
    }
    final NamedNodeMap aExpNotations = aExp.getNotations ();
    final NamedNodeMap aActNotations = aAct.getNotations ();
    assertEquals (sCtx + ": notation count", aExpNotations.getLength (), aActNotations.getLength ());
    for (int i = 0; i < aExpNotations.getLength (); i++)
    {
      final Notation aExpNotation = (Notation) aExpNotations.item (i);
      final Notation aActNotation = (Notation) aActNotations.getNamedItem (aExpNotation.getNodeName ());
      assertNotNull (sCtx + ": notation " + aExpNotation.getNodeName (), aActNotation);
      assertEquals (aExpNotation.getPublicId (), aActNotation.getPublicId ());
      if (aExpNotation.getSystemId () == null)
        assertEquals (null, aActNotation.getSystemId ());
      else
        assertTrue (aExpNotation.getSystemId ().endsWith (aActNotation.getSystemId ()));
    }
  }

  private static void _compare (final String sXml, final DomBuildOptions aOptions) throws Exception
  {
    final String sCtx = "ns=" +
                        aOptions.isNamespaceAware () +
                        ",expand=" +
                        aOptions.isExpandEntityReferences () +
                        ",coalescing=" +
                        aOptions.isCoalescing () +
                        ",ignComments=" +
                        aOptions.isIgnoringComments () +
                        ",ignECW=" +
                        aOptions.isIgnoringElementContentWhitespace ();
    final Document aJdkDoc = _createJdkBuilder (aOptions).parse (new InputSource (new NonBlockingStringReader (sXml)));
    final FastDocument aFastDoc = FastDomTestHelper.parse (sXml, aOptions);

    assertEquals (sCtx, aJdkDoc.getXmlVersion (), aFastDoc.getXmlVersion ());
    assertEquals (sCtx, Boolean.valueOf (aJdkDoc.getXmlStandalone ()), Boolean.valueOf (aFastDoc.getXmlStandalone ()));
    _assertSameTree (sCtx, aJdkDoc, aFastDoc, false, true);

    if (aOptions.isExpandEntityReferences ())
    {
      // The generic algorithm in both directions on the document element
      final Node aJdkRoot = aJdkDoc.getDocumentElement ();
      final Node aFastRoot = aFastDoc.getDocumentElement ();
      assertTrue (sCtx, DomAlgorithms.isEqualNode (aJdkRoot, aFastRoot));
      assertTrue (sCtx, DomAlgorithms.isEqualNode (aFastRoot, aJdkRoot));
      assertTrue (sCtx, aFastRoot.isEqualNode (aJdkRoot));
      assertTrue (sCtx, aJdkRoot.isEqualNode (aFastRoot));
      // Xerces leaves out element content white space in textContent, DOM Level 3 does not
      if (aOptions.isIgnoringElementContentWhitespace ())
        assertEquals (sCtx, aJdkRoot.getTextContent (), aFastRoot.getTextContent ());

      // Importing the JDK tree into an empty document (default attributes are dropped) gives the
      // same result as with the JDK (which does not keep the element content white space flag)
      final Node aFastImported = new FastDocument ().importNode (aJdkRoot, true);
      final Node aJdkImported = _createJdkBuilder (aOptions).newDocument ().importNode (aJdkRoot, true);
      _assertSameTree (sCtx + "/import", aJdkImported, aFastImported, true, false);
      assertTrue (sCtx, DomAlgorithms.isEqualNode (aJdkImported, aFastImported));
    }
    // A deep clone is equal to the original
    final Node aClone = aFastDoc.getDocumentElement ().cloneNode (true);
    assertTrue (sCtx, aClone.isEqualNode (aFastDoc.getDocumentElement ()));
  }

  @Test
  public void testAllCombinations () throws Exception
  {
    for (final String sXml : DOCS)
      for (int nCombo = 0; nCombo < 32; nCombo++)
      {
        final DomBuildOptions aOptions = new DomBuildOptions ().setNamespaceAware ((nCombo & 1) != 0)
                                                               .setExpandEntityReferences ((nCombo & 2) != 0)
                                                               .setCoalescing ((nCombo & 4) != 0)
                                                               .setIgnoringComments ((nCombo & 8) != 0)
                                                               .setIgnoringElementContentWhitespace ((nCombo & 16) != 0);
        if (aOptions.isNamespaceAware () && sXml.contains ("root:with:colons"))
          continue;
        _compare (sXml, aOptions);
      }
  }
}
