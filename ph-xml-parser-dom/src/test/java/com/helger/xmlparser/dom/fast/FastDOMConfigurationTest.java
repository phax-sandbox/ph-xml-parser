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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.DOMErrorHandler;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMStringList;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests of {@link FastDOMConfiguration} and its effect on {@link FastDocument#normalizeDocument()}
 * as DOM Level 3 Core section 1.4 defines the parameters.
 *
 * @author Philip Helger
 */
public final class FastDOMConfigurationTest
{
  private static final String [] BOOLEAN_PARAMS = { FastDOMConfiguration.CDATA_SECTIONS,
                                                    FastDOMConfiguration.COMMENTS,
                                                    FastDOMConfiguration.ELEMENT_CONTENT_WHITESPACE,
                                                    FastDOMConfiguration.ENTITIES,
                                                    FastDOMConfiguration.NAMESPACES,
                                                    FastDOMConfiguration.NAMESPACE_DECLARATIONS,
                                                    FastDOMConfiguration.SPLIT_CDATA_SECTIONS,
                                                    FastDOMConfiguration.WELL_FORMED };
  private static final String [] FALSE_ONLY_PARAMS = { FastDOMConfiguration.CANONICAL_FORM,
                                                       FastDOMConfiguration.CHECK_CHARACTER_NORMALIZATION,
                                                       FastDOMConfiguration.DATATYPE_NORMALIZATION,
                                                       FastDOMConfiguration.NORMALIZE_CHARACTERS,
                                                       FastDOMConfiguration.VALIDATE,
                                                       FastDOMConfiguration.VALIDATE_IF_SCHEMA };

  @Test
  public void testBooleanParameters ()
  {
    final FastDOMConfiguration aCfg = (FastDOMConfiguration) new FastDocument ().getDomConfig ();
    for (final String sName : BOOLEAN_PARAMS)
    {
      // default true
      assertEquals (sName, Boolean.TRUE, aCfg.getParameter (sName));
      assertTrue (sName, aCfg.canSetParameter (sName, Boolean.FALSE));
      assertTrue (sName, aCfg.canSetParameter (sName, Boolean.TRUE));
      assertTrue (sName, aCfg.canSetParameter (sName, null));
      aCfg.setParameter (sName, Boolean.FALSE);
      assertEquals (sName, Boolean.FALSE, aCfg.getParameter (sName));
      // null resets to the default
      aCfg.setParameter (sName, null);
      assertEquals (sName, Boolean.TRUE, aCfg.getParameter (sName));
    }
    for (final String sName : FALSE_ONLY_PARAMS)
    {
      assertEquals (sName, Boolean.FALSE, aCfg.getParameter (sName));
      assertFalse (sName, aCfg.canSetParameter (sName, Boolean.TRUE));
      assertTrue (sName, aCfg.canSetParameter (sName, Boolean.FALSE));
      // setting the supported value is allowed
      aCfg.setParameter (sName, Boolean.FALSE);
      aCfg.setParameter (sName, null);
      assertEquals (sName, Boolean.FALSE, aCfg.getParameter (sName));
      assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aCfg.setParameter (sName, Boolean.TRUE));
    }
    // the typed getters
    aCfg.setParameter (FastDOMConfiguration.SPLIT_CDATA_SECTIONS, Boolean.FALSE);
    aCfg.setParameter (FastDOMConfiguration.WELL_FORMED, Boolean.FALSE);
    aCfg.setParameter (FastDOMConfiguration.CDATA_SECTIONS, Boolean.FALSE);
    aCfg.setParameter (FastDOMConfiguration.NAMESPACES, Boolean.FALSE);
    aCfg.setParameter (FastDOMConfiguration.ENTITIES, Boolean.FALSE);
    assertFalse (aCfg.isSplitCDataSections ());
    assertFalse (aCfg.isWellFormed ());
    assertFalse (aCfg.isCDataSections ());
    assertFalse (aCfg.isNamespaces ());
    assertFalse (aCfg.isEntities ());
    assertTrue (aCfg.isComments ());

    // infoset false has no effect
    aCfg.setParameter (FastDOMConfiguration.INFOSET, Boolean.FALSE);
    assertFalse (aCfg.isCDataSections ());
    assertFalse (aCfg.isNamespaces ());
    // infoset true sets the infoset parameters
    aCfg.setParameter (FastDOMConfiguration.INFOSET, Boolean.TRUE);
    assertTrue (aCfg.isNamespaces ());
    assertTrue (aCfg.isWellFormed ());
    assertFalse (aCfg.isCDataSections ());
    assertEquals (Boolean.TRUE, aCfg.getParameter ("Infoset"));
  }

  @Test
  public void testErrorHandler ()
  {
    final FastDOMConfiguration aCfg = (FastDOMConfiguration) new FastDocument ().getDomConfig ();
    assertNull (aCfg.getErrorHandler ());
    assertNull (aCfg.getParameter (FastDOMConfiguration.ERROR_HANDLER));
    final DOMErrorHandler aEH = aError -> true;
    assertTrue (aCfg.canSetParameter (FastDOMConfiguration.ERROR_HANDLER, aEH));
    assertTrue (aCfg.canSetParameter (FastDOMConfiguration.ERROR_HANDLER, null));
    assertFalse (aCfg.canSetParameter (FastDOMConfiguration.ERROR_HANDLER, "no"));
    aCfg.setParameter ("Error-Handler", aEH);
    assertSame (aEH, aCfg.getErrorHandler ());
    assertSame (aEH, aCfg.getParameter (FastDOMConfiguration.ERROR_HANDLER));
    aCfg.setParameter (FastDOMConfiguration.ERROR_HANDLER, null);
    assertNull (aCfg.getErrorHandler ());
  }

  @Test
  public void testUnknownAndInvalid ()
  {
    final FastDOMConfiguration aCfg = (FastDOMConfiguration) new FastDocument ().getDomConfig ();
    assertFalse (aCfg.canSetParameter (null, Boolean.TRUE));
    assertFalse (aCfg.canSetParameter ("unknown", null));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.setParameter (null, Boolean.TRUE));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.getParameter (null));
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.setParameter ("unknown", null));
    // an unknown name is NOT_FOUND_ERR even with a value of the wrong type
    assertDOMException (DOMException.NOT_FOUND_ERR, () -> aCfg.setParameter ("unknown", "x"));
  }

  @Test
  public void testParameterNames ()
  {
    final DOMStringList aNames = new FastDocument ().getDomConfig ().getParameterNames ();
    assertEquals (BOOLEAN_PARAMS.length + FALSE_ONLY_PARAMS.length + 2, aNames.getLength ());
    for (final String sName : BOOLEAN_PARAMS)
      assertTrue (aNames.contains (sName));
    for (final String sName : FALSE_ONLY_PARAMS)
      assertTrue (aNames.contains (sName));
    assertTrue (aNames.contains (FastDOMConfiguration.INFOSET));
    assertTrue (aNames.contains (FastDOMConfiguration.ERROR_HANDLER));
    assertEquals (FastDOMConfiguration.CANONICAL_FORM, aNames.item (0));
    assertNull (aNames.item (-1));
    assertNull (aNames.item (aNames.getLength ()));
  }

  @Test
  public void testNormalizeCDataSections () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<a>x<![CDATA[<y>]]>z<b><![CDATA[c]]></b></a>");
    aDoc.getDomConfig ().setParameter (FastDOMConfiguration.CDATA_SECTIONS, Boolean.FALSE);
    aDoc.normalizeDocument ();
    // DOM Level 3: CDATA sections become text nodes, merged with adjacent text
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals (Node.TEXT_NODE, aRoot.getFirstChild ().getNodeType ());
    assertEquals ("x<y>z", aRoot.getFirstChild ().getNodeValue ());
    assertEquals ("b", aRoot.getFirstChild ().getNextSibling ().getNodeName ());
    assertEquals (Node.TEXT_NODE, aRoot.getLastChild ().getFirstChild ().getNodeType ());
    assertEquals ("c", aRoot.getLastChild ().getTextContent ());
  }

  @Test
  public void testNormalizeEntities () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<!DOCTYPE a [<!ENTITY e 'in <b>bold</b>'><!ENTITY empty ''>]><a>x&e;y&empty;z</a>",
                                                       new DomBuildOptions ().setNamespaceAware (true)
                                                                             .setExpandEntityReferences (false));
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals (Node.ENTITY_REFERENCE_NODE, aRoot.getFirstChild ().getNextSibling ().getNodeType ());
    aDoc.getDomConfig ().setParameter (FastDOMConfiguration.ENTITIES, Boolean.FALSE);
    aDoc.normalizeDocument ();
    // DOM Level 3: entity references are replaced by their expansion, text nodes are merged
    assertEquals ("xin ", aRoot.getFirstChild ().getNodeValue ());
    final Node aB = aRoot.getFirstChild ().getNextSibling ();
    assertEquals ("b", aB.getNodeName ());
    assertEquals ("yz", aB.getNextSibling ().getNodeValue ());
    assertSame (aB.getNextSibling (), aRoot.getLastChild ());
    // the copies are no longer read-only
    ((Element) aB).setAttribute ("x", "1");
  }

  @Test
  public void testNormalizeElementContentWhitespace () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse ("<!DOCTYPE a [<!ELEMENT a (b*)><!ELEMENT b (#PCDATA)>]><a>\n  <b> x </b>\n</a>");
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals (3, aRoot.getChildNodes ().getLength ());
    aDoc.getDomConfig ().setParameter (FastDOMConfiguration.ELEMENT_CONTENT_WHITESPACE, Boolean.FALSE);
    aDoc.normalizeDocument ();
    // only the white space in element content is removed
    assertEquals (1, aRoot.getChildNodes ().getLength ());
    assertEquals (" x ", aRoot.getFirstChild ().getTextContent ());
  }

  @Test
  public void testNormalizeNamespaces () throws Exception
  {
    final FastDocument aDoc = new FastDocument ();
    final Element aRoot = aDoc.createElementNS ("urn:d", "root");
    aDoc.appendChild (aRoot);
    // an element in no namespace below an element with a default namespace
    final Element aNoNS = aDoc.createElementNS (null, "plain");
    aRoot.appendChild (aNoNS);
    // a prefixed attribute without declaration
    aNoNS.setAttributeNS ("urn:p", "p:att", "v");
    // an xml: attribute needs no declaration
    aNoNS.setAttributeNS ("http://www.w3.org/XML/1998/namespace", "xml:lang", "en");
    // a declaration with another value is replaced on the element
    final Element aRedeclared = aDoc.createElementNS ("urn:q", "q:e");
    aRedeclared.setAttributeNS ("http://www.w3.org/2000/xmlns/", "xmlns:q", "urn:other");
    aRoot.appendChild (aRedeclared);

    aDoc.normalizeDocument ();
    assertEquals ("urn:d", aRoot.getAttributeNS ("http://www.w3.org/2000/xmlns/", "xmlns"));
    assertTrue (aNoNS.hasAttributeNS ("http://www.w3.org/2000/xmlns/", "xmlns"));
    assertEquals ("", aNoNS.getAttributeNS ("http://www.w3.org/2000/xmlns/", "xmlns"));
    assertEquals ("urn:p", aNoNS.getAttributeNS ("http://www.w3.org/2000/xmlns/", "p"));
    assertFalse (aNoNS.hasAttributeNS ("http://www.w3.org/2000/xmlns/", "xml"));
    assertEquals ("urn:q", aRedeclared.getAttributeNS ("http://www.w3.org/2000/xmlns/", "q"));
    assertEquals ("urn:q", aRedeclared.lookupNamespaceURI ("q"));

    // a second normalisation changes nothing
    aDoc.normalizeDocument ();
    // p:att, xml:lang, xmlns and xmlns:p
    assertEquals (4, aNoNS.getAttributes ().getLength ());

    // without "namespaces" no fix-up takes place
    final Element aNew = aDoc.createElementNS ("urn:new", "n:new");
    aRoot.appendChild (aNew);
    aDoc.getDomConfig ().setParameter (FastDOMConfiguration.NAMESPACES, Boolean.FALSE);
    aDoc.normalizeDocument ();
    assertFalse (aNew.hasAttributes ());
  }
}
