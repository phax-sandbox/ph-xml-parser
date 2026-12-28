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

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.WillCloseWhenClosed;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Decodes UTF-16 in a fixed byte order. Surrogates are passed on unchanged; the scanner checks that
 * they are paired. An odd number of bytes is an {@link XmlEncodingException}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class Utf16Reader extends AbstractByteDecodingReader
{
  private final boolean m_bBigEndian;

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
   * @param bBigEndian
   *        <code>true</code> for big endian, <code>false</code> for little endian
   */
  public Utf16Reader (@NonNull @WillCloseWhenClosed final InputStream aIS,
                      final byte @NonNull [] aBuffer,
                      @Nonnegative final int nPos,
                      @Nonnegative final int nEnd,
                      final boolean bBigEndian)
  {
    super (aIS, aBuffer, nPos, nEnd);
    m_bBigEndian = bBigEndian;
  }

  @Override
  public int read (final char @NonNull [] aCBuf, final int nOfs, final int nLen) throws IOException
  {
    if (nLen == 0)
      return 0;
    while (m_nBEnd - m_nBPos < 2)
    {
      if (!fillBytes ())
      {
        if (m_nBEnd - m_nBPos == 1)
          throw new XmlEncodingException ("Odd number of bytes in UTF-16 input");
        return -1;
      }
    }
    final byte [] aBBuf = m_aBBuf;
    int nBPos = m_nBPos;
    // only whole code units; an odd trailing byte stays in the buffer for the next fill
    final int nCount = Math.min (nLen, (m_nBEnd - nBPos) >> 1);
    final int nLimit = nOfs + nCount;
    if (m_bBigEndian)
      for (int i = nOfs; i < nLimit; i++)
      {
        aCBuf[i] = (char) (((aBBuf[nBPos] & 0xff) << 8) | (aBBuf[nBPos + 1] & 0xff));
        nBPos += 2;
      }
    else
      for (int i = nOfs; i < nLimit; i++)
      {
        aCBuf[i] = (char) ((aBBuf[nBPos] & 0xff) | ((aBBuf[nBPos + 1] & 0xff) << 8));
        nBPos += 2;
      }
    m_nBPos = nBPos;
    return nCount;
  }
}
