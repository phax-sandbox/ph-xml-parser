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

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.DOMStringList;

import com.helger.annotation.concurrent.Immutable;

/**
 * An immutable string list.
 *
 * @author Philip Helger
 */
@Immutable
final class FastDOMStringList implements DOMStringList
{
  private final List <String> m_aList;

  FastDOMStringList (@NonNull final List <String> aList)
  {
    m_aList = List.copyOf (aList);
  }

  public String item (final int nIndex)
  {
    return nIndex >= 0 && nIndex < m_aList.size () ? m_aList.get (nIndex) : null;
  }

  public int getLength ()
  {
    return m_aList.size ();
  }

  public boolean contains (final String sStr)
  {
    return m_aList.contains (sStr);
  }
}
