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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.ext.Locator2;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Tests of {@link PhXmlXMLReader} and the JAXP SAX factory.
 *
 * @author Philip Helger
 */
public final class PhXmlXMLReaderTest
{
  @NonNull
  private static InputSource _src (@NonNull final String s)
  {
    return new InputSource (new NonBlockingStringReader (s));
  }

  @NonNull
  private static InputSource _bytes (@NonNull final byte [] a)
  {
    return new InputSource (new NonBlockingByteArrayInputStream (a));
  }

  @NonNull
  private static String _parseError (@NonNull final XMLReader aReader, @NonNull final InputSource aSrc) throws Exception
  {
    try
    {
      aReader.parse (aSrc);
      fail ("Expected a parse error");
      return null;
    }
    catch (final SAXParseException ex)
    {
      return ex.getMessage ();
    }
  }

  @Test
  public void testLocator () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aPositions = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      private Locator m_aLocator;

      @Override
      public void setDocumentLocator (final Locator aLocator)
      {
        m_aLocator = aLocator;
      }

      @Override
      public void startDocument ()
      {
        final Locator2 aL2 = (Locator2) m_aLocator;
        aPositions.add ("doc " + aL2.getXMLVersion () + " " + aL2.getEncoding ());
      }

      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aPositions.add (sQName + " " + m_aLocator.getLineNumber () + ":" + m_aLocator.getColumnNumber ());
      }
    });
    final String sXml = "<?xml version='1.0' encoding='ISO-8859-1'?>\r\n<a>\r\n  <b/>\n\r<c\n x='1'/></a>";
    aReader.parse (_bytes (sXml.getBytes (StandardCharsets.ISO_8859_1)));
    assertEquals ("[doc 1.0 ISO-8859-1, a 2:4, b 3:7, c 6:9]", aPositions.toString ());
  }

  @Test
  public void testErrorLocation () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    try
    {
      aReader.parse (_src ("<a>\n<b>\n</a>"));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertEquals (3, ex.getLineNumber ());
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("'b'"));
    }
  }

  @Test
  public void testBillionLaughsIsRejected () throws Exception
  {
    final StringBuilder aSB = new StringBuilder ("<!DOCTYPE lolz [<!ENTITY lol0 \"lol\">");
    for (int i = 1; i < 10; i++)
      aSB.append ("<!ENTITY lol").append (i).append (" \"").append (("&lol" + (i - 1) + ";").repeat (10)).append ("\">");
    aSB.append ("]><lolz>&lol9;</lolz>");
    final String sMsg = _parseError (new PhXmlXMLReader (), _src (aSB.toString ()));
    assertTrue (sMsg, sMsg.contains ("entity expansions"));

    // the same in an attribute value
    final String sAttr = aSB.toString ().replace ("<lolz>&lol9;</lolz>", "<lolz a='&lol9;'/>");
    final String sMsg2 = _parseError (new PhXmlXMLReader (), _src (sAttr));
    assertTrue (sMsg2, sMsg2.contains ("entity expansions"));

    // without secure processing it is parsed
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, false);
    final StringBuilder aSmall = new StringBuilder ("<!DOCTYPE lolz [<!ENTITY lol0 \"lol\">");
    for (int i = 1; i < 5; i++)
      aSmall.append ("<!ENTITY lol").append (i).append (" \"").append (("&lol" + (i - 1) + ";").repeat (10)).append ("\">");
    aSmall.append ("]><lolz>&lol4;</lolz>");
    final StringBuilder aText = new StringBuilder ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void characters (final char [] aCh, final int nStart, final int nLength)
      {
        aText.append (aCh, nStart, nLength);
      }
    });
    aReader.parse (_src (aSmall.toString ()));
    assertEquals (3 * 10000, aText.length ());
  }

  @Test
  public void testRecursiveEntities () throws Exception
  {
    String sMsg = _parseError (new PhXmlXMLReader (), _src ("<!DOCTYPE a [<!ENTITY x '&y;'><!ENTITY y '&x;'>]><a>&x;</a>"));
    assertTrue (sMsg, sMsg.contains ("Recursive"));
    sMsg = _parseError (new PhXmlXMLReader (), _src ("<!DOCTYPE a [<!ENTITY x '&y;'><!ENTITY y '&x;'>]><a b='&x;'/>"));
    assertTrue (sMsg, sMsg.contains ("Recursive"));
  }

  @Test
  public void testDisallowDoctype () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE, true);
    assertTrue (aReader.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
    final String sMsg = _parseError (aReader, _src ("<!DOCTYPE a><a/>"));
    assertTrue (sMsg, sMsg.contains ("DOCTYPE is disallowed"));
    aReader.parse (_src ("<a/>"));
  }

  @Test
  public void testExternalEntitiesThroughResolver () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aResolved = new ArrayList <> ();
    aReader.setEntityResolver (new DefaultHandler2 ()
    {
      @Override
      public InputSource resolveEntity (final String sName, final String sPublicId, final String sBaseURI, final String sSystemId)
      {
        aResolved.add (sName + "|" + sSystemId);
        if (sSystemId.equals ("ext.dtd"))
          return new InputSource (new NonBlockingStringReader ("<!ENTITY ext 'from dtd'><!ATTLIST a d CDATA 'def'>"));
        return new InputSource (new NonBlockingStringReader ("<?xml encoding='UTF-8'?>text <b/>"));
      }
    });
    final StringBuilder aOut = new StringBuilder ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.append ('<').append (sQName);
        for (int i = 0; i < aAttrs.getLength (); i++)
          aOut.append (' ').append (aAttrs.getQName (i)).append ('=').append (aAttrs.getValue (i));
        aOut.append ('>');
      }

      @Override
      public void characters (final char [] aCh, final int nStart, final int nLength)
      {
        aOut.append (aCh, nStart, nLength);
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a SYSTEM 'ext.dtd' [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;&ext;</a>")));
    assertEquals ("[[dtd]|ext.dtd, e|e.xml]", aResolved.toString ());
    assertEquals ("<a d=def>text <b>from dtd", aOut.toString ());

    // switched off: skipped
    aReader.setFeature ("http://xml.org/sax/features/external-general-entities", false);
    final List <String> aSkipped = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void skippedEntity (final String sName)
      {
        aSkipped.add (sName);
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;</a>")));
    assertEquals ("[e]", aSkipped.toString ());
  }

  @Test
  public void testAccessExternalDtd () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
    final String sMsg = _parseError (aReader, _src ("<!DOCTYPE a SYSTEM 'file:///does/not/exist.dtd'><a/>"));
    assertTrue (sMsg, sMsg.contains ("accessExternalDTD"));
    // not loaded at all: fine
    aReader.setFeature (PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD, false);
    aReader.parse (_src ("<!DOCTYPE a SYSTEM 'file:///does/not/exist.dtd'><a/>"));
  }

  @Test
  public void testAttributes2AndDefaults () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aOut = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        final Attributes2 a = (Attributes2) aAttrs;
        for (int i = 0; i < a.getLength (); i++)
          aOut.add (a.getQName (i) + "=" + a.getValue (i) + "|" + a.getType (i) + "|" + a.isSpecified (i) + "|" + a.isDeclared (i));
      }
    });
    aReader.parse (_src ("<!DOCTYPE a [<!ATTLIST a t NMTOKENS #IMPLIED d CDATA 'x  y' i ID #IMPLIED>]><a t='  p   q ' u='v'/>"));
    assertEquals ("[t=p q|NMTOKENS|true|true, u=v|CDATA|true|false, d=x  y|CDATA|false|true]", aOut.toString ());
  }

  @Test
  public void testNamespacePrefixesFeature () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature ("http://xml.org/sax/features/namespace-prefixes", true);
    aReader.setFeature ("http://xml.org/sax/features/xmlns-uris", true);
    final List <String> aOut = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.add ("{" + sURI + "}" + sLocalName);
        for (int i = 0; i < aAttrs.getLength (); i++)
          aOut.add ("@{" + aAttrs.getURI (i) + "}" + aAttrs.getLocalName (i) + "|" + aAttrs.getQName (i));
      }
    });
    aReader.parse (_src ("<p:a xmlns:p='urn:p' xmlns='urn:d' p:x='1' y='2'/>"));
    assertEquals ("[{urn:p}a, @{http://www.w3.org/2000/xmlns/}p|xmlns:p, @{http://www.w3.org/2000/xmlns/}xmlns|xmlns, @{urn:p}x|p:x, @{}y|y]",
                  aOut.toString ());
  }

  @Test
  public void testNamespaceErrors () throws Exception
  {
    for (final String s : new String [] { "<p:a/>",
                                          "<a xmlns:p=''/>",
                                          "<a xmlns:xml='urn:x'/>",
                                          "<a xmlns:x='http://www.w3.org/XML/1998/namespace'/>",
                                          "<a xmlns:xmlns='urn:x'/>",
                                          "<xmlns:a/>",
                                          "<a:b:c xmlns:a='urn:a'/>",
                                          "<a xmlns:p='urn:x' xmlns:q='urn:x' p:b='1' q:b='2'/>",
                                          "<?a:b c?><a/>" })
      _parseError (new PhXmlXMLReader (), _src (s));
    // fine without namespaces
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature ("http://xml.org/sax/features/namespaces", false);
    aReader.parse (_src ("<p:a a:b:c='1'><?a:b c?></p:a>"));
  }

  @Test
  public void testEncodings () throws Exception
  {
    final String sXml = "<a>ä€😀</a>";
    for (final String sEnc : new String [] { "UTF-8", "UTF-16", "UTF-16LE", "UTF-16BE", "windows-1252", "UTF-32BE" })
    {
      if (sEnc.equals ("windows-1252"))
        continue;
      final byte [] aBytes = ("<?xml version='1.0' encoding='" + sEnc + "'?>" + sXml).getBytes (sEnc);
      final StringBuilder aText = new StringBuilder ();
      final PhXmlXMLReader aReader = new PhXmlXMLReader ();
      aReader.setContentHandler (new DefaultHandler2 ()
      {
        @Override
        public void characters (final char [] aCh, final int nStart, final int nLength)
        {
          aText.append (aCh, nStart, nLength);
        }
      });
      aReader.parse (_bytes (aBytes));
      assertEquals (sEnc, "ä€😀", aText.toString ());
    }
    // UTF-16 with BOM and no declaration
    final byte [] aBOM = ("﻿" + sXml).getBytes (StandardCharsets.UTF_16LE);
    new PhXmlXMLReader ().parse (_bytes (aBOM));
    // declared ASCII-incompatible encoding in an ASCII document
    _parseError (new PhXmlXMLReader (), _bytes ("<?xml version='1.0' encoding='UTF-16'?><a/>".getBytes (StandardCharsets.US_ASCII)));
    // unknown encoding
    _parseError (new PhXmlXMLReader (), _bytes ("<?xml version='1.0' encoding='X-unknown-42'?><a/>".getBytes (StandardCharsets.US_ASCII)));
    // invalid UTF-8
    final String sMsg = _parseError (new PhXmlXMLReader (), _bytes (new byte [] { '<', 'a', '>', (byte) 0xC3, '<', '/', 'a', '>' }));
    assertTrue (sMsg, sMsg.contains ("UTF-8"));
    // overlong encoding of '/'
    _parseError (new PhXmlXMLReader (), _bytes (new byte [] { '<', 'a', '>', (byte) 0xC0, (byte) 0xAF, '<', '/', 'a', '>' }));
    // encoded surrogate
    _parseError (new PhXmlXMLReader (), _bytes (new byte [] { '<', 'a', '>', (byte) 0xED, (byte) 0xA0, (byte) 0x80, '<', '/', 'a', '>' }));
  }

  @Test
  public void testFifthEditionNames () throws Exception
  {
    // U+0E01 (Thai) and supplementary characters are name characters in the 5th edition
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.parse (_src ("<ก 𐀀='1'><ߩ𐐀/></ก>"));
    _parseError (aReader, _src ("<a×/>"));
    _parseError (aReader, _src ("<\ud800/>"));
  }

  /**
   * Supplementary characters through the generic charset decoder with a tiny character buffer: the
   * scanner may ask for a single character in front of a surrogate pair (this used to hang).
   *
   * @throws Exception
   *         on error
   */
  @Test (timeout = 10_000)
  public void testSupplementaryCharactersWithTinyBuffer () throws Exception
  {
    final String sValue = "😀".repeat (50);
    for (final String sEncoding : new String [] { "UTF-32BE", "GB18030" })
    {
      final String sXml = "<?xml version='1.0' encoding='" + sEncoding + "'?><a v='" + sValue + "'>" + sValue + "</a>";
      final StringBuilder aText = new StringBuilder ();
      final StringBuilder aAttr = new StringBuilder ();
      final PhXmlXMLReader aReader = new PhXmlXMLReader (EParserFlavour.COMPACT);
      aReader.getSettings ().setCharBufferSize (9);
      aReader.setContentHandler (new DefaultHandler2 ()
      {
        @Override
        public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
        {
          aAttr.append (aAttrs.getValue ("v"));
        }

        @Override
        public void characters (final char [] aCh, final int nStart, final int nLength)
        {
          aText.append (aCh, nStart, nLength);
        }
      });
      aReader.parse (new InputSource (new NonBlockingByteArrayInputStream (sXml.getBytes (Charset.forName (sEncoding)))));
      assertEquals (sEncoding, sValue, aAttr.toString ());
      assertEquals (sEncoding, sValue, aText.toString ());
    }
  }

  @Test
  public void testLongTokensAcrossBuffers () throws Exception
  {
    final String sLongName = "n" + "x".repeat (20_000);
    final String sLongValue = "v\r\n".repeat (10_000);
    final String sXml = "<" + sLongName + " a='" + sLongValue + "'><!--" + "c".repeat (30_000) + "--><?pi " + "d".repeat (30_000) +
                        "?><![CDATA[" + "e\r\n".repeat (20_000) + "]]></" + sLongName + ">";
    final StringBuilder aOut = new StringBuilder ();
    final PhXmlXMLReader aReader = new PhXmlXMLReader (EParserFlavour.COMPACT);
    aReader.getSettings ().setCharBufferSize (64);
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.append (sQName.length ()).append (' ').append (aAttrs.getValue (0).length ()).append (' ');
      }

      @Override
      public void characters (final char [] aCh, final int nStart, final int nLength)
      {
        for (int i = nStart; i < nStart + nLength; i++)
          if (aCh[i] == '\r')
            fail ("CR must be normalised");
        aOut.append ('t').append (nLength > 0 ? "" : "");
      }

      @Override
      public void processingInstruction (final String sTarget, final String sData)
      {
        aOut.append ("pi ").append (sData.length ()).append (' ');
      }
    });
    aReader.parse (_src (sXml));
    // CR LF becomes one LF, which becomes a space: 2 characters per repetition
    assertTrue (aOut.toString (), aOut.toString ().startsWith ("20001 20000 pi 30000 t"));
  }

  @Test
  public void testUnknownFeatureAndProperty () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    try
    {
      aReader.setFeature ("http://example.org/unknown", true);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      aReader.getProperty ("http://example.org/unknown");
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    assertTrue (aReader.getFeature ("http://xml.org/sax/features/namespaces"));
    assertFalse (aReader.getFeature ("http://xml.org/sax/features/validation"));
    aReader.setProperty ("jdk.xml.entityExpansionLimit", "10");
    assertEquals (Integer.valueOf (10), aReader.getProperty ("http://www.oracle.com/xml/jaxp/properties/entityExpansionLimit"));
  }

  @Test
  public void testJaxpFactory () throws Exception
  {
    final SAXParserFactory aSPF = SAXParserFactory.newInstance (PhXmlCompactSAXParserFactory.class.getName (), null);
    assertTrue (aSPF instanceof PhXmlCompactSAXParserFactory);
    assertFalse (aSPF.isNamespaceAware ());
    final SAXParser aParser = aSPF.newSAXParser ();
    final List <String> aOut = new ArrayList <> ();
    aParser.parse (new NonBlockingByteArrayInputStream ("<p:a xmlns:p='urn:p' x='1'/>".getBytes (StandardCharsets.UTF_8)), new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.add (sURI + "|" + sLocalName + "|" + sQName + "|" + aAttrs.getLength ());
      }
    });
    // not namespace aware: xmlns attributes are reported, no URIs
    assertEquals ("[||p:a|2]", aOut.toString ());
    // XInclude needs namespaces: without them the parser is created, but nothing is included
    aSPF.setXIncludeAware (true);
    assertTrue (aSPF.newSAXParser ().isXIncludeAware ());
  }

  @Test
  public void testSchemaValidation () throws Exception
  {
    final String sXsd = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:t' xmlns='urn:t' elementFormDefault='qualified'>" +
                        "<xs:element name='root'><xs:complexType><xs:sequence><xs:element name='n' type='xs:int'/></xs:sequence></xs:complexType></xs:element></xs:schema>";
    final Schema aSchema = SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (sXsd)));
    final SAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setNamespaceAware (true);
    aSPF.setSchema (aSchema);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final List <String> aErrors = new ArrayList <> ();
    final List <String> aElements = new ArrayList <> ();
    final DefaultHandler2 aHandler = new DefaultHandler2 ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        aErrors.add (ex.getMessage ());
      }

      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aElements.add (sLocalName);
      }
    };
    aReader.setContentHandler (aHandler);
    aReader.setErrorHandler (aHandler);
    aReader.parse (_src ("<root xmlns='urn:t'><n>42</n></root>"));
    assertEquals ("[]", aErrors.toString ());
    assertEquals ("[root, n]", aElements.toString ());
    aReader.parse (_src ("<root xmlns='urn:t'><n>abc</n></root>"));
    assertFalse (aErrors.toString (), aErrors.isEmpty ());
  }

  @Test
  public void testDtdValidation () throws Exception
  {
    final SAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setValidating (true);
    final List <String> aErrors = new ArrayList <> ();
    final DefaultHandler2 aHandler = new DefaultHandler2 ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        aErrors.add (ex.getMessage ());
      }
    };
    final SAXParser aParser = aSPF.newSAXParser ();
    aParser.parse (_src ("<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c (#PCDATA)>]><a><b/><c>x</c></a>"), aHandler);
    assertEquals ("[]", aErrors.toString ());
    aParser.parse (_src ("<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c (#PCDATA)>]><a><c>x</c><b>y</b></a>"), aHandler);
    assertEquals (aErrors.toString (), 2, aErrors.size ());
    assertTrue (aErrors.get (0), aErrors.get (0).contains ("'c' is not allowed here"));
    assertTrue (aErrors.get (1), aErrors.get (1).contains ("'b' is declared EMPTY"));
  }

  @Test
  public void testLexicalEventsAndDecls () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final SaxEventRecorder aRec = new SaxEventRecorder (true);
    aReader.setContentHandler (aRec);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRec);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aRec);
    aReader.parse (_src ("<!DOCTYPE a [<!ELEMENT a (#PCDATA|b)*><!ENTITY e 'x<b/>'>]><!--c--><a>&e;<![CDATA[<>]]>&amp;</a>"));
    assertEquals ("[startDocument, DTD a null null, !ELEMENT a (#PCDATA|b)*, !ENTITY e x<b/>, /DTD, C c, S {}a|a {}, [E e, T x, S {}b|b {}, E {}b|b, ]E e, [CDATA, T <>, ]CDATA, [E amp, T &, ]E amp, E {}a|a, endDocument]",
                  aRec.getEvents ().toString ());
  }

  @Test
  public void testIsStandaloneFeature () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <Boolean> aOut = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs) throws SAXException
      {
        aOut.add (Boolean.valueOf (aReader.getFeature ("http://xml.org/sax/features/is-standalone")));
        assertNotNull (aReader.getProperty ("http://xml.org/sax/properties/document-xml-version"));
      }
    });
    aReader.parse (_src ("<?xml version='1.0' standalone='yes'?><a/>"));
    aReader.parse (_src ("<a/>"));
    assertEquals ("[true, false]", aOut.toString ());
    assertNull (aReader.getProperty ("http://xml.org/sax/properties/lexical-handler"));
  }
}
