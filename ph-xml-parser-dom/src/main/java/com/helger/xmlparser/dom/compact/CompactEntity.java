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
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Entity;

import com.helger.annotation.concurrent.Immutable;

/**
 * A general entity declared in the DTD. The replacement text is not exposed as children.
 *
 * @author Philip Helger
 */
@Immutable
final class CompactEntity extends AbstractCompactDetachedNode implements Entity
{
  private final String m_sName;
  private final String m_sPublicID;
  private final String m_sSystemID;
  private final String m_sNotationName;

  CompactEntity (@NonNull final CompactDocument aDoc,
                 @NonNull final String sName,
                 @Nullable final String sPublicID,
                 @Nullable final String sSystemID,
                 @Nullable final String sNotationName)
  {
    super (aDoc);
    m_sName = sName;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
    m_sNotationName = sNotationName;
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return ENTITY_NODE;
  }

  public String getPublicId ()
  {
    return m_sPublicID;
  }

  public String getSystemId ()
  {
    return m_sSystemID;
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
