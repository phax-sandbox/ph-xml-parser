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

import java.util.Arrays;
import java.util.function.IntPredicate;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;
import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;

/**
 * An element of the compact DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactElement extends AbstractCompactTreeNode implements Element
{

  CompactElement (@NonNull final CompactDocument aDoc, final int nIndex)
  {
    super (aDoc, nIndex);
  }

  @NonNull
  private CompactName _name ()
  {
    return m_aDoc.getNameEntry (m_aDoc.m_aBeta[m_nIndex]);
  }

  private static boolean _matchesAll (@NonNull final String s)
  {
    return s.length () == 1 && s.charAt (0) == '*';
  }

  @NonNull
  private static NodeList _collect (@NonNull final CompactDocument aDoc,
                                    final int nRoot,
                                    @NonNull final IntPredicate aNameMatcher)
  {
    final int nEnd = aDoc.getSubtreeEnd (nRoot);
    int [] aFound = new int [16];
    int nCount = 0;
    // the descendants are the index range up to the subtree end, already in document order
    for (int n = nRoot + 1; n < nEnd; n++)
      if (aDoc.getKind (n) == ELEMENT_NODE && aNameMatcher.test (aDoc.m_aBeta[n]))
      {
        if (nCount == aFound.length)
          aFound = Arrays.copyOf (aFound, nCount * 2);
        aFound[nCount++] = n;
      }
    return new CompactIndexNodeList (aDoc, aFound, nCount);
  }

  /**
   * getElementsByTagName below a node. As the document is read-only, the list is a snapshot.
   */
  @NonNull
  static NodeList getElementsByTagName (@NonNull final CompactDocument aDoc, final int nRoot, @Nullable final String sTagName)
  {
    if (sTagName == null)
      return new CompactIndexNodeList (aDoc, new int [0], 0);
    final boolean bAll = _matchesAll (sTagName);
    return _collect (aDoc, nRoot, nCode -> bAll || aDoc.getNameEntry (nCode).m_sQName.equals (sTagName));
  }

  @NonNull
  static NodeList getElementsByTagNameNS (@NonNull final CompactDocument aDoc,
                                          final int nRoot,
                                          @Nullable final String sNamespaceURI,
                                          @Nullable final String sLocalName)
  {
    final boolean bAllNS = sNamespaceURI != null && _matchesAll (sNamespaceURI);
    final boolean bAllLocal = sLocalName != null && _matchesAll (sLocalName);
    final String sNS = sNamespaceURI == null || sNamespaceURI.isEmpty () ? null : sNamespaceURI;
    return _collect (aDoc, nRoot, nCode -> {
      final CompactName aName = aDoc.getNameEntry (nCode);
      if (aName.m_sLocalName == null)
      {
        // DOM Level 1 nodes: undefined by the spec; like the JDK, "*" and "*" matches them
        return bAllNS && bAllLocal;
      }
      if (!bAllLocal && !aName.m_sLocalName.equals (sLocalName))
        return false;
      if (bAllNS)
        return true;
      return sNS == null ? aName.m_sNamespaceURI == null : sNS.equals (aName.m_sNamespaceURI);
    });
  }

  /**
   * @return The index of the first attribute; only meaningful if {@link #getAttrCount()} is not 0
   */
  int getFirstAttrIndex ()
  {
    return m_aDoc.m_aAlpha[m_nIndex];
  }

  int getAttrCount ()
  {
    return m_aDoc.getAttrCount (m_nIndex);
  }

  /**
   * @return The attribute index for the qualified name or -1
   */
  private int _findAttr (@Nullable final String sName)
  {
    if (sName == null)
      return -1;
    // without attributes the first index is -1 and the count 0, so the loop does not run
    final int nFirst = getFirstAttrIndex ();
    final int nEnd = nFirst + getAttrCount ();
    for (int a = nFirst; a < nEnd; a++)
      if (m_aDoc.getNameEntry (m_aDoc.m_aAttrName[a]).m_sQName.equals (sName))
        return a;
    return -1;
  }

  private int _findAttrNS (@Nullable final String sNamespaceURI, @Nullable final String sLocalName)
  {
    if (sLocalName == null)
      return -1;
    final String sNS = sNamespaceURI == null || sNamespaceURI.isEmpty () ? null : sNamespaceURI;
    final int nFirst = getFirstAttrIndex ();
    final int nEnd = nFirst + getAttrCount ();
    for (int a = nFirst; a < nEnd; a++)
    {
      final CompactName aName = m_aDoc.getNameEntry (m_aDoc.m_aAttrName[a]);
      if (sLocalName.equals (aName.m_sLocalName) &&
          (sNS == null ? aName.m_sNamespaceURI == null : sNS.equals (aName.m_sNamespaceURI)))
        return a;
    }
    return -1;
  }

  @NonNull
  private String _getAttrValue (final int a)
  {
    return a < 0 ? "" : m_aDoc.getString (m_aDoc.m_aAttrStart[a], m_aDoc.m_aAttrLen[a]);
  }

  public String getNodeName ()
  {
    return _name ().m_sQName;
  }

  public short getNodeType ()
  {
    return ELEMENT_NODE;
  }

  @Override
  public NamedNodeMap getAttributes ()
  {
    // a new (cheap) view per call: a cached one would make every element object larger
    return new CompactAttributeMap (m_aDoc, this);
  }

  @Override
  public boolean hasAttributes ()
  {
    return getFirstAttrIndex () >= 0;
  }

  @Override
  public String getNamespaceURI ()
  {
    return _name ().m_sNamespaceURI;
  }

  @Override
  public String getPrefix ()
  {
    return _name ().m_sPrefix;
  }

  @Override
  public String getLocalName ()
  {
    return _name ().m_sLocalName;
  }

  @Override
  public String getTextContent () throws DOMException
  {
    // all descendant text nodes are in one contiguous index range
    final int nEnd = m_aDoc.getSubtreeEnd (m_nIndex);
    final StringBuilder aSB = new StringBuilder ();
    for (int n = m_nIndex + 1; n < nEnd; n++)
    {
      final int nKind = m_aDoc.getKind (n);
      if (nKind == TEXT_NODE || nKind == CDATA_SECTION_NODE)
        m_aDoc.appendCharacterData (aSB, n);
    }
    return aSB.toString ();
  }

  public String getTagName ()
  {
    return _name ().m_sQName;
  }

  public String getAttribute (final String sName)
  {
    return _getAttrValue (_findAttr (sName));
  }

  public void setAttribute (final String sName, final String sValue) throws DOMException
  {
    throw readOnly ();
  }

  public void removeAttribute (final String sName) throws DOMException
  {
    throw readOnly ();
  }

  public Attr getAttributeNode (final String sName)
  {
    final int a = _findAttr (sName);
    return a < 0 ? null : m_aDoc.getAttr (a, m_nIndex);
  }

  public Attr setAttributeNode (final Attr aNewAttr) throws DOMException
  {
    throw readOnly ();
  }

  public Attr removeAttributeNode (final Attr aOldAttr) throws DOMException
  {
    throw readOnly ();
  }

  public NodeList getElementsByTagName (final String sName)
  {
    return getElementsByTagName (m_aDoc, m_nIndex, sName);
  }

  public String getAttributeNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    return _getAttrValue (_findAttrNS (sNamespaceURI, sLocalName));
  }

  public void setAttributeNS (final String sNamespaceURI, final String sQualifiedName, final String sValue) throws DOMException
  {
    throw readOnly ();
  }

  public void removeAttributeNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    throw readOnly ();
  }

  public Attr getAttributeNodeNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    final int a = _findAttrNS (sNamespaceURI, sLocalName);
    return a < 0 ? null : m_aDoc.getAttr (a, m_nIndex);
  }

  public Attr setAttributeNodeNS (final Attr aNewAttr) throws DOMException
  {
    throw readOnly ();
  }

  public NodeList getElementsByTagNameNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    return getElementsByTagNameNS (m_aDoc, m_nIndex, sNamespaceURI, sLocalName);
  }

  public boolean hasAttribute (final String sName)
  {
    return _findAttr (sName) >= 0;
  }

  public boolean hasAttributeNS (final String sNamespaceURI, final String sLocalName) throws DOMException
  {
    return _findAttrNS (sNamespaceURI, sLocalName) >= 0;
  }

  public TypeInfo getSchemaTypeInfo ()
  {
    return CompactTypeInfo.NONE;
  }

  public void setIdAttribute (final String sName, final boolean bIsId) throws DOMException
  {
    throw readOnly ();
  }

  public void setIdAttributeNS (final String sNamespaceURI, final String sLocalName, final boolean bIsId) throws DOMException
  {
    throw readOnly ();
  }

  public void setIdAttributeNode (final Attr aIdAttr, final boolean bIsId) throws DOMException
  {
    throw readOnly ();
  }

  @Override
  public String toString ()
  {
    return "[" + getNodeName () + ": null]";
  }

  @Override
  public String getBaseURI ()
  {
    return DomAlgorithms.getElementBaseURI (this);
  }
}
