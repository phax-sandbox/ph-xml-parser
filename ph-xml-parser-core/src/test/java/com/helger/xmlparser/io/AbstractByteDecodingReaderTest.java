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

import static com.helger.xmlparser.io.ReaderTestHelper.bytes;
import static com.helger.xmlparser.io.ReaderTestHelper.preloadedBuffer;
import static com.helger.xmlparser.io.ReaderTestHelper.readAll;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;

/**
 * Test class for class {@link AbstractByteDecodingReader}: buffer adoption and refilling, tested
 * through a {@link SingleByteReader}.
 *
 * @author Philip Helger
 */
public final class AbstractByteDecodingReaderTest
{
  /** A stream that returns 0 bytes on every second call */
  private static final class ZeroReturningInputStream extends InputStream
  {
    private final InputStream m_aIn;
    private boolean m_bZero = true;
    private int m_nCalls;

    ZeroReturningInputStream (@NonNull final InputStream aIn)
    {
      m_aIn = aIn;
    }

    @Override
    public int read () throws IOException
    {
      return m_aIn.read ();
    }

    @Override
    public int read (final byte [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      m_nCalls++;
      m_bZero = !m_bZero;
      if (!m_bZero)
        return 0;
      return m_aIn.read (aBuf, nOfs, Math.min (nLen, 1));
    }

    int getCalls ()
    {
      return m_nCalls;
    }
  }

  @Test
  public void testBufferIsAdopted () throws IOException
  {
    final byte [] aBuf = preloadedBuffer (bytes ('a', 'b'), 2, 16);
    final SingleByteReader aReader = new SingleByteReader (stream (bytes ('c', 'd'), 1000), aBuf, 0, 2, false);
    assertSame (aBuf, aReader.m_aBBuf);
    assertEquals ("abcd", readAll (aReader));
    // the bytes read from the stream went into the adopted buffer (after the consumed bytes were
    // dropped from its start)
    assertSame (aBuf, aReader.m_aBBuf);
    assertArrayEquals (bytes ('c', 'd'), Arrays.copyOf (aBuf, 2));
  }

  @Test
  public void testFillBytesWithFullBufferDoesNotRead () throws IOException
  {
    final ReaderTestHelper.ChunkedInputStream aIS = stream (bytes ('x'), 1000);
    try (final SingleByteReader aReader = new SingleByteReader (aIS,
                                                                preloadedBuffer (bytes (1, 2, 3, 4, 5), 5, 5),
                                                                0,
                                                                5,
                                                                false))
    {
      assertTrue (aReader.fillBytes ());
      assertEquals (0, aReader.m_nBPos);
      assertEquals (5, aReader.m_nBEnd);
      // the stream was not touched
      assertEquals ('x', aIS.read ());
    }
  }

  @Test
  public void testFillBytesMovesUnreadBytesToStart () throws IOException
  {
    final byte [] aBuf = preloadedBuffer (bytes (1, 2, 3, 4, 5, 6), 6, 8);
    try (final SingleByteReader aReader = new SingleByteReader (stream (bytes (7, 8, 9), 1), aBuf, 4, 6, false))
    {
      assertTrue (aReader.fillBytes ());
      assertEquals (0, aReader.m_nBPos);
      assertEquals (3, aReader.m_nBEnd);
      assertArrayEquals (bytes (5, 6, 7), Arrays.copyOf (aBuf, 3));
      assertTrue (aReader.fillBytes ());
      assertEquals (4, aReader.m_nBEnd);
      assertTrue (aReader.fillBytes ());
      assertEquals (5, aReader.m_nBEnd);
      assertArrayEquals (bytes (5, 6, 7, 8, 9), Arrays.copyOf (aBuf, 5));
      assertFalse (aReader.fillBytes ());
      assertTrue (aReader.m_bEOF);
      // end of input is sticky and leaves the bytes alone
      assertFalse (aReader.fillBytes ());
      assertEquals (5, aReader.m_nBEnd);
    }
  }

  @Test
  public void testFillBytesConsumedBuffer () throws IOException
  {
    final byte [] aBuf = preloadedBuffer (bytes (1, 2, 3), 3, 8);
    try (final SingleByteReader aReader = new SingleByteReader (stream (bytes (4), 1000), aBuf, 3, 3, false))
    {
      assertTrue (aReader.fillBytes ());
      assertEquals (0, aReader.m_nBPos);
      assertEquals (1, aReader.m_nBEnd);
      assertEquals (4, aBuf[0]);
    }
  }

  @Test
  public void testStreamReturningZeroBytes () throws IOException
  {
    final ZeroReturningInputStream aIS = new ZeroReturningInputStream (new NonBlockingByteArrayInputStream ("abc\u00e9".getBytes (StandardCharsets.UTF_8)));
    final Utf8Reader aReader = new Utf8Reader (aIS, new byte [8], 0, 0);
    assertEquals ("abc\u00e9", readAll (aReader, 1));
    assertTrue (aIS.getCalls () > 5);
  }

  @SuppressWarnings ("resource")
  @Test
  public void testCloseClosesStream () throws IOException
  {
    final ReaderTestHelper.ChunkedInputStream aIS = stream (bytes ('a'), 1);
    final SingleByteReader aReader = new SingleByteReader (aIS, new byte [8], 0, 0, true);
    assertFalse (aIS.isClosed ());
    aReader.close ();
    assertTrue (aIS.isClosed ());
  }

  @Test
  public void testBufferReuseAcrossReaders () throws IOException
  {
    // One buffer used for several readers one after the other (like a parser for its documents)
    final byte [] aBuf = new byte [16];
    final String [] aTexts = { "first document \u00e9\u20ac", "2nd", "\ud83d\ude00 third, the longest of them all" };
    for (final String sText : aTexts)
    {
      final Utf8Reader aReader = new Utf8Reader (stream (sText.getBytes (StandardCharsets.UTF_8), 5), aBuf, 0, 0);
      assertSame (aBuf, aReader.m_aBBuf);
      assertEquals (sText, readAll (aReader, 3));
    }
  }
}
