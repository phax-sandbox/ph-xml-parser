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

import java.util.Arrays;
import java.util.Objects;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The live node list of <code>getElementsByTagName</code> and
 * <code>getElementsByTagNameNS</code>. Matches are collected incrementally on access and the cache
 * is dropped whenever the modification counter of the document changes.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class FastElementsByTagName implements NodeList
{
  private static final String WILDCARD = "*";

  private final AbstractFastParentNode m_aRoot;
  private final boolean m_bNS;
  private final String m_sNamespaceURI;
  private final String m_sName;
  private final boolean m_bAnyNS;
  private final boolean m_bAnyName;

  // Live list, filled lazily: matches are collected only as far as item () asks for them, and
  // everything is discarded when the modification counter of the document changed
  private FastElement [] m_aFound = new FastElement [8];
  private int m_nFound;
  private AbstractFastNode m_aCursor;
  private boolean m_bComplete;
  private int m_nModCount;

  /**
   * Namespace unaware list (by node name).
   *
   * @param aRoot
   *        Root (not included)
   * @param sName
   *        Tag name or "*"
   */
  FastElementsByTagName (@NonNull final AbstractFastParentNode aRoot, @Nullable final String sName)
  {
    m_aRoot = aRoot;
    m_bNS = false;
    m_sNamespaceURI = null;
    m_sName = sName;
    m_bAnyNS = true;
    m_bAnyName = WILDCARD.equals (sName);
    _reset ();
  }

  /**
   * Namespace aware list (by namespace URI and local name).
   *
   * @param aRoot
   *        Root (not included)
   * @param sNamespaceURI
   *        Namespace URI, "*" for any
   * @param sLocalName
   *        Local name, "*" for any
   */
  FastElementsByTagName (@NonNull final AbstractFastParentNode aRoot,
                         @Nullable final String sNamespaceURI,
                         @Nullable final String sLocalName)
  {
    m_aRoot = aRoot;
    m_bNS = true;
    m_sNamespaceURI = FastDomHelper.emptyToNull (sNamespaceURI);
    m_sName = sLocalName;
    m_bAnyNS = WILDCARD.equals (m_sNamespaceURI);
    m_bAnyName = WILDCARD.equals (sLocalName);
    _reset ();
  }

  private void _reset ()
  {
    m_nFound = 0;
    // Starting at the root: the first step of the walk enters its children, the root itself is
    // never a match
    m_aCursor = m_aRoot;
    m_bComplete = false;
    m_nModCount = m_aRoot.m_aDoc.m_nModCount;
  }

  private boolean _matches (@NonNull final FastElement aElement)
  {
    final FastName aName = aElement.m_aName;
    if (!m_bNS)
      return m_bAnyName || aName.getQName ().equals (m_sName);
    if (!m_bAnyNS && !Objects.equals (m_sNamespaceURI, aName.getNamespaceURI ()))
      return false;
    return m_bAnyName || (m_sName != null && m_sName.equals (aName.getLocalName ()));
  }

  private void _validate ()
  {
    if (m_aRoot.m_aDoc.m_nModCount != m_nModCount)
      _reset ();
  }

  private void _findNext ()
  {
    AbstractFastNode aCur = m_aCursor;
    while ((aCur = AbstractFastNode.getNextInPreorder (aCur, m_aRoot)) != null)
      if (aCur instanceof final FastElement aElement && _matches (aElement))
      {
        if (m_nFound == m_aFound.length)
          m_aFound = Arrays.copyOf (m_aFound, m_nFound * 2);
        m_aFound[m_nFound++] = aElement;
        m_aCursor = aCur;
        return;
      }
    m_aCursor = null;
    m_bComplete = true;
  }

  public Node item (final int nIndex)
  {
    if (nIndex < 0)
      return null;
    _validate ();
    while (m_nFound <= nIndex && !m_bComplete)
      _findNext ();
    return nIndex < m_nFound ? m_aFound[nIndex] : null;
  }

  public int getLength ()
  {
    _validate ();
    while (!m_bComplete)
      _findNext ();
    return m_nFound;
  }
}
