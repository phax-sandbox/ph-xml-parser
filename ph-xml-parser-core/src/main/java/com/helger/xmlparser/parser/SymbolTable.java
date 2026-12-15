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
 * Maps the characters of a name to its one {@link XmlName} instance without creating a string for
 * names already seen. The hash is computed by the scanner while it reads the name
 * ({@link #hashStep(int, char)}), so that a lookup costs one bucket walk and one array compare.
 * <p>
 * The table keeps all names of a parse; between parses it is kept as long as it holds at most
 * {@link #getMaxRetainedSize()} names, which bounds the memory of a reused parser.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class SymbolTable
{
  private XmlName [] m_aBuckets;
  private int m_nSize;
  private int m_nThreshold;
  private final int m_nInitialCapacity;
  private final int m_nMaxRetainedSize;

  /**
   * @param nInitialCapacity
   *        The initial number of buckets (rounded up to a power of 2)
   * @param nMaxRetainedSize
   *        The number of names up to which the table is kept between parses
   */
  public SymbolTable (@Nonnegative final int nInitialCapacity, @Nonnegative final int nMaxRetainedSize)
  {
    int nCap = 16;
    while (nCap < nInitialCapacity)
      nCap <<= 1;
    m_nInitialCapacity = nCap;
    m_nMaxRetainedSize = nMaxRetainedSize;
    m_aBuckets = new XmlName [nCap];
    m_nThreshold = nCap * 3 / 4;
  }

  /**
   * @return The number of names up to which the table is kept between parses.
   */
  public int getMaxRetainedSize ()
  {
    return m_nMaxRetainedSize;
  }

  /**
   * @return The number of names in the table.
   */
  public int size ()
  {
    return m_nSize;
  }

  /**
   * Called between two parses: drops all names if the table grew beyond the retained size.
   */
  public void trimAfterParse ()
  {
    if (m_nSize > m_nMaxRetainedSize)
    {
      m_aBuckets = new XmlName [m_nInitialCapacity];
      m_nThreshold = m_nInitialCapacity * 3 / 4;
      m_nSize = 0;
    }
  }

  /**
   * One step of the hash function.
   *
   * @param nHash
   *        The hash so far (0 at the start)
   * @param c
   *        The next character
   * @return The new hash
   */
  public static int hashStep (final int nHash, final char c)
  {
    return nHash * 31 + c;
  }

  /**
   * @param aBuf
   *        Buffer
   * @param nOfs
   *        Offset
   * @param nLen
   *        Length
   * @return The hash of the characters, the same as hashStep over all characters
   */
  public static int hash (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    int h = 0;
    final int nEnd = nOfs + nLen;
    for (int i = nOfs; i < nEnd; i++)
      h = h * 31 + aBuf[i];
    return h;
  }

  private static int _spread (final int h)
  {
    return h ^ (h >>> 16);
  }

  private void _rehash ()
  {
    final XmlName [] aOld = m_aBuckets;
    final XmlName [] aNew = new XmlName [aOld.length * 2];
    final int nMask = aNew.length - 1;
    for (XmlName aEntry : aOld)
      while (aEntry != null)
      {
        final XmlName aNext = aEntry.m_aNext;
        final int nIdx = _spread (aEntry.m_nHash) & nMask;
        aEntry.m_aNext = aNew[nIdx];
        aNew[nIdx] = aEntry;
        aEntry = aNext;
      }
    m_aBuckets = aNew;
    m_nThreshold = aNew.length * 3 / 4;
  }

  /**
   * Looks up a name and adds it if it is new.
   *
   * @param aBuf
   *        The buffer with the characters
   * @param nOfs
   *        The offset of the first character
   * @param nLen
   *        The number of characters
   * @param nHash
   *        The hash as computed by {@link #hash(char[], int, int)}
   * @return The name. Never <code>null</code>.
   */
  @NonNull
  public XmlName lookup (final char @NonNull [] aBuf, final int nOfs, final int nLen, final int nHash)
  {
    final XmlName [] aBuckets = m_aBuckets;
    final int nIdx = _spread (nHash) & (aBuckets.length - 1);
    for (XmlName aEntry = aBuckets[nIdx]; aEntry != null; aEntry = aEntry.m_aNext)
    {
      if (aEntry.m_nHash == nHash)
      {
        final char [] aChars = aEntry.m_aChars;
        if (aChars.length == nLen)
        {
          // names are short: a plain loop beats the intrinsic
          int i = 0;
          while (i < nLen && aChars[i] == aBuf[nOfs + i])
            i++;
          if (i == nLen)
            return aEntry;
        }
      }
    }
    // a copy: the characters of the source buffer are overwritten by the next fill.
    // Interned, so that the scanner can compare with literals such as "xmlns" by identity
    final char [] aChars = Arrays.copyOfRange (aBuf, nOfs, nOfs + nLen);
    final XmlName aNew = new XmlName (new String (aChars).intern (), aChars, nHash);
    aNew.m_aNext = aBuckets[nIdx];
    aBuckets[nIdx] = aNew;
    if (++m_nSize > m_nThreshold)
      _rehash ();
    return aNew;
  }

  /**
   * Looks up a name given as string.
   *
   * @param sName
   *        The name. May not be <code>null</code>.
   * @return The name entry. Never <code>null</code>.
   */
  @NonNull
  public XmlName lookup (@NonNull final String sName)
  {
    final char [] aChars = sName.toCharArray ();
    return lookup (aChars, 0, aChars.length, hash (aChars, 0, aChars.length));
  }
}
