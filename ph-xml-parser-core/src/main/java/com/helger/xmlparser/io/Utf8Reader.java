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

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A strict UTF-8 decoder: overlong forms, encoded surrogates, code points above U+10FFFF and
 * truncated sequences are reported as {@link XmlEncodingException}. Runs of ASCII bytes are copied
 * in a tight loop.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class Utf8Reader extends AbstractByteDecodingReader
{
  // Reads 8 bytes of a byte array as one long (little endian), for the ASCII check of 8 bytes at a
  // time
  private static final VarHandle LONG_VIEW = MethodHandles.byteArrayViewVarHandle (long [].class,
                                                                                   ByteOrder.LITTLE_ENDIAN);
  private static final long HIGH_BITS = 0x8080808080808080L;

  // A low surrogate that did not fit into the previous read call; 0 if none
  private char m_cPendingLow;

  /**
   * @param aIS
   *        The stream to read after the initial bytes. May not be <code>null</code>.
   * @param aBuffer
   *        The byte buffer with the bytes already read; adopted, not copied. May not be
   *        <code>null</code>.
   * @param nPos
   *        The index of the first byte to decode (after a BOM)
   * @param nEnd
   *        The end of the bytes already read (exclusive)
   */
  public Utf8Reader (@NonNull final InputStream aIS,
                     final byte @NonNull [] aBuffer,
                     @Nonnegative final int nPos,
                     @Nonnegative final int nEnd)
  {
    super (aIS, aBuffer, nPos, nEnd);
  }

  @NonNull
  private static XmlEncodingException _invalid (final int nByteIndex, final int nSeqLen)
  {
    return new XmlEncodingException ("Invalid byte " + nByteIndex + " of " + nSeqLen + "-byte UTF-8 sequence");
  }

  /**
   * @return The number of ASCII bytes from nPos on, at most nMax.
   */
  private static int _asciiRun (final byte @NonNull [] aBBuf, final int nPos, final int nMax)
  {
    int n = 0;
    while (n + 8 <= nMax && ((long) LONG_VIEW.get (aBBuf, nPos + n) & HIGH_BITS) == 0)
      n += 8;
    while (n < nMax && aBBuf[nPos + n] >= 0)
      n++;
    return n;
  }

  /**
   * Reads until at least n bytes are available at the current position.
   */
  private void _fillAtLeast (final int n) throws IOException
  {
    final int nHave = m_nBEnd - m_nBPos;
    while (m_nBEnd - m_nBPos < n)
      if (!fillBytes ())
        throw new XmlEncodingException ("Truncated " +
                                        n +
                                        "-byte UTF-8 sequence at the end of the input (" +
                                        nHave +
                                        " bytes)");
  }

  @Override
  public int read (final char @NonNull [] aCBuf, final int nOfs, final int nLen) throws IOException
  {
    if (nLen == 0)
      return 0;

    int nOut = nOfs;
    final int nLimit = nOfs + nLen;
    // the previous call ended between the two surrogates of a 4 byte sequence
    if (m_cPendingLow != 0)
    {
      aCBuf[nOut++] = m_cPendingLow;
      m_cPendingLow = 0;
    }

    byte [] aBBuf = m_aBBuf;
    int nBPos = m_nBPos;
    int nBEnd = m_nBEnd;
    while (nOut < nLimit)
    {
      final int nAvail = nBEnd - nBPos;
      if (nAvail <= 0)
      {
        // hand out what was decoded instead of blocking on the stream for more (here and below)
        if (nOut > nOfs)
          break;
        m_nBPos = nBPos;
        if (!fillBytes ())
          return -1;
        aBBuf = m_aBBuf;
        nBPos = m_nBPos;
        nBEnd = m_nBEnd;
        continue;
      }

      final int b0 = aBBuf[nBPos];
      if (b0 >= 0)
      {
        // ASCII run: short runs (markup between non-ASCII text) byte by byte; long runs are
        // measured 8 bytes at a time and then widened in a branch free (vectorisable) loop
        final int nMax = Math.min (nLimit - nOut, nAvail);
        int n = 0;
        while (n < nMax && n < 16)
        {
          final byte b = aBBuf[nBPos + n];
          if (b < 0)
            break;
          aCBuf[nOut + n] = (char) b;
          n++;
        }

        if (n == 16 && n < nMax)
        {
          final int nRun = n + _asciiRun (aBBuf, nBPos + n, nMax - n);
          for (int i = n; i < nRun; i++)
            aCBuf[nOut + i] = (char) aBBuf[nBPos + i];
          n = nRun;
        }

        nOut += n;
        nBPos += n;
        continue;
      }

      final int c0 = b0 & 0xff;
      if (c0 >= 0xE0 && c0 <= 0xEF)
      {
        // 3 byte sequences (most non-Latin BMP scripts): tight loop
        if (nAvail < 3)
        {
          if (nOut > nOfs)
            break;
          m_nBPos = nBPos;
          _fillAtLeast (3);
          aBBuf = m_aBBuf;
          nBPos = m_nBPos;
          nBEnd = m_nBEnd;
          continue;
        }

        // decode consecutive 3 byte sequences in one go
        int d0 = c0;
        while (true)
        {
          // the loop condition below guarantees 3 bytes for every further sequence
          final int c1 = aBBuf[nBPos + 1] & 0xff;
          final int c2 = aBBuf[nBPos + 2] & 0xff;
          // both continuation bytes 80..BF in one branch; which one is wrong only matters for the message
          if ((((c1 ^ 0x80) | (c2 ^ 0x80)) & 0xC0) != 0)
            throw (c1 & 0xC0) != 0x80 ? _invalid (2, 3) : _invalid (3, 3);
          // E0 needs a second byte A0..BF (below that it is an overlong form of a code point below
          // U+0800), ED needs 80..9F (above that it encodes a surrogate D800..DFFF) - RFC 3629 section 4.
          // The lead byte is tested first: it is rarely E0 or ED, while the second byte is unpredictable
          if ((d0 == 0xE0 || d0 == 0xED) && (c1 < 0xA0 ? d0 == 0xE0 : d0 == 0xED))
            throw _invalid (2, 3);
          aCBuf[nOut++] = (char) (((d0 & 0x0F) << 12) | ((c1 & 0x3F) << 6) | (c2 & 0x3F));
          nBPos += 3;
          // a sequence that may cross the end of the buffer goes back to the outer loop, which refills
          if (nOut >= nLimit || nBEnd - nBPos < 3)
            break;
          d0 = aBBuf[nBPos] & 0xff;
          // another lead byte than E0..EF: dispatched by the outer loop
          if ((d0 & 0xF0) != 0xE0)
            break;
        }
        continue;
      }

      // C0 and C1 are excluded: they could only start overlong forms of ASCII characters
      if (c0 >= 0xC2 && c0 <= 0xDF)
      {
        if (nAvail < 2)
        {
          if (nOut > nOfs)
            break;
          m_nBPos = nBPos;
          _fillAtLeast (2);
          aBBuf = m_aBBuf;
          nBPos = m_nBPos;
          nBEnd = m_nBEnd;
          continue;
        }

        final int c1 = aBBuf[nBPos + 1] & 0xff;
        if ((c1 & 0xC0) != 0x80)
          throw _invalid (2, 2);
        aCBuf[nOut++] = (char) (((c0 & 0x1F) << 6) | (c1 & 0x3F));
        nBPos += 2;
        continue;
      }

      // F5..FF would start code points above U+10FFFF
      if (c0 >= 0xF0 && c0 <= 0xF4)
      {
        if (nAvail < 4)
        {
          if (nOut > nOfs)
            break;
          m_nBPos = nBPos;
          _fillAtLeast (4);
          aBBuf = m_aBBuf;
          nBPos = m_nBPos;
          nBEnd = m_nBEnd;
          continue;
        }

        final int c1 = aBBuf[nBPos + 1] & 0xff;
        final int c2 = aBBuf[nBPos + 2] & 0xff;
        final int c3 = aBBuf[nBPos + 3] & 0xff;
        if ((c1 & 0xC0) != 0x80)
          throw _invalid (2, 4);
        if ((c2 & 0xC0) != 0x80)
          throw _invalid (3, 4);
        if ((c3 & 0xC0) != 0x80)
          throw _invalid (4, 4);
        // F0 needs a second byte 90..BF (below that it is overlong, below U+10000), F4 needs
        // 80..8F (above that the code point is beyond U+10FFFF) - RFC 3629 section 4
        if ((c1 < 0x90 ? c0 == 0xF0 : c0 == 0xF4))
          throw _invalid (2, 4);

        final int nCP = ((c0 & 0x07) << 18) | ((c1 & 0x3F) << 12) | ((c2 & 0x3F) << 6) | (c3 & 0x3F);
        aCBuf[nOut++] = Character.highSurrogate (nCP);
        nBPos += 4;
        final char cLow = Character.lowSurrogate (nCP);
        // no room for the low surrogate: it starts the next read call
        if (nOut < nLimit)
          aCBuf[nOut++] = cLow;
        else
          m_cPendingLow = cLow;
        continue;
      }

      // a continuation byte 80..BF without lead byte, or one of C0, C1, F5..FF
      throw _invalid (1, 1);
    }
    m_nBPos = nBPos;
    return nOut - nOfs;
  }
}
