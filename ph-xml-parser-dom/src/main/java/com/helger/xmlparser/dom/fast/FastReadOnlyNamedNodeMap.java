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

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A read-only named node map over a list of nodes (entities and notations of a document type).
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class FastReadOnlyNamedNodeMap implements NamedNodeMap
{
  private final List <? extends AbstractFastNode> m_aNodes;

  FastReadOnlyNamedNodeMap (@NonNull final List <? extends AbstractFastNode> aNodes)
  {
    m_aNodes = aNodes;
  }

  public Node getNamedItem (final String sName)
  {
    for (final AbstractFastNode aNode : m_aNodes)
      if (aNode.getNodeName ().equals (sName))
        return aNode;
    return null;
  }

  public Node setNamedItem (final Node aArg)
  {
    throw FastDomHelper.noModification ();
  }

  public Node removeNamedItem (final String sName)
  {
    throw FastDomHelper.noModification ();
  }

  public Node item (final int nIndex)
  {
    return nIndex >= 0 && nIndex < m_aNodes.size () ? m_aNodes.get (nIndex) : null;
  }

  public int getLength ()
  {
    return m_aNodes.size ();
  }

  // Entities and notations have no namespace URI and no local name
  public Node getNamedItemNS (final String sNamespaceURI, final String sLocalName)
  {
    return null;
  }

  public Node setNamedItemNS (final Node aArg)
  {
    throw FastDomHelper.noModification ();
  }

  public Node removeNamedItemNS (final String sNamespaceURI, final String sLocalName)
  {
    throw FastDomHelper.noModification ();
  }
}
