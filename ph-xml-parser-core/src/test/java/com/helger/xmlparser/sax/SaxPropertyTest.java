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
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.FilterInputStream;
import java.io.FilterReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyAssume;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based tests of the SAX parser: the JDK parser is the reference for random well-formed
 * documents; the result must not depend on buffer sizes, chunking of the input, the encoding or the
 * flavour; damaged documents must be rejected cleanly.
 *
 * @author Philip Helger
 */
public final class SaxPropertyTest
{
  private static final IGenerator <String> DOCS_NS = new RandomXmlGenerator (true, false, 4);
  private static final IGenerator <String> DOCS_NS_DTD = new RandomXmlGenerator (true, true, 4);
  private static final IGenerator <String> DOCS_NO_NS = new RandomXmlGenerator (false, true, 4);
  private static final IGenerator <String> DOCS_11_NS_DTD = new RandomXmlGenerator (true, true, 4).setXml11 (true);
  private static final IGenerator <String> DOCS_11_NO_NS = new RandomXmlGenerator (false, true, 4).setXml11 (true);

  /** A reader that returns at most n characters per call */
  private static final class ChunkedReader extends FilterReader
  {
    private final int m_nMax;

    ChunkedReader (@NonNull final Reader aIn, final int nMax)
    {
      super (aIn);
      m_nMax = nMax;
    }

    @Override
    public int read (final char [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      return super.read (aBuf, nOfs, Math.min (nLen, m_nMax));
    }
  }

  /** A stream that returns at most n bytes per call */
  private static final class ChunkedInputStream extends FilterInputStream
  {
    private final int m_nMax;

    ChunkedInputStream (@NonNull final InputStream aIn, final int nMax)
    {
      super (aIn);
      m_nMax = nMax;
    }

    @Override
    public int read (final byte [] aBuf, final int nOfs, final int nLen) throws IOException
    {
      return super.read (aBuf, nOfs, Math.min (nLen, m_nMax));
    }
  }

  private static void _assertSameAsJdk (@NonNull final String sXml, final boolean bNamespaces) throws Exception
  {
    final SaxEventRecorder.Result aJdk = SaxEventRecorder.parseJdk (SaxEventRecorder.source (new NonBlockingStringReader (sXml),
                                                                                             null), bNamespaces, true);
    final SaxEventRecorder.Result aOwn = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new NonBlockingStringReader (sXml),
                                                                                               null),
                                                                      bNamespaces,
                                                                      EParserFlavour.FAST,
                                                                      -1,
                                                                      true);
    assertTrue ("JDK rejected the generated document: " + aJdk.error () + "\n" + sXml, aJdk.isSuccess ());
    assertTrue ("ph-xml-parser rejected the document: " + aOwn.error () + "\n" + sXml, aOwn.isSuccess ());
    SaxEventRecorder.assertSameEvents (sXml, aJdk.events (), aOwn.events ());
  }

  @Test
  public void testSameEventsAsJdkWithNamespaces ()
  {
    new PropertyChecker ().forAll (DOCS_NS, sXml -> _assertSameAsJdk (sXml, true));
  }

  @Test
  public void testSameEventsAsJdkWithDtd ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD, sXml -> _assertSameAsJdk (sXml, true));
  }

  @Test
  public void testSameEventsAsJdkWithoutNamespaces ()
  {
    new PropertyChecker ().forAll (DOCS_NO_NS, sXml -> _assertSameAsJdk (sXml, false));
  }

  @Test
  public void testSameEventsAsJdkXml11 ()
  {
    new PropertyChecker ().forAll (DOCS_11_NS_DTD, sXml -> _assertSameAsJdk (sXml, true));
    new PropertyChecker ().forAll (DOCS_11_NO_NS, sXml -> _assertSameAsJdk (sXml, false));
  }

  private static void _assertInvariant (@NonNull final String sXml, final int nBufSize, final int nChunk) throws Exception
  {
    final SaxEventRecorder.Result aRef = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new NonBlockingStringReader (sXml),
                                                                                               null),
                                                                      true,
                                                                      EParserFlavour.FAST,
                                                                      -1,
                                                                      true);
    final SaxEventRecorder.Result aSmall = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new ChunkedReader (new NonBlockingStringReader (sXml),
                                                                                                                    nChunk),
                                                                                                 null),
                                                                        true,
                                                                        EParserFlavour.COMPACT,
                                                                        nBufSize,
                                                                        true);
    final byte [] aBytes = sXml.getBytes (StandardCharsets.UTF_8);
    final SaxEventRecorder.Result aBytesSmall = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (null,
                                                                                                      new ChunkedInputStream (new NonBlockingByteArrayInputStream (aBytes),
                                                                                                                              nChunk)),
                                                                             true,
                                                                             EParserFlavour.COMPACT,
                                                                             nBufSize,
                                                                             true);
    assertTrue (aRef.error (), aRef.isSuccess ());
    assertEquals (sXml, aRef.events (), aSmall.events ());
    assertEquals (sXml, aRef.events (), aBytesSmall.events ());
  }

  @Test
  public void testBufferSizeAndChunkingInvariance ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD,
                                   Generators.ints (1, 40),
                                   Generators.ints (1, 7),
                                   (sXml, aBufSize, aChunk) -> _assertInvariant (sXml, aBufSize.intValue (), aChunk.intValue ()));
  }

  @Test
  public void testBufferSizeAndChunkingInvarianceXml11 ()
  {
    new PropertyChecker ().forAll (DOCS_11_NS_DTD,
                                   Generators.ints (1, 40),
                                   Generators.ints (1, 7),
                                   (sXml, aBufSize, aChunk) -> _assertInvariant (sXml, aBufSize.intValue (), aChunk.intValue ()));
  }

  private static final String [] ENCODINGS = { "UTF-8",
                                               "UTF-8-BOM",
                                               "UTF-16",
                                               "UTF-16LE",
                                               "UTF-16BE",
                                               "UTF-32BE",
                                               "UTF-32LE",
                                               "ISO-8859-1",
                                               "US-ASCII",
                                               "windows-1252",
                                               "ISO-8859-15",
                                               "Shift_JIS",
                                               "EUC-JP",
                                               "GB18030",
                                               "Big5",
                                               "KOI8-R",
                                               "IBM037" };

  /**
   * Encodes the document with an XML declaration naming the encoding. Characters the encoding
   * cannot represent are written as character references where that is possible.
   *
   * @return <code>null</code> if the document cannot be represented
   */
  private static byte [] _encode (@NonNull final String sXmlWithoutDecl, @NonNull final String sEncoding)
  {
    final boolean bBOM = sEncoding.endsWith ("-BOM");
    final String sCharset = bBOM ? sEncoding.substring (0, sEncoding.length () - 4) : sEncoding;
    final Charset aCharset = Charset.forName (sCharset);
    final String sDoc = "<?xml version=\"1.0\" encoding=\"" + sCharset + "\"?>" + sXmlWithoutDecl;
    final CharsetEncoder aEnc = aCharset.newEncoder ()
                                        .onMalformedInput (CodingErrorAction.REPORT)
                                        .onUnmappableCharacter (CodingErrorAction.REPORT);
    try
    {
      final ByteBuffer aBB = aEnc.encode (CharBuffer.wrap (sDoc));
      final byte [] aBytes = new byte [aBB.remaining ()];
      aBB.get (aBytes);
      // only charsets that map the document losslessly (e.g. IBM037 maps NEL to LF)
      if (!new String (aBytes, aCharset).equals (sDoc))
        return null;
      if (!bBOM)
        return aBytes;
      final byte [] ret = new byte [aBytes.length + 3];
      ret[0] = (byte) 0xEF;
      ret[1] = (byte) 0xBB;
      ret[2] = (byte) 0xBF;
      System.arraycopy (aBytes, 0, ret, 3, aBytes.length);
      return ret;
    }
    catch (final CharacterCodingException ex)
    {
      return null;
    }
  }

  @Test
  public void testEncodingInvariance ()
  {
    final IGenerator <String> aDocs = new RandomXmlGenerator (true, false, 3).map (s -> s.startsWith ("<?xml ") ? s
                                                                                                                   .substring (s.indexOf ("?>") +
                                                                                                                               2)
                                                                                                                : s);
    new PropertyChecker ().forAll (aDocs, Generators.of (ENCODINGS), (sXml, sEncoding) -> {
      final byte [] aBytes = _encode (sXml, sEncoding);
      PropertyAssume.that (aBytes != null);
      final String sUtf8Doc = "<?xml version=\"1.0\"?>" + sXml;
      final SaxEventRecorder.Result aRef = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new NonBlockingStringReader (sUtf8Doc),
                                                                                                 null),
                                                                        true,
                                                                        EParserFlavour.FAST,
                                                                        -1,
                                                                        false);
      final SaxEventRecorder.Result aEncoded = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (null,
                                                                                                     new NonBlockingByteArrayInputStream (aBytes)),
                                                                            true,
                                                                            EParserFlavour.FAST,
                                                                            -1,
                                                                            false);
      assertTrue (sEncoding + ": " + aEncoded.error (), aEncoded.isSuccess ());
      assertEquals (sEncoding + "\n" + sXml, aRef.events (), aEncoded.events ());
    });
  }

  @Test
  public void testFlavoursAreEquivalent ()
  {
    new PropertyChecker ().forAll (DOCS_NS_DTD, sXml -> {
      final SaxEventRecorder.Result aFast = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new NonBlockingStringReader (sXml),
                                                                                                  null),
                                                                         true,
                                                                         EParserFlavour.FAST,
                                                                         -1,
                                                                         true);
      final SaxEventRecorder.Result aCompact = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (new NonBlockingStringReader (sXml),
                                                                                                     null),
                                                                            true,
                                                                            EParserFlavour.COMPACT,
                                                                            -1,
                                                                            true);
      assertEquals (aFast, aCompact);
    });
  }

  /**
   * Messages of ph-xml-parser for errors that the JDK parser does not detect (JDK leniencies,
   * documented in docs/jdk-differences.md).
   */
  private static final String [] JDK_LENIENCIES = { "White space is required before the attribute name in the attribute-list declaration",
                                                    // a name with a leading colon in namespace mode
                                                    "The attribute name ':",
                                                    "The element name ':",
                                                    // colons in PI targets, entity and notation
                                                    // names
                                                    "The processing instruction target '",
                                                    "The entity name '",
                                                    "The notation name '" };

  private static boolean _isKnownJdkLeniency (@NonNull final String sOwnError)
  {
    for (final String s : JDK_LENIENCIES)
      if (sOwnError.startsWith (s))
        return true;
    return false;
  }

  @Test
  public void testDamagedDocumentsAreRejectedLikeJdk ()
  {
    final IGenerator <byte []> aValid = new RandomXmlGenerator (true, true, 3).setParameterEntities (false)
                                                                              .map (s -> s.getBytes (StandardCharsets.UTF_8));
    new PropertyChecker ().setTries (1000).forAll (Generators.mutatedByteArrays (aValid), aBytes -> {
      final SaxEventRecorder.Result aOwn;
      try
      {
        aOwn = SaxEventRecorder.parsePhXml (SaxEventRecorder.source (null, new NonBlockingByteArrayInputStream (aBytes)),
                                            true,
                                            EParserFlavour.FAST,
                                            -1,
                                            false);
      }
      catch (final RuntimeException | IOException ex)
      {
        throw new AssertionError ("Unexpected exception for " + new String (aBytes, StandardCharsets.ISO_8859_1), ex);
      }
      final SaxEventRecorder.Result aJdk;
      try
      {
        aJdk = SaxEventRecorder.parseJdk (SaxEventRecorder.source (null, new NonBlockingByteArrayInputStream (aBytes)),
                                          true,
                                          false);
      }
      catch (final Exception ex)
      {
        // the JDK parser has its own problems - not the subject of this test
        PropertyAssume.that (false);
        return;
      }
      final String sDoc = new String (aBytes, StandardCharsets.UTF_8);
      PropertyAssume.that (!(aJdk.isSuccess () && !aOwn.isSuccess () && _isKnownJdkLeniency (aOwn.error ())));
      PropertyAssume.that (sDoc.codePoints ().allMatch (RandomXmlGenerator::isKnownCodePoint));
      // XML 1.0 5th edition: a version 1.x other than 1.0 is processed as 1.0; the JDK rejects it
      PropertyAssume.that (!(aOwn.isSuccess () &&
                             !aJdk.isSuccess () &&
                             sDoc.startsWith ("<?xml version=") &&
                             !sDoc.startsWith ("<?xml version=\"1.0\"") &&
                             !sDoc.startsWith ("<?xml version='1.0'")));
      assertTrue ("Acceptance differs (JDK: " + aJdk.error () + ", ph-xml-parser: " + aOwn.error () + ") for\n" + sDoc,
                  aJdk.isSuccess () == aOwn.isSuccess ());
      if (aJdk.isSuccess ())
        SaxEventRecorder.assertSameEvents (sDoc, aJdk.events (), aOwn.events ());
    });
  }
}
