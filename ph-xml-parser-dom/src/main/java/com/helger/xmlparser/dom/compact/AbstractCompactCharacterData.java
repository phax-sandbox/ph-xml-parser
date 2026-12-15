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
import org.w3c.dom.CharacterData;
import org.w3c.dom.DOMException;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Base class of text, CDATA section and comment nodes: the data is a range of the character store.
 *
 * @author Philip Helger
 */
@NotThreadSafe
abstract class AbstractCompactCharacterData extends AbstractCompactTreeNode implements CharacterData
{
  AbstractCompactCharacterData (@NonNull final CompactDocument aDoc, final int nIndex)
  {
    super (aDoc, nIndex);
  }

  @Override
  public final String getNodeValue () throws DOMException
  {
    return getData ();
  }

  @Override
  public final String getTextContent () throws DOMException
  {
    return getData ();
  }

  @Override
  public final boolean hasChildNodes ()
  {
    return false;
  }

  public final String getData () throws DOMException
  {
    return m_aDoc.getCharacterData (m_nIndex);
  }

  public final void setData (final String sData) throws DOMException
  {
    throw readOnly ();
  }

  public final int getLength ()
  {
    // beta is the length also for inlined white space, so no string is created
    return m_aDoc.m_aBeta[m_nIndex];
  }

  public final String substringData (final int nOffset, final int nCount) throws DOMException
  {
    return CompactCharacterDataHelper.substring (getData (), nOffset, nCount);
  }

  public final void appendData (final String sArg) throws DOMException
  {
    throw readOnly ();
  }

  public final void insertData (final int nOffset, final String sArg) throws DOMException
  {
    throw readOnly ();
  }

  public final void deleteData (final int nOffset, final int nCount) throws DOMException
  {
    throw readOnly ();
  }

  public final void replaceData (final int nOffset, final int nCount, final String sArg) throws DOMException
  {
    throw readOnly ();
  }
}
