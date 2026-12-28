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
 * Decodes ISO-8859-1 (every byte is the character with the same number) or, in strict ASCII mode,
 * US-ASCII (a byte above 0x7F is an {@link XmlEncodingException}).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class SingleByteReader extends AbstractByteDecodingReader
{
  private final boolean m_bAsciiOnly;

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
   * @param bAsciiOnly
   *        <code>true</code> for US-ASCII, <code>false</code> for ISO-8859-1
   */
  public SingleByteReader (@NonNull @WillCloseWhenClosed final InputStream aIS,
                           final byte @NonNull [] aBuffer,
                           @Nonnegative final int nPos,
                           @Nonnegative final int nEnd,
                           final boolean bAsciiOnly)
  {
    super (aIS, aBuffer, nPos, nEnd);
    m_bAsciiOnly = bAsciiOnly;
  }

  @Override
  public int read (final char @NonNull [] aCBuf, final int nOfs, final int nLen) throws IOException
  {
    if (nLen == 0)
      return 0;

    if (m_nBPos >= m_nBEnd && !fillBytes ())
      return -1;

    final byte [] aBBuf = m_aBBuf;
    final int nBPos = m_nBPos;
    // only what is buffered: a short result instead of blocking on the stream for more
    final int nCount = Math.min (nLen, m_nBEnd - nBPos);
    if (m_bAsciiOnly)
    {
      for (int i = 0; i < nCount; i++)
      {
        final byte b = aBBuf[nBPos + i];
        if (b < 0)
          throw new XmlEncodingException ("Invalid byte 0x" + Integer.toHexString (b & 0xff) + " in US-ASCII input");
        aCBuf[nOfs + i] = (char) b;
      }
    }
    else
    {
      for (int i = 0; i < nCount; i++)
        aCBuf[nOfs + i] = (char) (aBBuf[nBPos + i] & 0xff);
    }

    m_nBPos = nBPos + nCount;
    return nCount;
  }
}
