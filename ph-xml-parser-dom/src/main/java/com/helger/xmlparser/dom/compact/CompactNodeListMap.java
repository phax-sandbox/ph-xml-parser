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

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.DOMException;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.Immutable;

/**
 * A read-only named node map over a list of nodes (entities, notations).
 *
 * @author Philip Helger
 */
@Immutable
final class CompactNodeListMap implements NamedNodeMap
{
  private final List <Node> m_aNodes;

  CompactNodeListMap (@NonNull final List <Node> aNodes)
  {
    m_aNodes = aNodes;
  }

  public Node getNamedItem (final String sName)
  {
    for (final Node aNode : m_aNodes)
      if (aNode.getNodeName ().equals (sName))
        return aNode;
    return null;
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
    return nIndex >= 0 && nIndex < m_aNodes.size () ? m_aNodes.get (nIndex) : null;
  }

  public int getLength ()
  {
    return m_aNodes.size ();
  }

  public Node getNamedItemNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    return null;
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
