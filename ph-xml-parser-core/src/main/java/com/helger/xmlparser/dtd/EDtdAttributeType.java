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

/**
 * The attribute types of an attribute-list declaration.
 *
 * @author Philip Helger
 */
public enum EDtdAttributeType
{
  /** String type CDATA */
  CDATA ("CDATA"),
  /** Tokenized type ID */
  ID ("ID"),
  /** Tokenized type IDREF */
  IDREF ("IDREF"),
  /** Tokenized type IDREFS */
  IDREFS ("IDREFS"),
  /** Tokenized type ENTITY */
  ENTITY ("ENTITY"),
  /** Tokenized type ENTITIES */
  ENTITIES ("ENTITIES"),
  /** Tokenized type NMTOKEN */
  NMTOKEN ("NMTOKEN"),
  /** Tokenized type NMTOKENS */
  NMTOKENS ("NMTOKENS"),
  /** Enumerated type NOTATION (notation type) */
  NOTATION ("NOTATION"),
  /** Enumerated type: an enumeration of name tokens */
  ENUMERATION ("NMTOKEN");

  private final String m_sSaxName;

  EDtdAttributeType (@NonNull final String sSaxName)
  {
    m_sSaxName = sSaxName;
  }

  /**
   * @return The type name as reported by SAX {@link org.xml.sax.Attributes#getType(int)}: an
   *         enumeration is reported as "NMTOKEN".
   */
  @NonNull
  public String getSaxName ()
  {
    return m_sSaxName;
  }

  /**
   * @return <code>true</code> for every type except CDATA: their values are normalised further
   *         (leading and trailing spaces removed, sequences of spaces collapsed).
   */
  public boolean isTokenized ()
  {
    return this != CDATA;
  }
}
