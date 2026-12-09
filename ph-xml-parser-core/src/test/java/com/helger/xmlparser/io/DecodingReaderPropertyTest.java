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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of the decoding readers: for random valid text (including supplementary
 * characters), random buffer sizes, stream chunk sizes and read sizes the readers must give the
 * same result as the JDK.
 *
 * @author Philip Helger
 */
public final class DecodingReaderPropertyTest
{
  /** Creates the reader under test */
  @FunctionalInterface
  private interface IReaderFactory
  {
    @NonNull
    Reader create (@NonNull InputStream aIS, byte @NonNull [] aBuffer, int nPos, int nEnd);
  }

  /** Text mixing ASCII runs with characters of every UTF-8 sequence length */
  private static final IGenerator <String> TEXT = Generators.lists (Generators.oneOf (Generators.strings (' ',
                                                                                                          '~',
                                                                                                          0,
                                                                                                          40),
                                                                                      Generators.strings ('\u0080',
                                                                                                          '\u07ff',
                                                                                                          0,
                                                                                                          5),
                                                                                      Generators.strings ('\u0800',
                                                                                                          '\ud7ff',
                                                                                                          0,
                                                                                                          5),
                                                                                      Generators.strings ('\ue000',
                                                                                                          '\uffff',
                                                                                                          0,
                                                                                                          5),
                                                                                      Generators.unicodeStrings (0, 5)),
                                                                    0,
                                                                    12).map (aList -> String.join ("", aList));
  private static final IGenerator <String> LATIN1_TEXT = Generators.strings ('\u0000', '\u00ff', 0, 200);
  private static final IGenerator <String> ASCII_TEXT = Generators.strings ('\u0000', '\u007f', 0, 200);
  private static final IGenerator <Integer> BUFFER_SIZES = Generators.ints (5, 40);
  private static final IGenerator <Integer> STREAM_CHUNKS = Generators.ints (1, 9);
  private static final IGenerator <Integer> READ_CHUNKS = Generators.ints (1, 20);

  /**
   * @return The text decoded strictly by the JDK or <code>null</code> if the bytes are invalid
   */
  @Nullable
  private static String _jdkDecode (final byte @NonNull [] aBytes, @NonNull final Charset aCharset)
  {
    try
    {
      return aCharset.newDecoder ()
                     .onMalformedInput (CodingErrorAction.REPORT)
                     .onUnmappableCharacter (CodingErrorAction.REPORT)
                     .decode (ByteBuffer.wrap (aBytes))
                     .toString ();
    }
    catch (final CharacterCodingException ex)
    {
      return null;
    }
  }

  /**
   * Decodes the bytes with the reader, with a part of the bytes already in the buffer (as after the
   * encoding detection) and the rest read from the stream.
   *
   * @return The decoded text or <code>null</code> if the reader reported an encoding error
   */
  @Nullable
  private static String _decode (final byte @NonNull [] aBytes,
                                 @NonNull final IReaderFactory aFactory,
                                 final int nBufSize,
                                 final int nStreamChunk,
                                 final int nReadChunk) throws IOException
  {
    final int nPreload = Math.min (aBytes.length, nBufSize) / 2;
    final Reader aReader = aFactory.create (restStream (aBytes, nPreload, nStreamChunk),
                                            preloadedBuffer (aBytes, nPreload, nBufSize),
                                            0,
                                            nPreload);
    try
    {
      return readAll (aReader, nReadChunk);
    }
    catch (final XmlEncodingException ex)
    {
      return null;
    }
  }

  private static void _assertSameAsJdk (@NonNull final IGenerator <String> aTextGen,
                                        @NonNull final Charset aCharset,
                                        @NonNull final IGenerator <Integer> aReadChunks,
                                        @NonNull final IReaderFactory aFactory)
  {
    new PropertyChecker ().forAll (aTextGen,
                                   BUFFER_SIZES,
                                   STREAM_CHUNKS,
                                   aReadChunks,
                                   (sText, aBufSize, aStreamChunk, aReadChunk) -> {
                                     final byte [] aBytes = sText.getBytes (aCharset);
                                     final String sExpected = new String (aBytes, aCharset);
                                     assertEquals (sText, sExpected);
                                     final String sActual = _decode (aBytes,
                                                                     aFactory,
                                                                     aBufSize.intValue (),
                                                                     aStreamChunk.intValue (),
                                                                     aReadChunk.intValue ());
                                     if (sActual == null)
                                       fail ("Reader rejected valid " + aCharset.name () + " input: " + hex (sText));
                                     assertEquals (hex (sExpected), hex (sActual));
                                   });
  }

  @Test
  public void testUtf8ReaderSameAsJdk ()
  {
    _assertSameAsJdk (TEXT, StandardCharsets.UTF_8, READ_CHUNKS, Utf8Reader::new);
  }

  @Test
  public void testUtf16BigEndianReaderSameAsJdk ()
  {
    _assertSameAsJdk (TEXT,
                      StandardCharsets.UTF_16BE,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new Utf16Reader (aIS, aBuf, nPos, nEnd, true));
  }

  @Test
  public void testUtf16LittleEndianReaderSameAsJdk ()
  {
    _assertSameAsJdk (TEXT,
                      StandardCharsets.UTF_16LE,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new Utf16Reader (aIS, aBuf, nPos, nEnd, false));
  }

  @Test
  public void testLatin1ReaderSameAsJdk ()
  {
    _assertSameAsJdk (LATIN1_TEXT,
                      StandardCharsets.ISO_8859_1,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new SingleByteReader (aIS, aBuf, nPos, nEnd, false));
  }

  @Test
  public void testAsciiReaderSameAsJdk ()
  {
    _assertSameAsJdk (ASCII_TEXT,
                      StandardCharsets.US_ASCII,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new SingleByteReader (aIS, aBuf, nPos, nEnd, true));
  }

  @Test
  public void testCharsetDecodingReaderUtf8SameAsJdk ()
  {
    _assertSameAsJdk (TEXT,
                      StandardCharsets.UTF_8,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new CharsetDecodingReader (aIS,
                                                                            aBuf,
                                                                            nPos,
                                                                            nEnd,
                                                                            StandardCharsets.UTF_8));
  }

  @Test
  public void testCharsetDecodingReaderUtf32SameAsJdk ()
  {
    final Charset aUtf32 = Charset.forName ("UTF-32LE");
    _assertSameAsJdk (TEXT,
                      aUtf32,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new CharsetDecodingReader (aIS, aBuf, nPos, nEnd, aUtf32));
  }

  @Test
  public void testCharsetDecodingReaderWindows1252SameAsJdk ()
  {
    final Charset aCp1252 = Charset.forName ("windows-1252");
    // only characters that windows-1252 can encode
    final IGenerator <String> aText = Generators.strings ("abc <>&\u00e9\u00fc\u00ff\u20ac\u2122\u0160\u201c\u201d",
                                                          0,
                                                          100);
    _assertSameAsJdk (aText,
                      aCp1252,
                      READ_CHUNKS,
                      (aIS, aBuf, nPos, nEnd) -> new CharsetDecodingReader (aIS, aBuf, nPos, nEnd, aCp1252));
  }

  @Test
  public void testUtf8ReaderOnDamagedInputSameAsJdk ()
  {
    // Random edits of valid UTF-8: the strict JDK decoder and the reader must agree on validity and
    // on the decoded text
    final IGenerator <byte []> aDamaged = Generators.mutatedByteArrays (TEXT.map (sText -> sText.getBytes (StandardCharsets.UTF_8)));
    new PropertyChecker ().setTries (1000)
                          .forAll (aDamaged,
                                   BUFFER_SIZES,
                                   STREAM_CHUNKS,
                                   READ_CHUNKS,
                                   (aBytes, aBufSize, aStreamChunk, aReadChunk) -> {
                                     final String sInput = hex (new String (aBytes, StandardCharsets.ISO_8859_1));
                                     final String sExpected = _jdkDecode (aBytes, StandardCharsets.UTF_8);
                                     final String sActual = _decode (aBytes,
                                                                     Utf8Reader::new,
                                                                     aBufSize.intValue (),
                                                                     aStreamChunk.intValue (),
                                                                     aReadChunk.intValue ());
                                     if (sExpected == null)
                                       assertNull ("JDK rejects " + sInput + " but the reader accepted it", sActual);
                                     else
                                     {
                                       if (sActual == null)
                                         fail ("Reader rejected valid UTF-8: " + sInput);
                                       assertEquals (sInput, hex (sExpected), hex (sActual));
                                     }
                                   });
  }

  @Test
  public void testDetectorRoundTrip ()
  {
    // A document with byte order mark in one of the Unicode encodings is detected and decoded
    final Charset [] aCharsets = { StandardCharsets.UTF_8,
                                   StandardCharsets.UTF_8,
                                   StandardCharsets.UTF_16BE,
                                   StandardCharsets.UTF_16LE,
                                   Charset.forName ("UTF-32BE"),
                                   Charset.forName ("UTF-32LE") };
    final byte [] [] aBOMs = { new byte [0],
                               bytes (0xEF, 0xBB, 0xBF),
                               bytes (0xFE, 0xFF),
                               bytes (0xFF, 0xFE),
                               bytes (0, 0, 0xFE, 0xFF),
                               bytes (0xFF, 0xFE, 0, 0) };
    new PropertyChecker ().forAll (TEXT,
                                   Generators.ints (0, aCharsets.length - 1),
                                   STREAM_CHUNKS,
                                   READ_CHUNKS,
                                   (sText, aVariant, aStreamChunk, aReadChunk) -> {
                                     final Charset aCharset = aCharsets[aVariant.intValue ()];
                                     final byte [] aBOM = aBOMs[aVariant.intValue ()];
                                     final String sXml = "<?xml version=\"1.0\"?><a>" + sText + "</a>";
                                     final XmlEncodingDetector.Result aRes = XmlEncodingDetector.detect (stream (concat (aBOM,
                                                                                                                         sXml.getBytes (aCharset)),
                                                                                                                 aStreamChunk.intValue ()),
                                                                                                         null,
                                                                                                         new byte [512]);
                                     assertNull (aRes.getError (), aRes.getError ());
                                     assertEquals (hex (sXml),
                                                   hex (readAll (aRes.getReader (), aReadChunk.intValue ())));
                                   });
  }
}
