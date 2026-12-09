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
import static com.helger.xmlparser.io.ReaderTestHelper.restStream;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Test class for class {@link SingleByteReader}.
 *
 * @author Philip Helger
 */
public final class SingleByteReaderTest
{
  @NonNull
  private static SingleByteReader _reader (final byte @NonNull [] aBytes,
                                           final boolean bAsciiOnly,
                                           final int nBufSize,
                                           final int nMaxPerRead)
  {
    return new SingleByteReader (stream (aBytes, nMaxPerRead), new byte [nBufSize], 0, 0, bAsciiOnly);
  }

  private static byte @NonNull [] _allBytes (final int nMax)
  {
    final byte [] ret = new byte [nMax + 1];
    for (int i = 0; i <= nMax; i++)
      ret[i] = (byte) i;
    return ret;
  }

  @Test
  public void testEmpty () throws IOException
  {
    assertEquals ("", readAll (_reader (new byte [0], false, 16, 1)));
    assertEquals ("", readAll (_reader (new byte [0], true, 16, 1)));
    assertEquals (0, _reader (bytes ('a'), true, 16, 1).read (new char [2], 0, 0));
  }

  @Test
  public void testLatin1AllBytes () throws IOException
  {
    final byte [] aBytes = _allBytes (0xFF);
    final String sExpected = new String (aBytes, StandardCharsets.ISO_8859_1);
    for (final int nBufSize : new int [] { 5, 16, 8192 })
      for (final int nMaxPerRead : new int [] { 1, 7, 1000 })
        for (final int nChunk : new int [] { 1, 3, 1000 })
          assertEquals (sExpected, readAll (_reader (aBytes, false, nBufSize, nMaxPerRead), nChunk));
  }

  @Test
  public void testAsciiAllValidBytes () throws IOException
  {
    final byte [] aBytes = _allBytes (0x7F);
    final String sExpected = new String (aBytes, StandardCharsets.US_ASCII);
    for (final int nBufSize : new int [] { 5, 16, 8192 })
      for (final int nMaxPerRead : new int [] { 1, 7, 1000 })
        for (final int nChunk : new int [] { 1, 3, 1000 })
          assertEquals (sExpected, readAll (_reader (aBytes, true, nBufSize, nMaxPerRead), nChunk));
  }

  @Test
  public void testAsciiRejectsHighBytes ()
  {
    for (int nByte = 0x80; nByte <= 0xFF; nByte++)
    {
      final byte [] aBytes = bytes ('a', 'b', nByte, 'c');
      final XmlEncodingException ex = assertThrows (XmlEncodingException.class,
                                                    () -> readAll (_reader (aBytes, true, 16, 1000)));
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("US-ASCII"));
      assertThrows (XmlEncodingException.class, () -> readAll (_reader (aBytes, true, 5, 1), 1));
    }
  }

  @Test
  public void testLatin1AcceptsHighBytes () throws IOException
  {
    assertEquals ("a\u0080\u00e9\u00ff", readAll (_reader (bytes ('a', 0x80, 0xE9, 0xFF), false, 16, 1), 1));
  }

  @Test
  public void testPreloadedBytesAndStartPosition () throws IOException
  {
    final byte [] aData = bytes ('x', 'y', 'a', 0xE9, 'b', 'c', 'd', 'e', 'f');
    for (int nPreload = 2; nPreload <= aData.length; nPreload++)
    {
      final SingleByteReader aReader = new SingleByteReader (restStream (aData, nPreload, 2),
                                                             preloadedBuffer (aData, nPreload, 16),
                                                             2,
                                                             nPreload,
                                                             false);
      assertEquals ("a\u00e9bcdef", readAll (aReader, 2));
    }
  }
}
