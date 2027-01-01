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

  /**
   * Constructor.
   *
   * @param nInitialCapacity
   *        The initial capacity in characters. Values below 16 are raised to 16.
   */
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

  /**
   * @return The number of characters currently in the buffer.
   */
  public int length ()
  {
    return m_nLen;
  }

  /**
   * Sets the number of characters in the buffer, e.g. to truncate it. The array is neither cleared
   * nor grown.
   *
   * @param nLen
   *        The new length. Must not exceed the capacity of the internal array.
   */
  public void setLength (@Nonnegative final int nLen)
  {
    m_nLen = nLen;
  }

  void ensureCapacity (final int nCapacity)
  {
    if (nCapacity > m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, Math.max (m_aChars.length * 2, nCapacity));
  }

  /**
   * Appends one character, growing the array if needed.
   *
   * @param c
   *        The character to append.
   */
  public void append (final char c)
  {
    if (m_nLen == m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, m_aChars.length * 2);
    m_aChars[m_nLen++] = c;
  }

  /**
   * Appends a range of a character array, growing the internal array if needed.
   *
   * @param aBuf
   *        The source array. May not be <code>null</code>.
   * @param nOfs
   *        The index of the first character to append.
   * @param nLen
   *        The number of characters to append.
   */
  public void append (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    if (m_nLen + nLen > m_aChars.length)
      m_aChars = Arrays.copyOf (m_aChars, Math.max (m_aChars.length * 2, m_nLen + nLen));
    System.arraycopy (aBuf, nOfs, m_aChars, m_nLen, nLen);
    m_nLen += nLen;
  }

  /**
   * Appends a code point: one character in the Basic Multilingual Plane, otherwise a surrogate
   * pair.
   * <p>
   * The code point is not checked, on purpose: this is on the hot path of attribute and entity
   * values, and every caller has already checked it as an XML <code>Char</code> (through
   * <code>readCheckedCodePoint</code> or <code>XmlChars.isXmlChar</code> for character references),
   * which excludes negative values, lone surrogates and values above U+10FFFF. An unchecked
   * surrogate code unit would be appended unchanged, and a value above U+10FFFF would be turned into
   * a wrong surrogate pair.
   *
   * @param nCP
   *        The code point to append. Must be a valid XML character (checked by the caller).
   */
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

  /**
   * Creates a string from a range of the buffer.
   *
   * @param nStart
   *        The index of the first character (inclusive).
   * @param nEnd
   *        The end index (exclusive).
   * @return A new string with the characters of the range. Never <code>null</code>.
   */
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
