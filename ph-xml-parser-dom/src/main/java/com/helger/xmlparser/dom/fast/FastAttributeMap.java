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
import org.w3c.dom.Attr;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The live attribute map of an element.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class FastAttributeMap implements NamedNodeMap
{
  // A view without state of its own: always live, and a new instance per getAttributes () costs
  // the element no field
  private final FastElement m_aElement;

  FastAttributeMap (@NonNull final FastElement aElement)
  {
    m_aElement = aElement;
  }

  @NonNull
  private Attr _checkArg (final Node aArg)
  {
    m_aElement.checkWritable ();
    if (aArg instanceof final AbstractFastNode aFastNode && aFastNode.getOwnerFastDocument () != m_aElement.m_aDoc)
      throw FastDomHelper.wrongDocument ();
    if (!(aArg instanceof final Attr aAttr))
      throw FastDomHelper.hierarchy ("Only attributes can be added to an attribute map");
    return aAttr;
  }

  public Node getNamedItem (final String sName)
  {
    return m_aElement.getAttributeNode (sName);
  }

  public Node setNamedItem (final Node aArg)
  {
    return m_aElement.setAttributeNode (_checkArg (aArg));
  }

  public Node removeNamedItem (final String sName)
  {
    m_aElement.checkWritable ();
    final int i = m_aElement.indexOfQName (sName);
    // Unlike Element.removeAttribute, NamedNodeMap.removeNamedItem reports a missing item
    if (i < 0)
      throw FastDomHelper.notFound ("No attribute '" + sName + "'");
    return m_aElement.removeAttributeNode (m_aElement.m_aAttrs[i]);
  }

  public Node item (final int nIndex)
  {
    return m_aElement.getAttrAt (nIndex);
  }

  public int getLength ()
  {
    return m_aElement.getAttrCount ();
  }

  public Node getNamedItemNS (final String sNamespaceURI, final String sLocalName)
  {
    return m_aElement.getAttributeNodeNS (sNamespaceURI, sLocalName);
  }

  public Node setNamedItemNS (final Node aArg)
  {
    return m_aElement.setAttributeNodeNS (_checkArg (aArg));
  }

  public Node removeNamedItemNS (final String sNamespaceURI, final String sLocalName)
  {
    m_aElement.checkWritable ();
    final int i = m_aElement.indexOfNS (sNamespaceURI, sLocalName);
    // Unlike Element.removeAttributeNS, NamedNodeMap.removeNamedItemNS reports a missing item
    if (i < 0)
      throw FastDomHelper.notFound ("No attribute '{" + sNamespaceURI + "}" + sLocalName + "'");
    return m_aElement.removeAttributeNode (m_aElement.m_aAttrs[i]);
  }
}
