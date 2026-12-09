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

import java.util.Arrays;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A growable character array with direct field access, used for attribute values.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class TextBuffer
{
  char [] m_aChars;
  int m_nLen;

  public TextBuffer (@Nonnegative final int nInitialCapacity)
  {
    m_aChars = new char [Math.max (16, nInitialCapacity)];
  }

  /**
   * @return The internal array. Valid up to {@link #length()}.
   */
  public char @NonNull [] getChars ()
  {
    return m_aChars;
  }

  public int length ()
  {
    return m_nLen;
  }

  public void setLength (@Nonnegative final int nLen)
  {
    m_nLen = nLen;
  }

  void ensureCapacity (final int nCapacity)
  {
    if (nCapacity > m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, Math.max (m_aChars.length * 2, nCapacity));
  }

  public void append (final char c)
  {
    if (m_nLen == m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, m_aChars.length * 2);
    m_aChars[m_nLen++] = c;
  }

  public void append (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    if (m_nLen + nLen > m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, Math.max (m_aChars.length * 2, m_nLen + nLen));
    System.arraycopy (aBuf, nOfs, m_aChars, m_nLen, nLen);
    m_nLen += nLen;
  }

  public void appendCodePoint (final int nCP)
  {
    if (nCP < 0x10000)
      append ((char) nCP);
    else
    {
      append (Character.highSurrogate (nCP));
      append (Character.lowSurrogate (nCP));
    }
  }

  @NonNull
  public String substring (final int nStart, final int nEnd)
  {
    return new String (m_aChars, nStart, nEnd - nStart);
  }

  @Override
  public String toString ()
  {
    return new String (m_aChars, 0, m_nLen);
  }
}
