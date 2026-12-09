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
import org.w3c.dom.DOMException;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The read-only attribute map of a {@link CompactElement}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactAttributeMap implements NamedNodeMap
{
  private final CompactDocument m_aDoc;
  private final CompactElement m_aElement;
  // the document is read-only: the attributes are counted once per view
  private final int m_nFirst;
  private final int m_nCount;

  CompactAttributeMap (@NonNull final CompactDocument aDoc, @NonNull final CompactElement aElement)
  {
    m_aDoc = aDoc;
    m_aElement = aElement;
    m_nFirst = aElement.getFirstAttrIndex ();
    m_nCount = aElement.getAttrCount ();
  }

  public Node getNamedItem (final String sName)
  {
    return m_aElement.getAttributeNode (sName);
  }

  public Node setNamedItem (final Node aArg) throws DOMException
  {
    throw AbstractCompactNode.readOnly ();
  }

  public Node removeNamedItem (final String sName) throws DOMException
  {
    throw AbstractCompactNode.readOnly ();
  }

  public Node item (final int nIndex)
  {
    if (nIndex < 0 || nIndex >= m_nCount)
      return null;
    return m_aDoc.getAttr (m_nFirst + nIndex, m_aElement.getIndex ());
  }

  public int getLength ()
  {
    return m_nCount;
  }

  public Node getNamedItemNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    return m_aElement.getAttributeNodeNS (sNamespaceURI, sLocalName);
  }

  public Node setNamedItemNS (final Node aArg) throws DOMException
  {
    throw AbstractCompactNode.readOnly ();
  }

  public Node removeNamedItemNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    throw AbstractCompactNode.readOnly ();
  }
}
