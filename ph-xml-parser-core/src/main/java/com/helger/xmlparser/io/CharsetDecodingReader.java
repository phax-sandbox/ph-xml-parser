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
import com.helger.annotation.WillCloseWhenClosed;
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
  // a surrogate pair decoded when only one character fitted: the low surrogate for the next read
  private final char [] m_aPair = new char [2];
  private boolean m_bHasPendingLow;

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
  public CharsetDecodingReader (@NonNull @WillCloseWhenClosed final InputStream aIS,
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

  @NonNull
  private XmlEncodingException _createError (@NonNull final CoderResult aRes)
  {
    return new XmlEncodingException ("Invalid byte sequence of length " +
                                     aRes.length () +
                                     " for encoding " +
                                     m_aCharset.name ());
  }

  /**
   * Called when the output has room for one character only and the next character is a surrogate
   * pair: decodes it into a separate buffer, writes the high surrogate and keeps the low one.
   */
  private int _readSurrogatePair (final char @NonNull [] aCBuf, final int nOfs) throws IOException
  {
    final CharBuffer aPair = CharBuffer.wrap (m_aPair);
    final ByteBuffer aIn = ByteBuffer.wrap (m_aBBuf, m_nBPos, m_nBEnd - m_nBPos);
    final CoderResult aRes = m_aDecoder.decode (aIn, aPair, m_bEOF);
    m_nBPos = aIn.position ();
    if (aRes.isError ())
      throw _createError (aRes);

    if (aPair.position () == 0)
      throw new IllegalStateException ("The decoder of " +
                                       m_aCharset.name () +
                                       " produced no character with room for two");

    aCBuf[nOfs] = m_aPair[0];
    m_bHasPendingLow = aPair.position () == 2;
    return 1;
  }

  /**
   * Called when the flush of the decoder overflowed without output, i.e. the output has room for one
   * character only and the next flushed character is a surrogate pair: flushes into a separate
   * buffer, writes the first character and keeps the low surrogate.
   */
  private int _flushSurrogatePair (final char @NonNull [] aCBuf, final int nOfs) throws IOException
  {
    final CharBuffer aPair = CharBuffer.wrap (m_aPair);
    final CoderResult aFlush = m_aDecoder.flush (aPair);
    if (aPair.position () == 0)
      throw new IllegalStateException ("The decoder of " +
                                       m_aCharset.name () +
                                       " flushed no character with room for two");

    // on overflow the rest of the flush output comes with the next call
    if (aFlush.isUnderflow ())
    {
      m_bFlushed = true;
      if (m_nBPos < m_nBEnd)
        throw new XmlEncodingException ("Truncated byte sequence at the end of the input for encoding " +
                                        m_aCharset.name ());
    }
    aCBuf[nOfs] = m_aPair[0];
    m_bHasPendingLow = aPair.position () == 2;
    return 1;
  }

  @Override
  public int read (final char @NonNull [] aCBuf, final int nOfs, final int nLen) throws IOException
  {
    if (nLen == 0)
      return 0;

    if (m_bHasPendingLow)
    {
      aCBuf[nOfs] = m_aPair[1];
      m_bHasPendingLow = false;
      return 1;
    }

    if (m_bFlushed)
      return -1;

    final CharBuffer aOut = CharBuffer.wrap (aCBuf, nOfs, nLen);
    while (true)
    {
      final ByteBuffer aIn = ByteBuffer.wrap (m_aBBuf, m_nBPos, m_nBEnd - m_nBPos);
      final CoderResult aRes = m_aDecoder.decode (aIn, aOut, m_bEOF);
      m_nBPos = aIn.position ();
      if (aRes.isError ())
        throw _createError (aRes);
      final int nProduced = aOut.position () - nOfs;
      if (aRes.isOverflow ())
        // overflow without output: the next character is a surrogate pair and nLen is 1
        return nProduced > 0 ? nProduced : _readSurrogatePair (aCBuf, nOfs);
      // underflow: need more input
      if (m_bEOF)
      {
        final CoderResult aFlush = m_aDecoder.flush (aOut);
        final int nTotal = aOut.position () - nOfs;
        if (aFlush.isOverflow ())
        {
          // the rest of the flush output comes with the next call (not flushed yet); overflow
          // without output: the next flushed character is a surrogate pair and nLen is 1
          return nTotal > 0 ? nTotal : _flushSurrogatePair (aCBuf, nOfs);
        }
        m_bFlushed = true;
        // bytes the decoder did not consume at the end of the input are an incomplete sequence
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
