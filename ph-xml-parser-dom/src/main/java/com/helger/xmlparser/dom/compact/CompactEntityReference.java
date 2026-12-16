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
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An entity reference of the compact DOM (only present if entity references are not expanded).
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactEntityReference extends AbstractCompactTreeNode implements EntityReference
{
  CompactEntityReference (@NonNull final CompactDocument aDoc, final int nIndex)
  {
    super (aDoc, nIndex);
  }

  public String getNodeName ()
  {
    return m_aDoc.getNameEntry (m_aDoc.m_aBeta[m_nIndex]).m_sQName;
  }

  public short getNodeType ()
  {
    return ENTITY_REFERENCE_NODE;
  }

  @Override
  public String getBaseURI ()
  {
    // the base URI of the parent (which applies its xml:base), or the document's if detached
    final Node aParent = getParentNode ();
    return aParent != null ? aParent.getBaseURI () : m_aDoc.getDocumentURI ();
  }
}
