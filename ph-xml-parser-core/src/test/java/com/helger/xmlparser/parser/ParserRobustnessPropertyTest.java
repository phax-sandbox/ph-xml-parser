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
package com.helger.xmlparser.parser;

import static org.junit.Assert.fail;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.AfterClass;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.sax.PhXmlXMLReader;
import com.helger.xmlparser.sax.RandomXmlGenerator;

/**
 * Robustness properties of the parser for arbitrary input: random bytes, and valid documents with
 * inserted markup fragments, encoded in different encodings and then damaged at byte level. The
 * reference is the contract of {@link org.xml.sax.XMLReader#parse(InputSource)}: the parse either
 * completes or ends with a {@link SAXException} or an {@link IOException} (which includes
 * {@link com.helger.xmlparser.io.XmlEncodingException}); no other exception type may escape, and
 * every parse terminates (each runs with a timeout). External entities are resolved to empty
 * input, so that no file or network access happens.
 *
 * @author Philip Helger
 */
public final class ParserRobustnessPropertyTest
{
  /** One parse to run */
  private static final class ParseSample
  {
    private final byte [] m_aBytes;
    private final String m_sChars;
    private final EParserFlavour m_eFlavour;
    private final int m_nBufferSize;
    private final int m_nChunk;
    private final boolean m_bValidating;
    private final boolean m_bNamespaces;

    ParseSample (final byte @Nullable [] aBytes,
                 @Nullable final String sChars,
                 @NonNull final EParserFlavour eFlavour,
                 final int nBufferSize,
                 final int nChunk,
                 final boolean bValidating,
                 final boolean bNamespaces)
    {
      m_aBytes = aBytes;
      m_sChars = sChars;
      m_eFlavour = eFlavour;
      m_nBufferSize = nBufferSize;
      m_nChunk = nChunk;
      m_bValidating = bValidating;
      m_bNamespaces = bNamespaces;
    }

    @Override
    public String toString ()
    {
      final StringBuilder aSB = new StringBuilder ();
      aSB.append (m_eFlavour)
         .append (", buffer ")
         .append (m_nBufferSize)
         .append (", chunk ")
         .append (m_nChunk)
         .append (m_bValidating ? ", validating" : "")
         .append (m_bNamespaces ? ", namespaces" : "")
         .append (": ");
      if (m_aBytes != null)
      {
        aSB.append ("bytes");
        for (final byte b : m_aBytes)
          aSB.append (' ').append (HEX.charAt ((b >> 4) & 0xf)).append (HEX.charAt (b & 0xf));
      }
      else
        aSB.append ("chars ").append (m_sChars.replace ("\r", "\\r").replace ("\n", "\\n"));
      return aSB.toString ();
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

  private static final String HEX = "0123456789ABCDEF";

  /** The maximum time of one parse */
  private static final long TIMEOUT_SECONDS = 10;

  /** Markup fragments inserted into valid documents */
  private static final String [] FRAGMENTS = { "<",
                                               ">",
                                               "&",
                                               ";",
                                               "]]>",
                                               "<![CDATA[",
                                               "<!--",
                                               "-->",
                                               "<?",
                                               "?>",
                                               "<?xml version='1.0'?>",
                                               "<!DOCTYPE d [",
                                               "]>",
                                               "<!ENTITY e 'x&e;'>",
                                               "<!ENTITY % p '<!ENTITY q \"&#60;\">'>%p;",
                                               "<!ENTITY ext SYSTEM 'ext.xml'>&ext;",
                                               "<!ATTLIST a b ID #REQUIRED c (x|y) 'z'>",
                                               "<!ELEMENT a (b|c)*>",
                                               "<![INCLUDE[",
                                               "<![IGNORE[",
                                               "%p;",
                                               "&e;",
                                               "&undefined;",
                                               "&#0;",
                                               "&#xD800;",
                                               "&#x110000;",
                                               "&#99999999999;",
                                               "\u0000",
                                               "￾",
                                               "\ud800",
                                               "\udc00x",
                                               "\r",
                                               "\u0085",
                                               "\"",
                                               "'",
                                               "=",
                                               "</",
                                               "/>",
                                               "<a xmlns:p='urn:p' p:x='1' x='2'>",
                                               "<p:b xmlns:p=''>",
                                               "xmlns='urn:x'",
                                               "<a a='1' a='2'>" };

  private static final String [] ENCODINGS = { "UTF-8",
                                               "UTF-16LE",
                                               "UTF-16BE",
                                               "UTF-32BE",
                                               "ISO-8859-1",
                                               "US-ASCII",
                                               "windows-1252",
                                               "Shift_JIS",
                                               "GB18030",
                                               "IBM037" };

  /** Daemon threads, so that a parse that does not terminate does not block the JVM */
  private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool (r -> {
    final Thread aThread = new Thread (r, "robustness-parse");
    aThread.setDaemon (true);
    return aThread;
  });

  @AfterClass
  public static void afterClass ()
  {
    EXECUTOR.shutdownNow ();
  }

  @NonNull
  private static ParseSample _sample (@NonNull final ChoiceSequence aCS, final byte @Nullable [] aBytes, @Nullable final String sChars)
  {
    return new ParseSample (aBytes,
                            sChars,
                            Generators.of (EParserFlavour.values ()).generate (aCS),
                            Generators.ints (1, 64).generate (aCS).intValue (),
                            Generators.ints (1, 64).generate (aCS).intValue (),
                            Generators.booleans ().generate (aCS).booleanValue (),
                            !Generators.booleans ().generate (aCS).booleanValue ());
  }

  /**
   * @return The document encoded with an XML declaration naming the encoding (unmappable
   *         characters replaced), or with a byte order mark for UTF-16
   */
  private static byte @NonNull [] _encode (@NonNull final String sXml, @NonNull final String sEncoding)
  {
    final Charset aCharset = Charset.forName (sEncoding);
    final String sDoc = (sEncoding.startsWith ("UTF-16") ? "﻿" : "") +
                        "<?xml version=\"1.0\" encoding=\"" +
                        sEncoding +
                        "\"?>" +
                        sXml;
    try
    {
      final ByteBuffer aBB = aCharset.newEncoder ()
                                     .onMalformedInput (CodingErrorAction.REPLACE)
                                     .onUnmappableCharacter (CodingErrorAction.REPLACE)
                                     .encode (CharBuffer.wrap (sDoc));
      final byte [] ret = new byte [aBB.remaining ()];
      aBB.get (ret);
      return ret;
    }
    catch (final CharacterCodingException ex)
    {
      throw new IllegalStateException (ex);
    }
  }

  /** Random documents (without own XML declaration) with inserted fragments */
  @NonNull
  private static String _damagedText (@NonNull final ChoiceSequence aCS)
  {
    String sXml = new RandomXmlGenerator (Generators.booleans ().generate (aCS).booleanValue (), true, 4).generate (aCS);
    if (sXml.startsWith ("<?xml "))
      sXml = sXml.substring (sXml.indexOf ("?>") + 2);
    final StringBuilder aSB = new StringBuilder (sXml);
    final List <String> aInserts = Generators.lists (Generators.of (FRAGMENTS), 0, 4).generate (aCS);
    for (final String sInsert : aInserts)
      aSB.insert (Generators.ints (0, aSB.length ()).generate (aCS).intValue (), sInsert);
    return aSB.toString ();
  }

  /** Damaged documents as bytes: inserted fragments, encoded, then byte level edits */
  @NonNull
  private static ParseSample _damagedBytes (@NonNull final ChoiceSequence aCS)
  {
    final String sEncoding = Generators.of (ENCODINGS).generate (aCS);
    final IGenerator <byte []> aEncoded = aChoices -> _encode (_damagedText (aChoices), sEncoding);
    final byte [] aBytes = Generators.booleans ().generate (aCS).booleanValue () ? Generators.mutatedByteArrays (aEncoded)
                                                                                             .generate (aCS)
                                                                                 : aEncoded.generate (aCS);
    return _sample (aCS, aBytes, null);
  }

  /** Damaged documents as characters (no decoding; lone surrogates possible) */
  @NonNull
  private static ParseSample _damagedChars (@NonNull final ChoiceSequence aCS)
  {
    return _sample (aCS, null, _damagedText (aCS));
  }

  /** Random bytes, mostly after a valid start in one of the encodings */
  @NonNull
  private static ParseSample _randomBytes (@NonNull final ChoiceSequence aCS)
  {
    final String sPrefix = Generators.of ("", "<?xml version='1.0' encoding='", "<r>", "<!DOCTYPE r [<!ENTITY ")
                                     .generate (aCS);
    final String sEncoding = Generators.of (ENCODINGS).generate (aCS);
    final byte [] aPrefix = ((sEncoding.startsWith ("UTF-16") ? "\ufeff" : "") + sPrefix).getBytes (Charset.forName (sEncoding));
    final byte [] aRandom = Generators.byteArrays (0, 200).generate (aCS);
    final byte [] aBytes = new byte [aPrefix.length + aRandom.length];
    System.arraycopy (aPrefix, 0, aBytes, 0, aPrefix.length);
    System.arraycopy (aRandom, 0, aBytes, aPrefix.length, aRandom.length);
    return _sample (aCS, aBytes, null);
  }

  private static void _parse (@NonNull final ParseSample aSample) throws IOException, SAXException
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
    aReader.getSettings ()
           .setCharBufferSize (aSample.m_nBufferSize)
           .setValidating (aSample.m_bValidating)
           .setNamespaceAware (aSample.m_bNamespaces);
    final DefaultHandler aHandler = new DefaultHandler ()
    {
      @Override
      public InputSource resolveEntity (final String sPublicID, final String sSystemID)
      {
        // never access files or the network
        return new InputSource (new NonBlockingStringReader (""));
      }

      @Override
      public void fatalError (final SAXParseException ex) throws SAXException
      {
        throw ex;
      }
    };
    aReader.setContentHandler (aHandler);
    aReader.setErrorHandler (aHandler);
    aReader.setEntityResolver (aHandler);
    aReader.setDTDHandler (aHandler);
    final InputSource aSource;
    if (aSample.m_aBytes != null)
      aSource = new InputSource (new ChunkedInputStream (new NonBlockingByteArrayInputStream (aSample.m_aBytes), aSample.m_nChunk));
    else
      aSource = new InputSource (new ScannerTestHelper.ChunkedReader (new NonBlockingStringReader (aSample.m_sChars), aSample.m_nChunk));
    aSource.setSystemId ("file:/robustness/doc.xml");
    aReader.parse (aSource);
  }

  private static void _assertRobust (@NonNull final ParseSample aSample) throws Exception
  {
    final Future <?> aFuture = EXECUTOR.submit ( () -> {
      _parse (aSample);
      return null;
    });
    try
    {
      aFuture.get (TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
    catch (final TimeoutException ex)
    {
      aFuture.cancel (true);
      fail ("The parse did not terminate within " + TIMEOUT_SECONDS + " seconds");
    }
    catch (final ExecutionException ex)
    {
      final Throwable aCause = ex.getCause ();
      if (!(aCause instanceof SAXException) && !(aCause instanceof IOException))
        throw new AssertionError ("Unexpected exception " + aCause.getClass ().getName () + ": " + aCause.getMessage (), aCause);
    }
  }

  @Test
  public void testRandomBytes ()
  {
    new PropertyChecker ().setTries (3000)
                          .forAll (ParserRobustnessPropertyTest::_randomBytes, ParserRobustnessPropertyTest::_assertRobust);
  }

  @Test
  public void testDamagedDocumentsAsBytes ()
  {
    new PropertyChecker ().setTries (5000)
                          .forAll (ParserRobustnessPropertyTest::_damagedBytes, ParserRobustnessPropertyTest::_assertRobust);
  }

  @Test
  public void testDamagedDocumentsAsCharacters ()
  {
    new PropertyChecker ().setTries (3000)
                          .forAll (ParserRobustnessPropertyTest::_damagedChars, ParserRobustnessPropertyTest::_assertRobust);
  }
}
