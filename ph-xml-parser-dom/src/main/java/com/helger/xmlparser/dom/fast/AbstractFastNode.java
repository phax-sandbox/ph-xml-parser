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

import java.util.ArrayList;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.dom.IUserDataHandlerSource;

/**
 * Base class of all nodes of the fast DOM. A node has three references: its owner (the parent, the
 * owner element of an attribute, or the owner document if it has neither), its next sibling and its
 * previous sibling. The previous sibling of the first child is the last child of the parent, so a
 * parent only needs a reference to its first child.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractFastNode implements Node, IUserDataHandlerSource
{
  /** m_aOwner is the parent (or the owner element of an attribute) */
  static final int F_OWNED = 0x0001;
  /** The node is read-only */
  static final int F_READONLY = 0x0002;
  /** Attribute: specified */
  static final int F_SPECIFIED = 0x0004;
  /** Attribute: is an ID */
  static final int F_ID = 0x0008;
  /** Text: white space in element content */
  static final int F_ELEMENT_CONTENT_WS = 0x0010;
  /** Attribute: the children were materialised */
  static final int F_ATTR_CHILDREN = 0x0020;
  /** Attribute: shift of the DTD type code */
  static final int ATTR_TYPE_SHIFT = 8;
  /** Attribute: mask of the DTD type code */
  static final int ATTR_TYPE_MASK = 0x0f00;

  /** The parent if F_OWNED is set, the owner document otherwise */
  AbstractFastNode m_aOwner;
  AbstractFastNode m_aNext;
  /** The previous sibling; for the first child the last child */
  AbstractFastNode m_aPrev;
  short m_nFlags;

  AbstractFastNode (@Nullable final FastDocument aDoc)
  {
    m_aOwner = aDoc;
  }

  final boolean hasFlag (final int nFlag)
  {
    return (m_nFlags & nFlag) != 0;
  }

  final void setFlag (final int nFlag, final boolean bSet)
  {
    if (bSet)
      m_nFlags = (short) (m_nFlags | nFlag);
    else
      m_nFlags = (short) (m_nFlags & ~nFlag);
  }

  /**
   * @return The owner document of this node; for a document the document itself. May be
   *         <code>null</code> only for a document type not yet used with a document.
   */
  @Nullable
  FastDocument getOwnerFastDocument ()
  {
    // Leaf nodes have no document field: an owned node asks its parent (parents keep m_aDoc),
    // an unowned one keeps the document in m_aOwner directly
    if ((m_nFlags & F_OWNED) != 0)
      return m_aOwner.getOwnerFastDocument ();
    return (FastDocument) m_aOwner;
  }

  /**
   * @return The parent node as a {@link AbstractFastParentNode} or <code>null</code>.
   */
  @Nullable
  AbstractFastParentNode getFastParent ()
  {
    return (m_nFlags & F_OWNED) != 0 ? (AbstractFastParentNode) m_aOwner : null;
  }

  /**
   * @return <code>true</code> if this node is read-only (content of entities and entity references,
   *         notations, entities)
   */
  public final boolean isReadOnlyNode ()
  {
    return (m_nFlags & F_READONLY) != 0;
  }

  final void checkWritable ()
  {
    if ((m_nFlags & F_READONLY) != 0)
      throw FastDomHelper.noModification ();
  }

  final void markModified ()
  {
    // One counter per document: every cache keyed on it (child index and length, live element
    // lists, ID map) is dropped on the next access
    final FastDocument aDoc = getOwnerFastDocument ();
    if (aDoc != null)
      aDoc.m_nModCount++;
  }

  /**
   * @return The next node in document order after aNode within aRoot, not entering the children of
   *         aNode; <code>null</code> at the end.
   */
  @Nullable
  static AbstractFastNode getNextInPreorderSkippingChildren (@NonNull final AbstractFastNode aNode, @NonNull final AbstractFastNode aRoot)
  {
    AbstractFastNode aCur = aNode;
    while (aCur != aRoot)
    {
      if (aCur.m_aNext != null)
        return aCur.m_aNext;
      aCur = aCur.getFastParent ();
      if (aCur == null)
        return null;
    }
    return null;
  }

  /**
   * @return The next node in document order after aNode within aRoot (attributes are not visited);
   *         <code>null</code> at the end.
   */
  @Nullable
  static AbstractFastNode getNextInPreorder (@NonNull final AbstractFastNode aNode, @NonNull final AbstractFastNode aRoot)
  {
    if (aNode instanceof final AbstractFastParentNode aParent && aParent.m_aFirstChild != null)
      return aParent.m_aFirstChild;
    return getNextInPreorderSkippingChildren (aNode, aRoot);
  }

  /**
   * Internal: marks this node (and with bDeep its subtree, including attributes) read-only. Used by
   * tree builders for entity and entity reference content.
   *
   * @param bDeep
   *        <code>true</code> to include all descendants
   */
  public final void internalSetReadOnly (final boolean bDeep)
  {
    AbstractFastNode aCur = this;
    while (aCur != null)
    {
      aCur.m_nFlags |= F_READONLY;
      if (aCur instanceof final FastElement aElement)
        aElement.setAttributesReadOnly ();
      if (!bDeep)
        break;
      aCur = getNextInPreorder (aCur, this);
    }
  }

  /**
   * @param bCreate
   *        <code>true</code> to create the map if it does not exist
   * @return The user data map of this node. May be <code>null</code>.
   */
  @Nullable
  Map <String, FastUserData> getUserDataMap (final boolean bCreate)
  {
    final FastDocument aDoc = getOwnerFastDocument ();
    // User data lives in one identity map of the document instead of a field per node, so nodes
    // without user data pay nothing for it
    return aDoc == null ? null : aDoc.getUserDataMapOf (this, bCreate);
  }

  /**
   * Calls the user data handlers of a node.
   *
   * @param aSrc
   *        The node whose handlers are called
   * @param aDst
   *        The new node or <code>null</code>
   * @param nOperation
   *        One of the {@link UserDataHandler} constants
   */
  static void callUserDataHandlers (@NonNull final AbstractFastNode aSrc, @Nullable final Node aDst, final short nOperation)
  {
    final Map <String, FastUserData> aMap = aSrc.getUserDataMap (false);
    if (aMap == null || aMap.isEmpty ())
      return;
    // Iterate over a copy: a handler may set or remove user data of the source node
    for (final Map.Entry <String, FastUserData> aEntry : new ArrayList <> (aMap.entrySet ()))
    {
      final FastUserData aUD = aEntry.getValue ();
      if (aUD.m_aHandler != null)
        aUD.m_aHandler.handle (nOperation, aEntry.getKey (), aUD.m_aData, aSrc, aDst);
    }
  }

  public final void callUserDataHandlers (@Nullable final Node aDst, final short nOperation)
  {
    callUserDataHandlers (this, aDst, nOperation);
  }

  public String getNodeValue ()
  {
    return null;
  }

  public void setNodeValue (final String sNodeValue)
  {
    // No effect for nodes whose value is defined as null
  }

  public Node getParentNode ()
  {
    return (m_nFlags & F_OWNED) != 0 ? m_aOwner : null;
  }

  public NodeList getChildNodes ()
  {
    return FastEmptyNodeList.INSTANCE;
  }

  public Node getFirstChild ()
  {
    return null;
  }

  public Node getLastChild ()
  {
    return null;
  }

  public Node getPreviousSibling ()
  {
    if ((m_nFlags & F_OWNED) == 0)
      return null;
    // The previous reference of the first child is the last child, not a sibling
    return ((AbstractFastParentNode) m_aOwner).m_aFirstChild == this ? null : m_aPrev;
  }

  public Node getNextSibling ()
  {
    return m_aNext;
  }

  public NamedNodeMap getAttributes ()
  {
    return null;
  }

  public Document getOwnerDocument ()
  {
    return getOwnerFastDocument ();
  }

  public Node insertBefore (final Node aNewChild, final Node aRefChild)
  {
    throw FastDomHelper.hierarchy ("Nodes of type " + getNodeType () + " have no children");
  }

  public Node replaceChild (final Node aNewChild, final Node aOldChild)
  {
    throw FastDomHelper.hierarchy ("Nodes of type " + getNodeType () + " have no children");
  }

  // A node without children has no child to remove, but a read-only one reports that first
  public Node removeChild (final Node aOldChild)
  {
    checkWritable ();
    throw FastDomHelper.notFound ("The node is not a child of this node");
  }

  public Node appendChild (final Node aNewChild)
  {
    throw FastDomHelper.hierarchy ("Nodes of type " + getNodeType () + " have no children");
  }

  public boolean hasChildNodes ()
  {
    return false;
  }

  public Node cloneNode (final boolean bDeep)
  {
    return FastNodeCopier.copy (this, getOwnerFastDocument (), bDeep, UserDataHandler.NODE_CLONED);
  }

  public void normalize ()
  {
    // nothing to normalise without children
  }

  public boolean isSupported (final String sFeature, final String sVersion)
  {
    return FastDOMImplementation.getInstance ().hasFeature (sFeature, sVersion);
  }

  public String getNamespaceURI ()
  {
    return null;
  }

  public String getPrefix ()
  {
    return null;
  }

  public void setPrefix (final String sPrefix)
  {
    // No effect for nodes other than elements and attributes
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
    return null;
  }

  public short compareDocumentPosition (final Node aOther)
  {
    return DomAlgorithms.compareDocumentPosition (this, aOther);
  }

  public String getTextContent ()
  {
    return DomAlgorithms.getTextContent (this);
  }

  public void setTextContent (final String sTextContent)
  {
    // No effect for documents, document types and notations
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

  public boolean isEqualNode (final Node aOther)
  {
    return DomAlgorithms.isEqualNode (this, aOther);
  }

  public Object getFeature (final String sFeature, final String sVersion)
  {
    return isSupported (sFeature, sVersion) ? this : null;
  }

  public Object setUserData (final String sKey, final Object aData, final UserDataHandler aHandler)
  {
    if (aData == null)
    {
      final Map <String, FastUserData> aMap = getUserDataMap (false);
      if (aMap == null)
        return null;
      final FastUserData aOld = aMap.remove (sKey);
      return aOld == null ? null : aOld.m_aData;
    }
    final Map <String, FastUserData> aMap = getUserDataMap (true);
    if (aMap == null)
      return null;
    final FastUserData aOld = aMap.put (sKey, new FastUserData (aData, aHandler));
    return aOld == null ? null : aOld.m_aData;
  }

  public Object getUserData (final String sKey)
  {
    final Map <String, FastUserData> aMap = getUserDataMap (false);
    if (aMap == null)
      return null;
    final FastUserData aUD = aMap.get (sKey);
    return aUD == null ? null : aUD.m_aData;
  }

  @Override
  public String toString ()
  {
    return "[" + getNodeName () + ": " + getNodeValue () + "]";
  }
}
