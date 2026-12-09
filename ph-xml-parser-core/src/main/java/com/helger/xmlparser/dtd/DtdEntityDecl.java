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

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A general or parameter entity declaration.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DtdEntityDecl
{
  private final String m_sName;
  private final boolean m_bParameter;
  private final char [] m_aValue;
  private final String m_sPublicID;
  private final String m_sSystemID;
  private final String m_sBaseURI;
  private final String m_sNotation;
  private final boolean m_bExternalDecl;
  // set while the entity is being expanded (recursion check)
  private boolean m_bInUse;

  /**
   * @param sName
   *        Name
   * @param bParameter
   *        <code>true</code> for a parameter entity
   * @param aValue
   *        Replacement text of an internal entity, <code>null</code> for an external one
   * @param sPublicID
   *        Public ID of an external entity
   * @param sSystemID
   *        System ID (as written) of an external entity
   * @param sBaseURI
   *        Base URI of the declaration, to resolve the system ID against
   * @param sNotation
   *        Notation name of an unparsed entity
   * @param bExternalDecl
   *        <code>true</code> if declared in the external subset or a parameter entity
   */
  public DtdEntityDecl (@NonNull final String sName,
                        final boolean bParameter,
                        final char @Nullable [] aValue,
                        @Nullable final String sPublicID,
                        @Nullable final String sSystemID,
                        @Nullable final String sBaseURI,
                        @Nullable final String sNotation,
                        final boolean bExternalDecl)
  {
    m_sName = sName;
    m_bParameter = bParameter;
    m_aValue = aValue;
    m_sPublicID = sPublicID;
    m_sSystemID = sSystemID;
    m_sBaseURI = sBaseURI;
    m_sNotation = sNotation;
    m_bExternalDecl = bExternalDecl;
  }

  @NonNull
  public String getName ()
  {
    return m_sName;
  }

  public boolean isParameter ()
  {
    return m_bParameter;
  }

  public boolean isInternal ()
  {
    return m_aValue != null;
  }

  public boolean isExternal ()
  {
    return m_aValue == null;
  }

  public boolean isUnparsed ()
  {
    return m_sNotation != null;
  }

  public char @Nullable [] getValue ()
  {
    return m_aValue;
  }

  @Nullable
  public String getValueAsString ()
  {
    return m_aValue == null ? null : new String (m_aValue);
  }

  @Nullable
  public String getPublicID ()
  {
    return m_sPublicID;
  }

  @Nullable
  public String getSystemID ()
  {
    return m_sSystemID;
  }

  @Nullable
  public String getBaseURI ()
  {
    return m_sBaseURI;
  }

  @Nullable
  public String getNotation ()
  {
    return m_sNotation;
  }

  /**
   * @return <code>true</code> if the declaration is in the external subset or in a parameter
   *         entity, which matters for documents declared standalone
   */
  public boolean isExternalDecl ()
  {
    return m_bExternalDecl;
  }

  public boolean isInUse ()
  {
    return m_bInUse;
  }

  public void setInUse (final boolean bInUse)
  {
    m_bInUse = bInUse;
  }
}
