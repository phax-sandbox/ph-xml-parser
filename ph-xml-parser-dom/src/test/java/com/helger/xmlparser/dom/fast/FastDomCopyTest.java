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
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Entity;
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.w3c.dom.UserDataHandler;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.DomBuildOptions;

/**
 * Tests cloning, importing and adopting nodes and the user data handlers of the fast DOM.
 *
 * @author Philip Helger
 */
public final class FastDomCopyTest
{
  private static final String DTD_XML = "<!DOCTYPE r [<!ATTLIST e def CDATA 'dv' id ID #IMPLIED>" +
                                        "<!ENTITY ent 'x<b>y</b>z'>]>" +
                                        "<r><e id='i1' a='1'>t<c/>&ent;</e></r>";

  private static final class RecordingHandler implements UserDataHandler
  {
    private final List <String> m_aEvents = new ArrayList <> ();

    public void handle (final short nOperation, final String sKey, final Object aData, final Node aSrc, final Node aDst)
    {
      m_aEvents.add (nOperation + ":" + sKey + ":" + aData + ":" + aSrc.getNodeName () + ":" + (aDst == null ? "null" : aDst.getNodeName ()));
    }
  }

  @Test
  public void testCloneNode () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse (DTD_XML);
    final Element aE = (Element) aDoc.getDocumentElement ().getFirstChild ();
    assertFalse (aE.getAttributeNode ("def").getSpecified ());

    final Element aShallow = (Element) aE.cloneNode (false);
    assertNull (aShallow.getParentNode ());
    assertFalse (aShallow.hasChildNodes ());
    assertEquals (3, aShallow.getAttributes ().getLength ());
    assertEquals ("1", aShallow.getAttribute ("a"));
    // unspecified attributes stay unspecified, ID attributes stay IDs
    assertFalse (aShallow.getAttributeNode ("def").getSpecified ());
    assertTrue (aShallow.getAttributeNode ("id").isId ());
    assertNotSame (aE.getAttributeNode ("a"), aShallow.getAttributeNode ("a"));

    final Element aDeep = (Element) aE.cloneNode (true);
    assertTrue (aDeep.isEqualNode (aE));
    assertEquals (5, aDeep.getChildNodes ().getLength ());
    assertEquals ("txyz", aDeep.getTextContent ());
    assertSame (aDoc, aDeep.getOwnerDocument ());

    // a directly cloned attribute is specified
    final Attr aDefClone = (Attr) aE.getAttributeNode ("def").cloneNode (false);
    assertTrue (aDefClone.getSpecified ());
    assertNull (aDefClone.getOwnerElement ());
    assertEquals ("dv", aDefClone.getValue ());

    final Text aText = (Text) aE.getFirstChild ().cloneNode (false);
    assertEquals ("t", aText.getData ());
    assertNull (aText.getParentNode ());

    // the clone of a document
    final Document aDocClone = (Document) aDoc.cloneNode (true);
    assertTrue (aDocClone.getDocumentElement ().isEqualNode (aDoc.getDocumentElement ()));
    assertNotNull (aDocClone.getDoctype ());
    assertSame (aDocClone, aDocClone.getDoctype ().getOwnerDocument ());
    assertSame (aDocClone, aDocClone.getDocumentElement ().getOwnerDocument ());
    assertNotNull (aDocClone.getElementById ("i1"));
  }

  @Test
  public void testCloneEntityReference () throws Exception
  {
    final FastDocument aDoc = FastDomTestHelper.parse (DTD_XML,
                                                       new DomBuildOptions ().setNamespaceAware (true)
                                                                             .setExpandEntityReferences (false));
    final Element aE = (Element) aDoc.getDocumentElement ().getFirstChild ();
    final EntityReference aRef = (EntityReference) aE.getLastChild ();
    assertEquals ("xyz", aRef.getTextContent ());
    // even a shallow clone gets the content
    final EntityReference aClone = (EntityReference) aRef.cloneNode (false);
    assertEquals ("xyz", aClone.getTextContent ());
    assertDOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR, () -> ((Text) aClone.getFirstChild ()).setData ("q"));
    // the Entity node got the content of the first reference
    final Entity aEntity = (Entity) aDoc.getDoctype ().getEntities ().getNamedItem ("ent");
    assertEquals ("xyz", aEntity.getTextContent ());
    assertEquals (3, aEntity.getChildNodes ().getLength ());
  }

  @Test
  public void testImportNode () throws Exception
  {
    final DocumentBuilderFactory aDBF = DocumentBuilderFactory.newDefaultInstance ();
    aDBF.setNamespaceAware (true);
    final Document aJdkDoc = aDBF.newDocumentBuilder ()
                                                   .parse (new InputSource (new NonBlockingStringReader ("<r xmlns:p='urn:p'><p:a x='1' p:y='2'>text<!--c--><?pi d?><![CDATA[cd]]></p:a></r>")));
    final FastDocument aDoc = new FastDocument ();
    final Node aImported = aDoc.importNode (aJdkDoc.getDocumentElement (), true);
    assertSame (aDoc, aImported.getOwnerDocument ());
    assertNull (aImported.getParentNode ());
    assertTrue (aImported.isEqualNode (aJdkDoc.getDocumentElement ()));
    aDoc.appendChild (aImported);
    final Element aA = (Element) aImported.getFirstChild ();
    assertEquals ("urn:p", aA.getNamespaceURI ());
    assertEquals ("2", aA.getAttributeNS ("urn:p", "y"));
    assertEquals (4, aA.getChildNodes ().getLength ());

    final Node aShallow = aDoc.importNode (aJdkDoc.getDocumentElement (), false);
    assertFalse (aShallow.hasChildNodes ());
    assertEquals (1, aShallow.getAttributes ().getLength ());

    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aDoc.importNode (aJdkDoc, true));
    assertDOMException (DOMException.NOT_SUPPORTED_ERR,
                        () -> aDoc.importNode (FastDOMImplementation.getInstance ().createDocumentType ("x", null, null), true));

    // importing from another fast document drops unspecified attributes and the ID property
    final FastDocument aSrc = FastDomTestHelper.parse (DTD_XML);
    final Element aE = (Element) aDoc.importNode (aSrc.getDocumentElement ().getFirstChild (), true);
    assertFalse (aE.hasAttribute ("def"));
    assertFalse (aE.getAttributeNode ("id").isId ());
    // the target document has no entity 'ent', so the expanded content stays text and elements
    assertEquals ("txyz", aE.getTextContent ());

    // import into a document with the same DTD defaults adds them again
    final FastDocument aTarget = (FastDocument) aSrc.cloneNode (false);
    final Element aE2 = (Element) aTarget.importNode (aSrc.getDocumentElement ().getFirstChild (), false);
    assertEquals ("dv", aE2.getAttribute ("def"));
    assertFalse (aE2.getAttributeNode ("def").getSpecified ());

    // an imported attribute is specified and has no owner
    final Attr aAttr = (Attr) aDoc.importNode (aSrc.getDocumentElement ().getFirstChild ().getAttributes ().getNamedItem ("def"), false);
    assertTrue (aAttr.getSpecified ());
    assertNull (aAttr.getOwnerElement ());
  }

  @Test
  public void testAdoptNode () throws Exception
  {
    final FastDocument aSrc = FastDomTestHelper.parse (DTD_XML);
    final FastDocument aDoc = new FastDocument ();
    final Element aE = (Element) aSrc.getDocumentElement ().getFirstChild ();
    final RecordingHandler aHandler = new RecordingHandler ();
    aE.setUserData ("k", "v", aHandler);
    aE.getFirstChild ().setUserData ("t", "tv", aHandler);

    assertSame (aE, aDoc.adoptNode (aE));
    assertNull (aE.getParentNode ());
    assertFalse (aSrc.getDocumentElement ().hasChildNodes ());
    assertSame (aDoc, aE.getOwnerDocument ());
    assertSame (aDoc, aE.getFirstChild ().getOwnerDocument ());
    assertSame (aDoc, aE.getAttributeNode ("a").getOwnerDocument ());
    // default attributes are discarded
    assertFalse (aE.hasAttribute ("def"));
    // user data moved
    assertEquals ("v", aE.getUserData ("k"));
    assertEquals ("tv", aE.getFirstChild ().getUserData ("t"));
    assertEquals (List.of (UserDataHandler.NODE_ADOPTED + ":k:v:e:null", UserDataHandler.NODE_ADOPTED + ":t:tv:#text:null"),
                  aHandler.m_aEvents);
    aDoc.appendChild (aE);
    assertSame (aE, aDoc.getDocumentElement ());

    // adopting an attribute removes it from its element
    final Attr aAttr = aE.getAttributeNode ("a");
    final FastDocument aThird = new FastDocument ();
    assertSame (aAttr, aThird.adoptNode (aAttr));
    assertFalse (aE.hasAttribute ("a"));
    assertNull (aAttr.getOwnerElement ());
    assertSame (aThird, aAttr.getOwnerDocument ());

    // adopting within the same document only removes the node from its parent
    final Node aChild = aE.getFirstChild ();
    assertSame (aChild, aDoc.adoptNode (aChild));
    assertNull (aChild.getParentNode ());

    assertNull (aDoc.adoptNode (DocumentBuilderFactory.newDefaultInstance ().newDocumentBuilder ().newDocument ().createElement ("x")));
    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aDoc.adoptNode (aSrc));
    assertDOMException (DOMException.NOT_SUPPORTED_ERR, () -> aDoc.adoptNode (aSrc.getDoctype ()));
  }

  @Test
  public void testUserData ()
  {
    final FastDocument aDoc = new FastDocument ();
    final Element aE = aDoc.createElement ("e");
    assertNull (aE.getUserData ("k"));
    assertNull (aE.setUserData ("k", "v1", null));
    assertEquals ("v1", aE.setUserData ("k", "v2", null));
    assertEquals ("v2", aE.getUserData ("k"));
    assertEquals ("v2", aE.setUserData ("k", null, null));
    assertNull (aE.getUserData ("k"));
    assertNull (aE.setUserData ("other", null, null));

    final RecordingHandler aHandler = new RecordingHandler ();
    aE.setUserData ("k", "v", aHandler);
    aE.appendChild (aDoc.createTextNode ("x")).setUserData ("tk", "tv", aHandler);
    aE.setAttribute ("a", "1");
    aE.getAttributeNode ("a").setUserData ("ak", "av", aHandler);
    final Node aClone = aE.cloneNode (true);
    assertEquals (List.of (UserDataHandler.NODE_CLONED + ":ak:av:a:a",
                           UserDataHandler.NODE_CLONED + ":k:v:e:e",
                           UserDataHandler.NODE_CLONED + ":tk:tv:#text:#text"),
                  aHandler.m_aEvents);
    // the user data is not copied
    assertNull (aClone.getUserData ("k"));
    aHandler.m_aEvents.clear ();

    final FastDocument aOther = new FastDocument ();
    aOther.importNode (aE, false);
    assertEquals (List.of (UserDataHandler.NODE_IMPORTED + ":ak:av:a:a", UserDataHandler.NODE_IMPORTED + ":k:v:e:e"),
                  aHandler.m_aEvents);

    // user data on an orphan document type moves with it into the document
    final Node aDT = FastDOMImplementation.getInstance ().createDocumentType ("r", null, null);
    aDT.setUserData ("dk", "dv", null);
    final Document aNewDoc = FastDOMImplementation.getInstance ().createDocument (null, "r", (DocumentType) aDT);
    assertSame (aNewDoc, aDT.getOwnerDocument ());
    assertEquals ("dv", aDT.getUserData ("dk"));
  }
}
