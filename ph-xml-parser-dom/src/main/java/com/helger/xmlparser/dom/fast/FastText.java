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
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;

/**
 * A text node of the fast DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastText extends AbstractFastCharacterData implements Text
{
  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sData
   *        Text. May not be <code>null</code>.
   */
  public FastText (@NonNull final FastDocument aDoc, @NonNull final String sData)
  {
    super (aDoc, sData);
  }

  /**
   * @param sData
   *        The text of the new node
   * @return A new node of the same type as this one
   */
  @NonNull
  FastText createSplitNode (@NonNull final String sData)
  {
    return new FastText (getOwnerFastDocument (), sData);
  }

  /**
   * @return <code>true</code> if the entity reference contains only text, CDATA sections and
   *         entity references.
   */
  private static boolean _isTextOnlyEntityReference (@NonNull final AbstractFastNode aRef)
  {
    for (AbstractFastNode aCur = getNextInPreorder (aRef, aRef); aCur != null; aCur = getNextInPreorder (aCur, aRef))
    {
      final short nType = aCur.getNodeType ();
      if (nType != Node.TEXT_NODE && nType != Node.CDATA_SECTION_NODE && nType != Node.ENTITY_REFERENCE_NODE)
        return false;
    }
    return true;
  }

  /**
   * @return <code>true</code> if the sibling is logically adjacent text that can be removed,
   *         <code>false</code> if it ends the range.
   */
  private static boolean _isRemovableNeighbour (@NonNull final AbstractFastNode aSibling, final boolean bBackwards)
  {
    final short nType = aSibling.getNodeType ();
    if (nType == Node.TEXT_NODE || nType == Node.CDATA_SECTION_NODE)
      return true;
    if (nType != Node.ENTITY_REFERENCE_NODE)
      return false;
    if (_isTextOnlyEntityReference (aSibling))
      return true;
    // DOM Level 3 Core replaceWholeText: a read-only entity reference whose content is only partly
    // logically adjacent text can neither be removed nor changed, so the replacement fails
    // The entity reference has text adjacent to this node but other content too
    Node aEdge = aSibling;
    while (aEdge != null && aEdge.getNodeType () == Node.ENTITY_REFERENCE_NODE)
      aEdge = bBackwards ? aEdge.getLastChild () : aEdge.getFirstChild ();
    if (aEdge != null)
    {
      final short nEdgeType = aEdge.getNodeType ();
      if (nEdgeType == Node.TEXT_NODE || nEdgeType == Node.CDATA_SECTION_NODE)
        throw FastDomHelper.noModification ();
    }
    return false;
  }

  public String getNodeName ()
  {
    return "#text";
  }

  public short getNodeType ()
  {
    return Node.TEXT_NODE;
  }

  /**
   * Internal: marks this text node as white space in element content.
   *
   * @param b
   *        <code>true</code> for element content white space
   */
  public final void internalSetElementContentWhitespace (final boolean b)
  {
    setFlag (F_ELEMENT_CONTENT_WS, b);
  }

  public Text splitText (final int nOffset)
  {
    checkWritable ();
    if (nOffset < 0 || nOffset > m_sData.length ())
      throw FastDomHelper.indexSize ();
    final FastText aNew = createSplitNode (m_sData.substring (nOffset));
    m_sData = m_sData.substring (0, nOffset);
    final AbstractFastParentNode aParent = getFastParent ();
    if (aParent != null)
    {
      // The new node becomes the next sibling, so the text order stays the same
      aParent.linkBefore (aNew, m_aNext);
      aParent.afterChildChange ();
    }
    markModified ();
    return aNew;
  }

  public boolean isElementContentWhitespace ()
  {
    return (m_nFlags & F_ELEMENT_CONTENT_WS) != 0;
  }

  public String getWholeText ()
  {
    return DomAlgorithms.getWholeText (this);
  }

  @Nullable
  public Text replaceWholeText (final String sContent)
  {
    checkWritable ();
    final AbstractFastParentNode aParent = getFastParent ();
    if (aParent != null)
    {
      final List <AbstractFastNode> aRemove = new ArrayList <> ();
      for (Node aCur = getPreviousSibling (); aCur != null; aCur = aCur.getPreviousSibling ())
      {
        if (!_isRemovableNeighbour ((AbstractFastNode) aCur, true))
          break;
        aRemove.add ((AbstractFastNode) aCur);
      }
      for (AbstractFastNode aCur = m_aNext; aCur != null; aCur = aCur.m_aNext)
      {
        if (!_isRemovableNeighbour (aCur, false))
          break;
        aRemove.add (aCur);
      }
      for (final AbstractFastNode aCur : aRemove)
        aParent.unlink (aCur);
      if (sContent == null || sContent.isEmpty ())
      {
        aParent.unlink (this);
        aParent.afterChildChange ();
        aParent.m_aDoc.m_nModCount++;
        return null;
      }
      if (!aRemove.isEmpty ())
        aParent.m_aDoc.m_nModCount++;
    }
    else
      if (sContent == null || sContent.isEmpty ())
        return null;
    setDataUnchecked (sContent);
    return this;
  }
}
