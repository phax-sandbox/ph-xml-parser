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

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.TypeInfo;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An attribute of the compact DOM. Attributes are not part of the node arrays; they live in the
 * attribute arrays of the document. The value is exposed as one read-only text child.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactAttr extends AbstractCompactNode implements Attr
{
  private final int m_nAttr;
  private final int m_nOwner;
  private CompactAttrText m_aText;

  CompactAttr (@NonNull final CompactDocument aDoc, final int nAttr, final int nOwner)
  {
    // -1: attributes have no entry in the node arrays; m_nAttr indexes the attribute arrays
    super (aDoc, -1);
    m_nAttr = nAttr;
    m_nOwner = nOwner;
  }

  @NonNull
  private CompactName _name ()
  {
    return m_aDoc.getNameEntry (m_aDoc.m_aAttrName[m_nAttr]);
  }

  @NonNull
  private CompactAttrText _text ()
  {
    // created on demand and kept, so the text child keeps its identity
    if (m_aText == null)
      m_aText = new CompactAttrText (m_aDoc, this);
    return m_aText;
  }

  public String getNodeName ()
  {
    return _name ().m_sQName;
  }

  public short getNodeType ()
  {
    return ATTRIBUTE_NODE;
  }

  @Override
  public String getNodeValue () throws DOMException
  {
    return getValue ();
  }

  @Override
  public String getTextContent () throws DOMException
  {
    return getValue ();
  }

  @Override
  public Node getParentNode ()
  {
    return null;
  }

  @Override
  public NodeList getChildNodes ()
  {
    // an empty value has no text child, like getFirstChild and hasChildNodes
    if (m_aDoc.m_aAttrLen[m_nAttr] == 0)
      return new CompactIndexNodeList (m_aDoc, new int [0], 0);
    return new CompactIndexNodeList (_text ());
  }

  @Override
  public Node getFirstChild ()
  {
    return m_aDoc.m_aAttrLen[m_nAttr] == 0 ? null : _text ();
  }

  @Override
  public Node getLastChild ()
  {
    return getFirstChild ();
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
    return m_aDoc.m_aAttrLen[m_nAttr] > 0;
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

  public String getName ()
  {
    return _name ().m_sQName;
  }

  public boolean getSpecified ()
  {
    return (m_aDoc.m_aAttrFlags[m_nAttr] & CompactDocument.ATTR_SPECIFIED) != 0;
  }

  public String getValue ()
  {
    return m_aDoc.getString (m_aDoc.m_aAttrStart[m_nAttr], m_aDoc.m_aAttrLen[m_nAttr]);
  }

  public void setValue (final String sValue) throws DOMException
  {
    throw readOnly ();
  }

  public Element getOwnerElement ()
  {
    return (Element) m_aDoc.getNode (m_nOwner);
  }

  public TypeInfo getSchemaTypeInfo ()
  {
    return CompactTypeInfo.NONE;
  }

  public boolean isId ()
  {
    return (m_aDoc.m_aAttrFlags[m_nAttr] & CompactDocument.ATTR_ID) != 0;
  }

  @Override
  public String toString ()
  {
    return "[" + getNodeName () + "=\"" + getValue () + "\"]";
  }
}
