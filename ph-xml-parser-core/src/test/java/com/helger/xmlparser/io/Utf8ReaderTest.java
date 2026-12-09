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
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

/**
 * Test class for class {@link Utf8Reader}.
 *
 * @author Philip Helger
 */
public final class Utf8ReaderTest
{
  private static final int [] BOUNDARY_CODE_POINTS = { 0x0000,
                                                       0x007F,
                                                       0x0080,
                                                       0x07FF,
                                                       0x0800,
                                                       0x0FFF,
                                                       0x1000,
                                                       0xD7FF,
                                                       0xE000,
                                                       0xFFFD,
                                                       0xFFFF,
                                                       0x10000,
                                                       0x3FFFF,
                                                       0x40000,
                                                       0xFFFFF,
                                                       0x100000,
                                                       0x10FFFF };

  @NonNull
  private static Utf8Reader _reader (final byte @NonNull [] aBytes, final int nBufSize, final int nMaxPerRead)
  {
    return new Utf8Reader (stream (aBytes, nMaxPerRead), new byte [nBufSize], 0, 0);
  }

  @NonNull
  private static String _decode (final byte @NonNull [] aBytes,
                                 final int nBufSize,
                                 final int nMaxPerRead,
                                 final int nChunk) throws IOException
  {
    return readAll (_reader (aBytes, nBufSize, nMaxPerRead), nChunk);
  }

  /**
   * Decodes the bytes in several configurations (buffer size, bytes per stream read, characters per
   * reader call) and checks that each gives the expected text.
   */
  private static void _assertDecodes (@NonNull final String sExpected, final byte @NonNull [] aBytes) throws IOException
  {
    for (final int nBufSize : new int [] { 5, 7, 16, 64, 8192 })
      for (final int nMaxPerRead : new int [] { 1, 2, 3, 1000 })
        for (final int nChunk : new int [] { 1, 2, 3, 17, 1000 })
          assertEquals ("buf=" + nBufSize + ", perRead=" + nMaxPerRead + ", chunk=" + nChunk,
                        hex (sExpected),
                        hex (_decode (aBytes, nBufSize, nMaxPerRead, nChunk)));
  }

  private static void _assertInvalid (final byte @NonNull [] aBytes)
  {
    for (final int nBufSize : new int [] { 5, 64 })
      for (final int nMaxPerRead : new int [] { 1, 1000 })
        for (final int nChunk : new int [] { 1, 1000 })
          try
          {
            final String sResult = _decode (aBytes, nBufSize, nMaxPerRead, nChunk);
            fail ("Expected an XmlEncodingException for " +
                  hex (new String (aBytes, StandardCharsets.ISO_8859_1)) +
                  " but got " +
                  hex (sResult));
          }
          catch (final XmlEncodingException ex)
          {
            // expected
            assertTrue (ex.getMessage ().length () > 0);
          }
          catch (final IOException ex)
          {
            fail ("Unexpected exception " + ex);
          }
  }

  /**
   * Checks the invalid sequence on its own, after ASCII, after a long ASCII run (fast path) and
   * after other multi-byte characters.
   */
  private static void _assertInvalidInContexts (final byte @NonNull [] aBytes)
  {
    _assertInvalid (aBytes);
    _assertInvalid (concat ("a".getBytes (StandardCharsets.UTF_8), aBytes));
    _assertInvalid (concat ("abcdefghijklmnopqrstuvwxyz0123456789".getBytes (StandardCharsets.UTF_8), aBytes));
    _assertInvalid (concat ("\u00e9\u4e00\u4e01".getBytes (StandardCharsets.UTF_8), aBytes));
    _assertInvalid (concat (concat ("x".getBytes (StandardCharsets.UTF_8), aBytes), "yz".getBytes (StandardCharsets.UTF_8)));
  }

  @Test
  public void testEmpty () throws IOException
  {
    _assertDecodes ("", new byte [0]);
    final Utf8Reader aReader = _reader (new byte [0], 16, 1);
    assertEquals (-1, aReader.read (new char [4], 0, 4));
    assertEquals (-1, aReader.read (new char [4], 0, 4));
  }

  @Test
  public void testZeroLengthRead () throws IOException
  {
    final Utf8Reader aReader = _reader ("abc".getBytes (StandardCharsets.UTF_8), 16, 1);
    assertEquals (0, aReader.read (new char [4], 0, 0));
    assertEquals ("abc", readAll (aReader));
    assertEquals (0, aReader.read (new char [4], 0, 0));
  }

  @Test
  public void testAscii () throws IOException
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 128; i++)
      aSB.append ((char) i);
    final String sText = aSB.toString () + aSB.toString () + aSB.toString ();
    _assertDecodes (sText, sText.getBytes (StandardCharsets.US_ASCII));
  }

  @Test
  public void testValidBoundaries () throws IOException
  {
    for (final int nCP : BOUNDARY_CODE_POINTS)
    {
      final String sChar = new String (Character.toChars (nCP));
      _assertDecodes (sChar, sChar.getBytes (StandardCharsets.UTF_8));
      final String sInText = "a" + sChar + "b" + sChar + sChar;
      _assertDecodes (sInText, sInText.getBytes (StandardCharsets.UTF_8));
    }
  }

  @Test
  public void testExplicitBoundaryBytes () throws IOException
  {
    assertEquals ("\u007f", _decode (bytes (0x7F), 16, 1, 1));
    assertEquals ("\u0080", _decode (bytes (0xC2, 0x80), 16, 1, 1));
    assertEquals ("\u07ff", _decode (bytes (0xDF, 0xBF), 16, 1, 1));
    assertEquals ("\u0800", _decode (bytes (0xE0, 0xA0, 0x80), 16, 1, 1));
    assertEquals ("\ud7ff", _decode (bytes (0xED, 0x9F, 0xBF), 16, 1, 1));
    assertEquals ("\ue000", _decode (bytes (0xEE, 0x80, 0x80), 16, 1, 1));
    assertEquals ("\uffff", _decode (bytes (0xEF, 0xBF, 0xBF), 16, 1, 1));
    assertEquals ("\ud800\udc00", _decode (bytes (0xF0, 0x90, 0x80, 0x80), 16, 1, 1));
    assertEquals ("\udbff\udfff", _decode (bytes (0xF4, 0x8F, 0xBF, 0xBF), 16, 1, 1));
  }

  @Test
  public void testSupplementaryAsSurrogatePairs () throws IOException
  {
    final String sText = "\ud83d\ude00x\ud800\udc00\udbff\udfff\ud83d\ude00\ud83d\ude01";
    _assertDecodes (sText, sText.getBytes (StandardCharsets.UTF_8));
  }

  @Test
  public void testSupplementaryWithOneCharRead () throws IOException
  {
    // The low surrogate must be kept for the next call when only one char is requested
    final Utf8Reader aReader = _reader ("\ud83d\ude00a".getBytes (StandardCharsets.UTF_8), 16, 1000);
    final char [] aBuf = new char [3];
    assertEquals (1, aReader.read (aBuf, 1, 1));
    assertEquals ('\ud83d', aBuf[1]);
    assertEquals (1, aReader.read (aBuf, 2, 1));
    assertEquals ('\ude00', aBuf[2]);
    assertEquals (1, aReader.read (aBuf, 0, 1));
    assertEquals ('a', aBuf[0]);
    assertEquals (-1, aReader.read (aBuf, 0, 1));
  }

  @Test
  public void testPendingLowSurrogateAtEndOfRequest () throws IOException
  {
    // "ab" fills a request of 3 together with the high surrogate; the low one comes first next time
    final Utf8Reader aReader = _reader ("ab\ud83d\ude00\ud83d\ude01".getBytes (StandardCharsets.UTF_8), 64, 1000);
    final char [] aBuf = new char [8];
    assertEquals (3, aReader.read (aBuf, 0, 3));
    assertEquals ("ab\ud83d", new String (aBuf, 0, 3));
    assertEquals (3, aReader.read (aBuf, 0, 3));
    assertEquals ("\ude00\ud83d\ude01", new String (aBuf, 0, 3));
    assertEquals (-1, aReader.read (aBuf, 0, 3));
  }

  @Test
  public void testMultiByteSplitAcrossRefills () throws IOException
  {
    final String sText = "a\u00e9b\u20acc\ud83d\ude00d\u07ff\u0800\uffff\udbff\udfff";
    final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_8);
    // every byte read on its own, the smallest buffer and one char per call
    assertEquals (sText, _decode (aBytes, 5, 1, 1));
    // the sequences start at every position relative to the buffer end
    for (int nBufSize = 5; nBufSize < 20; nBufSize++)
      for (int nPreload = 0; nPreload <= Math.min (nBufSize, aBytes.length); nPreload++)
      {
        final Utf8Reader aReader = new Utf8Reader (restStream (aBytes, nPreload, 3),
                                                   preloadedBuffer (aBytes, nPreload, nBufSize),
                                                   0,
                                                   nPreload);
        assertEquals ("buf=" + nBufSize + ", preload=" + nPreload, sText, readAll (aReader, 4));
      }
  }

  @Test
  public void testAsciiFastPathBoundary () throws IOException
  {
    // Non-ASCII characters placed at every position around the 16 byte short run and the 8 byte
    // blocks of the fast path
    final String [] aSpecials = { "\u00e9", "\u20ac", "\ud83d\ude00" };
    for (final String sSpecial : aSpecials)
      for (int nPrefix = 0; nPrefix <= 41; nPrefix++)
      {
        final StringBuilder aSB = new StringBuilder ();
        for (int i = 0; i < nPrefix; i++)
          aSB.append ((char) ('a' + i % 26));
        aSB.append (sSpecial);
        for (int i = 0; i < 37; i++)
          aSB.append ((char) ('A' + i % 26));
        aSB.append (sSpecial).append (sSpecial);
        final String sText = aSB.toString ();
        final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_8);
        for (final int nChunk : new int [] { 1, 7, 8, 9, 15, 16, 17, 24, 1000 })
        {
          assertEquals ("prefix=" + nPrefix + ", chunk=" + nChunk, sText, _decode (aBytes, 8192, 1000, nChunk));
          assertEquals ("prefix=" + nPrefix + ", chunk=" + nChunk, sText, _decode (aBytes, 29, 13, nChunk));
        }
      }
  }

  @Test
  public void testLongAsciiRun () throws IOException
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 5000; i++)
      aSB.append ((char) (' ' + i % 95));
    final String sText = aSB.toString ();
    _assertDecodes (sText, sText.getBytes (StandardCharsets.UTF_8));
  }

  @Test
  public void testConsecutiveThreeByteSequences () throws IOException
  {
    // The tight loop for consecutive 3 byte sequences, interrupted by other characters
    final String sText = "\u4e00\u4e01\u4e02\u4e03\u4e04a\u0800\uffff\ud7ff\ue000\u20ac\u00e9\u4e05\ud83d\ude00\u4e06";
    _assertDecodes (sText, sText.getBytes (StandardCharsets.UTF_8));
  }

  @Test
  public void testOverlongTwoByte ()
  {
    // U+0000 and U+007F as 2 bytes
    _assertInvalidInContexts (bytes (0xC0, 0x80));
    _assertInvalidInContexts (bytes (0xC0, 0xAF));
    _assertInvalidInContexts (bytes (0xC1, 0xBF));
  }

  @Test
  public void testOverlongThreeByte ()
  {
    // U+0000, U+002F and U+07FF as 3 bytes
    _assertInvalidInContexts (bytes (0xE0, 0x80, 0x80));
    _assertInvalidInContexts (bytes (0xE0, 0x80, 0xAF));
    _assertInvalidInContexts (bytes (0xE0, 0x9F, 0xBF));
  }

  @Test
  public void testOverlongFourByte ()
  {
    // U+0000, U+002F and U+FFFF as 4 bytes
    _assertInvalidInContexts (bytes (0xF0, 0x80, 0x80, 0x80));
    _assertInvalidInContexts (bytes (0xF0, 0x80, 0x80, 0xAF));
    _assertInvalidInContexts (bytes (0xF0, 0x8F, 0xBF, 0xBF));
  }

  @Test
  public void testOverlongFiveAndSixByte ()
  {
    _assertInvalidInContexts (bytes (0xF8, 0x80, 0x80, 0x80, 0xAF));
    _assertInvalidInContexts (bytes (0xFC, 0x80, 0x80, 0x80, 0x80, 0xAF));
  }

  @Test
  public void testEncodedSurrogates ()
  {
    // U+D800, U+DB7F, U+DB80, U+DBFF, U+DC00, U+DF80, U+DFFF
    _assertInvalidInContexts (bytes (0xED, 0xA0, 0x80));
    _assertInvalidInContexts (bytes (0xED, 0xAD, 0xBF));
    _assertInvalidInContexts (bytes (0xED, 0xAE, 0x80));
    _assertInvalidInContexts (bytes (0xED, 0xAF, 0xBF));
    _assertInvalidInContexts (bytes (0xED, 0xB0, 0x80));
    _assertInvalidInContexts (bytes (0xED, 0xBE, 0x80));
    _assertInvalidInContexts (bytes (0xED, 0xBF, 0xBF));
    // a surrogate pair encoded as two 3 byte sequences (CESU-8)
    _assertInvalidInContexts (bytes (0xED, 0xA0, 0xBD, 0xED, 0xB8, 0x80));
  }

  @Test
  public void testEncodedSurrogateInsideThreeByteRun ()
  {
    // the surrogate comes after valid 3 byte sequences, i.e. in the tight loop
    _assertInvalid (bytes (0xE4, 0xB8, 0x80, 0xE4, 0xB8, 0x81, 0xED, 0xA0, 0x80));
    _assertInvalid (bytes (0xE4, 0xB8, 0x80, 0xE4, 0xB8, 0x81, 0xE0, 0x80, 0x80));
    _assertInvalid (bytes (0xE4, 0xB8, 0x80, 0xE4, 0x41, 0x81));
    _assertInvalid (bytes (0xE4, 0xB8, 0x80, 0xE4, 0xB8, 0x41));
  }

  @Test
  public void testAboveMaxCodePoint ()
  {
    // U+110000, U+13FFFF and lead bytes F5 - FF
    _assertInvalidInContexts (bytes (0xF4, 0x90, 0x80, 0x80));
    _assertInvalidInContexts (bytes (0xF4, 0xBF, 0xBF, 0xBF));
    _assertInvalidInContexts (bytes (0xF5, 0x80, 0x80, 0x80));
    _assertInvalidInContexts (bytes (0xF7, 0xBF, 0xBF, 0xBF));
    for (int nLead = 0xF5; nLead <= 0xFF; nLead++)
      _assertInvalidInContexts (bytes (nLead, 0x80, 0x80, 0x80));
  }

  @Test
  public void testTruncatedAtEndOfInput ()
  {
    _assertInvalidInContexts (bytes (0xC3));
    _assertInvalidInContexts (bytes (0xE2));
    _assertInvalidInContexts (bytes (0xE2, 0x82));
    _assertInvalidInContexts (bytes (0xF0));
    _assertInvalidInContexts (bytes (0xF0, 0x9F));
    _assertInvalidInContexts (bytes (0xF0, 0x9F, 0x98));
    // after consecutive 3 byte sequences
    _assertInvalid (bytes (0xE4, 0xB8, 0x80, 0xE4, 0xB8));
  }

  @Test
  public void testTruncatedMessage ()
  {
    final XmlEncodingException ex = assertThrows (XmlEncodingException.class,
                                                  () -> readAll (_reader (bytes (0xE2, 0x82), 16, 1000)));
    assertTrue (ex.getMessage (), ex.getMessage ().contains ("Truncated"));
  }

  @Test
  public void testCharactersBeforeErrorAreDelivered () throws IOException
  {
    // The valid characters before an invalid sequence are returned before the error is reported
    final Utf8Reader aReader = _reader (bytes ('a', 'b', 0xC3), 16, 1000);
    final char [] aBuf = new char [10];
    assertEquals (2, aReader.read (aBuf, 0, 10));
    assertEquals ("ab", new String (aBuf, 0, 2));
    assertThrows (XmlEncodingException.class, () -> aReader.read (aBuf, 0, 10));
  }

  @Test
  public void testInvalidContinuationBytes ()
  {
    // 2 byte sequences
    _assertInvalidInContexts (bytes (0xC3, 0x41));
    _assertInvalidInContexts (bytes (0xC3, 0xC3));
    _assertInvalidInContexts (bytes (0xC3, 0x00));
    // 3 byte sequences
    _assertInvalidInContexts (bytes (0xE2, 0x41, 0x82));
    _assertInvalidInContexts (bytes (0xE2, 0x82, 0x41));
    _assertInvalidInContexts (bytes (0xE2, 0xC2, 0x82));
    _assertInvalidInContexts (bytes (0xE2, 0x82, 0xE2));
    // 4 byte sequences
    _assertInvalidInContexts (bytes (0xF0, 0x41, 0x98, 0x80));
    _assertInvalidInContexts (bytes (0xF0, 0x9F, 0x41, 0x80));
    _assertInvalidInContexts (bytes (0xF0, 0x9F, 0x98, 0x41));
    _assertInvalidInContexts (bytes (0xF0, 0x9F, 0x98, 0xF0));
  }

  @Test
  public void testLoneContinuationBytes ()
  {
    for (int nByte = 0x80; nByte <= 0xBF; nByte++)
      _assertInvalidInContexts (bytes (nByte));
  }

  @Test
  public void testAllTwoByteSequences () throws IOException
  {
    // every well-formed 2 byte sequence gives the same result as the JDK
    for (int nB0 = 0xC2; nB0 <= 0xDF; nB0++)
      for (int nB1 = 0x80; nB1 <= 0xBF; nB1++)
      {
        final byte [] aBytes = bytes (nB0, nB1);
        assertEquals (new String (aBytes, StandardCharsets.UTF_8), _decode (aBytes, 16, 1, 1));
      }
  }

  @Test
  public void testAllBmpCharacters () throws IOException
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int nChar = 0; nChar <= 0xFFFF; nChar++)
      if (!Character.isSurrogate ((char) nChar))
        aSB.append ((char) nChar);
    final String sText = aSB.toString ();
    final byte [] aBytes = sText.getBytes (StandardCharsets.UTF_8);
    assertEquals (sText, _decode (aBytes, 8192, 100_000, 4096));
    assertEquals (sText, _decode (aBytes, 7, 5, 3));
  }

  @Test
  public void testStartPositionSkipsBytes () throws IOException
  {
    // the bytes before nPos (e.g. a BOM) are not decoded
    final byte [] aBuf = preloadedBuffer (bytes (0xEF, 0xBB, 0xBF, 'a', 0xC3, 0xA9), 6, 16);
    final Utf8Reader aReader = new Utf8Reader (stream (bytes ('b'), 1), aBuf, 3, 6);
    assertEquals ("a\u00e9b", readAll (aReader, 1));
  }
}
