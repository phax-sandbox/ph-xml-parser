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
package com.helger.xmlparser.parser;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;

/**
 * A name from the symbol table: the qualified name as it appears in the document and, computed
 * once, its prefix and local part. All strings are interned ({@link String#intern()}), so names can
 * be compared by identity. One instance exists per distinct name and parser.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlName
{
  private final String m_sQName;
  private final String m_sPrefix;
  private final String m_sLocalName;
  private final boolean m_bValidQName4;
  private final boolean m_bValidQName5;
  final char [] m_aChars;
  final int m_nHash;
  // Next entry in the same hash bucket
  XmlName m_aNext;

  XmlName (@NonNull final String sQName, final char @NonNull [] aChars, final int nHash)
  {
    m_sQName = sQName;
    m_aChars = aChars;
    m_nHash = nHash;
    final int nColon = sQName.indexOf (':');
    if (nColon < 0)
    {
      m_sPrefix = "";
      m_sLocalName = sQName;
      // a Name without a colon is an NCName (the scanner checks Name while reading)
      m_bValidQName4 = true;
      m_bValidQName5 = true;
    }
    else
    {
      // interned, so that prefixes and local names compare by identity (e.g. with "xmlns")
      m_sPrefix = sQName.substring (0, nColon).intern ();
      m_sLocalName = sQName.substring (nColon + 1).intern ();
      // The table is kept between parses with other settings, so both answers are kept
      m_bValidQName4 = XmlChars.isQName (sQName, EXmlNameRules.FOURTH_EDITION);
      m_bValidQName5 = XmlChars.isQName (sQName, EXmlNameRules.FIFTH_EDITION);
    }
  }

  /**
   * @return The name as written in the document. Interned.
   */
  @NonNull
  public String getQName ()
  {
    return m_sQName;
  }

  /**
   * @return The prefix (part before the colon) or the empty string if there is no colon. Interned.
   */
  @NonNull
  public String getPrefix ()
  {
    return m_sPrefix;
  }

  /**
   * @return <code>true</code> if the name has a prefix
   */
  public boolean hasPrefix ()
  {
    return !m_sPrefix.isEmpty ();
  }

  /**
   * @return The local part (after the colon) or the complete name if there is no colon. Interned.
   */
  @NonNull
  public String getLocalName ()
  {
    return m_sLocalName;
  }

  /**
   * @return <code>true</code> if the name matches the production QName of Namespaces in XML.
   */
  @Deprecated (forRemoval = true, since = "0.9.1")
  public boolean isValidQName ()
  {
    return m_bValidQName5;
  }

  /**
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if the name matches the production QName of Namespaces in XML under
   *         the given name rules.
   */
  public boolean isValidQName (@NonNull final EXmlNameRules eRules)
  {
    return eRules == EXmlNameRules.FIFTH_EDITION ? m_bValidQName5 : m_bValidQName4;
  }

  @Override
  public String toString ()
  {
    return m_sQName;
  }
}
