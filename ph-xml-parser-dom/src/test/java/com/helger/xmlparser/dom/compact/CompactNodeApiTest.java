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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.Comment;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Entity;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Notation;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.w3c.dom.TypeInfo;
import org.w3c.dom.UserDataHandler;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.PhXmlCompactDocumentBuilderFactory;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;

/**
 * Tests of the DOM Level 3 Core API of the compact DOM nodes: accessors, the read-only and
 * not-supported operations, and the declaration nodes of the document type.
 *
 * @author Philip Helger
 */
public final class CompactNodeApiTest
{
  private static final String XML = "<?xml version='1.0' encoding='UTF-8' standalone='yes'?>\n" +
                                    "<!DOCTYPE p:root [\n" +
                                    "<!ATTLIST p:root id ID #IMPLIED>\n" +
                                    "<!ENTITY ent 'entity <i>text</i>'>\n" +
                                    "<!NOTATION gif PUBLIC '-//GIF//EN' 'viewer.exe'>\n" +
                                    "<!NOTATION png SYSTEM 'png.exe'>\n" +
                                    "<!ENTITY pic PUBLIC '-//PIC//EN' 'pic.gif' NDATA gif>\n" +
                                    "]>\n" +
                                    "<p:root xmlns:p='urn:p' xmlns='urn:d' id='r1' p:a='v' e=''>" +
                                    "text<![CDATA[cdata]]>&ent;<!--comment--><?target data?><child/>" +
                                    "</p:root>";

  @NonNull
  private static Document _parse (@NonNull final String sXml, final boolean bExpandEntities) throws Exception
  {
    final PhXmlDocumentBuilderFactory aDBF = new PhXmlCompactDocumentBuilderFactory ();
    aDBF.setNamespaceAware (true);
    aDBF.setExpandEntityReferences (bExpandEntities);
    final InputSource aIS = new InputSource (new NonBlockingStringReader (sXml));
    aIS.setSystemId ("http://example.org/dir/doc.xml");
    return aDBF.newDocumentBuilder ().parse (aIS);
  }

  @FunctionalInterface
  private interface IThrowingRunnable
  {
    void run () throws Exception;
  }

  private static void _assertDOMException (final short nCode, @NonNull final IThrowingRunnable aRunnable)
  {
    try
    {
      aRunnable.run ();
      fail ("Expected DOMException with code " + nCode);
    }
    catch (final DOMException ex)
    {
      assertEquals (ex.getMessage (), nCode, ex.code);
    }
    catch (final Exception ex)
    {
      throw new IllegalStateException ("Unexpected exception", ex);
    }
  }

  private static void _assertReadOnly (@NonNull final IThrowingRunnable aRunnable)
  {
    _assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, aRunnable);
  }

  private static void _assertNotSupported (@NonNull final IThrowingRunnable aRunnable)
  {
    _assertDOMException (DOMException.NOT_SUPPORTED_ERR, aRunnable);
  }

  /** The common read-only operations of {@link Node} */
  private static void _assertNodeReadOnly (@NonNull final Node aNode)
  {
    _assertReadOnly (() -> aNode.setNodeValue ("x"));
    _assertReadOnly (() -> aNode.setTextContent ("x"));
    _assertReadOnly (() -> aNode.setPrefix ("x"));
    _assertReadOnly (() -> aNode.appendChild (aNode));
    _assertReadOnly (() -> aNode.insertBefore (aNode, null));
    _assertReadOnly (() -> aNode.replaceChild (aNode, aNode));
    _assertReadOnly (() -> aNode.removeChild (aNode));
    _assertNotSupported (() -> aNode.cloneNode (false));
    // normalize changes nothing in a normalised tree and so is allowed
    aNode.normalize ();
  }

  /** A declaration node: no parent, siblings or children, read-only */
  private static void _assertDetached (@NonNull final Document aDoc, @NonNull final Node aNode)
  {
    assertNull (aNode.getParentNode ());
    assertNull (aNode.getFirstChild ());
    assertNull (aNode.getLastChild ());
    assertNull (aNode.getPreviousSibling ());
    assertNull (aNode.getNextSibling ());
    assertFalse (aNode.hasChildNodes ());
    assertEquals (0, aNode.getChildNodes ().getLength ());
    assertSame (aDoc, aNode.getOwnerDocument ());
    assertNull (aNode.getNodeValue ());
    _assertNodeReadOnly (aNode);
  }

  @Test
  public void testDocument () throws Exception
  {
    final Document aDoc = _parse (XML, false);
    assertEquals ("#document", aDoc.getNodeName ());
    assertNull (aDoc.getNodeValue ());
    assertNull (aDoc.getParentNode ());
    assertNull (aDoc.getNextSibling ());
    assertNull (aDoc.getPreviousSibling ());
    assertNull (aDoc.getOwnerDocument ());
    assertNull (aDoc.getAttributes ());
    assertFalse (aDoc.hasAttributes ());
    // DOM Level 3: textContent of a document is null
    assertNull (aDoc.getTextContent ());
    assertEquals ("http://example.org/dir/doc.xml", aDoc.getBaseURI ());
    assertEquals ("http://example.org/dir/doc.xml", aDoc.getDocumentURI ());
    assertEquals ("UTF-8", aDoc.getInputEncoding ());
    assertEquals ("UTF-8", aDoc.getXmlEncoding ());
    assertEquals ("1.0", aDoc.getXmlVersion ());
    assertTrue (aDoc.getXmlStandalone ());
    assertTrue (aDoc.getStrictErrorChecking ());
    aDoc.setStrictErrorChecking (false);
    assertFalse (aDoc.getStrictErrorChecking ());
    assertTrue (aDoc.isSupported ("Core", "2.0"));
    assertSame (aDoc, aDoc.getFeature ("Core", "3.0"));
    assertNull (aDoc.getFeature ("unknown-feature", null));
    assertTrue (aDoc.isSameNode (aDoc));
    assertFalse (aDoc.isSameNode (aDoc.getDocumentElement ()));
    assertTrue (aDoc instanceof CompactDocument);
    assertTrue (((CompactDocument) aDoc).getNodeCount () > 5);
    assertTrue (((CompactDocument) aDoc).getCharacterCount () > 0);

    _assertNodeReadOnly (aDoc);
    _assertReadOnly (() -> aDoc.setXmlStandalone (false));
    _assertReadOnly (() -> aDoc.setXmlVersion ("1.0"));
    _assertReadOnly (() -> aDoc.setDocumentURI ("urn:x"));
    _assertReadOnly (() -> aDoc.adoptNode (aDoc.getDocumentElement ()));
    _assertReadOnly (() -> aDoc.renameNode (aDoc.getDocumentElement (), null, "x"));
    _assertNotSupported (() -> aDoc.createElement ("x"));
    _assertNotSupported (() -> aDoc.createElementNS ("urn:x", "x"));
    _assertNotSupported (() -> aDoc.createDocumentFragment ());
    _assertNotSupported (() -> aDoc.createTextNode ("x"));
    _assertNotSupported (() -> aDoc.createComment ("x"));
    _assertNotSupported (() -> aDoc.createCDATASection ("x"));
    _assertNotSupported (() -> aDoc.createProcessingInstruction ("x", "y"));
    _assertNotSupported (() -> aDoc.createAttribute ("x"));
    _assertNotSupported (() -> aDoc.createAttributeNS ("urn:x", "x"));
    _assertNotSupported (() -> aDoc.createEntityReference ("x"));
    _assertNotSupported (() -> aDoc.importNode (aDoc.getDocumentElement (), true));
    // normalizeDocument has nothing to do on a read-only document
    aDoc.normalizeDocument ();

    assertNull (aDoc.getElementById (null));
    assertNull (aDoc.getElementById ("unknown"));
    assertEquals ("p:root", aDoc.getElementById ("r1").getTagName ());
    assertEquals (0, aDoc.getElementsByTagName (null).getLength ());
    assertEquals (1, aDoc.getElementsByTagName ("child").getLength ());
    // p:root, i (from the entity) and child
    assertEquals (3, aDoc.getElementsByTagName ("*").getLength ());
  }

  @Test
  public void testDocumentWithoutElementChildren () throws Exception
  {
    final Document aDoc = _parse ("<?pi?><!--c--><a/>", true);
    assertEquals ("a", aDoc.getDocumentElement ().getNodeName ());
    assertEquals (Node.PROCESSING_INSTRUCTION_NODE, aDoc.getFirstChild ().getNodeType ());
    assertEquals (Node.ELEMENT_NODE, aDoc.getLastChild ().getNodeType ());
    assertNull (aDoc.getDoctype ());
    assertNull (aDoc.getXmlEncoding ());
    assertFalse (aDoc.getXmlStandalone ());
  }

  @Test
  public void testElement () throws Exception
  {
    final Document aDoc = _parse (XML, false);
    final Element aRoot = aDoc.getDocumentElement ();
    assertEquals ("p:root", aRoot.getTagName ());
    assertEquals ("urn:p", aRoot.getNamespaceURI ());
    assertEquals ("p", aRoot.getPrefix ());
    assertEquals ("root", aRoot.getLocalName ());
    assertNull (aRoot.getNodeValue ());
    assertSame (aDoc, aRoot.getOwnerDocument ());
    assertSame (aDoc, aRoot.getParentNode ());
    assertTrue (aRoot.hasAttributes ());
    assertTrue (aRoot.hasChildNodes ());
    assertEquals ("http://example.org/dir/doc.xml", aRoot.getBaseURI ());
    assertTrue (aRoot.isSupported ("XML", "1.0"));
    assertNotNull (aRoot.toString ());

    assertTrue (aRoot.hasAttribute ("id"));
    assertTrue (aRoot.hasAttribute ("p:a"));
    assertFalse (aRoot.hasAttribute ("a"));
    assertFalse (aRoot.hasAttribute (null));
    assertTrue (aRoot.hasAttributeNS ("urn:p", "a"));
    assertTrue (aRoot.hasAttributeNS (null, "e"));
    assertTrue (aRoot.hasAttributeNS ("", "e"));
    assertFalse (aRoot.hasAttributeNS ("urn:other", "a"));
    assertFalse (aRoot.hasAttributeNS ("urn:p", null));
    assertEquals ("v", aRoot.getAttributeNS ("urn:p", "a"));
    // DOM Level 3: the empty string for an attribute that has no value
    assertEquals ("", aRoot.getAttributeNS ("urn:p", "missing"));
    assertEquals ("", aRoot.getAttribute ("missing"));
    assertNull (aRoot.getAttributeNode ("missing"));
    assertNull (aRoot.getAttributeNodeNS ("urn:p", "missing"));
    assertEquals ("a", aRoot.getAttributeNodeNS ("urn:p", "a").getLocalName ());
    assertEquals ("urn:p", aRoot.lookupNamespaceURI ("p"));
    assertTrue (aRoot.isDefaultNamespace ("urn:d"));
    assertFalse (aRoot.isDefaultNamespace ("urn:p"));

    final TypeInfo aTI = aRoot.getSchemaTypeInfo ();
    assertNull (aTI.getTypeName ());
    assertNull (aTI.getTypeNamespace ());
    assertFalse (aTI.isDerivedFrom ("http://www.w3.org/2001/XMLSchema", "anyType", TypeInfo.DERIVATION_RESTRICTION));

    _assertNodeReadOnly (aRoot);
    _assertReadOnly (() -> aRoot.setAttribute ("x", "y"));
    _assertReadOnly (() -> aRoot.setAttributeNS (null, "x", "y"));
    _assertReadOnly (() -> aRoot.removeAttribute ("id"));
    _assertReadOnly (() -> aRoot.removeAttributeNS ("urn:p", "a"));
    _assertReadOnly (() -> aRoot.setAttributeNode (aRoot.getAttributeNode ("id")));
    _assertReadOnly (() -> aRoot.setAttributeNodeNS (aRoot.getAttributeNode ("id")));
    _assertReadOnly (() -> aRoot.removeAttributeNode (aRoot.getAttributeNode ("id")));
    _assertReadOnly (() -> aRoot.setIdAttribute ("id", true));
    _assertReadOnly (() -> aRoot.setIdAttributeNS (null, "id", true));
    _assertReadOnly (() -> aRoot.setIdAttributeNode (aRoot.getAttributeNode ("id"), true));

    // getElementsByTagNameNS with the wildcards and the empty namespace
    final Element aChild = (Element) aRoot.getLastChild ();
    assertEquals ("child", aChild.getLocalName ());
    assertEquals ("urn:d", aChild.getNamespaceURI ());
    assertFalse (aChild.hasAttributes ());
    assertFalse (aChild.hasChildNodes ());
    assertFalse (aChild.hasAttribute ("id"));
    assertEquals (1, aRoot.getElementsByTagNameNS ("urn:d", "child").getLength ());
    assertEquals (1, aRoot.getElementsByTagNameNS ("*", "child").getLength ());
    // i (from the entity, in the default namespace) and child
    assertEquals (2, aRoot.getElementsByTagNameNS ("urn:d", "*").getLength ());
    assertEquals (0, aRoot.getElementsByTagNameNS ("", "child").getLength ());
    assertEquals (0, aRoot.getElementsByTagNameNS (null, "child").getLength ());
    assertEquals (3, aDoc.getElementsByTagNameNS ("*", "*").getLength ());
  }

  @Test
  public void testElementsByTagNameNSWithoutNamespaces () throws Exception
  {
    // DOM Level 1 nodes (no local name): only "*" and "*" matches them, as in the JDK
    final PhXmlDocumentBuilderFactory aDBF = new PhXmlCompactDocumentBuilderFactory ();
    final Document aDoc = aDBF.newDocumentBuilder ()
                              .parse (new InputSource (new NonBlockingStringReader ("<a><b/></a>")));
    assertNull (aDoc.getDocumentElement ().getLocalName ());
    assertEquals (2, aDoc.getElementsByTagNameNS ("*", "*").getLength ());
    assertEquals (0, aDoc.getElementsByTagNameNS ("*", "b").getLength ());
    assertEquals (0, aDoc.getElementsByTagNameNS (null, "b").getLength ());
    assertEquals (1, aDoc.getElementsByTagName ("b").getLength ());
  }

  @Test
  public void testAttributes () throws Exception
  {
    final Document aDoc = _parse (XML, false);
    final Element aRoot = aDoc.getDocumentElement ();
    final NamedNodeMap aAttrs = aRoot.getAttributes ();
    // xmlns:p, xmlns, id, p:a and e
    assertEquals (5, aAttrs.getLength ());
    assertNull (aAttrs.item (-1));
    assertNull (aAttrs.item (5));
    assertSame (aRoot.getAttributeNode ("id"), aAttrs.getNamedItem ("id"));
    assertNull (aAttrs.getNamedItem ("missing"));
    assertSame (aRoot.getAttributeNodeNS ("urn:p", "a"), aAttrs.getNamedItemNS ("urn:p", "a"));
    _assertReadOnly (() -> aAttrs.setNamedItem (aAttrs.item (0)));
    _assertReadOnly (() -> aAttrs.setNamedItemNS (aAttrs.item (0)));
    _assertReadOnly (() -> aAttrs.removeNamedItem ("id"));
    _assertReadOnly (() -> aAttrs.removeNamedItemNS ("urn:p", "a"));

    final Attr aID = aRoot.getAttributeNode ("id");
    assertEquals ("id", aID.getName ());
    assertEquals ("r1", aID.getValue ());
    assertEquals ("r1", aID.getNodeValue ());
    assertEquals ("r1", aID.getTextContent ());
    assertTrue (aID.isId ());
    assertTrue (aID.getSpecified ());
    assertSame (aRoot, aID.getOwnerElement ());
    // DOM Level 3: an attribute has no parent, no siblings and no base URI
    assertNull (aID.getParentNode ());
    assertNull (aID.getPreviousSibling ());
    assertNull (aID.getNextSibling ());
    assertNull (aID.getBaseURI ());
    assertNull (aID.getSchemaTypeInfo ().getTypeName ());
    assertEquals ("[id=\"r1\"]", aID.toString ());
    _assertReadOnly (() -> aID.setValue ("x"));
    _assertNodeReadOnly (aID);
    assertFalse (aRoot.getAttributeNodeNS ("urn:p", "a").isId ());

    // The text child of an attribute: identity is kept
    assertTrue (aID.hasChildNodes ());
    final Text aText = (Text) aID.getFirstChild ();
    assertSame (aText, aID.getLastChild ());
    assertSame (aText, aID.getFirstChild ());
    final NodeList aChildren = aID.getChildNodes ();
    assertEquals (1, aChildren.getLength ());
    assertSame (aText, aChildren.item (0));
    assertNull (aChildren.item (1));
    assertNull (aChildren.item (-1));

    assertEquals ("#text", aText.getNodeName ());
    assertEquals (Node.TEXT_NODE, aText.getNodeType ());
    assertEquals ("r1", aText.getNodeValue ());
    assertEquals ("r1", aText.getData ());
    assertEquals ("r1", aText.getTextContent ());
    assertEquals ("r1", aText.getWholeText ());
    assertEquals (2, aText.getLength ());
    assertEquals ("1", aText.substringData (1, 5));
    assertFalse (aText.isElementContentWhitespace ());
    assertSame (aID, aText.getParentNode ());
    assertSame (aDoc, aText.getOwnerDocument ());
    assertNull (aText.getFirstChild ());
    assertNull (aText.getLastChild ());
    assertNull (aText.getNextSibling ());
    assertNull (aText.getPreviousSibling ());
    assertFalse (aText.hasChildNodes ());
    assertEquals (0, aText.getChildNodes ().getLength ());
    _assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (3, 1));
    _assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (-1, 1));
    _assertDOMException (DOMException.INDEX_SIZE_ERR, () -> aText.substringData (0, -1));
    _assertReadOnly (() -> aText.setData ("x"));
    _assertReadOnly (() -> aText.appendData ("x"));
    _assertReadOnly (() -> aText.insertData (0, "x"));
    _assertReadOnly (() -> aText.deleteData (0, 1));
    _assertReadOnly (() -> aText.replaceData (0, 1, "x"));
    _assertReadOnly (() -> aText.splitText (1));
    _assertReadOnly (() -> aText.replaceWholeText ("x"));
    _assertReadOnly (() -> aText.setNodeValue ("x"));

    // An empty attribute value has no text child
    final Attr aEmpty = aRoot.getAttributeNode ("e");
    assertEquals ("", aEmpty.getValue ());
    assertFalse (aEmpty.hasChildNodes ());
    assertNull (aEmpty.getFirstChild ());
    assertNull (aEmpty.getLastChild ());
    assertEquals (0, aEmpty.getChildNodes ().getLength ());
    assertNull (aEmpty.getChildNodes ().item (0));
  }

  @Test
  public void testCharacterData () throws Exception
  {
    final Document aDoc = _parse (XML, false);
    final Element aRoot = aDoc.getDocumentElement ();
    final Text aText = (Text) aRoot.getFirstChild ();
    assertEquals ("text", aText.getData ());
    assertEquals ("ex", aText.substringData (1, 2));
    // DOM Level 3: the logically-adjacent text nodes, also CDATA sections and the text at the start
    // of an entity reference, up to the element in it
    assertEquals ("textcdataentity ", aText.getWholeText ());
    assertFalse (aText.isElementContentWhitespace ());
    assertNull (aText.getAttributes ());
    assertNull (aText.getBaseURI ());
    assertFalse (aText.hasChildNodes ());
    assertEquals ("[#text: text]", aText.toString ());
    _assertReadOnly (() -> aText.splitText (1));
    _assertReadOnly (() -> aText.replaceWholeText ("x"));
    _assertReadOnly (() -> aText.setData ("x"));
    _assertReadOnly (() -> aText.appendData ("x"));
    _assertReadOnly (() -> aText.insertData (0, "x"));
    _assertReadOnly (() -> aText.deleteData (0, 1));
    _assertReadOnly (() -> aText.replaceData (0, 1, "x"));
    _assertNodeReadOnly (aText);

    final Node aCData = aText.getNextSibling ();
    assertEquals (Node.CDATA_SECTION_NODE, aCData.getNodeType ());
    assertEquals ("#cdata-section", aCData.getNodeName ());
    assertEquals ("cdata", aCData.getNodeValue ());
    assertSame (aText, aCData.getPreviousSibling ());

    final Node aRef = aCData.getNextSibling ();
    assertEquals (Node.ENTITY_REFERENCE_NODE, aRef.getNodeType ());
    assertEquals ("ent", aRef.getNodeName ());
    assertEquals ("http://example.org/dir/doc.xml", aRef.getBaseURI ());
    assertEquals ("entity text", aRef.getTextContent ());
    assertEquals ("i", aRef.getLastChild ().getNodeName ());
    _assertNodeReadOnly (aRef);

    final Comment aComment = (Comment) aRef.getNextSibling ();
    assertEquals ("#comment", aComment.getNodeName ());
    assertEquals ("comment", aComment.getData ());
    assertEquals ("comment", aComment.getTextContent ());
    assertEquals (7, aComment.getLength ());
    _assertReadOnly (() -> aComment.appendData ("x"));

    final ProcessingInstruction aPI = (ProcessingInstruction) aComment.getNextSibling ();
    assertEquals ("target", aPI.getTarget ());
    assertEquals ("target", aPI.getNodeName ());
    assertEquals ("data", aPI.getData ());
    assertEquals ("data", aPI.getNodeValue ());
    assertEquals ("data", aPI.getTextContent ());
    assertFalse (aPI.hasChildNodes ());
    assertEquals ("http://example.org/dir/doc.xml", aPI.getBaseURI ());
    _assertReadOnly (() -> aPI.setData ("x"));
    _assertNodeReadOnly (aPI);
  }

  @Test
  public void testDocumentType () throws Exception
  {
    final Document aDoc = _parse (XML, false);
    final DocumentType aDT = aDoc.getDoctype ();
    assertSame (aDT, aDoc.getFirstChild ());
    assertEquals ("p:root", aDT.getName ());
    assertEquals ("p:root", aDT.getNodeName ());
    assertNull (aDT.getNodeValue ());
    // DOM Level 3: textContent of a document type is null
    assertNull (aDT.getTextContent ());
    assertNull (aDT.getPublicId ());
    assertNull (aDT.getSystemId ());
    assertTrue (aDT.getInternalSubset ().contains ("<!NOTATION gif PUBLIC '-//GIF//EN' 'viewer.exe'>"));
    assertFalse (aDT.hasChildNodes ());
    assertSame (aDoc, aDT.getParentNode ());
    _assertNodeReadOnly (aDT);

    final NamedNodeMap aNotations = aDT.getNotations ();
    assertEquals (2, aNotations.getLength ());
    assertNull (aNotations.item (2));
    assertNull (aNotations.item (-1));
    assertNull (aNotations.getNamedItem ("unknown"));
    assertNull (aNotations.getNamedItemNS (null, "gif"));
    _assertReadOnly (() -> aNotations.setNamedItem (aNotations.item (0)));
    _assertReadOnly (() -> aNotations.setNamedItemNS (aNotations.item (0)));
    _assertReadOnly (() -> aNotations.removeNamedItem ("gif"));
    _assertReadOnly (() -> aNotations.removeNamedItemNS (null, "gif"));

    final Notation aGif = (Notation) aNotations.getNamedItem ("gif");
    assertEquals (Node.NOTATION_NODE, aGif.getNodeType ());
    assertEquals ("gif", aGif.getNodeName ());
    assertEquals ("-//GIF//EN", aGif.getPublicId ());
    assertTrue (aGif.getSystemId ().endsWith ("viewer.exe"));
    _assertDetached (aDoc, aGif);
    final Notation aPng = (Notation) aNotations.getNamedItem ("png");
    assertNull (aPng.getPublicId ());
    assertTrue (aPng.getSystemId ().endsWith ("png.exe"));

    final NamedNodeMap aEntities = aDT.getEntities ();
    assertEquals (2, aEntities.getLength ());
    final Entity aEnt = (Entity) aEntities.getNamedItem ("ent");
    assertEquals (Node.ENTITY_NODE, aEnt.getNodeType ());
    assertEquals ("ent", aEnt.getNodeName ());
    assertNull (aEnt.getPublicId ());
    assertNull (aEnt.getSystemId ());
    assertNull (aEnt.getNotationName ());
    // DOM Level 3: only known for external parsed entities
    assertNull (aEnt.getInputEncoding ());
    assertNull (aEnt.getXmlEncoding ());
    assertNull (aEnt.getXmlVersion ());
    final Entity aPic = (Entity) aEntities.getNamedItem ("pic");
    assertEquals ("-//PIC//EN", aPic.getPublicId ());
    assertTrue (aPic.getSystemId ().endsWith ("pic.gif"));
    assertEquals ("gif", aPic.getNotationName ());
    _assertDetached (aDoc, aPic);
  }

  @Test
  public void testUserData () throws Exception
  {
    final Document aDoc = _parse (XML, true);
    final Element aRoot = aDoc.getDocumentElement ();
    final Node aText = aRoot.getFirstChild ();

    // nothing set yet
    assertNull (aRoot.getUserData ("k"));
    assertNull (aRoot.setUserData ("k", null, null));

    final List <String> aCalls = new ArrayList <> ();
    final UserDataHandler aHandler = (nOperation, sKey, aData, aSrc, aDst) -> aCalls.add (sKey + "=" + aData);
    assertNull (aRoot.setUserData ("k", "v1", aHandler));
    // another node without user data
    assertNull (aText.getUserData ("k"));
    assertNull (aText.setUserData ("k", null, null));
    // DOM Level 3: setUserData returns the previous value
    assertEquals ("v1", aRoot.setUserData ("k", "v2", aHandler));
    assertEquals ("v2", aRoot.getUserData ("k"));
    assertNull (aRoot.getUserData ("other"));

    // import into a mutable document calls the handler with NODE_IMPORTED
    final Document aMutable = aDoc.getImplementation ().createDocument (null, null, null);
    aMutable.importNode (aRoot, false);
    assertEquals (List.of ("k=v2"), aCalls);
    // a node without handlers
    aMutable.importNode (aText, false);
    assertEquals (1, aCalls.size ());

    // null removes the value
    assertEquals ("v2", aRoot.setUserData ("k", null, null));
    assertNull (aRoot.getUserData ("k"));
  }
}
