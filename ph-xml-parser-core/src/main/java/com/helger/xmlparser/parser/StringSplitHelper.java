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
package com.helger.xmlparser.parser;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;

/**
 * Splitting of strings at a single character, without regular expressions (a replacement for
 * {@link String#split(String)}, which the core cannot take from ph-commons).
 *
 * @author Philip Helger
 */
@Immutable
public final class StringSplitHelper
{
  private StringSplitHelper ()
  {}

  /**
   * Splits a string at every occurrence of a separator character. Empty tokens are kept, also
   * leading and trailing ones, so the result always has one element more than the number of
   * separators (like <code>String.split (sep, -1)</code>).
   *
   * @param cSep
   *        The separator character
   * @param sText
   *        The text to split
   * @return The tokens. Never <code>null</code> and never empty: an empty text gives one empty
   *         token.
   */
  public static String @NonNull [] getExploded (final char cSep, @NonNull final String sText)
  {
    final List <String> ret = new ArrayList <> ();
    int nStart = 0;
    int nIndex;
    while ((nIndex = sText.indexOf (cSep, nStart)) >= 0)
    {
      ret.add (sText.substring (nStart, nIndex));
      nStart = nIndex + 1;
    }
    ret.add (sText.substring (nStart));
    return ret.toArray (new String [0]);
  }
}
