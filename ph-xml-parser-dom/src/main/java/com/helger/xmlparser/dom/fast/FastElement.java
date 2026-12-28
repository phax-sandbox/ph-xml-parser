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
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.dom.fast.FastDocument.DefaultAttribute;
import com.helger.xmlparser.dtd.EDtdAttributeType;

/**
 * An element of the fast DOM. The attributes are kept in an array inside the element (trailing
 * slots may be <code>null</code>).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastElement extends AbstractFastParentNode implements Element
{
  FastName m_aName;
  FastAttr [] m_aAttrs;

  FastElement (@NonNull final FastDocument aDoc, @NonNull final FastName aName)
  {
    super (aDoc);
    m_aName = aName;
  }

  /**
   * @return The number of attributes
   */
  final int getAttrCount ()
  {
    final FastAttr [] aAttrs = m_aAttrs;
    if (aAttrs == null)
      return 0;
    // The array may have unused null slots at the end (reserved or freed)
    int n = aAttrs.length;
    while (n > 0 && aAttrs[n - 1] == null)
      n--;
    return n;
  }

  @Nullable
  final FastAttr getAttrAt (final int nIndex)
  {
    return nIndex >= 0 && nIndex < getAttrCount () ? m_aAttrs[nIndex] : null;
  }

  final int indexOfQName (@Nullable final String sName)
  {
    final int nCount = getAttrCount ();
    for (int i = 0; i < nCount; i++)
      if (m_aAttrs[i].m_aName.getQName ().equals (sName))
        return i;
    return -1;
  }

  final int indexOfNS (@Nullable final String sNamespaceURI, @Nullable final String sLocalName)
  {
    if (sLocalName == null)
      return -1;
    final String sNS = FastDomHelper.emptyToNull (sNamespaceURI);
    final int nCount = getAttrCount ();
    for (int i = 0; i < nCount; i++)
    {
      final FastName aName = m_aAttrs[i].m_aName;
      if (sLocalName.equals (aName.getLocalName ()) && Objects.equals (sNS, aName.getNamespaceURI ()))
        return i;
    }
    return -1;
  }

  final int indexOfAttr (@Nullable final Node aAttr)
  {
    final int nCount = getAttrCount ();
    for (int i = 0; i < nCount; i++)
      if (m_aAttrs[i] == aAttr)
        return i;
    return -1;
  }

  final void addAttr (@NonNull final FastAttr aAttr)
  {
    final int nCount = getAttrCount ();
    if (m_aAttrs == null)
      m_aAttrs = new FastAttr [1];
    else
      // Grow by one; the builders reserve the exact size up front
      if (nCount == m_aAttrs.length)
        m_aAttrs = Arrays.copyOf (m_aAttrs, nCount + 1);
    m_aAttrs[nCount] = aAttr;
    aAttr.m_aOwner = this;
    aAttr.m_nFlags |= F_OWNED;
  }

  private void _detach (@NonNull final FastAttr aAttr)
  {
    aAttr.m_aOwner = m_aDoc;
    aAttr.m_nFlags &= ~F_OWNED;
  }

  @NonNull
  private FastAttr _removeAttrAt (final int nIndex)
  {
    final FastAttr aAttr = m_aAttrs[nIndex];
    final int nCount = getAttrCount ();
    System.arraycopy (m_aAttrs, nIndex + 1, m_aAttrs, nIndex, nCount - nIndex - 1);
    // Clear the freed slot so that getAttrCount stops before it
    m_aAttrs[nCount - 1] = null;
    _detach (aAttr);
    return aAttr;
  }

  private void _restoreDefault (@NonNull final FastAttr aRemoved)
  {
    // A removed attribute with a DTD default is replaced by an unspecified one with the default value
    final DefaultAttribute aDA = m_aDoc.getDefaultAttribute (m_aName.getQName (),
                                                                          aRemoved.m_aName.getQName ());
    if (aDA != null)
      internalAddAttribute (aRemoved.m_aName, aDA.getValue (), false, aDA.isId ());
  }

  @NonNull
  private FastName _createDefaultAttrName (@NonNull final DefaultAttribute aDA)
  {
    final String sQName = aDA.getQName ();
    // Default attributes follow the namespace awareness of the element they are added to
    if (!m_aName.isNamespaceAware ())
      return m_aDoc.getOrCreateName (sQName);
    final int nColon = sQName.indexOf (':');
    final String sPrefix = nColon < 0 ? null : sQName.substring (0, nColon);
    final String sLocalName = nColon < 0 ? sQName : sQName.substring (nColon + 1);
    String sNS = aDA.getNamespaceURI ();
    if (sNS == null)
    {
      if ("xmlns".equals (sQName) || "xmlns".equals (sPrefix))
        sNS = FastDomHelper.XMLNS_NS_URI;
      else
        if ("xml".equals (sPrefix))
          sNS = FastDomHelper.XML_NS_URI;
        else
          // Resolved in the scope of this element; an unprefixed attribute has no namespace
          if (sPrefix != null)
            sNS = DomAlgorithms.lookupNamespaceURI (this, sPrefix);
    }
    return m_aDoc.getOrCreateName (sNS, sQName, sPrefix, sLocalName);
  }

  /**
   * Adds the DTD default attributes of this element name that are not present.
   */
  final void applyDefaultAttributes ()
  {
    final List <DefaultAttribute> aList = m_aDoc.getDefaultAttributes (m_aName.getQName ());
    if (aList == null)
      return;
    for (final DefaultAttribute aDA : aList)
      if (indexOfQName (aDA.getQName ()) < 0)
        internalAddAttribute (_createDefaultAttrName (aDA), aDA.getValue (), false, aDA.isId ());
  }

  /**
   * Removes all attributes with specified=false.
   */
  final void removeUnspecifiedAttributes ()
  {
    int i = 0;
    while (i < getAttrCount ())
    {
      if (!m_aAttrs[i].hasFlag (F_SPECIFIED))
        _removeAttrAt (i);
      else
        i++;
    }
  }

  /**
   * Removes all namespace declaration attributes.
   */
  final void removeNamespaceDeclarations ()
  {
    int i = 0;
    while (i < getAttrCount ())
    {
      final FastName aName = m_aAttrs[i].m_aName;
      final String sQName = aName.getQName ();
      // By QName too, to catch declarations in namespace unaware names
      if (FastDomHelper.XMLNS_NS_URI.equals (aName.getNamespaceURI ()) ||
          sQName.equals ("xmlns") ||
          sQName.startsWith ("xmlns:"))
        _removeAttrAt (i);
      else
        i++;
    }
  }

  final void setAttributesReadOnly ()
  {
    final int nCount = getAttrCount ();
    for (int i = 0; i < nCount; i++)
    {
      final FastAttr aAttr = m_aAttrs[i];
      aAttr.m_nFlags |= F_READONLY;
      for (AbstractFastNode aChild = aAttr.m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
        aChild.internalSetReadOnly (true);
    }
  }

  final boolean normalizeAttributes ()
  {
    boolean bChanged = false;
    final int nCount = getAttrCount ();
    for (int i = 0; i < nCount; i++)
    {
      final FastAttr aAttr = m_aAttrs[i];
      // An attribute whose children were never materialised is just one string
      if (aAttr.hasFlag (F_ATTR_CHILDREN) && aAttr.m_aFirstChild != null)
        bChanged |= aAttr.normalizeTextChildren ();
    }
    return bChanged;
  }

  /**
   * Renames this element: unspecified attributes are removed and the defaults of the new name are
   * added.
   *
   * @param aNewName
   *        The new name
   */
  final void internalRename (@NonNull final FastName aNewName)
  {
    removeUnspecifiedAttributes ();
    m_aName = aNewName;
    applyDefaultAttributes ();
  }

  /**
   * Internal: reserves space for a number of attributes before adding them with
   * {@link #internalAddAttribute(FastName, String, boolean, boolean, EDtdAttributeType)}.
   *
   * @param nCount
   *        The number of attributes
   */
  public final void internalReserveAttributes (final int nCount)
  {
    if (m_aAttrs == null && nCount > 0)
      m_aAttrs = new FastAttr [nCount];
  }

  /**
   * Internal fast path for tree builders: adds an attribute without any check (no duplicate check,
   * no modification count).
   *
   * @param aName
   *        Attribute name
   * @param sValue
   *        Attribute value
   * @param bSpecified
   *        <code>false</code> for an attribute defaulted from the DTD
   * @param bIsId
   *        <code>true</code> if it is an ID attribute
   * @return The new attribute. Never <code>null</code>.
   */
  @NonNull
  public final FastAttr internalAddAttribute (@NonNull final FastName aName,
                                              @NonNull final String sValue,
                                              final boolean bSpecified,
                                              final boolean bIsId)
  {
    return internalAddAttribute (aName, sValue, bSpecified, bIsId, null);
  }

  /**
   * Internal fast path for tree builders: adds an attribute without any check (no duplicate check,
   * no modification count).
   *
   * @param aName
   *        Attribute name
   * @param sValue
   *        Attribute value
   * @param bSpecified
   *        <code>false</code> for an attribute defaulted from the DTD
   * @param bIsId
   *        <code>true</code> if it is an ID attribute
   * @param eType
   *        The declared DTD type or <code>null</code>
   * @return The new attribute. Never <code>null</code>.
   */
  @NonNull
  public final FastAttr internalAddAttribute (@NonNull final FastName aName,
                                              @NonNull final String sValue,
                                              final boolean bSpecified,
                                              final boolean bIsId,
                                              @Nullable final EDtdAttributeType eType)
  {
    final FastAttr aAttr = new FastAttr (m_aDoc, aName, sValue);
    int nFlags = aAttr.m_nFlags;
    if (!bSpecified)
      nFlags &= ~F_SPECIFIED;
    if (bIsId)
      nFlags |= F_ID;
    // + 1 so that type code 0 means "no declared type" (see FastTypeInfo.getForCode)
    if (eType != null)
      nFlags |= (eType.ordinal () + 1) << ATTR_TYPE_SHIFT;
    aAttr.m_nFlags = (short) nFlags;
    addAttr (aAttr);
    return aAttr;
  }

  public String getNodeName ()
  {
    return m_aName.getQName ();
  }

  public short getNodeType ()
  {
    return Node.ELEMENT_NODE;
  }

  @Override
  public NamedNodeMap getAttributes ()
  {
    return new FastAttributeMap (this);
  }

  @Override
  public boolean hasAttributes ()
  {
    return getAttrCount () > 0;
  }

  @Override
  public String getNamespaceURI ()
  {
    return m_aName.getNamespaceURI ();
  }

  @Override
  public String getPrefix ()
  {
    return m_aName.getPrefix ();
  }

  @Override
  public String getLocalName ()
  {
    return m_aName.getLocalName ();
  }

  @Override
  public void setPrefix (final String sPrefix)
  {
    checkWritable ();
    m_aName = FastAttr.getPrefixedName (m_aDoc, m_aName, sPrefix, false);
    m_aDoc.m_nModCount++;
  }

  @Override
  public String getBaseURI ()
  {
    return m_aDoc.getElementBaseURI (this);
  }

  public String getTagName ()
  {
    return m_aName.getQName ();
  }

  public String getAttribute (final String sName)
  {
    final int i = indexOfQName (sName);
    return i < 0 ? "" : m_aAttrs[i].getValue ();
  }

  public void setAttribute (final String sName, final String sValue)
  {
    checkWritable ();
    final int i = indexOfQName (sName);
    if (i >= 0)
    {
      m_aAttrs[i].setValue (sValue);
      return;
    }
    m_aDoc.checkName (sName);
    addAttr (new FastAttr (m_aDoc, m_aDoc.getOrCreateName (sName), sValue == null ? "" : sValue));
    m_aDoc.m_nModCount++;
  }

  public void removeAttribute (final String sName)
  {
    checkWritable ();
    final int i = indexOfQName (sName);
    if (i < 0)
      return;
    _restoreDefault (_removeAttrAt (i));
    m_aDoc.m_nModCount++;
  }

  public Attr getAttributeNode (final String sName)
  {
    final int i = indexOfQName (sName);
    return i < 0 ? null : m_aAttrs[i];
  }

  @Nullable
  private Attr _setAttributeNode (@Nullable final Attr aNewAttr, final boolean bNS)
  {
    checkWritable ();
    if (!(aNewAttr instanceof final FastAttr aAttr) || aAttr.getOwnerFastDocument () != m_aDoc)
      throw FastDomHelper.wrongDocument ();
    final FastElement aOwner = aAttr.getOwnerFastElement ();
    // Setting an attribute that is already attached here changes nothing
    if (aOwner == this)
      return aAttr;
    if (aOwner != null)
      throw FastDomHelper.ex (DOMException.INUSE_ATTRIBUTE_ERR, "The attribute is in use by another element");
    final FastName aName = aAttr.m_aName;
    // A namespace unaware attribute has no local name and can only be matched by its QName
    final int i = bNS && aName.getLocalName () != null ? indexOfNS (aName.getNamespaceURI (), aName.getLocalName ())
                                                       : indexOfQName (aName.getQName ());
    FastAttr aOld = null;
    if (i >= 0)
    {
      // Replaced in place: the attribute order stays the same and no DTD default is restored
      aOld = m_aAttrs[i];
      _detach (aOld);
      m_aAttrs[i] = aAttr;
      aAttr.m_aOwner = this;
      aAttr.m_nFlags |= F_OWNED;
    }
    else
      addAttr (aAttr);
    m_aDoc.m_nModCount++;
    return aOld;
  }

  public Attr setAttributeNode (final Attr aNewAttr)
  {
    return _setAttributeNode (aNewAttr, false);
  }

  public Attr removeAttributeNode (final Attr aOldAttr)
  {
    checkWritable ();
    final int i = indexOfAttr (aOldAttr);
    if (i < 0)
      throw FastDomHelper.notFound ("The attribute is not an attribute of this element");
    final FastAttr ret = _removeAttrAt (i);
    _restoreDefault (ret);
    m_aDoc.m_nModCount++;
    return ret;
  }

  public NodeList getElementsByTagName (final String sName)
  {
    return new FastElementsByTagName (this, sName);
  }

  public String getAttributeNS (final String sNamespaceURI, final String sLocalName)
  {
    final int i = indexOfNS (sNamespaceURI, sLocalName);
    return i < 0 ? "" : m_aAttrs[i].getValue ();
  }

  public void setAttributeNS (final String sNamespaceURI, final String sQualifiedName, final String sValue)
  {
    checkWritable ();
    final FastName aName = m_aDoc.getCheckedNSName (sNamespaceURI, sQualifiedName);
    final int i = indexOfNS (aName.getNamespaceURI (), aName.getLocalName ());
    if (i >= 0)
    {
      final FastAttr aAttr = m_aAttrs[i];
      // Same namespace URI and local name: only the prefix may change with the new qualified name
      aAttr.checkWritable ();
      aAttr.m_aName = aName;
      aAttr.setValue (sValue);
    }
    else
      addAttr (new FastAttr (m_aDoc, aName, sValue == null ? "" : sValue));
    m_aDoc.m_nModCount++;
  }

  public void removeAttributeNS (final String sNamespaceURI, final String sLocalName)
  {
    checkWritable ();
    final int i = indexOfNS (sNamespaceURI, sLocalName);
    if (i < 0)
      return;
    _restoreDefault (_removeAttrAt (i));
    m_aDoc.m_nModCount++;
  }

  public Attr getAttributeNodeNS (final String sNamespaceURI, final String sLocalName)
  {
    final int i = indexOfNS (sNamespaceURI, sLocalName);
    return i < 0 ? null : m_aAttrs[i];
  }

  public Attr setAttributeNodeNS (final Attr aNewAttr)
  {
    return _setAttributeNode (aNewAttr, true);
  }

  public NodeList getElementsByTagNameNS (final String sNamespaceURI, final String sLocalName)
  {
    return new FastElementsByTagName (this, sNamespaceURI, sLocalName);
  }

  public boolean hasAttribute (final String sName)
  {
    return indexOfQName (sName) >= 0;
  }

  public boolean hasAttributeNS (final String sNamespaceURI, final String sLocalName)
  {
    return indexOfNS (sNamespaceURI, sLocalName) >= 0;
  }

  public TypeInfo getSchemaTypeInfo ()
  {
    return FastTypeInfo.NONE;
  }

  private void _setId (final int nIndex, final boolean bIsId)
  {
    checkWritable ();
    if (nIndex < 0)
      throw FastDomHelper.notFound ("The attribute is not an attribute of this element");
    m_aAttrs[nIndex].setFlag (F_ID, bIsId);
    m_aDoc.m_nModCount++;
  }

  public void setIdAttribute (final String sName, final boolean bIsId)
  {
    _setId (indexOfQName (sName), bIsId);
  }

  public void setIdAttributeNS (final String sNamespaceURI, final String sLocalName, final boolean bIsId)
  {
    _setId (indexOfNS (sNamespaceURI, sLocalName), bIsId);
  }

  public void setIdAttributeNode (final Attr aIdAttr, final boolean bIsId)
  {
    _setId (indexOfAttr (aIdAttr), bIsId);
  }
}
