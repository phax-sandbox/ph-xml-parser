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

import java.security.SecureRandom;
import java.util.Arrays;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.VisibleForTesting;

/**
 * Maps the characters of a name to its one {@link XmlName} instance without creating a string for
 * names already seen. The hash is computed by the scanner while it reads the name
 * ({@link #hashStep(int, char)}), so that a lookup costs one bucket walk and one array compare.
 * <p>
 * The table keeps all names of a parse; between parses it is kept as long as it holds at most
 * {@link #getMaxRetainedSize()} names, which bounds the memory of a reused parser.
 * <p>
 * The scanner's hash is that of {@link String}, so an attacker can craft any number of names with
 * the same hash (built from the blocks <code>Aa</code> and <code>BB</code>), which would make every
 * lookup walk all earlier names. Once a lookup walks more than {@link #MAX_CHAIN_LENGTH} entries,
 * the table places its names by a hash with a random seed instead, which a document cannot predict.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class SymbolTable
{
  /**
   * The number of entries a lookup may walk before the table switches to the seeded hash. Without
   * an attack a chain has one or two entries.
   */
  public static final int MAX_CHAIN_LENGTH = 32;

  private static final SecureRandom RANDOM = new SecureRandom ();

  private XmlName [] m_aBuckets;
  private int m_nSize;
  private int m_nThreshold;
  private final int m_nInitialCapacity;
  private final int m_nMaxRetainedSize;
  // the buckets are chosen by the seeded hash instead of the scanner's hash
  private boolean m_bSeeded;
  private int m_nSeed;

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
  @Nonnegative
  public int getMaxRetainedSize ()
  {
    return m_nMaxRetainedSize;
  }

  /**
   * @return The number of names in the table.
   */
  @Nonnegative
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
      m_bSeeded = false;
    }
  }

  /**
   * @return <code>true</code> if a lookup walked more than {@link #MAX_CHAIN_LENGTH} entries and
   *         the names are placed by the seeded hash since.
   */
  @VisibleForTesting
  boolean isSeeded ()
  {
    return m_bSeeded;
  }

  /**
   * @return The number of entries in the longest bucket.
   */
  @VisibleForTesting
  @Nonnegative
  int getLongestChainLength ()
  {
    int ret = 0;
    for (XmlName aEntry : m_aBuckets)
    {
      int nLen = 0;
      while (aEntry != null)
      {
        nLen++;
        aEntry = aEntry.m_aNext;
      }
      ret = Math.max (ret, nLen);
    }
    return ret;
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

  /**
   * The seeded hash, MurmurHash3 (x86, 32 bit) over the characters.
   */
  private static int _seededHash (final int nSeed, final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    int h = nSeed;
    final int nEnd = nOfs + nLen;
    for (int i = nOfs; i < nEnd; i++)
    {
      int k = aBuf[i] * 0xcc9e2d51;
      k = Integer.rotateLeft (k, 15) * 0x1b873593;
      h ^= k;
      h = Integer.rotateLeft (h, 13) * 5 + 0xe6546b64;
    }
    h ^= nLen;
    h ^= h >>> 16;
    h *= 0x85ebca6b;
    h ^= h >>> 13;
    h *= 0xc2b2ae35;
    h ^= h >>> 16;
    return h;
  }

  private int _getIndex (final char @NonNull [] aBuf, final int nOfs, final int nLen, final int nHash, final int nMask)
  {
    if (m_bSeeded)
      return _seededHash (m_nSeed, aBuf, nOfs, nLen) & nMask;
    return _spread (nHash) & nMask;
  }

  private void _rebuild (final int nCapacity)
  {
    final XmlName [] aOld = m_aBuckets;
    final XmlName [] aNew = new XmlName [nCapacity];
    final int nMask = aNew.length - 1;
    for (XmlName aEntry : aOld)
      while (aEntry != null)
      {
        final XmlName aNext = aEntry.m_aNext;
        final int nIdx = _getIndex (aEntry.m_aChars, 0, aEntry.m_aChars.length, aEntry.m_nHash, nMask);
        aEntry.m_aNext = aNew[nIdx];
        aNew[nIdx] = aEntry;
        aEntry = aNext;
      }
    m_aBuckets = aNew;
    m_nThreshold = aNew.length * 3 / 4;
  }

  private void _switchToSeededHash ()
  {
    m_bSeeded = true;
    m_nSeed = RANDOM.nextInt ();
    _rebuild (m_aBuckets.length);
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
    final int nIdx = _getIndex (aBuf, nOfs, nLen, nHash, aBuckets.length - 1);
    int nWalked = 0;
    for (XmlName aEntry = aBuckets[nIdx]; aEntry != null; aEntry = aEntry.m_aNext)
    {
      nWalked++;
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
      _rebuild (aBuckets.length * 2);

    // crafted names with the same hash: from now on the buckets are chosen by a hash the document
    // cannot predict. A chain only grows by misses, and each of them walks the whole chain
    if (nWalked > MAX_CHAIN_LENGTH && !m_bSeeded)
      _switchToSeededHash ();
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
