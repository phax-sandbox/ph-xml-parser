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
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Base class of the nodes that are children in the tree (elements, character data, processing
 * instructions, entity references). The arrays of the document have no parent link (the parent is
 * found by following the next links to the last sibling), so the node object caches its parent
 * index: it is known when the node is reached from its parent or a sibling, and computed once
 * otherwise. The field fits into the alignment gap of the object, so it costs no memory.
 *
 * @author Philip Helger
 */
@NotThreadSafe
abstract class AbstractCompactTreeNode extends AbstractCompactNode
{
  private int m_nParent = CompactDocument.PARENT_UNKNOWN;

  /**
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @param nIndex
   *        The node index
   */
  AbstractCompactTreeNode (@NonNull final CompactDocument aDoc, final int nIndex)
  {
    super (aDoc, nIndex);
  }

  @Override
  final int getKnownParentIndex ()
  {
    return m_nParent;
  }

  final void setParentIndex (final int nParent)
  {
    m_nParent = nParent;
  }

  @Override
  public final Node getParentNode ()
  {
    // only nodes not reached from their parent or a sibling (e.g. by index from a node list) pay
    // for the walk along the next links, and only once
    if (m_nParent == CompactDocument.PARENT_UNKNOWN)
      m_nParent = m_aDoc.getParentIndex (m_nIndex);
    return m_aDoc.getNode (m_nParent);
  }
}
