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
import org.w3c.dom.DOMException;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The read-only text child of a {@link CompactAttr}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactAttrText extends AbstractCompactNode implements Text
{
  private final CompactAttr m_aAttr;

  CompactAttrText (@NonNull final CompactDocument aDoc, @NonNull final CompactAttr aAttr)
  {
    super (aDoc, -1);
    m_aAttr = aAttr;
  }

  public String getNodeName ()
  {
    return "#text";
  }

  public short getNodeType ()
  {
    return TEXT_NODE;
  }

  @Override
  public String getNodeValue () throws DOMException
  {
    return m_aAttr.getValue ();
  }

  @Override
  public String getTextContent () throws DOMException
  {
    return m_aAttr.getValue ();
  }

  @Override
  public Node getParentNode ()
  {
    return m_aAttr;
  }

  @Override
  public NodeList getChildNodes ()
  {
    return new CompactIndexNodeList (m_aDoc, new int [0], 0);
  }

  @Override
  public Node getFirstChild ()
  {
    return null;
  }

  @Override
  public Node getLastChild ()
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
    return false;
  }

  public String getData () throws DOMException
  {
    return m_aAttr.getValue ();
  }

  public void setData (final String sData) throws DOMException
  {
    throw readOnly ();
  }

  public int getLength ()
  {
    return getData ().length ();
  }

  public String substringData (final int nOffset, final int nCount) throws DOMException
  {
    return CompactCharacterDataHelper.substring (getData (), nOffset, nCount);
  }

  public void appendData (final String sArg) throws DOMException
  {
    throw readOnly ();
  }

  public void insertData (final int nOffset, final String sArg) throws DOMException
  {
    throw readOnly ();
  }

  public void deleteData (final int nOffset, final int nCount) throws DOMException
  {
    throw readOnly ();
  }

  public void replaceData (final int nOffset, final int nCount, final String sArg) throws DOMException
  {
    throw readOnly ();
  }

  public Text splitText (final int nOffset) throws DOMException
  {
    throw readOnly ();
  }

  public boolean isElementContentWhitespace ()
  {
    return false;
  }

  public String getWholeText ()
  {
    return getData ();
  }

  public Text replaceWholeText (final String sContent) throws DOMException
  {
    throw readOnly ();
  }
}
