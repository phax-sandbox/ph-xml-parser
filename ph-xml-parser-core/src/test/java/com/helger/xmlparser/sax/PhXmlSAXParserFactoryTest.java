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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Tests of {@link PhXmlSAXParserFactory}, {@link PhXmlFastSAXParserFactory} and
 * {@link PhXmlCompactSAXParserFactory}.
 *
 * @author Philip Helger
 */
public final class PhXmlSAXParserFactoryTest
{
  private static final String F = "http://xml.org/sax/features/";

  /** Features that are stored by the factory and passed on to the reader */
  private static final String [] PASSED_FEATURES = { F + "namespace-prefixes",
                                                     F + "external-general-entities",
                                                     F + "external-parameter-entities",
                                                     F + "use-entity-resolver2",
                                                     F + "xmlns-uris",
                                                     F + "resolve-dtd-uris",
                                                     XMLConstants.FEATURE_SECURE_PROCESSING,
                                                     PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE,
                                                     PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD };

  /** Counts errors */
  static final class ErrorCounter extends DefaultHandler2
  {
    int m_nErrors;

    @Override
    public void error (final SAXParseException ex)
    {
      m_nErrors++;
    }
  }

  @Test
  public void testFlavours () throws Exception
  {
    assertEquals (EParserFlavour.FAST, new PhXmlSAXParserFactory ().getFlavour ());
    assertEquals (EParserFlavour.COMPACT, new PhXmlSAXParserFactory (EParserFlavour.COMPACT).getFlavour ());
    assertEquals (EParserFlavour.FAST, new PhXmlFastSAXParserFactory ().getFlavour ());
    assertEquals (EParserFlavour.COMPACT, new PhXmlCompactSAXParserFactory ().getFlavour ());

    final SAXParserFactory aFast = SAXParserFactory.newInstance (PhXmlFastSAXParserFactory.class.getName (), null);
    assertTrue (aFast instanceof PhXmlFastSAXParserFactory);
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final SAXParser aParser = new PhXmlSAXParserFactory (eFlavour).newSAXParser ();
      assertTrue (aParser instanceof PhXmlSAXParser);
      final XMLReader aReader = aParser.getXMLReader ();
      assertTrue (aReader instanceof PhXmlXMLReader);
      assertEquals (eFlavour, aReader.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
      assertEquals (eFlavour, aParser.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
    }
  }

  @Test
  public void testDefaults () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    assertFalse (aSPF.isNamespaceAware ());
    assertFalse (aSPF.isValidating ());
    assertFalse (aSPF.isXIncludeAware ());
    assertNull (aSPF.getSchema ());
    assertFalse (aSPF.getFeature (F + "namespaces"));
    // without namespace processing the prefixes are reported
    assertTrue (aSPF.getFeature (F + "namespace-prefixes"));
    assertFalse (aSPF.getFeature (F + "validation"));
    assertTrue (aSPF.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));
    assertTrue (aSPF.getFeature (F + "external-general-entities"));

    final SAXParser aParser = aSPF.newSAXParser ();
    assertFalse (aParser.isNamespaceAware ());
    assertFalse (aParser.isValidating ());
    assertFalse (aParser.isXIncludeAware ());
    assertNull (aParser.getSchema ());
    final XMLReader aReader = aParser.getXMLReader ();
    assertFalse (aReader.getFeature (F + "namespaces"));
    assertTrue (aReader.getFeature (F + "namespace-prefixes"));
    assertFalse (aReader.getFeature (F + "validation"));
    // the same reader each time
    assertSame (aReader, aParser.getXMLReader ());
  }

  @Test
  public void testNamespaceAwareAndValidating () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setNamespaceAware (true);
    aSPF.setValidating (true);
    assertTrue (aSPF.getFeature (F + "namespaces"));
    assertFalse (aSPF.getFeature (F + "namespace-prefixes"));
    assertTrue (aSPF.getFeature (F + "validation"));
    final SAXParser aParser = aSPF.newSAXParser ();
    assertTrue (aParser.isNamespaceAware ());
    assertTrue (aParser.isValidating ());
    final XMLReader aReader = aParser.getXMLReader ();
    assertTrue (aReader.getFeature (F + "namespaces"));
    assertFalse (aReader.getFeature (F + "namespace-prefixes"));
    assertTrue (aReader.getFeature (F + "validation"));

    // the features namespaces and validation are the same as the factory settings
    final PhXmlSAXParserFactory aSPF2 = new PhXmlSAXParserFactory ();
    aSPF2.setFeature (F + "namespaces", true);
    aSPF2.setFeature (F + "validation", true);
    assertTrue (aSPF2.isNamespaceAware ());
    assertTrue (aSPF2.isValidating ());
    aSPF2.setFeature (F + "namespaces", false);
    aSPF2.setFeature (F + "validation", false);
    assertFalse (aSPF2.isNamespaceAware ());
    assertFalse (aSPF2.isValidating ());
  }

  @Test
  public void testFeaturesArePassedToTheReader () throws Exception
  {
    for (final String sFeature : PASSED_FEATURES)
      for (final boolean bValue : new boolean [] { true, false })
      {
        final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
        aSPF.setNamespaceAware (true);
        aSPF.setFeature (sFeature, bValue);
        assertEquals (sFeature, Boolean.valueOf (bValue), Boolean.valueOf (aSPF.getFeature (sFeature)));
        final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
        assertEquals (sFeature, Boolean.valueOf (bValue), Boolean.valueOf (aReader.getFeature (sFeature)));
      }
  }

  @Test
  public void testSecureProcessing () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, false);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    assertEquals (Integer.valueOf (0), aReader.getProperty ("jdk.xml.entityExpansionLimit"));
    final StringBuilder aSB = new StringBuilder ("<!DOCTYPE lolz [<!ENTITY lol0 \"lol\">");
    for (int i = 1; i < 6; i++)
      aSB.append ("<!ENTITY lol").append (i).append (" \"").append (("&lol" + (i - 1) + ";").repeat (10)).append ("\">");
    aSB.append ("]><lolz>&lol5;</lolz>");
    // 111111 expansions: more than the default limit, but no limit is set
    aReader.parse (new InputSource (new NonBlockingStringReader (aSB.toString ())));
    try
    {
      new PhXmlSAXParserFactory ().newSAXParser ().getXMLReader ().parse (new InputSource (new NonBlockingStringReader (aSB.toString ())));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("entity expansions"));
    }
  }

  @Test
  public void testFeatureErrors () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    try
    {
      aSPF.setFeature ("http://example.org/unknown", true);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      aSPF.getFeature ("http://example.org/unknown");
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      // JAXP contract
      aSPF.setFeature (null, true);
      fail ();
    }
    catch (final NullPointerException ex)
    {
      // expected
    }
    try
    {
      aSPF.getFeature (null);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    for (final String sFeature : new String [] { F + "unicode-normalization-checking", F + "is-standalone" })
      try
      {
        aSPF.setFeature (sFeature, true);
        fail (sFeature);
      }
      catch (final SAXNotSupportedException ex)
      {
        // expected
      }
    // a rejected feature is not stored: parsers can still be created
    aSPF.newSAXParser ();
  }

  @Test
  public void testXIncludeAware () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setXIncludeAware (true);
    assertTrue (aSPF.isXIncludeAware ());
    final SAXParser aParser = aSPF.newSAXParser ();
    assertTrue (aParser.isXIncludeAware ());
    assertTrue (aParser.getXMLReader ().getFeature (PhXmlXMLReader.FEATURE_XINCLUDE));
    aSPF.setXIncludeAware (false);
    assertFalse (aSPF.isXIncludeAware ());
    assertFalse (aSPF.newSAXParser ().isXIncludeAware ());
  }

  @Test
  public void testSchema () throws Exception
  {
    final String sXsd = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'><xs:element name='root' type='xs:int'/></xs:schema>";
    final Schema aSchema = SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (sXsd)));
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setSchema (aSchema);
    assertSame (aSchema, aSPF.getSchema ());
    final SAXParser aParser = aSPF.newSAXParser ();
    assertSame (aSchema, aParser.getSchema ());
    assertTrue (aParser.getXMLReader () instanceof SchemaValidatingXMLReader);
    final ErrorCounter aHandler = new ErrorCounter ();
    aParser.parse (new InputSource (new NonBlockingStringReader ("<root>42</root>")), aHandler);
    assertEquals (0, aHandler.m_nErrors);
    aParser.parse (new InputSource (new NonBlockingStringReader ("<root>x</root>")), aHandler);
    assertTrue (aHandler.m_nErrors > 0);

    // removed again
    aSPF.setSchema (null);
    assertNull (aSPF.getSchema ());
    assertTrue (aSPF.newSAXParser ().getXMLReader () instanceof PhXmlXMLReader);
  }

  @Test
  public void testLaterFactoryChangesDoNotAffectParsers () throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    final SAXParser aParser = aSPF.newSAXParser ();
    aSPF.setNamespaceAware (true);
    aSPF.setFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE, true);
    assertFalse (aParser.isNamespaceAware ());
    assertFalse (aParser.getXMLReader ().getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
    aParser.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a><a/>")), new DefaultHandler2 ());
    try
    {
      aSPF.newSAXParser ().parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a><a/>")), new DefaultHandler2 ());
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("DOCTYPE is disallowed"));
    }
  }
}
