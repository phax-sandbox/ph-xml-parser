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
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Decodes any encoding supported by the JDK with a {@link CharsetDecoder} that reports malformed
 * and unmappable input as {@link XmlEncodingException}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class CharsetDecodingReader extends AbstractByteDecodingReader
{
  private final Charset m_aCharset;
  private final CharsetDecoder m_aDecoder;
  private boolean m_bFlushed;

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
   * @param aCharset
   *        The charset to decode. May not be <code>null</code>.
   */
  public CharsetDecodingReader (@NonNull final InputStream aIS,
                                final byte @NonNull [] aBuffer,
      @Nonnegative final int nPos,
      @Nonnegative final int nEnd,
                                @NonNull final Charset aCharset)
  {
    super (aIS, aBuffer, nPos, nEnd);
    m_aCharset = aCharset;
    m_aDecoder = aCharset.newDecoder ()
                         .onMalformedInput (CodingErrorAction.REPORT)
                         .onUnmappableCharacter (CodingErrorAction.REPORT);
  }

  @Override
  public int read (final char @NonNull [] aCBuf, final int nOfs, final int nLen) throws IOException
  {
    if (nLen == 0)
      return 0;
    if (m_bFlushed)
      return -1;
    final CharBuffer aOut = CharBuffer.wrap (aCBuf, nOfs, nLen);
    while (true)
    {
      final ByteBuffer aIn = ByteBuffer.wrap (m_aBBuf, m_nBPos, m_nBEnd - m_nBPos);
      final CoderResult aRes = m_aDecoder.decode (aIn, aOut, m_bEOF);
      m_nBPos = aIn.position ();
      if (aRes.isError ())
        throw new XmlEncodingException ("Invalid byte sequence of length " +
                                        aRes.length () +
                                        " for encoding " +
                                        m_aCharset.name ());
      final int nProduced = aOut.position () - nOfs;
      if (aRes.isOverflow ())
        return nProduced;
      // underflow: need more input
      if (m_bEOF)
      {
        final CoderResult aFlush = m_aDecoder.flush (aOut);
        if (aFlush.isOverflow ())
          return aOut.position () - nOfs;
        m_bFlushed = true;
        final int nTotal = aOut.position () - nOfs;
        if (m_nBPos < m_nBEnd)
          throw new XmlEncodingException ("Truncated byte sequence at the end of the input for encoding " +
                                          m_aCharset.name ());
        return nTotal > 0 ? nTotal : -1;
      }
      if (nProduced > 0)
        return nProduced;
      fillBytes ();
    }
  }
}
