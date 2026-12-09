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
 * Base class of the nodes outside the node arrays (entities and notations of the document type):
 * no parent, no siblings, no children.
 *
 * @author Philip Helger
 */
@NotThreadSafe
abstract class AbstractCompactDetachedNode extends AbstractCompactNode
{
  AbstractCompactDetachedNode (@NonNull final CompactDocument aDoc)
  {
    super (aDoc, -1);
  }

  @Override
  public final Node getParentNode ()
  {
    return null;
  }

  @Override
  public final NodeList getChildNodes ()
  {
    return new CompactIndexNodeList (m_aDoc, new int [0], 0);
  }

  @Override
  public final Node getFirstChild ()
  {
    return null;
  }

  @Override
  public final Node getLastChild ()
  {
    return null;
  }

  @Override
  public final Node getPreviousSibling ()
  {
    return null;
  }

  @Override
  public final Node getNextSibling ()
  {
    return null;
  }

  @Override
  public final boolean hasChildNodes ()
  {
    return false;
  }
}
