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
import static com.helger.xmlparser.io.ReaderTestHelper.concat;
import static com.helger.xmlparser.io.ReaderTestHelper.hex;
import static com.helger.xmlparser.io.ReaderTestHelper.preloadedBuffer;
import static com.helger.xmlparser.io.ReaderTestHelper.readAll;
import static com.helger.xmlparser.io.ReaderTestHelper.restStream;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Test class for class {@link CharsetDecodingReader}.
 *
 * @author Philip Helger
 */
public final class CharsetDecodingReaderTest
{
  private static final Charset WINDOWS_1252 = Charset.forName ("windows-1252");
  private static final Charset SHIFT_JIS = Charset.forName ("Shift_JIS");
  private static final Charset IBM037 = Charset.forName ("IBM037");
  private static final Charset UTF_32BE = Charset.forName ("UTF-32BE");

  /**
   * A charset whose decoder consumes all bytes without output and writes one supplementary
   * character (U+1F600, a surrogate pair) when it is flushed, as a stateful decoder may do
   */
  private static final class FlushPairCharset extends Charset
  {
    FlushPairCharset ()
    {
      super ("x-flush-pair", null);
    }

    @Override
    public boolean contains (final Charset aCS)
    {
      return aCS instanceof FlushPairCharset;
    }

    @Override
    public CharsetDecoder newDecoder ()
    {
      return new CharsetDecoder (this, 1f, 2f)
      {
        @Override
        protected CoderResult decodeLoop (final ByteBuffer aIn, final CharBuffer aOut)
        {
          aIn.position (aIn.limit ());
          return CoderResult.UNDERFLOW;
        }

        @Override
        protected CoderResult implFlush (final CharBuffer aOut)
        {
          // the surrogate pair is written as a whole or not at all
          if (aOut.remaining () < 2)
            return CoderResult.OVERFLOW;
          aOut.put ("\uD83D\uDE00");
          return CoderResult.UNDERFLOW;
        }
      };
    }

    @Override
    public CharsetEncoder newEncoder ()
    {
      throw new UnsupportedOperationException ();
    }
  }

  @NonNull
  private static CharsetDecodingReader _reader (final byte @NonNull [] aBytes,
                                                @NonNull final Charset aCharset,
                                                final int nBufSize,
                                                final int nMaxPerRead)
  {
    return new CharsetDecodingReader (stream (aBytes, nMaxPerRead), new byte [nBufSize], 0, 0, aCharset);
  }

  private static void _assertDecodes (@NonNull final String sText, @NonNull final Charset aCharset) throws IOException
  {
    final byte [] aBytes = sText.getBytes (aCharset);
    final int [] aChunks = { 1, 2, 5, 1000 };
    for (final int nBufSize : new int [] { 8, 13, 64, 8192 })
      for (final int nMaxPerRead : new int [] { 1, 3, 1000 })
        for (final int nChunk : aChunks)
          assertEquals (aCharset.name () + ": buf=" + nBufSize + ", perRead=" + nMaxPerRead + ", chunk=" + nChunk,
                        hex (sText),
                        hex (readAll (_reader (aBytes, aCharset, nBufSize, nMaxPerRead), nChunk)));
  }

  private static void _assertInvalid (final byte @NonNull [] aBytes, @NonNull final Charset aCharset)
  {
    for (final int nBufSize : new int [] { 8, 64 })
      for (final int nMaxPerRead : new int [] { 1, 1000 })
        for (final int nChunk : new int [] { 1, 1000 })
        {
          final XmlEncodingException ex = assertThrows (aCharset.name () +
                                                        " " +
                                                        hex (new String (aBytes, StandardCharsets.ISO_8859_1)),
                                                        XmlEncodingException.class,
                                                        () -> readAll (_reader (aBytes,
                                                                                aCharset,
                                                                                nBufSize,
                                                                                nMaxPerRead), nChunk));
          assertTrue (ex.getMessage (), ex.getMessage ().contains (aCharset.name ()));
        }
  }

  @Test
  public void testEmpty () throws IOException
  {
    assertEquals ("", readAll (_reader (new byte [0], WINDOWS_1252, 16, 1)));
    assertEquals (0, _reader (bytes ('a'), WINDOWS_1252, 16, 1).read (new char [2], 0, 0));
  }

  @Test
  public void testWindows1252 () throws IOException
  {
    assertEquals ("\u20ac\u201ca\u00e9", readAll (_reader (bytes (0x80, 0x93, 'a', 0xE9), WINDOWS_1252, 16, 1), 1));
    _assertDecodes ("<a b=\"\u20ac\u2122\">\u00e9\u00fc\u0160</a>", WINDOWS_1252);
  }

  @Test
  public void testShiftJis () throws IOException
  {
    _assertDecodes ("<?xml version=\"1.0\" encoding=\"Shift_JIS\"?><a>\u65e5\u672c\u8a9e\u30c6\u30b9\u30c8 abc \uff71</a>",
                    SHIFT_JIS);
  }

  @Test
  public void testEbcdic () throws IOException
  {
    _assertDecodes ("<?xml version=\"1.0\" encoding=\"IBM037\"?><a>Hello \u00e9</a>", IBM037);
  }

  @Test
  public void testUtf32Supplementary () throws IOException
  {
    _assertDecodes ("a\ud83d\ude00b\u4e00\udbff\udfff", UTF_32BE);
  }

  @Test
  public void testUnmappableIsError ()
  {
    // 0x81, 0x8D, 0x8F, 0x90 and 0x9D are not assigned in windows-1252
    _assertInvalid (bytes ('a', 0x81, 'b'), WINDOWS_1252);
    _assertInvalid (bytes (0x9D), WINDOWS_1252);
    // 0xA0 - 0xDF are half width katakana, 0xFD - 0xFF are not assigned in Shift_JIS
    _assertInvalid (bytes ('a', 0xFD), SHIFT_JIS);
  }

  @Test
  public void testMalformedIsError ()
  {
    // Shift_JIS lead byte followed by an invalid trail byte
    _assertInvalid (bytes ('a', 0x82, 0x20, 'b'), SHIFT_JIS);
    // UTF-8 through the JDK decoder: overlong form, encoded surrogate
    _assertInvalid (bytes ('a', 0xC0, 0x80), StandardCharsets.UTF_8);
    _assertInvalid (bytes (0xED, 0xA0, 0x80), StandardCharsets.UTF_8);
    // UTF-32 above U+10FFFF (a surrogate code point is passed on by the JDK decoder)
    _assertInvalid (bytes (0, 0x11, 0, 0), UTF_32BE);
  }

  @Test
  public void testTruncatedAtEndOfInputIsError ()
  {
    // Shift_JIS lead byte at the end
    _assertInvalid (bytes ('a', 'b', 0x82), SHIFT_JIS);
    // UTF-8 3 byte sequence without its last byte
    _assertInvalid (bytes ('a', 0xE2, 0x82), StandardCharsets.UTF_8);
    // UTF-32 with 2 bytes missing
    _assertInvalid (bytes (0, 0, 0, 'a', 0, 0), UTF_32BE);
  }

  @Test
  public void testSupplementaryWithOneCharRead () throws IOException
  {
    // Reader contract: a read with len > 0 returns at least one character or -1. Like Utf8Reader
    // the
    // high surrogate must be returned and the low surrogate kept for the next call.
    for (final Charset aCharset : new Charset [] { UTF_32BE, StandardCharsets.UTF_8, Charset.forName ("GB18030") })
    {
      final CharsetDecodingReader aReader = _reader ("\ud83d\ude00a".getBytes (aCharset), aCharset, 16, 1000);
      final char [] aBuf = new char [1];
      assertEquals (aCharset.name (), 1, aReader.read (aBuf, 0, 1));
      assertEquals ('\ud83d', aBuf[0]);
      assertEquals (1, aReader.read (aBuf, 0, 1));
      assertEquals ('\ude00', aBuf[0]);
      assertEquals (1, aReader.read (aBuf, 0, 1));
      assertEquals ('a', aBuf[0]);
      assertEquals (-1, aReader.read (aBuf, 0, 1));
    }
  }

  @Test
  public void testPreloadedBytesAndStartPosition () throws IOException
  {
    final String sText = "\u65e5\u672cabc\u8a9e";
    final byte [] aData = concat (bytes (0xEF, 0xBB, 0xBF), sText.getBytes (StandardCharsets.UTF_8));
    for (int nPreload = 3; nPreload <= aData.length; nPreload++)
    {
      final CharsetDecodingReader aReader = new CharsetDecodingReader (restStream (aData, nPreload, 2),
                                                                       preloadedBuffer (aData, nPreload, 32),
                                                                       3,
                                                                       nPreload,
                                                                       StandardCharsets.UTF_8);
      assertEquals (sText, readAll (aReader, 1));
    }
  }

  @Test
  public void testFlushOverflowWithOneCharRead () throws IOException
  {
    // a Reader returns at least one character or -1, never 0 for a request of one character or more
    try (final CharsetDecodingReader aReader = new CharsetDecodingReader (stream (bytes ('x'), 1000),
                                                                          new byte [16],
                                                                          0,
                                                                          0,
                                                                          new FlushPairCharset ()))
    {
      final char [] aBuf = new char [1];
      final StringBuilder aSB = new StringBuilder ();
      int nRead;
      while ((nRead = aReader.read (aBuf, 0, 1)) != -1)
      {
        assertNotEquals ("read returned 0 after " + hex (aSB.toString ()), 0, nRead);
        aSB.append (aBuf, 0, nRead);
      }
      assertEquals (hex ("\uD83D\uDE00"), hex (aSB.toString ()));
    }
  }
}
