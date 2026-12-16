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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.dom.IUserDataHandlerSource;

/**
 * Base class of all nodes of the compact DOM: a view of one entry of the arrays of the
 * {@link CompactDocument}. Every node is read-only; all modifying methods throw a
 * {@link DOMException} with code NO_MODIFICATION_ALLOWED_ERR. Navigation goes through the arrays,
 * node objects come from the cache of the document, so the same node is always the same object.
 *
 * @author Philip Helger
 */
@NotThreadSafe
abstract class AbstractCompactNode implements Node, IUserDataHandlerSource
{
  protected final CompactDocument m_aDoc;
  protected final int m_nIndex;

  /**
   * @param aDoc
   *        The document; <code>null</code> only for the document itself
   * @param nIndex
   *        The node index
   */
  AbstractCompactNode (@Nullable final CompactDocument aDoc, final int nIndex)
  {
    m_aDoc = aDoc != null ? aDoc : (CompactDocument) this;
    m_nIndex = nIndex;
  }

  @NonNull
  static DOMException readOnly ()
  {
    return new DOMException (DOMException.NO_MODIFICATION_ALLOWED_ERR,
                             "The compact ph-xml-parser DOM is read-only; import the node into a mutable document to change it");
  }

  @NonNull
  static DOMException notSupported (@NonNull final String sWhat)
  {
    return new DOMException (DOMException.NOT_SUPPORTED_ERR, sWhat + " is not supported by the read-only compact ph-xml-parser DOM");
  }

  /**
   * @return The index of this node in the arrays of the document; -1 for nodes outside the tree
   *         (attributes, doctype content).
   */
  final int getIndex ()
  {
    return m_nIndex;
  }

  /**
   * @return The parent index if this node knows it, {@link CompactDocument#PARENT_UNKNOWN}
   *         otherwise. Overridden by the nodes that cache it.
   */
  int getKnownParentIndex ()
  {
    return CompactDocument.PARENT_UNKNOWN;
  }

  public String getNodeValue () throws DOMException
  {
    return null;
  }

  public void setNodeValue (final String sNodeValue) throws DOMException
  {
    throw readOnly ();
  }

  public Node getParentNode ()
  {
    return m_aDoc.getNode (m_aDoc.getParentIndex (m_nIndex));
  }

  public NodeList getChildNodes ()
  {
    return new CompactChildList (m_aDoc, m_nIndex);
  }

  public Node getFirstChild ()
  {
    // this node is the parent of the result: pass it on for the parent index cache
    return m_aDoc.getNode (m_aDoc.getFirstChildIndex (m_nIndex), m_nIndex);
  }

  public Node getLastChild ()
  {
    return m_aDoc.getNode (m_aDoc.getLastChildIndex (m_nIndex), m_nIndex);
  }

  public Node getPreviousSibling ()
  {
    final int nParent = getKnownParentIndex ();
    return m_aDoc.getNode (m_aDoc.getPreviousSiblingIndex (m_nIndex, nParent), nParent);
  }

  public Node getNextSibling ()
  {
    // siblings share the parent
    return m_aDoc.getNode (m_aDoc.getNextSiblingIndex (m_nIndex), getKnownParentIndex ());
  }

  public NamedNodeMap getAttributes ()
  {
    return null;
  }

  public Document getOwnerDocument ()
  {
    return m_aDoc;
  }

  public Node insertBefore (final Node aNewChild, final Node aRefChild) throws DOMException
  {
    throw readOnly ();
  }

  public Node replaceChild (final Node aNewChild, final Node aOldChild) throws DOMException
  {
    throw readOnly ();
  }

  public Node removeChild (final Node aOldChild) throws DOMException
  {
    throw readOnly ();
  }

  public Node appendChild (final Node aNewChild) throws DOMException
  {
    throw readOnly ();
  }

  public boolean hasChildNodes ()
  {
    return m_aDoc.getFirstChildIndex (m_nIndex) >= 0;
  }

  public Node cloneNode (final boolean bDeep)
  {
    // a clone would be a new node outside the arrays, which the compact DOM cannot represent
    throw notSupported ("cloneNode");
  }

  public void normalize ()
  {
    // A compact document is normalised by construction: adjacent text is always one node
  }

  public boolean isSupported (final String sFeature, final String sVersion)
  {
    return m_aDoc.getImplementation ().hasFeature (sFeature, sVersion);
  }

  public String getNamespaceURI ()
  {
    return null;
  }

  public String getPrefix ()
  {
    return null;
  }

  public void setPrefix (final String sPrefix) throws DOMException
  {
    throw readOnly ();
  }

  public String getLocalName ()
  {
    return null;
  }

  public boolean hasAttributes ()
  {
    return false;
  }

  public String getBaseURI ()
  {
    // DOM Level 3 Core: null for attributes, character data and the declaration nodes, as in the
    // fast DOM; elements, processing instructions, entity references and the document override it
    return null;
  }

  public short compareDocumentPosition (final Node aOther) throws DOMException
  {
    return DomAlgorithms.compareDocumentPosition (this, aOther);
  }

  public String getTextContent () throws DOMException
  {
    return DomAlgorithms.getTextContent (this);
  }

  public void setTextContent (final String sTextContent) throws DOMException
  {
    throw readOnly ();
  }

  public boolean isSameNode (final Node aOther)
  {
    return this == aOther;
  }

  public String lookupPrefix (final String sNamespaceURI)
  {
    return DomAlgorithms.lookupPrefix (this, sNamespaceURI);
  }

  public boolean isDefaultNamespace (final String sNamespaceURI)
  {
    return DomAlgorithms.isDefaultNamespace (this, sNamespaceURI);
  }

  public String lookupNamespaceURI (final String sPrefix)
  {
    return DomAlgorithms.lookupNamespaceURI (this, sPrefix);
  }

  public boolean isEqualNode (final Node aArg)
  {
    return DomAlgorithms.isEqualNode (this, aArg);
  }

  public Object getFeature (final String sFeature, final String sVersion)
  {
    return isSupported (sFeature, sVersion) ? this : null;
  }

  public Object setUserData (final String sKey, final Object aData, final UserDataHandler aHandler)
  {
    // kept in one map of the document, so node objects have no field for it
    return m_aDoc.setUserData (this, sKey, aData, aHandler);
  }

  public Object getUserData (final String sKey)
  {
    return m_aDoc.getUserData (this, sKey);
  }

  public void callUserDataHandlers (@Nullable final Node aDst, final short nOperation)
  {
    m_aDoc.callUserDataHandlers (this, aDst, nOperation);
  }

  @Override
  public String toString ()
  {
    return "[" + getNodeName () + ": " + getNodeValue () + "]";
  }
}
