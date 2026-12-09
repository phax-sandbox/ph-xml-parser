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
import org.w3c.dom.NodeList;

import com.helger.annotation.concurrent.Immutable;

/**
 * A node list over node indexes (or over one fixed node). As the document is read-only, a snapshot
 * is also "live".
 *
 * @author Philip Helger
 */
@Immutable
final class CompactIndexNodeList implements NodeList
{
  private final CompactDocument m_aDoc;
  private final int [] m_aIndexes;
  private final int m_nCount;
  private final Node m_aSingle;

  CompactIndexNodeList (@NonNull final CompactDocument aDoc, final int @NonNull [] aIndexes, final int nCount)
  {
    m_aDoc = aDoc;
    m_aIndexes = aIndexes;
    m_nCount = nCount;
    m_aSingle = null;
  }

  CompactIndexNodeList (@NonNull final Node aSingle)
  {
    m_aDoc = null;
    m_aIndexes = null;
    m_nCount = 1;
    m_aSingle = aSingle;
  }

  public Node item (final int nIndex)
  {
    if (nIndex < 0 || nIndex >= m_nCount)
      return null;
    if (m_aSingle != null)
      return m_aSingle;
    return m_aDoc.getNode (m_aIndexes[nIndex]);
  }

  public int getLength ()
  {
    return m_nCount;
  }
}
