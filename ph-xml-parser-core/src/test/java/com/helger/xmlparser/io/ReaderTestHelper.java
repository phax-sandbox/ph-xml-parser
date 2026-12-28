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
package com.helger.xmlparser.io;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.Arrays;

import org.jspecify.annotations.NonNull;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;

/**
 * Shared helpers for the tests of the decoding readers.
 *
 * @author Philip Helger
 */
final class ReaderTestHelper
{
  /** The offset used in the target char array, to check that the readers honour it */
  private static final int TARGET_OFFSET = 3;

  /** A stream that returns at most n bytes per call and remembers whether it was closed */
  static final class ChunkedInputStream extends FilterInputStream
  {
    private final int m_nMax;
    private boolean m_bClosed;

    ChunkedInputStream (@NonNull final InputStream aIn, final int nMax)
    {
      super (aIn);
      m_nMax = nMax;
    }

    @Override
    public int read (final byte [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      return super.read (aBuf, nOfs, Math.min (nLen, m_nMax));
    }

    @Override
    public void close () throws IOException
    {
      m_bClosed = true;
      super.close ();
    }

    boolean isClosed ()
    {
      return m_bClosed;
    }
  }

  private ReaderTestHelper ()
  {}

  /**
   * @param aValues
   *        Byte values as ints (0-255)
   * @return The byte array
   */
  static byte @NonNull [] bytes (final int @NonNull... aValues)
  {
    final byte [] ret = new byte [aValues.length];
    for (int i = 0; i < aValues.length; i++)
      ret[i] = (byte) aValues[i];
    return ret;
  }

  /**
   * @return The concatenation of the passed arrays
   */
  static byte @NonNull [] concat (final byte @NonNull [] aFirst, final byte @NonNull [] aSecond)
  {
    final byte [] ret = Arrays.copyOf (aFirst, aFirst.length + aSecond.length);
    System.arraycopy (aSecond, 0, ret, aFirst.length, aSecond.length);
    return ret;
  }

  /**
   * @return A stream over the bytes that returns at most nMaxPerRead bytes per call
   */
  @NonNull
  static ChunkedInputStream stream (final byte @NonNull [] aBytes, final int nMaxPerRead)
  {
    return new ChunkedInputStream (new NonBlockingByteArrayInputStream (aBytes), nMaxPerRead);
  }

  /**
   * @return A byte buffer of the passed size with the first nPreload bytes of aData in it
   */
  static byte @NonNull [] preloadedBuffer (final byte @NonNull [] aData, final int nPreload, final int nBufSize)
  {
    final byte [] ret = new byte [nBufSize];
    System.arraycopy (aData, 0, ret, 0, nPreload);
    return ret;
  }

  /**
   * @return A stream over the bytes of aData from nPreload on
   */
  @NonNull
  static ChunkedInputStream restStream (final byte @NonNull [] aData, final int nPreload, final int nMaxPerRead)
  {
    return stream (Arrays.copyOfRange (aData, nPreload, aData.length), nMaxPerRead);
  }

  /**
   * Reads everything from the reader with calls of at most nChunk characters into a target array
   * at a non-zero offset, checking the contract of {@link Reader#read(char[], int, int)}.
   *
   * @return All characters read
   */
  @NonNull
  static String readAll (@NonNull final Reader aReader, final int nChunk) throws IOException
  {
    final char [] aBuf = new char [TARGET_OFFSET + nChunk + 2];
    final StringBuilder aSB = new StringBuilder ();
    while (true)
    {
      final int nRead = aReader.read (aBuf, TARGET_OFFSET, nChunk);
      if (nRead < 0)
        break;
      assertNotEquals ("read returned 0 for a non-empty request", 0, nRead);
      assertTrue ("read returned more than requested: " + nRead + " > " + nChunk, nRead <= nChunk);
      aSB.append (aBuf, TARGET_OFFSET, nRead);
    }
    // the end of input is sticky
    assertTrue (aReader.read (aBuf, TARGET_OFFSET, nChunk) < 0);
    return aSB.toString ();
  }

  /**
   * @return All characters, read with a large chunk size
   */
  @NonNull
  static String readAll (@NonNull final Reader aReader) throws IOException
  {
    return readAll (aReader, 1024);
  }

  /**
   * @return The code points of the string as hex numbers, for readable failure messages
   */
  @NonNull
  static String hex (@NonNull final String sText)
  {
    final StringBuilder aSB = new StringBuilder ();
    sText.chars ().forEach (c -> aSB.append (aSB.length () == 0 ? "" : " ").append (Integer.toHexString (c)));
    return aSB.toString ();
  }
}
