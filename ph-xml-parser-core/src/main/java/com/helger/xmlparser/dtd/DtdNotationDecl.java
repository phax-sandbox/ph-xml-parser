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
package com.helger.xmlparser.dtd;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;

/**
 * A notation declaration.
 *
 * @author Philip Helger
 */
@Immutable
public final class DtdNotationDecl
{
  private final String m_sName;
  private final String m_sPublicID;
  private final String m_sSystemID;
  private final String m_sBaseURI;

  /**
   * Constructor.
   *
   * @param sName
   *        Notation name. May not be <code>null</code>.
   * @param sPublicID
   *        Public ID from the declaration. May be <code>null</code>.
   * @param sSystemID
   *        System ID (as written) from the declaration. May be <code>null</code>.
   * @param sBaseURI
   *        Base URI of the declaration. May be <code>null</code>.
   */
  public DtdNotationDecl (@NonNull final String sName,
                          @Nullable final String sPublicID,
                          @Nullable final String sSystemID,
                          @Nullable final String sBaseURI)
  {
    m_sName = sName;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
    m_sBaseURI = sBaseURI;
  }

  /**
   * @return The notation name. Never <code>null</code>.
   */
  @NonNull
  public String getName ()
  {
    return m_sName;
  }

  /**
   * @return The public ID from the declaration. May be <code>null</code>.
   */
  @Nullable
  public String getPublicID ()
  {
    return m_sPublicID;
  }

  /**
   * @return The system ID (as written) from the declaration. May be <code>null</code>.
   */
  @Nullable
  public String getSystemID ()
  {
    return m_sSystemID;
  }

  /**
   * @return The base URI of the declaration. May be <code>null</code>.
   */
  @Nullable
  public String getBaseURI ()
  {
    return m_sBaseURI;
  }
}
