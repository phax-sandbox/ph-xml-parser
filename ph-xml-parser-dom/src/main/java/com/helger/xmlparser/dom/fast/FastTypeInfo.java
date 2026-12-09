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
import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.dtd.EDtdAttributeType;

/**
 * Type information of elements and attributes. Only DTD attribute types are known.
 *
 * @author Philip Helger
 */
@Immutable
public final class FastTypeInfo implements TypeInfo
{
  /** The namespace of DTD types as defined by DOM Level 3 */
  public static final String DTD_TYPE_NAMESPACE = "http://www.w3.org/TR/REC-xml";

  /** No type information */
  static final FastTypeInfo NONE = new FastTypeInfo (null, null);

  private static final FastTypeInfo [] DTD_TYPES;
  static
  {
    final EDtdAttributeType [] aTypes = EDtdAttributeType.values ();
    DTD_TYPES = new FastTypeInfo [aTypes.length];
    for (int i = 0; i < aTypes.length; i++)
      DTD_TYPES[i] = new FastTypeInfo (aTypes[i].name (), DTD_TYPE_NAMESPACE);
  }

  private final String m_sTypeName;
  private final String m_sTypeNamespace;

  private FastTypeInfo (@Nullable final String sTypeName, @Nullable final String sTypeNamespace)
  {
    m_sTypeName = sTypeName;
    m_sTypeNamespace = sTypeNamespace;
  }

  /**
   * @param nTypeCode
   *        0 for none, otherwise the ordinal of {@link EDtdAttributeType} plus 1
   * @return The matching type info. Never <code>null</code>.
   */
  @NonNull
  static FastTypeInfo getForCode (final int nTypeCode)
  {
    return nTypeCode <= 0 || nTypeCode > DTD_TYPES.length ? NONE : DTD_TYPES[nTypeCode - 1];
  }

  public String getTypeName ()
  {
    return m_sTypeName;
  }

  public String getTypeNamespace ()
  {
    return m_sTypeNamespace;
  }

  public boolean isDerivedFrom (final String sTypeNamespaceArg, final String sTypeNameArg, final int nDerivationMethod)
  {
    // DTD types are not derived from anything
    return false;
  }
}
