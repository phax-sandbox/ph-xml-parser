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
import org.w3c.dom.CharacterData;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Base class of text, CDATA section and comment nodes.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractFastCharacterData extends AbstractFastNode implements CharacterData
{
  String m_sData;

  AbstractFastCharacterData (@Nullable final FastDocument aDoc, @NonNull final String sData)
  {
    super (aDoc);
    m_sData = sData;
  }

  final void setDataUnchecked (@NonNull final String sData)
  {
    m_sData = sData;
    // An attribute recomputes its value from its text children
    final AbstractFastParentNode aParent = getFastParent ();
    if (aParent != null)
      aParent.afterChildChange ();
    markModified ();
  }

  private void _checkOffset (final int nOffset)
  {
    if (nOffset < 0 || nOffset > m_sData.length ())
      throw FastDomHelper.indexSize ();
  }

  private int _getEnd (final int nOffset, final int nCount)
  {
    if (nCount < 0)
      throw FastDomHelper.indexSize ();
    final int nLen = m_sData.length ();
    // A count beyond the end means "up to the end"; written to avoid an int overflow of nOffset + nCount
    return nCount > nLen - nOffset ? nLen : nOffset + nCount;
  }

  @Override
  public String getNodeValue ()
  {
    return m_sData;
  }

  @Override
  public void setNodeValue (final String sNodeValue)
  {
    setData (sNodeValue);
  }

  @Override
  public String getTextContent ()
  {
    return m_sData;
  }

  @Override
  public void setTextContent (final String sTextContent)
  {
    setData (sTextContent);
  }

  public String getData ()
  {
    return m_sData;
  }

  public void setData (final String sData)
  {
    checkWritable ();
    setDataUnchecked (sData == null ? "" : sData);
  }

  public int getLength ()
  {
    return m_sData.length ();
  }

  public String substringData (final int nOffset, final int nCount)
  {
    _checkOffset (nOffset);
    return m_sData.substring (nOffset, _getEnd (nOffset, nCount));
  }

  public void appendData (final String sArg)
  {
    checkWritable ();
    setDataUnchecked (m_sData + sArg);
  }

  public void insertData (final int nOffset, final String sArg)
  {
    checkWritable ();
    _checkOffset (nOffset);
    setDataUnchecked (m_sData.substring (0, nOffset) + sArg + m_sData.substring (nOffset));
  }

  public void deleteData (final int nOffset, final int nCount)
  {
    checkWritable ();
    _checkOffset (nOffset);
    final int nEnd = _getEnd (nOffset, nCount);
    setDataUnchecked (m_sData.substring (0, nOffset) + m_sData.substring (nEnd));
  }

  public void replaceData (final int nOffset, final int nCount, final String sArg)
  {
    checkWritable ();
    _checkOffset (nOffset);
    final int nEnd = _getEnd (nOffset, nCount);
    setDataUnchecked (m_sData.substring (0, nOffset) + sArg + m_sData.substring (nEnd));
  }
}
