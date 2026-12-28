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
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Entity;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An entity of the fast DOM. Entities and their children are read-only.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastEntity extends AbstractFastParentNode implements Entity
{
  private final String m_sName;
  private final String m_sPublicId;
  private final String m_sSystemId;
  private final String m_sNotationName;

  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sName
   *        Entity name
   * @param sPublicId
   *        Public ID. May be <code>null</code>.
   * @param sSystemId
   *        System ID. May be <code>null</code>.
   * @param sNotationName
   *        Notation name of an unparsed entity. May be <code>null</code>.
   */
  public FastEntity (@NonNull final FastDocument aDoc,
                     @NonNull final String sName,
                     @Nullable final String sPublicId,
                     @Nullable final String sSystemId,
                     @Nullable final String sNotationName)
  {
    super (aDoc);
    m_sName = sName;
    m_sPublicId = sPublicId;
    m_sSystemId = sSystemId;
    m_sNotationName = sNotationName;
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return Node.ENTITY_NODE;
  }

  public String getPublicId ()
  {
    return m_sPublicId;
  }

  public String getSystemId ()
  {
    return m_sSystemId;
  }

  public String getNotationName ()
  {
    return m_sNotationName;
  }

  public String getInputEncoding ()
  {
    return null;
  }

  public String getXmlEncoding ()
  {
    return null;
  }

  public String getXmlVersion ()
  {
    return null;
  }
}
