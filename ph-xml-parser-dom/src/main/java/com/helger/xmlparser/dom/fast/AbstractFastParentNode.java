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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Base class of all nodes that may have children. The node is its own (live) child node list. The
 * index of the last {@link #item(int)} access and the child count are cached in the document, so
 * sequential access is O(1) per call.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractFastParentNode extends AbstractFastNode implements NodeList
{
  // Parents keep their document directly, so getOwnerFastDocument of a leaf takes at most one
  // step up; the last child is m_aFirstChild.m_aPrev
  FastDocument m_aDoc;
  AbstractFastNode m_aFirstChild;

  AbstractFastParentNode (@Nullable final FastDocument aDoc)
  {
    super (aDoc);
    m_aDoc = aDoc;
  }

  @Override
  @Nullable
  FastDocument getOwnerFastDocument ()
  {
    return m_aDoc;
  }

  /**
   * Called before the children are accessed (attributes create their text child lazily).
   */
  void beforeChildAccess ()
  {}

  /**
   * Called after the children changed (attributes update their value).
   */
  void afterChildChange ()
  {}

  /**
   * @param nType
   *        Node type
   * @return <code>true</code> if a node of this type may be a child of this node.
   */
  boolean isAllowedChildType (final short nType)
  {
    switch (nType)
    {
      case Node.ELEMENT_NODE:
      case Node.TEXT_NODE:
      case Node.CDATA_SECTION_NODE:
      case Node.COMMENT_NODE:
      case Node.PROCESSING_INSTRUCTION_NODE:
      case Node.ENTITY_REFERENCE_NODE:
        return true;
      default:
        return false;
    }
  }

  /**
   * Additional checks before a child is inserted (the document checks the number of elements and
   * document types).
   *
   * @param aNew
   *        The node (or fragment) to insert
   * @param aReplaced
   *        The child that is replaced or <code>null</code>
   */
  void checkNewChild (@NonNull final AbstractFastNode aNew, @Nullable final AbstractFastNode aReplaced)
  {}

  /**
   * Links a node into the child list without any check.
   *
   * @param aNew
   *        The node to insert. Must not have a parent.
   * @param aRef
   *        The child to insert before or <code>null</code> to append
   */
  final void linkBefore (@NonNull final AbstractFastNode aNew, @Nullable final AbstractFastNode aRef)
  {
    aNew.m_aOwner = this;
    aNew.m_nFlags |= F_OWNED;
    final AbstractFastNode aFirst = m_aFirstChild;
    if (aFirst == null)
    {
      // A single child is its own last child
      m_aFirstChild = aNew;
      aNew.m_aPrev = aNew;
      aNew.m_aNext = null;
    }
    else
      if (aRef == null)
      {
        final AbstractFastNode aLast = aFirst.m_aPrev;
        aLast.m_aNext = aNew;
        aNew.m_aPrev = aLast;
        aNew.m_aNext = null;
        aFirst.m_aPrev = aNew;
      }
      else
        if (aRef == aFirst)
        {
          // The new first child takes over the reference to the last child
          aNew.m_aNext = aRef;
          aNew.m_aPrev = aRef.m_aPrev;
          aRef.m_aPrev = aNew;
          m_aFirstChild = aNew;
        }
        else
        {
          final AbstractFastNode aPrev = aRef.m_aPrev;
          aPrev.m_aNext = aNew;
          aNew.m_aPrev = aPrev;
          aNew.m_aNext = aRef;
          aRef.m_aPrev = aNew;
        }
  }

  /**
   * Removes a child from the child list without any check. Afterwards the child is owned by the
   * document.
   *
   * @param aChild
   *        The child to remove. Must be a child of this node.
   */
  final void unlink (@NonNull final AbstractFastNode aChild)
  {
    final AbstractFastNode aPrev = aChild.m_aPrev;
    final AbstractFastNode aNext = aChild.m_aNext;
    if (aChild == m_aFirstChild)
    {
      // aPrev is the last child: the next one becomes first and takes it over
      m_aFirstChild = aNext;
      if (aNext != null)
        aNext.m_aPrev = aPrev;
    }
    else
    {
      aPrev.m_aNext = aNext;
      if (aNext != null)
        aNext.m_aPrev = aPrev;
      else
        // The last child was removed: the first child must point to the new last one
        m_aFirstChild.m_aPrev = aPrev;
    }
    aChild.m_aNext = null;
    aChild.m_aPrev = null;
    // A detached node still knows its owner document
    aChild.m_aOwner = m_aDoc;
    aChild.m_nFlags &= ~F_OWNED;
  }

  /**
   * Internal fast path for tree builders: appends a child without any check.
   *
   * @param aChild
   *        The child to append. Must belong to the same document and must not have a parent.
   */
  public final void internalAppendChild (@NonNull final AbstractFastNode aChild)
  {
    // Unchecked, but counted like every other change of a child list
    linkBefore (aChild, null);
    m_aDoc.m_nModCount++;
  }

  @Nullable
  private Node _insertBefore (@Nullable final Node aNewChild,
                              @Nullable final Node aRefChild,
                              @Nullable final AbstractFastNode aReplaced)
  {
    beforeChildAccess ();
    checkWritable ();
    if (aNewChild == null)
      throw FastDomHelper.hierarchy ("The new child is null");
    if (!(aNewChild instanceof final AbstractFastNode aNew))
      throw FastDomHelper.wrongDocument ();
    final short nNewType = aNew.getNodeType ();
    if (nNewType == Node.DOCUMENT_NODE)
      throw FastDomHelper.hierarchy ("A document cannot be inserted");
    // Moving the node out of a read-only parent would modify that parent
    final AbstractFastParentNode aNewParent = aNew.getFastParent ();
    if (aNewParent != null && aNewParent.isReadOnlyNode ())
      throw FastDomHelper.noModification ();
    final FastDocument aNewDoc = aNew.getOwnerFastDocument ();
    // A document type from DOMImplementation.createDocumentType has no document yet and may be
    // added to any document
    if (aNewDoc != m_aDoc && !(aNewDoc == null && nNewType == Node.DOCUMENT_TYPE_NODE && this == m_aDoc))
      throw FastDomHelper.wrongDocument ();
    if (nNewType == Node.DOCUMENT_FRAGMENT_NODE)
    {
      for (AbstractFastNode aChild = ((AbstractFastParentNode) aNew).m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
        if (!isAllowedChildType (aChild.getNodeType ()))
          throw FastDomHelper.hierarchy ("A child of the fragment is not allowed here");
    }
    else
      if (!isAllowedChildType (nNewType))
        throw FastDomHelper.hierarchy ("A node of type " + nNewType + " is not allowed as a child here");
    // Inserting an ancestor (or the node itself) would create a cycle
    for (AbstractFastNode aCur = this; aCur != null; aCur = aCur.getFastParent ())
      if (aCur == aNew)
        throw FastDomHelper.hierarchy ("The new child is an ancestor of this node");
    checkNewChild (aNew, aReplaced);
    AbstractFastNode aRef = null;
    if (aRefChild != null)
    {
      if (!(aRefChild instanceof final AbstractFastNode aRealRef) || aRealRef.getFastParent () != this)
        throw FastDomHelper.notFound ("The reference node is not a child of this node");
      aRef = aRealRef;
    }
    // Inserting a node before itself changes nothing
    if (aNew == aRef)
      return aNew;
    if (nNewType == Node.DOCUMENT_FRAGMENT_NODE)
    {
      final AbstractFastParentNode aFragment = (AbstractFastParentNode) aNew;
      AbstractFastNode aChild;
      // The children of a fragment are moved, the fragment stays behind empty
      while ((aChild = aFragment.m_aFirstChild) != null)
      {
        aFragment.unlink (aChild);
        linkBefore (aChild, aRef);
      }
    }
    else
    {
      if (aNewParent != null)
      {
        aNewParent.unlink (aNew);
        aNewParent.afterChildChange ();
      }
      linkBefore (aNew, aRef);
    }
    m_aDoc.m_nModCount++;
    afterChildChange ();
    return aNew;
  }

  @Override
  public NodeList getChildNodes ()
  {
    beforeChildAccess ();
    return this;
  }

  @Override
  public Node getFirstChild ()
  {
    beforeChildAccess ();
    return m_aFirstChild;
  }

  @Override
  public Node getLastChild ()
  {
    beforeChildAccess ();
    return m_aFirstChild == null ? null : m_aFirstChild.m_aPrev;
  }

  @Override
  public boolean hasChildNodes ()
  {
    beforeChildAccess ();
    return m_aFirstChild != null;
  }

  public int getLength ()
  {
    beforeChildAccess ();
    final FastDocument aDoc = m_aDoc;
    // One cache entry per document (not per node, to keep the nodes small) serves the usual
    // for (i < getLength ()) loop
    if (aDoc.m_aLenParent == this && aDoc.m_nLenModCount == aDoc.m_nModCount)
      return aDoc.m_nLen;
    int nLen = 0;
    for (AbstractFastNode aChild = m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
      nLen++;
    aDoc.m_aLenParent = this;
    aDoc.m_nLenModCount = aDoc.m_nModCount;
    aDoc.m_nLen = nLen;
    return nLen;
  }

  public Node item (final int nIndex)
  {
    beforeChildAccess ();
    if (nIndex < 0 || m_aFirstChild == null)
      return null;
    final FastDocument aDoc = m_aDoc;
    AbstractFastNode aCur;
    int nCur;
    // Continue from the last item () position of this parent, so a sequential loop is linear;
    // below half of that position it is shorter to start again from the first child
    if (aDoc.m_aIdxParent == this && aDoc.m_nIdxModCount == aDoc.m_nModCount && nIndex >= (aDoc.m_nIdxIndex >> 1))
    {
      aCur = aDoc.m_aIdxNode;
      nCur = aDoc.m_nIdxIndex;
    }
    else
    {
      aCur = m_aFirstChild;
      nCur = 0;
    }
    while (nCur < nIndex)
    {
      aCur = aCur.m_aNext;
      if (aCur == null)
        return null;
      nCur++;
    }
    while (nCur > nIndex)
    {
      aCur = aCur.m_aPrev;
      nCur--;
    }
    aDoc.m_aIdxParent = this;
    aDoc.m_aIdxNode = aCur;
    aDoc.m_nIdxIndex = nCur;
    aDoc.m_nIdxModCount = aDoc.m_nModCount;
    return aCur;
  }

  @Override
  public Node insertBefore (final Node aNewChild, final Node aRefChild)
  {
    return _insertBefore (aNewChild, aRefChild, null);
  }

  @Override
  public Node appendChild (final Node aNewChild)
  {
    return _insertBefore (aNewChild, null, null);
  }

  @Override
  public Node removeChild (final Node aOldChild)
  {
    beforeChildAccess ();
    checkWritable ();
    if (!(aOldChild instanceof final AbstractFastNode aOld) || aOld.getFastParent () != this)
      throw FastDomHelper.notFound ("The node is not a child of this node");
    unlink (aOld);
    m_aDoc.m_nModCount++;
    afterChildChange ();
    return aOld;
  }

  @Override
  public Node replaceChild (final Node aNewChild, final Node aOldChild)
  {
    beforeChildAccess ();
    checkWritable ();
    if (!(aOldChild instanceof final AbstractFastNode aOld) || aOld.getFastParent () != this)
      throw FastDomHelper.notFound ("The node to replace is not a child of this node");
    if (aNewChild == aOldChild)
      return aOld;
    // aOld is passed as the replaced node, so the document may replace its only element or
    // document type
    _insertBefore (aNewChild, aOld, aOld);
    unlink (aOld);
    m_aDoc.m_nModCount++;
    afterChildChange ();
    return aOld;
  }

  /**
   * Merges adjacent text nodes among the children and removes empty ones.
   *
   * @return <code>true</code> if something changed
   */
  final boolean normalizeTextChildren ()
  {
    boolean bChanged = false;
    AbstractFastNode aChild = m_aFirstChild;
    while (aChild != null)
    {
      AbstractFastNode aNext = aChild.m_aNext;
      if (aChild.getNodeType () == Node.TEXT_NODE)
      {
        final FastText aText = (FastText) aChild;
        if (aNext != null && aNext.getNodeType () == Node.TEXT_NODE)
        {
          final StringBuilder aSB = new StringBuilder (aText.m_sData);
          boolean bECW = aText.hasFlag (F_ELEMENT_CONTENT_WS);
          while (aNext != null && aNext.getNodeType () == Node.TEXT_NODE)
          {
            aSB.append (((FastText) aNext).m_sData);
            bECW &= aNext.hasFlag (F_ELEMENT_CONTENT_WS);
            final AbstractFastNode aNextNext = aNext.m_aNext;
            unlink (aNext);
            aNext = aNextNext;
          }
          aText.m_sData = aSB.toString ();
          aText.setFlag (F_ELEMENT_CONTENT_WS, bECW);
          bChanged = true;
        }
        if (aText.m_sData.isEmpty ())
        {
          unlink (aText);
          bChanged = true;
        }
      }
      aChild = aNext;
    }
    if (bChanged)
      afterChildChange ();
    return bChanged;
  }

  @Override
  public void normalize ()
  {
    boolean bChanged = false;
    AbstractFastNode aCur = this;
    while (aCur != null)
    {
      // Read-only nodes (entity reference content) must not change; the walk passes through them
      if (!aCur.isReadOnlyNode ())
      {
        if (aCur instanceof final AbstractFastParentNode aParent && aParent.m_aFirstChild != null)
          bChanged |= aParent.normalizeTextChildren ();
        if (aCur instanceof final FastElement aElement)
          bChanged |= aElement.normalizeAttributes ();
      }
      aCur = getNextInPreorder (aCur, this);
    }
    // normalizeTextChildren uses unlink, which does not count: count once for the whole walk
    if (bChanged)
      m_aDoc.m_nModCount++;
  }

  @Override
  public void setTextContent (final String sTextContent)
  {
    checkWritable ();
    AbstractFastNode aChild;
    // An empty text content leaves no text node at all
    while ((aChild = m_aFirstChild) != null)
      unlink (aChild);
    if (sTextContent != null && !sTextContent.isEmpty ())
      linkBefore (new FastText (m_aDoc, sTextContent), null);
    m_aDoc.m_nModCount++;
    afterChildChange ();
  }
}
