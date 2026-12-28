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
import java.io.Reader;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.WillCloseWhenClosed;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Base class of the hand written decoders: a byte buffer in front of an input stream, filled in
 * bulk. The buffer is adopted from the caller (the encoding detection already read the first bytes
 * into it), so no bytes are copied and a parser can reuse one buffer for all its documents. Not
 * synchronized: a reader belongs to one parse.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public abstract class AbstractByteDecodingReader extends Reader
{
  /** The underlying input stream, read after the initial bytes in the buffer */
  protected final InputStream m_aIS;
  /** The byte buffer, adopted from the caller */
  protected byte [] m_aBBuf;
  /** The index of the next byte to decode in {@link #m_aBBuf} */
  protected int m_nBPos;
  /** The end of the valid bytes in {@link #m_aBBuf} (exclusive) */
  protected int m_nBEnd;
  /** <code>true</code> once the end of {@link #m_aIS} was reached */
  protected boolean m_bEOF;

  /**
   * @param aIS
   *        The stream to read after the initial bytes. May not be <code>null</code>.
   * @param aBuffer
   *        The byte buffer to use, containing the bytes already read from the stream. It is
   *        adopted, not copied. May not be <code>null</code> and must have a length &gt; 4.
   * @param nPos
   *        The index of the first byte to decode (after a BOM)
   * @param nEnd
   *        The end of the bytes already read (exclusive)
   */
  protected AbstractByteDecodingReader (@NonNull @WillCloseWhenClosed final InputStream aIS,
                                        final byte @NonNull [] aBuffer,
                                        @Nonnegative final int nPos,
                                        @Nonnegative final int nEnd)
  {
    m_aIS = aIS;
    m_aBBuf = aBuffer;
    m_nBPos = nPos;
    m_nBEnd = nEnd;
  }

  /**
   * Moves the unread bytes to the start of the buffer and reads more.
   *
   * @return <code>false</code> if the end of the stream was reached and nothing was read.
   * @throws IOException
   *         on read error
   */
  protected final boolean fillBytes () throws IOException
  {
    if (m_bEOF)
      return false;

    final int nRemaining = m_nBEnd - m_nBPos;
    if (m_nBPos > 0)
    {
      if (nRemaining > 0)
        System.arraycopy (m_aBBuf, m_nBPos, m_aBBuf, 0, nRemaining);
      m_nBPos = 0;
      m_nBEnd = nRemaining;
    }
    // buffer still full after compacting: nothing was consumed, but no caller needs more
    // than 4 bytes at once and the buffer is larger, so there is enough to continue
    if (m_nBEnd == m_aBBuf.length)
      return true;

    // InputStream.read may return 0 without being at the end: try again
    while (true)
    {
      final int nRead = m_aIS.read (m_aBBuf, m_nBEnd, m_aBBuf.length - m_nBEnd);
      if (nRead < 0)
      {
        m_bEOF = true;
        return false;
      }
      if (nRead > 0)
      {
        m_nBEnd += nRead;
        return true;
      }
    }
  }

  @Override
  public void close () throws IOException
  {
    m_aIS.close ();
  }
}
