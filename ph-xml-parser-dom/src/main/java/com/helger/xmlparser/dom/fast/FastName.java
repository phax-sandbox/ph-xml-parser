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

import com.helger.annotation.concurrent.Immutable;

/**
 * The name of an element or attribute: qualified name, prefix, local name and namespace URI in one
 * shared immutable object. A document keeps one instance per distinct name, so a node needs a single
 * field for all four parts. Names of namespace unaware nodes (DOM Level 1) have neither a local name
 * nor a namespace URI.
 *
 * @author Philip Helger
 */
@Immutable
public final class FastName
{
  private final String m_sQName;
  private final String m_sPrefix;
  private final String m_sLocalName;
  private final String m_sNamespaceURI;

  private FastName (@NonNull final String sQName,
                    @Nullable final String sPrefix,
                    @Nullable final String sLocalName,
                    @Nullable final String sNamespaceURI)
  {
    m_sQName = sQName;
    m_sPrefix = sPrefix;
    m_sLocalName = sLocalName;
    m_sNamespaceURI = sNamespaceURI;
  }

  /**
   * Creates a namespace unaware name.
   *
   * @param sQName
   *        The node name. May not be <code>null</code>.
   * @return The new name. Never <code>null</code>.
   */
  @NonNull
  public static FastName createUnaware (@NonNull final String sQName)
  {
    return new FastName (sQName, null, null, null);
  }

  /**
   * Creates a namespace aware name.
   *
   * @param sNamespaceURI
   *        Namespace URI, <code>null</code> (not empty) for none.
   * @param sQName
   *        Qualified name. May not be <code>null</code>.
   * @param sPrefix
   *        Prefix, <code>null</code> (not empty) for none.
   * @param sLocalName
   *        Local name. May not be <code>null</code>.
   * @return The new name. Never <code>null</code>.
   */
  @NonNull
  public static FastName createNS (@Nullable final String sNamespaceURI,
                                   @NonNull final String sQName,
                                   @Nullable final String sPrefix,
                                   @NonNull final String sLocalName)
  {
    return new FastName (sQName, sPrefix, sLocalName, sNamespaceURI);
  }

  /**
   * @return The qualified name (the node name). Never <code>null</code>.
   */
  @NonNull
  public String getQName ()
  {
    return m_sQName;
  }

  /**
   * @return The prefix or <code>null</code> if there is none.
   */
  @Nullable
  public String getPrefix ()
  {
    return m_sPrefix;
  }

  /**
   * @return The local name or <code>null</code> for a namespace unaware name.
   */
  @Nullable
  public String getLocalName ()
  {
    return m_sLocalName;
  }

  /**
   * @return The namespace URI or <code>null</code> for none.
   */
  @Nullable
  public String getNamespaceURI ()
  {
    return m_sNamespaceURI;
  }

  /**
   * @return <code>true</code> if this name was created namespace aware.
   */
  public boolean isNamespaceAware ()
  {
    return m_sLocalName != null;
  }

  boolean isSame (final boolean bNamespaceAware, @Nullable final String sNamespaceURI)
  {
    if (bNamespaceAware != (m_sLocalName != null))
      return false;
    // Identity first: the parser hands out canonicalised namespace URI strings
    if (m_sNamespaceURI == sNamespaceURI)
      return true;
    return m_sNamespaceURI != null && m_sNamespaceURI.equals (sNamespaceURI);
  }

  @Override
  public String toString ()
  {
    return m_sNamespaceURI == null ? m_sQName : "{" + m_sNamespaceURI + "}" + m_sQName;
  }
}
