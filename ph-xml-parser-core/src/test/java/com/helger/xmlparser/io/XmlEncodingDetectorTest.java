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
import static com.helger.xmlparser.io.ReaderTestHelper.readAll;
import static com.helger.xmlparser.io.ReaderTestHelper.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.string.StringReplace;

/**
 * Test class for class {@link XmlEncodingDetector}.
 *
 * @author Philip Helger
 */
public final class XmlEncodingDetectorTest
{
  private static final int BUFFER_SIZE = 512;
  private static final Charset UTF_32BE = Charset.forName ("UTF-32BE");
  private static final Charset UTF_32LE = Charset.forName ("UTF-32LE");
  private static final Charset IBM037 = Charset.forName ("IBM037");
  private static final Charset IBM1047 = Charset.forName ("IBM1047");
  private static final Charset WINDOWS_1252 = Charset.forName ("windows-1252");
  private static final Charset SHIFT_JIS = Charset.forName ("Shift_JIS");
  private static final byte [] BOM_UTF8 = bytes (0xEF, 0xBB, 0xBF);
  private static final byte [] BOM_UTF16BE = bytes (0xFE, 0xFF);
  private static final byte [] BOM_UTF16LE = bytes (0xFF, 0xFE);
  private static final byte [] BOM_UTF32BE = bytes (0, 0, 0xFE, 0xFF);
  private static final byte [] BOM_UTF32LE = bytes (0xFF, 0xFE, 0, 0);

  private static XmlEncodingDetector.Result _detect (final byte @NonNull [] aBytes,
                                                     @Nullable final String sExternalEncoding,
                                                     final int nMaxPerRead) throws IOException
  {
    return XmlEncodingDetector.detect (stream (aBytes, nMaxPerRead), sExternalEncoding, new byte [BUFFER_SIZE]);
  }

  /**
   * Detects with whole and with byte wise stream reads and checks the encoding name, the reader
   * class and the decoded text.
   */
  private static void _assertDetected (final byte @NonNull [] aBytes,
                                       @Nullable final String sExternalEncoding,
                                       @NonNull final String sExpectedEncoding,
                                       @NonNull final Class <? extends Reader> aExpectedReaderClass,
                                       @NonNull final String sExpectedText) throws IOException
  {
    for (final int nMaxPerRead : new int [] { 1, 3, 100_000 })
    {
      final XmlEncodingDetector.Result aRes = _detect (aBytes, sExternalEncoding, nMaxPerRead);
      assertNull (aRes.getError (), aRes.getError ());
      assertEquals (sExpectedEncoding, aRes.getEncoding ());
      final Reader aReader = aRes.getReader ();
      assertNotNull (aReader);
      assertSame (aExpectedReaderClass, aReader.getClass ());
      assertEquals ("perRead=" + nMaxPerRead, hex (sExpectedText), hex (readAll (aReader, 7)));
    }
  }

  private static void _assertError (final byte @NonNull [] aBytes,
                                    @Nullable final String sExternalEncoding,
                                    @Nullable final String sExpectedEncoding) throws IOException
  {
    for (final int nMaxPerRead : new int [] { 1, 100_000 })
    {
      final XmlEncodingDetector.Result aRes = _detect (aBytes, sExternalEncoding, nMaxPerRead);
      assertNotNull ("Expected a detection error", aRes.getError ());
      assertNull (aRes.getReader ());
      assertEquals (sExpectedEncoding, aRes.getEncoding ());
    }
  }

  @Test
  public void testUtf8WithoutDeclaration () throws IOException
  {
    final String sXml = "<a>\u00e9\u20ac\ud83d\ude00</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sXml);
  }

  @Test
  public void testUtf8WithDeclaration () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a>\u00e9</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sXml);
    final String sLower = "<?xml version='1.0' encoding='utf-8'?><a>\u00e9</a>";
    _assertDetected (sLower.getBytes (StandardCharsets.UTF_8), null, "utf-8", Utf8Reader.class, sLower);
  }

  @Test
  public void testUtf8WithBom () throws IOException
  {
    final String sXml = "<a>\u00e9</a>";
    _assertDetected (concat (BOM_UTF8, sXml.getBytes (StandardCharsets.UTF_8)), null, "UTF-8", Utf8Reader.class, sXml);
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a>\u00e9</a>";
    _assertDetected (concat (BOM_UTF8, sDecl.getBytes (StandardCharsets.UTF_8)), null, "UTF-8", Utf8Reader.class, sDecl);
  }

  @Test
  public void testUtf8BomWithOtherDeclarationIsError () throws IOException
  {
    _assertError (concat (BOM_UTF8,
                          "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a/>".getBytes (StandardCharsets.US_ASCII)),
                  null,
                  "ISO-8859-1");
    _assertError (concat (BOM_UTF8, "<?xml version=\"1.0\" encoding=\"UTF-16\"?><a/>".getBytes (StandardCharsets.US_ASCII)),
                  null,
                  "UTF-16");
  }

  @Test
  public void testUtf16WithBom () throws IOException
  {
    final String sXml = "<a>\u00e9\u20ac\ud83d\ude00</a>";
    _assertDetected (concat (BOM_UTF16BE, sXml.getBytes (StandardCharsets.UTF_16BE)), null, "UTF-16", Utf16Reader.class, sXml);
    _assertDetected (concat (BOM_UTF16LE, sXml.getBytes (StandardCharsets.UTF_16LE)), null, "UTF-16", Utf16Reader.class, sXml);
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-16\"?><a>\u00e9</a>";
    _assertDetected (concat (BOM_UTF16BE, sDecl.getBytes (StandardCharsets.UTF_16BE)), null, "UTF-16", Utf16Reader.class, sDecl);
    _assertDetected (concat (BOM_UTF16LE, sDecl.getBytes (StandardCharsets.UTF_16LE)), null, "UTF-16", Utf16Reader.class, sDecl);
  }

  @Test
  public void testUtf16BomWithOtherDeclarationIsError () throws IOException
  {
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a/>";
    _assertError (concat (BOM_UTF16BE, sDecl.getBytes (StandardCharsets.UTF_16BE)), null, "UTF-8");
    _assertError (concat (BOM_UTF16LE, sDecl.getBytes (StandardCharsets.UTF_16LE)), null, "UTF-8");
    final String sLatin1 = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a/>";
    _assertError (concat (BOM_UTF16LE, sLatin1.getBytes (StandardCharsets.UTF_16LE)), null, "ISO-8859-1");
  }

  @Test
  public void testUtf16WithoutBom () throws IOException
  {
    // Appendix F: "3C 00 3F 00" and "00 3C 00 3F" without byte order mark
    final String sLE = "<?xml version=\"1.0\" encoding=\"UTF-16LE\"?><a>\u00e9</a>";
    _assertDetected (sLE.getBytes (StandardCharsets.UTF_16LE), null, "UTF-16LE", Utf16Reader.class, sLE);
    final String sBE = "<?xml version=\"1.0\" encoding=\"UTF-16BE\"?><a>\u00e9</a>";
    _assertDetected (sBE.getBytes (StandardCharsets.UTF_16BE), null, "UTF-16BE", Utf16Reader.class, sBE);
    final String sNoEnc = "<?xml version=\"1.0\"?><a>\u00e9</a>";
    _assertDetected (sNoEnc.getBytes (StandardCharsets.UTF_16LE), null, "UTF-16", Utf16Reader.class, sNoEnc);
    _assertDetected (sNoEnc.getBytes (StandardCharsets.UTF_16BE), null, "UTF-16", Utf16Reader.class, sNoEnc);
    // processing instruction other than the XML declaration
    final String sPI = "<?pi?><a/>";
    _assertDetected (sPI.getBytes (StandardCharsets.UTF_16LE), null, "UTF-16", Utf16Reader.class, sPI);
  }

  @Test
  public void testUtf16WithoutBomAndOtherDeclarationIsError () throws IOException
  {
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a/>";
    _assertError (sDecl.getBytes (StandardCharsets.UTF_16LE), null, "UTF-8");
    _assertError (sDecl.getBytes (StandardCharsets.UTF_16BE), null, "UTF-8");
  }

  @Test
  public void testUtf32 () throws IOException
  {
    final String sXml = "<a>\u00e9\ud83d\ude00</a>";
    _assertDetected (concat (BOM_UTF32BE, sXml.getBytes (UTF_32BE)), null, "UTF-32", CharsetDecodingReader.class, sXml);
    _assertDetected (concat (BOM_UTF32LE, sXml.getBytes (UTF_32LE)), null, "UTF-32", CharsetDecodingReader.class, sXml);
    // Appendix F: "00 00 00 3C" and "3C 00 00 00" without byte order mark
    _assertDetected (sXml.getBytes (UTF_32BE), null, "UTF-32", CharsetDecodingReader.class, sXml);
    _assertDetected (sXml.getBytes (UTF_32LE), null, "UTF-32", CharsetDecodingReader.class, sXml);
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-32\"?><a>\u00e9</a>";
    _assertDetected (sDecl.getBytes (UTF_32BE), null, "UTF-32", CharsetDecodingReader.class, sDecl);
    final String sUcs4 = "<?xml version=\"1.0\" encoding=\"ISO-10646-UCS-4\"?><a>\u00e9</a>";
    _assertDetected (concat (BOM_UTF32LE, sUcs4.getBytes (UTF_32LE)),
                     null,
                     "ISO-10646-UCS-4",
                     CharsetDecodingReader.class,
                     sUcs4);
  }

  @Test
  public void testUtf32WithOtherDeclarationIsError () throws IOException
  {
    final String sDecl = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a/>";
    _assertError (sDecl.getBytes (UTF_32BE), null, "UTF-8");
    _assertError (concat (BOM_UTF32LE, sDecl.getBytes (UTF_32LE)), null, "UTF-8");
  }

  @Test
  public void testEbcdic () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"IBM037\"?><a b=\"c\">Hello \u00e9</a>";
    _assertDetected (sXml.getBytes (IBM037), null, "IBM037", CharsetDecodingReader.class, sXml);
    final String sXml1047 = "<?xml version=\"1.0\" encoding=\"IBM1047\"?><a>[x]</a>";
    _assertDetected (sXml1047.getBytes (IBM1047), null, "IBM1047", CharsetDecodingReader.class, sXml1047);
  }

  @Test
  public void testEbcdicWithoutDeclarationIsError () throws IOException
  {
    _assertError ("<?xml version=\"1.0\"?><a/>".getBytes (IBM037), null, null);
    _assertError ("<?xml version=\"1.0\" encoding=\"x-no-such-encoding\"?><a/>".getBytes (IBM037),
                  null,
                  "x-no-such-encoding");
  }

  @Test
  public void testDeclaredIso88591 () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a>\u00e9\u00ff\u0080</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.ISO_8859_1), null, "ISO-8859-1", SingleByteReader.class, sXml);
    final String sAlias = "<?xml version='1.0' encoding='latin1'?><a>\u00e9</a>";
    _assertDetected (sAlias.getBytes (StandardCharsets.ISO_8859_1), null, "latin1", SingleByteReader.class, sAlias);
  }

  @Test
  public void testDeclaredUsAscii () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"US-ASCII\"?><a>x</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.US_ASCII), null, "US-ASCII", SingleByteReader.class, sXml);
    // a byte above 0x7F is detected when reading
    final XmlEncodingDetector.Result aRes = _detect ("<?xml version=\"1.0\" encoding=\"US-ASCII\"?><a>\u00e9</a>".getBytes (StandardCharsets.ISO_8859_1),
                                                     null,
                                                     100_000);
    assertNull (aRes.getError ());
    assertThrows (XmlEncodingException.class, () -> readAll (aRes.getReader ()));
  }

  @Test
  public void testDeclaredWindows1252 () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"windows-1252\"?><a>\u20ac\u2122\u00e9</a>";
    _assertDetected (sXml.getBytes (WINDOWS_1252), null, "windows-1252", CharsetDecodingReader.class, sXml);
  }

  @Test
  public void testDeclaredShiftJis () throws IOException
  {
    final String sXml = "<?xml version=\"1.0\" encoding=\"Shift_JIS\"?><a>\u65e5\u672c\u8a9e</a>";
    _assertDetected (sXml.getBytes (SHIFT_JIS), null, "Shift_JIS", CharsetDecodingReader.class, sXml);
  }

  @Test
  public void testTextDeclarationWithoutVersion () throws IOException
  {
    final String sXml = "<?xml encoding='ISO-8859-1'?>\u00e9";
    _assertDetected (sXml.getBytes (StandardCharsets.ISO_8859_1), null, "ISO-8859-1", SingleByteReader.class, sXml);
  }

  @Test
  public void testUnknownEncodingIsError () throws IOException
  {
    _assertError ("<?xml version=\"1.0\" encoding=\"x-no-such-encoding\"?><a/>".getBytes (StandardCharsets.US_ASCII),
                  null,
                  "x-no-such-encoding");
  }

  @Test
  public void testAsciiFamilyWithNonAsciiDeclarationIsError () throws IOException
  {
    // UTF-16 needs a byte order mark or "<?" in UTF-16
    _assertError ("<?xml version=\"1.0\" encoding=\"UTF-16\"?><a/>".getBytes (StandardCharsets.US_ASCII), null, "UTF-16");
    _assertError ("<?xml version=\"1.0\" encoding=\"UTF-16LE\"?><a/>".getBytes (StandardCharsets.US_ASCII),
                  null,
                  "UTF-16LE");
    _assertError ("<?xml version=\"1.0\" encoding=\"UTF-32\"?><a/>".getBytes (StandardCharsets.US_ASCII), null, "UTF-32");
    // EBCDIC declared but the bytes are ASCII
    _assertError ("<?xml version=\"1.0\" encoding=\"IBM037\"?><a/>".getBytes (StandardCharsets.US_ASCII), null, "IBM037");
  }

  @Test
  public void testInvalidEncodingNameIsLeftToTheScanner () throws IOException
  {
    // The detector ignores a syntactically invalid name and decodes as UTF-8; the scanner reports it
    final String sXml = "<?xml version=\"1.0\" encoding=\"UTF 8\"?><a>\u00e9</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sXml);
    final String sDigit = "<?xml version=\"1.0\" encoding=\"8859-1\"?><a/>";
    _assertDetected (sDigit.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sDigit);
  }

  @Test
  public void testNotAnXmlDeclaration () throws IOException
  {
    // "<?xml" must be followed by white space; the encoding pseudo attribute of a PI is not used
    final String sPI = "<?xml-stylesheet href=\"a.xsl\" encoding=\"ISO-8859-1\"?><a>\u00e9</a>";
    _assertDetected (sPI.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sPI);
    final String sComment = "<!-- encoding=\"ISO-8859-1\" --><a>\u00e9</a>";
    _assertDetected (sComment.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sComment);
    // an encoding attribute after the declaration is not used
    final String sAttr = "<?xml version=\"1.0\"?><a encoding=\"ISO-8859-1\">\u00e9</a>";
    _assertDetected (sAttr.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sAttr);
  }

  @Test
  public void testDeclarationLongerThanFirstBuffer () throws IOException
  {
    final StringBuilder aSB = new StringBuilder ("<?xml version=\"1.0\"");
    for (int i = 0; i < 1500; i++)
      aSB.append (' ');
    aSB.append ("encoding=\"ISO-8859-1\"?><a>");
    for (int i = 0; i < 2000; i++)
      aSB.append ((char) (0xA0 + i % 0x60));
    aSB.append ("</a>");
    final String sXml = aSB.toString ();
    _assertDetected (sXml.getBytes (StandardCharsets.ISO_8859_1), null, "ISO-8859-1", SingleByteReader.class, sXml);

    // the same in UTF-16 (two bytes per character)
    final String sUtf16 = sXml.replace ("ISO-8859-1", "UTF-16");
    _assertDetected (concat (BOM_UTF16LE, sUtf16.getBytes (StandardCharsets.UTF_16LE)), null, "UTF-16", Utf16Reader.class, sUtf16);

    // the buffer had to grow: the reader adopted the larger copy
    final byte [] aBuf = new byte [BUFFER_SIZE];
    final XmlEncodingDetector.Result aRes = XmlEncodingDetector.detect (stream (sXml.getBytes (StandardCharsets.ISO_8859_1), 64),
                                                                        null,
                                                                        aBuf);
    final AbstractByteDecodingReader aReader = (AbstractByteDecodingReader) aRes.getReader ();
    assertNotNull (aReader);
    assertNotSame (aBuf, aReader.m_aBBuf);
    assertTrue (aReader.m_aBBuf.length > BUFFER_SIZE);
    assertEquals (sXml, readAll (aReader));
  }

  @Test
  public void testBufferIsAdopted () throws IOException
  {
    final byte [] aBuf = new byte [BUFFER_SIZE];
    final String sXml = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a>\u00e9</a>";
    final XmlEncodingDetector.Result aRes = XmlEncodingDetector.detect (stream (sXml.getBytes (StandardCharsets.ISO_8859_1),
                                                                                100_000),
                                                                        null,
                                                                        aBuf);
    final AbstractByteDecodingReader aReader = (AbstractByteDecodingReader) aRes.getReader ();
    assertNotNull (aReader);
    assertSame (aBuf, aReader.m_aBBuf);
    assertEquals (sXml, readAll (aReader));
  }

  @Test
  public void testLongDocument () throws IOException
  {
    // much longer than the buffer: the bytes read during detection and the rest of the stream
    final StringBuilder aSB = new StringBuilder ("<?xml version=\"1.0\"?><root>");
    for (int i = 0; i < 3000; i++)
      aSB.append ("<e>\u00e9\u4e00\ud83d\ude00").append (i).append ("</e>");
    aSB.append ("</root>");
    final String sXml = aSB.toString ();
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), null, "UTF-8", Utf8Reader.class, sXml);
    _assertDetected (concat (BOM_UTF16BE, sXml.getBytes (StandardCharsets.UTF_16BE)), null, "UTF-16", Utf16Reader.class, sXml);
  }

  @Test
  public void testVeryShortInputs () throws IOException
  {
    // 0 bytes
    _assertDetected (new byte [0], null, "UTF-8", Utf8Reader.class, "");
    // 1 byte
    _assertDetected (bytes ('<'), null, "UTF-8", Utf8Reader.class, "<");
    _assertDetected (bytes ('a'), null, "UTF-8", Utf8Reader.class, "a");
    // 2 bytes
    _assertDetected (bytes ('<', '?'), null, "UTF-8", Utf8Reader.class, "<?");
    _assertDetected (BOM_UTF16BE, null, "UTF-16", Utf16Reader.class, "");
    _assertDetected (BOM_UTF16LE, null, "UTF-16", Utf16Reader.class, "");
    // 3 bytes
    _assertDetected (BOM_UTF8, null, "UTF-8", Utf8Reader.class, "");
    _assertDetected (bytes ('<', '?', 'x'), null, "UTF-8", Utf8Reader.class, "<?x");
    // 4 bytes
    _assertDetected (BOM_UTF32BE, null, "UTF-32", CharsetDecodingReader.class, "");
    _assertDetected (bytes (0xFE, 0xFF, 0, '<'), null, "UTF-16", Utf16Reader.class, "<");
    _assertDetected (bytes ('<', 0, '?', 0), null, "UTF-16", Utf16Reader.class, "<?");
    _assertDetected (bytes ('<', '?', 'x', 'm'), null, "UTF-8", Utf8Reader.class, "<?xm");
    _assertDetected (bytes ('<', '?', 'x', 'm', 'l'), null, "UTF-8", Utf8Reader.class, "<?xml");
  }

  @Test
  public void testVeryShortInvalidInputsFailWhenReading () throws IOException
  {
    // a single byte that is not UTF-8: detection succeeds, reading fails
    final XmlEncodingDetector.Result aRes = _detect (bytes (0xFF), null, 1);
    assertNull (aRes.getError ());
    assertThrows (XmlEncodingException.class, () -> readAll (aRes.getReader ()));
    // a UTF-16 byte order mark followed by an odd byte
    final XmlEncodingDetector.Result aRes16 = _detect (bytes (0xFE, 0xFF, 0), null, 1);
    assertNull (aRes16.getError ());
    assertThrows (XmlEncodingException.class, () -> readAll (aRes16.getReader ()));
  }

  @Test
  public void testExternalEncoding () throws IOException
  {
    // the external encoding takes precedence over the declaration
    final String sXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a>\u00e9</a>";
    _assertDetected (sXml.getBytes (StandardCharsets.ISO_8859_1), "ISO-8859-1", "ISO-8859-1", SingleByteReader.class, sXml);
    _assertDetected (sXml.getBytes (StandardCharsets.US_ASCII), "US-ASCII", "US-ASCII", SingleByteReader.class, StringReplace.replaceAll (sXml, '\u00e9', '?'));
    _assertDetected (sXml.getBytes (WINDOWS_1252), "windows-1252", "windows-1252", CharsetDecodingReader.class, sXml);
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), "UTF-8", "UTF-8", Utf8Reader.class, sXml);
    // an empty external encoding is ignored
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_8), "", "UTF-8", Utf8Reader.class, sXml);
  }

  @Test
  public void testExternalEncodingUtf8SkipsBom () throws IOException
  {
    final String sXml = "<a>\u00e9</a>";
    _assertDetected (concat (BOM_UTF8, sXml.getBytes (StandardCharsets.UTF_8)), "UTF-8", "UTF-8", Utf8Reader.class, sXml);
    _assertDetected (concat (BOM_UTF8, sXml.getBytes (StandardCharsets.UTF_8)), "utf8", "utf8", Utf8Reader.class, sXml);
  }

  @Test
  public void testExternalEncodingUtf16 () throws IOException
  {
    final String sXml = "<a>\u00e9\ud83d\ude00</a>";
    _assertDetected (concat (BOM_UTF16BE, sXml.getBytes (StandardCharsets.UTF_16BE)), "UTF-16", "UTF-16", Utf16Reader.class, sXml);
    _assertDetected (concat (BOM_UTF16LE, sXml.getBytes (StandardCharsets.UTF_16LE)), "UTF-16", "UTF-16", Utf16Reader.class, sXml);
    // without byte order mark: big endian, unless it starts with "<" in little endian
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_16BE), "UTF-16", "UTF-16", Utf16Reader.class, sXml);
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_16LE), "UTF-16", "UTF-16", Utf16Reader.class, sXml);
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_16LE), "UTF-16LE", "UTF-16LE", Utf16Reader.class, sXml);
    _assertDetected (sXml.getBytes (StandardCharsets.UTF_16BE), "UTF-16BE", "UTF-16BE", Utf16Reader.class, sXml);
  }

  @Test
  public void testExternalEncodingUnknownIsError () throws IOException
  {
    _assertError ("<a/>".getBytes (StandardCharsets.US_ASCII), "x-no-such-encoding", "x-no-such-encoding");
    _assertError ("<a/>".getBytes (StandardCharsets.US_ASCII), "not a name", "not a name");
  }

  @Test
  public void testExtractEncodingName ()
  {
    assertEquals ("UTF-8", XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"));
    assertEquals ("ISO-8859-1",
                  XmlEncodingDetector.extractEncodingName ("<?xml version='1.0' encoding = 'ISO-8859-1' ?>"));
    assertEquals ("Shift_JIS",
                  XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\"\tencoding\r\n=\n\"Shift_JIS\"?><a/>"));
    assertEquals ("x", XmlEncodingDetector.extractEncodingName ("<?xml encoding=\"x\" standalone=\"yes\"?>"));
    // without "?>" the whole head is used
    assertEquals ("UTF-8", XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding=\"UTF-8\""));
    // a value containing the other quote character
    assertEquals ("a'b", XmlEncodingDetector.extractEncodingName ("<?xml encoding=\"a'b\"?>"));

    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\"?>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" standalone=\"yes\"?>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\"?><a encoding=\"x\"/>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" xencoding=\"x\"?>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding=UTF-8?>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding=\"UTF-8"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding ?>"));
    assertNull (XmlEncodingDetector.extractEncodingName ("<?xml version=\"1.0\" encoding= ?>"));
    assertNull (XmlEncodingDetector.extractEncodingName (""));
    // "encoding" in a value is skipped, the real pseudo attribute after it is found
    assertEquals ("y", XmlEncodingDetector.extractEncodingName ("<?xml version=\"encoding\" encoding=\"y\"?>"));
  }

  @Test
  public void testIsValidEncName ()
  {
    for (final String sName : new String [] { "UTF-8", "ISO-8859-1", "a", "Z", "x_y.z-1", "Shift_JIS", "windows-1252" })
      assertTrue (sName, XmlEncodingDetector.isValidEncName (sName));
    for (final String sName : new String [] { "", "1abc", "-a", ".a", "_a", "UTF 8", "a:b", "\u00e9", "a\u00e9", "a+b" })
      assertFalse (sName, XmlEncodingDetector.isValidEncName (sName));
  }

  @Test
  public void testGetCharset ()
  {
    assertEquals (StandardCharsets.UTF_8, XmlEncodingDetector.getCharset ("UTF-8"));
    assertEquals (StandardCharsets.UTF_8, XmlEncodingDetector.getCharset ("utf8"));
    assertEquals (StandardCharsets.UTF_16, XmlEncodingDetector.getCharset ("UTF-16"));
    assertEquals (StandardCharsets.UTF_16, XmlEncodingDetector.getCharset ("ISO-10646-UCS-2"));
    assertEquals (StandardCharsets.UTF_16, XmlEncodingDetector.getCharset ("ucs-2"));
    assertEquals (StandardCharsets.UTF_16LE, XmlEncodingDetector.getCharset ("UTF-16LE"));
    assertEquals (StandardCharsets.ISO_8859_1, XmlEncodingDetector.getCharset ("iso-8859-1"));
    assertEquals (StandardCharsets.ISO_8859_1, XmlEncodingDetector.getCharset ("Latin1"));
    assertEquals (StandardCharsets.US_ASCII, XmlEncodingDetector.getCharset ("ASCII"));
    assertEquals (StandardCharsets.US_ASCII, XmlEncodingDetector.getCharset ("us-ascii"));
    assertEquals (Charset.forName ("UTF-32"), XmlEncodingDetector.getCharset ("ISO-10646-UCS-4"));
    assertEquals (Charset.forName ("UTF-32"), XmlEncodingDetector.getCharset ("UCS-4"));
    assertEquals (WINDOWS_1252, XmlEncodingDetector.getCharset ("Windows-1252"));
    assertEquals (SHIFT_JIS, XmlEncodingDetector.getCharset ("shift_jis"));
    assertEquals (IBM037, XmlEncodingDetector.getCharset ("IBM037"));
    assertNull (XmlEncodingDetector.getCharset ("x-no-such-encoding"));
    assertNull (XmlEncodingDetector.getCharset ("not a name"));
    assertNull (XmlEncodingDetector.getCharset (""));
  }
}
