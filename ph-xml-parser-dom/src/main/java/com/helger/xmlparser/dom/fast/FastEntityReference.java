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
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An entity reference of the fast DOM. The reference and its children are read-only.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastEntityReference extends AbstractFastParentNode implements EntityReference
{
  private final String m_sName;

  /**
   * Creates an empty entity reference. Tree builders add the children with
   * {@link #internalAppendChild(AbstractFastNode)} and call {@link #internalSetReadOnly(boolean)}
   * afterwards.
   *
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sName
   *        Entity name
   */
  public FastEntityReference (@NonNull final FastDocument aDoc, @NonNull final String sName)
  {
    super (aDoc);
    m_sName = sName;
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return Node.ENTITY_REFERENCE_NODE;
  }

  @Override
  public String getBaseURI ()
  {
    final Node aParent = getParentNode ();
    return aParent == null ? null : aParent.getBaseURI ();
  }
}
