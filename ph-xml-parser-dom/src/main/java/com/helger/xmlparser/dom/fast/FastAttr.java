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
import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.XmlChars;

/**
 * An attribute of the fast DOM. The value is kept as a string; the single text child is only
 * created when the children are accessed. Once created, the children are authoritative and the value
 * is recomputed whenever they change.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastAttr extends AbstractFastParentNode implements Attr
{
  // The value is kept as a string; the text child is only created when the children are accessed
  // (F_ATTR_CHILDREN)
  FastName m_aName;
  String m_sValue;

  FastAttr (@NonNull final FastDocument aDoc, @NonNull final FastName aName, @NonNull final String sValue)
  {
    super (aDoc);
    m_aName = aName;
    m_sValue = sValue;
    m_nFlags = F_SPECIFIED;
  }

  /**
   * Creates the name with a changed prefix, checking the rules of DOM Level 3
   * <code>Node.prefix</code>.
   *
   * @param aDoc
   *        Document
   * @param aName
   *        The current name
   * @param sPrefix
   *        The new prefix, <code>null</code> or empty to remove it
   * @param bAttr
   *        <code>true</code> for an attribute
   * @return The new name. Never <code>null</code>.
   */
  @NonNull
  static FastName getPrefixedName (@NonNull final FastDocument aDoc,
                                   @NonNull final FastName aName,
                                   @Nullable final String sPrefix,
                                   final boolean bAttr)
  {
    final String sNewPrefix = FastDomHelper.emptyToNull (sPrefix);
    final String sLocalName = aName.getLocalName ();
    final String sNS = aName.getNamespaceURI ();
    if (sNewPrefix != null)
    {
      if (aDoc.m_bStrictErrorChecking && !XmlChars.isName (sNewPrefix, EXmlNameRules.FIFTH_EDITION))
        throw FastDomHelper.invalidCharacter (sNewPrefix);
      if (sLocalName == null || sNS == null)
        throw FastDomHelper.namespace ("A prefix requires a namespace URI");
      if (aDoc.m_bStrictErrorChecking && !XmlChars.isNCName (sNewPrefix, EXmlNameRules.FIFTH_EDITION))
        throw FastDomHelper.namespace ("The prefix '" + sNewPrefix + "' is malformed");
      if ("xml".equals (sNewPrefix) && !FastDomHelper.XML_NS_URI.equals (sNS))
        throw FastDomHelper.namespace ("The prefix 'xml' is bound to '" + FastDomHelper.XML_NS_URI + "'");
      if (bAttr && "xmlns".equals (sNewPrefix) && !FastDomHelper.XMLNS_NS_URI.equals (sNS))
        throw FastDomHelper.namespace ("The prefix 'xmlns' is bound to '" + FastDomHelper.XMLNS_NS_URI + "'");
      // Namespaces in XML section 3: "Element names MUST NOT have the prefix xmlns", as for
      // Document.createElementNS
      if (!bAttr && "xmlns".equals (sNewPrefix))
        throw FastDomHelper.namespace ("An element name must not have the prefix 'xmlns'");
      // Names in the xmlns namespace must have the prefix xmlns (or be xmlns), as for
      // Document.createAttributeNS
      if (FastDomHelper.XMLNS_NS_URI.equals (sNS) && !"xmlns".equals (sNewPrefix))
        throw FastDomHelper.namespace ("A name in the namespace '" + FastDomHelper.XMLNS_NS_URI + "' must have the prefix 'xmlns'");
      // The default namespace declaration xmlns must stay unprefixed
      if (bAttr && "xmlns".equals (aName.getQName ()))
        throw FastDomHelper.namespace ("The attribute 'xmlns' cannot get a prefix");
    }
    // Namespace unaware names have no prefix: removing it changes nothing
    if (sLocalName == null)
      return aName;
    final String sQName = sNewPrefix == null ? sLocalName : sNewPrefix + ":" + sLocalName;
    return aDoc.getOrCreateName (sNS, sQName, sNewPrefix, sLocalName);
  }

  @NonNull
  private String _computeValue ()
  {
    final AbstractFastNode aFirst = m_aFirstChild;
    if (aFirst == null)
      return "";
    if (aFirst.m_aNext == null && aFirst instanceof final FastText aText)
      return aText.m_sData;
    final StringBuilder aSB = new StringBuilder ();
    for (AbstractFastNode aChild = aFirst; aChild != null; aChild = aChild.m_aNext)
      if (aChild instanceof final FastText aText)
        aSB.append (aText.m_sData);
      else
        aSB.append (DomAlgorithms.getTextContent (aChild));
    return aSB.toString ();
  }

  @Override
  void beforeChildAccess ()
  {
    if ((m_nFlags & F_ATTR_CHILDREN) == 0)
    {
      m_nFlags |= F_ATTR_CHILDREN;
      if (!m_sValue.isEmpty ())
      {
        final FastText aText = new FastText (m_aDoc, m_sValue);
        // The value of a read-only attribute must not change through its child either
        if ((m_nFlags & F_READONLY) != 0)
          aText.m_nFlags |= F_READONLY;
        linkBefore (aText, null);
      }
    }
  }

  @Override
  void afterChildChange ()
  {
    // A changed value makes a defaulted attribute specified
    m_sValue = _computeValue ();
    m_nFlags |= F_SPECIFIED;
    m_aDoc.m_nModCount++;
  }

  @Override
  boolean isAllowedChildType (final short nType)
  {
    return nType == Node.TEXT_NODE || nType == Node.ENTITY_REFERENCE_NODE;
  }

  // m_aOwner of an attribute is its owner element, which is not its parent in the DOM
  @Override
  @Nullable
  AbstractFastParentNode getFastParent ()
  {
    return null;
  }

  /**
   * @return The owner element or <code>null</code>.
   */
  @Nullable
  final FastElement getOwnerFastElement ()
  {
    return (m_nFlags & F_OWNED) != 0 ? (FastElement) m_aOwner : null;
  }

  public String getNodeName ()
  {
    return m_aName.getQName ();
  }

  public short getNodeType ()
  {
    return Node.ATTRIBUTE_NODE;
  }

  @Override
  public String getNodeValue ()
  {
    return m_sValue;
  }

  @Override
  public void setNodeValue (final String sNodeValue)
  {
    setValue (sNodeValue);
  }

  @Override
  public Node getParentNode ()
  {
    return null;
  }

  @Override
  public Node getPreviousSibling ()
  {
    return null;
  }

  @Override
  public Node getNextSibling ()
  {
    return null;
  }

  @Override
  public boolean hasChildNodes ()
  {
    // Answered without materialising the text child
    if ((m_nFlags & F_ATTR_CHILDREN) == 0)
      return !m_sValue.isEmpty ();
    return m_aFirstChild != null;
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
    m_aName = getPrefixedName (m_aDoc, m_aName, sPrefix, true);
    m_aDoc.m_nModCount++;
  }

  @Override
  public String getTextContent ()
  {
    return m_sValue;
  }

  @Override
  public void setTextContent (final String sTextContent)
  {
    setValue (sTextContent);
  }

  @Override
  public String getBaseURI ()
  {
    return null;
  }

  @Override
  public void normalize ()
  {
    if ((m_nFlags & (F_ATTR_CHILDREN | F_READONLY)) == F_ATTR_CHILDREN && m_aFirstChild != null)
      normalizeTextChildren ();
  }

  public String getName ()
  {
    return m_aName.getQName ();
  }

  public boolean getSpecified ()
  {
    return (m_nFlags & F_SPECIFIED) != 0;
  }

  public String getValue ()
  {
    return m_sValue;
  }

  public void setValue (final String sValue)
  {
    checkWritable ();
    if ((m_nFlags & F_ATTR_CHILDREN) != 0)
    {
      AbstractFastNode aChild;
      // Back to the plain string form; a later child access creates a new text child
      while ((aChild = m_aFirstChild) != null)
        unlink (aChild);
      m_nFlags &= ~F_ATTR_CHILDREN;
    }
    m_sValue = sValue == null ? "" : sValue;
    m_nFlags |= F_SPECIFIED;
    m_aDoc.m_nModCount++;
  }

  public Element getOwnerElement ()
  {
    return getOwnerFastElement ();
  }

  public TypeInfo getSchemaTypeInfo ()
  {
    return FastTypeInfo.getForCode ((m_nFlags & ATTR_TYPE_MASK) >> ATTR_TYPE_SHIFT);
  }

  public boolean isId ()
  {
    return (m_nFlags & F_ID) != 0;
  }
}
