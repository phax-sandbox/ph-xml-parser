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
import org.w3c.dom.Node;
import org.w3c.dom.Notation;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A notation of the fast DOM. Notations are read-only.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastNotation extends AbstractFastNode implements Notation
{
  private final String m_sName;
  private final String m_sPublicId;
  private final String m_sSystemId;

  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sName
   *        Notation name
   * @param sPublicId
   *        Public ID. May be <code>null</code>.
   * @param sSystemId
   *        System ID. May be <code>null</code>.
   */
  public FastNotation (@NonNull final FastDocument aDoc,
                       @NonNull final String sName,
                       @Nullable final String sPublicId,
                       @Nullable final String sSystemId)
  {
    super (aDoc);
    m_sName = sName;
    m_sPublicId = sPublicId;
    m_sSystemId = sSystemId;
  }

  public String getNodeName ()
  {
    return m_sName;
  }

  public short getNodeType ()
  {
    return Node.NOTATION_NODE;
  }

  @Override
  public String getTextContent ()
  {
    return null;
  }

  public String getPublicId ()
  {
    return m_sPublicId;
  }

  public String getSystemId ()
  {
    return m_sSystemId;
  }
}
