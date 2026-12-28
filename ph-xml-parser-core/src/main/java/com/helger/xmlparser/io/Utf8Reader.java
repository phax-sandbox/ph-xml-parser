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
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.WillCloseWhenClosed;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A strict UTF-8 decoder: overlong forms, encoded surrogates, code points above U+10FFFF and
 * truncated sequences are reported as {@link XmlEncodingException}. Long runs of ASCII bytes are
 * copied by the JDK's US-ASCII decoder (vectorised intrinsics).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class Utf8Reader extends AbstractByteDecodingReader
{
  // A low surrogate that did not fit into the previous read call; 0 if none
  private char m_cPendingLow;
  // For long ASCII runs: the array loop of the JDK's US-ASCII decoder finds the end of the run and
  // widens it with two intrinsics (vectorised). Created on the first long run; the buffers wrap the
  // byte buffer and the last char buffer read into
  private CharsetDecoder m_aAsciiDecoder;
  private ByteBuffer m_aAsciiIn;
  private CharBuffer m_aAsciiOut;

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
  public Utf8Reader (@NonNull @WillCloseWhenClosed final InputStream aIS,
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
   * Copies the ASCII bytes from nBPos on, at most nMax, as characters to nOut.
   *
   * @return The number of characters copied (the length of the ASCII run, at most nMax).
   */
  private int _copyAsciiRun (final byte @NonNull [] aBBuf,
                             final int nBPos,
                             final char @NonNull [] aCBuf,
                             final int nOut,
                             final int nMax)
  {
    if (m_aAsciiDecoder == null)
      m_aAsciiDecoder = StandardCharsets.US_ASCII.newDecoder ();
    ByteBuffer aIn = m_aAsciiIn;
    if (aIn == null || aIn.array () != aBBuf)
    {
      aIn = ByteBuffer.wrap (aBBuf);
      m_aAsciiIn = aIn;
    }
    CharBuffer aOut = m_aAsciiOut;
    if (aOut == null || aOut.array () != aCBuf)
    {
      aOut = CharBuffer.wrap (aCBuf);
      m_aAsciiOut = aOut;
    }
    // the limit first: setting it below the old position also moves the position
    aIn.limit (nBPos + nMax).position (nBPos);
    aOut.limit (nOut + nMax).position (nOut);
    // stops at the first byte >= 0x80 (reported as malformed, which is ignored: the caller decodes
    // it) or at the limit; it never throws, as decode with buffers reports instead of throwing
    m_aAsciiDecoder.decode (aIn, aOut, false);
    return aIn.position () - nBPos;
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
        // ASCII run: short runs (markup between non-ASCII text) byte by byte; long runs through the
        // JDK's US-ASCII decoder (intrinsics), whose call costs more than a short run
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
          n += _copyAsciiRun (aBBuf, nBPos + n, aCBuf, nOut + n, nMax - n);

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
