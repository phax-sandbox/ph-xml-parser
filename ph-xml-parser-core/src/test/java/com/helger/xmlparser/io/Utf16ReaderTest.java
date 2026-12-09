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
import static com.helger.xmlparser.io.ReaderTestHelper.hex;
import static com.helger.xmlparser.io.ReaderTestHelper.preloadedBuffer;
import static com.helger.xmlparser.io.ReaderTestHelper.readAll;
import static com.helger.xmlparser.io.ReaderTestHelper.restStream;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Test class for class {@link Utf16Reader}.
 *
 * @author Philip Helger
 */
public final class Utf16ReaderTest
{
  @NonNull
  private static Utf16Reader _reader (final byte @NonNull [] aBytes,
                                      final boolean bBigEndian,
                                      final int nBufSize,
                                      final int nMaxPerRead)
  {
    return new Utf16Reader (stream (aBytes, nMaxPerRead), new byte [nBufSize], 0, 0, bBigEndian);
  }

  private static void _assertDecodes (@NonNull final String sText, final boolean bBigEndian) throws IOException
  {
    final Charset aCharset = bBigEndian ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE;
    final byte [] aBytes = sText.getBytes (aCharset);
    for (final int nBufSize : new int [] { 5, 6, 7, 64, 8192 })
      for (final int nMaxPerRead : new int [] { 1, 2, 3, 1000 })
        for (final int nChunk : new int [] { 1, 2, 3, 1000 })
          assertEquals ("buf=" + nBufSize + ", perRead=" + nMaxPerRead + ", chunk=" + nChunk,
                        hex (sText),
                        hex (readAll (_reader (aBytes, bBigEndian, nBufSize, nMaxPerRead), nChunk)));
  }

  @Test
  public void testEmpty () throws IOException
  {
    assertEquals ("", readAll (_reader (new byte [0], true, 16, 1)));
    assertEquals ("", readAll (_reader (new byte [0], false, 16, 1)));
    assertEquals (0, _reader (new byte [0], true, 16, 1).read (new char [2], 0, 0));
  }

  @Test
  public void testBigEndian () throws IOException
  {
    assertEquals ("<a\u00e9\u20ac", readAll (_reader (bytes (0, '<', 0, 'a', 0, 0xE9, 0x20, 0xAC), true, 16, 1), 1));
    _assertDecodes ("<?xml version=\"1.0\"?><a>\u00e9\u20ac\u4e00\uffff</a>", true);
  }

  @Test
  public void testLittleEndian () throws IOException
  {
    assertEquals ("<a\u00e9\u20ac", readAll (_reader (bytes ('<', 0, 'a', 0, 0xE9, 0, 0xAC, 0x20), false, 16, 1), 1));
    _assertDecodes ("<?xml version=\"1.0\"?><a>\u00e9\u20ac\u4e00\uffff</a>", false);
  }

  @Test
  public void testSurrogatePairs () throws IOException
  {
    final String sText = "\ud83d\ude00a\ud800\udc00\udbff\udfff\ud83d\ude00\ud83d\ude01";
    _assertDecodes (sText, true);
    _assertDecodes (sText, false);
  }

  @Test
  public void testUnpairedSurrogatesArePassedOn () throws IOException
  {
    // Per the class Javadoc surrogates are passed on unchanged; the scanner checks the pairing
    assertEquals ("\ud800a", readAll (_reader (bytes (0xD8, 0x00, 0, 'a'), true, 16, 1)));
    assertEquals ("a\udc00", readAll (_reader (bytes ('a', 0, 0x00, 0xDC), false, 16, 1)));
    assertEquals ("\udc00\ud800", readAll (_reader (bytes (0xDC, 0x00, 0xD8, 0x00), true, 16, 1)));
  }

  @Test
  public void testOddByteCount ()
  {
    for (final boolean bBigEndian : new boolean [] { true, false })
      for (final int nMaxPerRead : new int [] { 1, 1000 })
      {
        assertThrows (XmlEncodingException.class, () -> readAll (_reader (bytes (0), bBigEndian, 16, nMaxPerRead)));
        assertThrows (XmlEncodingException.class,
                      () -> readAll (_reader (bytes (0, 'a', 0), bBigEndian, 16, nMaxPerRead)));
        assertThrows (XmlEncodingException.class,
                      () -> readAll (_reader (bytes (0, 'a', 0, 'b', 0x20), bBigEndian, 5, nMaxPerRead)));
      }
  }

  @Test
  public void testCharactersBeforeOddByteAreDelivered () throws IOException
  {
    final Utf16Reader aReader = _reader (bytes (0, 'a', 0, 'b', 0), true, 16, 1000);
    final char [] aBuf = new char [8];
    assertEquals (2, aReader.read (aBuf, 0, 8));
    assertEquals ("ab", new String (aBuf, 0, 2));
    final XmlEncodingException ex = assertThrows (XmlEncodingException.class, () -> aReader.read (aBuf, 0, 8));
    assertTrue (ex.getMessage (), ex.getMessage ().contains ("Odd"));
  }

  @Test
  public void testCodeUnitSplitAcrossRefills () throws IOException
  {
    final String sText = "a\u00e9\ud83d\ude00\u4e00z";
    final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_16BE);
    for (int nBufSize = 5; nBufSize < 14; nBufSize++)
      for (int nPreload = 0; nPreload <= Math.min (nBufSize, aBytes.length); nPreload++)
      {
        final Utf16Reader aReader = new Utf16Reader (restStream (aBytes, nPreload, 3),
                                                     preloadedBuffer (aBytes, nPreload, nBufSize),
                                                     0,
                                                     nPreload,
                                                     true);
        assertEquals ("buf=" + nBufSize + ", preload=" + nPreload, sText, readAll (aReader, 2));
      }
  }

  @Test
  public void testStartPositionSkipsByteOrderMark () throws IOException
  {
    final byte [] aBuf = preloadedBuffer (bytes (0xFF, 0xFE, 'a', 0), 4, 16);
    final Utf16Reader aReader = new Utf16Reader (stream (bytes ('b', 0), 1), aBuf, 2, 4, false);
    assertEquals ("ab", readAll (aReader, 1));
  }
}
