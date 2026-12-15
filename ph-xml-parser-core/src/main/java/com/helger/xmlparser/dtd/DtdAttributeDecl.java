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
import com.helger.xmlparser.parser.XmlName;

/**
 * An attribute declaration from an attribute-list declaration.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class DtdAttributeDecl
{
  private final XmlName m_aElementName;
  private final XmlName m_aName;
  private final EDtdAttributeType m_eType;
  private final String [] m_aEnumeration;
  private final EDtdDefaultType m_eDefaultType;
  private final String m_sDefaultValue;
  private final boolean m_bExternal;

  /**
   * @param aElementName
   *        Element name
   * @param aName
   *        Attribute name
   * @param eType
   *        Type
   * @param aEnumeration
   *        The allowed values for NOTATION and enumerations, <code>null</code> otherwise
   * @param eDefaultType
   *        Default type
   * @param sDefaultValue
   *        The normalised default value for FIXED and DEFAULT, <code>null</code> otherwise
   * @param bExternal
   *        <code>true</code> if declared in the external subset or in a parameter entity
   */
  public DtdAttributeDecl (@NonNull final XmlName aElementName,
                           @NonNull final XmlName aName,
                           @NonNull final EDtdAttributeType eType,
                           final String @Nullable [] aEnumeration,
                           @NonNull final EDtdDefaultType eDefaultType,
                           @Nullable final String sDefaultValue,
                           final boolean bExternal)
  {
    m_aElementName = aElementName;
    m_aName = aName;
    m_eType = eType;
    m_aEnumeration = aEnumeration;
    m_eDefaultType = eDefaultType;
    m_sDefaultValue = sDefaultValue;
    m_bExternal = bExternal;
  }

  /**
   * @return The name of the element the attribute belongs to. Never <code>null</code>.
   */
  @NonNull
  public XmlName getElementName ()
  {
    return m_aElementName;
  }

  /**
   * @return The attribute name. Never <code>null</code>.
   */
  @NonNull
  public XmlName getName ()
  {
    return m_aName;
  }

  /**
   * @return The attribute type. Never <code>null</code>.
   */
  @NonNull
  public EDtdAttributeType getType ()
  {
    return m_eType;
  }

  /**
   * @return The allowed values for NOTATION and enumerations, <code>null</code> otherwise
   */
  public String @Nullable [] getEnumeration ()
  {
    return m_aEnumeration;
  }

  /**
   * @return The default type. Never <code>null</code>.
   */
  @NonNull
  public EDtdDefaultType getDefaultType ()
  {
    return m_eDefaultType;
  }

  /**
   * @return The normalised default value for FIXED and DEFAULT, <code>null</code> otherwise
   */
  @Nullable
  public String getDefaultValue ()
  {
    return m_sDefaultValue;
  }

  /**
   * @return <code>true</code> if a value is filled in when the attribute is not specified
   */
  public boolean hasDefaultValue ()
  {
    return m_sDefaultValue != null;
  }

  /**
   * @return <code>true</code> if declared in the external subset or in a parameter entity
   */
  public boolean isExternal ()
  {
    return m_bExternal;
  }

  /**
   * @return The type in the form of SAX DeclHandler.attributeDecl, e.g. <code>NOTATION (a|b)</code>
   *         or <code>(x|y)</code>
   */
  @NonNull
  public String getTypeString ()
  {
    if (m_eType != EDtdAttributeType.NOTATION && m_eType != EDtdAttributeType.ENUMERATION)
      return m_eType.name ();
    final StringBuilder aSB = new StringBuilder ();
    if (m_eType == EDtdAttributeType.NOTATION)
      aSB.append ("NOTATION ");
    aSB.append ('(');
    for (int i = 0; i < m_aEnumeration.length; i++)
    {
      if (i > 0)
        aSB.append ('|');
      aSB.append (m_aEnumeration[i]);
    }
    return aSB.append (')').toString ();
  }

  /**
   * @return The mode in the form of SAX DeclHandler.attributeDecl: <code>#REQUIRED</code>,
   *         <code>#IMPLIED</code>, <code>#FIXED</code> or <code>null</code>
   */
  @Nullable
  public String getModeString ()
  {
    return switch (m_eDefaultType)
    {
      case REQUIRED -> "#REQUIRED";
      case IMPLIED -> "#IMPLIED";
      case FIXED -> "#FIXED";
      // a plain default value has no keyword
      default -> null;
    };
  }
}
