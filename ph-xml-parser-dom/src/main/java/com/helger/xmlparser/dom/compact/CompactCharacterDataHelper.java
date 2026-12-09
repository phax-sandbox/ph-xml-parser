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

import com.helger.annotation.concurrent.Immutable;

/**
 * Shared code of the character data nodes.
 *
 * @author Philip Helger
 */
@Immutable
final class CompactCharacterDataHelper
{
  private CompactCharacterDataHelper ()
  {}

  /**
   * DOM CharacterData.substringData semantics.
   *
   * @param sData
   *        The data
   * @param nOffset
   *        Start offset
   * @param nCount
   *        Number of characters
   * @return The substring
   * @throws DOMException
   *         INDEX_SIZE_ERR if offset or count are invalid
   */
  @NonNull
  static String substring (@NonNull final String sData, final int nOffset, final int nCount) throws DOMException
  {
    if (nOffset < 0 || nOffset > sData.length () || nCount < 0)
      throw new DOMException (DOMException.INDEX_SIZE_ERR, "Invalid offset or count");
    return sData.substring (nOffset, Math.min (sData.length (), nOffset + nCount));
  }
}
