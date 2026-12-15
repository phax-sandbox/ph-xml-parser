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

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The children of a node. Sequential access (item (i) after item (i - 1)) costs one step per
 * call; the length is computed once.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactChildList implements NodeList
{
  private final CompactDocument m_aDoc;
  private final int m_nParent;
  private int m_nLength = -1;
  private int m_nLastPos = -1;
  private int m_nLastIndex = -1;

  CompactChildList (@NonNull final CompactDocument aDoc, final int nParent)
  {
    m_aDoc = aDoc;
    m_nParent = nParent;
  }

  public Node item (final int nIndex)
  {
    if (nIndex < 0 || m_nParent < 0)
      return null;
    int nPos;
    int nNode;
    // there are only forward links: continue from the last position if possible, otherwise
    // restart at the first child
    if (m_nLastPos >= 0 && nIndex >= m_nLastPos)
    {
      nPos = m_nLastPos;
      nNode = m_nLastIndex;
    }
    else
    {
      nPos = 0;
      nNode = m_aDoc.getFirstChildIndex (m_nParent);
    }
    // a negative next link is the end of the siblings (-1 - parent)
    while (nNode >= 0 && nPos < nIndex)
    {
      nNode = m_aDoc.m_aNext[nNode];
      nPos++;
    }
    if (nNode < 0)
      return null;
    m_nLastPos = nPos;
    m_nLastIndex = nNode;
    return m_aDoc.getNode (nNode, m_nParent);
  }

  public int getLength ()
  {
    if (m_nLength < 0)
    {
      int n = 0;
      if (m_nParent >= 0)
        for (int i = m_aDoc.getFirstChildIndex (m_nParent); i >= 0; i = m_aDoc.m_aNext[i])
          n++;
      m_nLength = n;
    }
    return m_nLength;
  }
}
