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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.XmlParserSettings;

/**
 * Tests of the features and properties of {@link PhXmlXMLReader}: round trips, read-only features
 * and properties, changes during a parse, and the JDK limit properties.
 *
 * @author Philip Helger
 */
public final class PhXmlXMLReaderFeaturesTest
{
  private static final String F = "http://xml.org/sax/features/";
  private static final String P = "http://xml.org/sax/properties/";
  private static final String ORACLE = "http://www.oracle.com/xml/jaxp/properties/";

  /** Features that can be switched on and off */
  private static final String [] READ_WRITE_FEATURES = { F + "namespaces",
                                                         F + "validation",
                                                         F + "external-general-entities",
                                                         F + "external-parameter-entities",
                                                         F + "use-entity-resolver2",
                                                         F + "xmlns-uris",
                                                         F + "resolve-dtd-uris",
                                                         XMLConstants.FEATURE_SECURE_PROCESSING,
                                                         PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE,
                                                         PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD };

  /** Features that are always true */
  private static final String [] TRUE_FEATURES = { F + "lexical-handler/parameter-entities",
                                                   F + "string-interning",
                                                   F + "use-attributes2",
                                                   F + "use-locator2" };

  @NonNull
  private static InputSource _src (@NonNull final String s)
  {
    return new InputSource (new NonBlockingStringReader (s));
  }

  @NonNull
  private static String _parseError (@NonNull final PhXmlXMLReader aReader, @NonNull final String sXml) throws Exception
  {
    try
    {
      aReader.parse (_src (sXml));
      fail ("Expected a parse error: " + sXml);
      return null;
    }
    catch (final SAXParseException ex)
    {
      return ex.getMessage ();
    }
  }

  @Test
  public void testDefaults () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    assertTrue (aReader.getFeature (F + "namespaces"));
    assertFalse (aReader.getFeature (F + "namespace-prefixes"));
    assertFalse (aReader.getFeature (F + "validation"));
    assertTrue (aReader.getFeature (F + "external-general-entities"));
    assertTrue (aReader.getFeature (F + "external-parameter-entities"));
    assertTrue (aReader.getFeature (F + "use-entity-resolver2"));
    assertFalse (aReader.getFeature (F + "xmlns-uris"));
    assertTrue (aReader.getFeature (F + "resolve-dtd-uris"));
    assertTrue (aReader.getFeature (F + "xml-1.1"));
    assertFalse (aReader.getFeature (F + "unicode-normalization-checking"));
    assertTrue (aReader.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));
    assertFalse (aReader.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
    assertTrue (aReader.getFeature (PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD));
    for (final String sFeature : TRUE_FEATURES)
      assertTrue (sFeature, aReader.getFeature (sFeature));

    assertNull (aReader.getProperty (P + "lexical-handler"));
    assertNull (aReader.getProperty (P + "declaration-handler"));
    assertEquals ("all", aReader.getProperty (XMLConstants.ACCESS_EXTERNAL_DTD));
    assertEquals ("all", aReader.getProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA));
    assertEquals (EParserFlavour.FAST, aReader.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
    assertEquals (EParserFlavour.COMPACT, new PhXmlXMLReader (EParserFlavour.COMPACT).getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_ENTITY_EXPANSION_LIMIT), aReader.getProperty ("jdk.xml.entityExpansionLimit"));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_MAX_NAME_LENGTH), aReader.getProperty ("jdk.xml.maxXMLNameLimit"));

    assertNull (aReader.getContentHandler ());
    assertNull (aReader.getDTDHandler ());
    assertNull (aReader.getEntityResolver ());
    assertNull (aReader.getErrorHandler ());
  }

  @Test
  public void testFeatureRoundTrips () throws Exception
  {
    for (final String sFeature : READ_WRITE_FEATURES)
    {
      final PhXmlXMLReader aReader = new PhXmlXMLReader ();
      for (final boolean b : new boolean [] { false, true, false, true })
      {
        aReader.setFeature (sFeature, b);
        assertEquals (sFeature, Boolean.valueOf (b), Boolean.valueOf (aReader.getFeature (sFeature)));
      }
    }

    // namespace-prefixes returns the value set, also without namespace processing (as the JDK)
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature (F + "namespace-prefixes", true);
    assertTrue (aReader.getFeature (F + "namespace-prefixes"));
    aReader.setFeature (F + "namespace-prefixes", false);
    assertFalse (aReader.getFeature (F + "namespace-prefixes"));
    aReader.setFeature (F + "namespaces", false);
    assertFalse (aReader.getFeature (F + "namespace-prefixes"));
  }

  @Test
  public void testConstantFeatures () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    // switching on what is on is fine
    for (final String sFeature : TRUE_FEATURES)
      aReader.setFeature (sFeature, true);
    try
    {
      aReader.setFeature (F + "use-locator2", false);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    // switching off what is off is fine
    aReader.setFeature (F + "unicode-normalization-checking", false);
    try
    {
      aReader.setFeature (F + "unicode-normalization-checking", true);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    // XML 1.1 support can be switched off and on again
    aReader.setFeature (PhXmlXMLReader.FEATURE_XML11, false);
    assertFalse (aReader.getFeature (PhXmlXMLReader.FEATURE_XML11));
    assertFalse (aReader.getSettings ().isXml11Enabled ());
    aReader.setFeature (PhXmlXMLReader.FEATURE_XML11, true);
    assertTrue (aReader.getFeature (PhXmlXMLReader.FEATURE_XML11));
  }

  @Test
  public void testConstantFeaturesDoNotChangeOtherFeatures () throws Exception
  {
    for (final String sFeature : new String [] { F + "lexical-handler/parameter-entities", F + "string-interning", F + "use-attributes2" })
    {
      final PhXmlXMLReader aReader = new PhXmlXMLReader ();
      try
      {
        aReader.setFeature (sFeature, false);
      }
      catch (final SAXNotSupportedException ex)
      {
        // rejecting it is fine as well
      }
      assertTrue (sFeature, aReader.getFeature (F + "resolve-dtd-uris"));
      assertTrue (sFeature, aReader.getFeature (sFeature));
    }
  }

  @Test
  public void testReadOnlyOutsideParse () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    try
    {
      aReader.getFeature (F + "is-standalone");
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    try
    {
      aReader.setFeature (F + "is-standalone", true);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    try
    {
      aReader.getProperty (P + "document-xml-version");
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    try
    {
      aReader.setProperty (P + "document-xml-version", "1.0");
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
  }

  @Test
  public void testNullAndUnknownNames () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    try
    {
      aReader.getFeature (null);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      aReader.setFeature (null, true);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      aReader.getProperty (null);
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    try
    {
      aReader.setProperty (null, "x");
      fail ();
    }
    catch (final SAXNotRecognizedException ex)
    {
      // expected
    }
    for (final String sName : new String [] { F + "unknown", "jdk.xml.unknownLimit", ORACLE + "unknownLimit" })
    {
      try
      {
        aReader.getFeature (sName);
        fail (sName);
      }
      catch (final SAXNotRecognizedException ex)
      {
        // expected
      }
      try
      {
        aReader.getProperty (sName);
        fail (sName);
      }
      catch (final SAXNotRecognizedException ex)
      {
        // expected
      }
      try
      {
        aReader.setProperty (sName, "1");
        fail (sName);
      }
      catch (final SAXNotRecognizedException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testPropertyRoundTrips () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final DefaultHandler2 aHandler = new DefaultHandler2 ();
    aReader.setProperty (P + "lexical-handler", aHandler);
    aReader.setProperty (P + "declaration-handler", aHandler);
    assertSame (aHandler, aReader.getProperty (P + "lexical-handler"));
    assertSame (aHandler, aReader.getProperty (P + "declaration-handler"));
    aReader.setProperty (P + "lexical-handler", null);
    aReader.setProperty (P + "declaration-handler", null);
    assertNull (aReader.getProperty (P + "lexical-handler"));
    assertNull (aReader.getProperty (P + "declaration-handler"));
    for (final String sName : new String [] { P + "lexical-handler", P + "declaration-handler" })
      try
      {
        aReader.setProperty (sName, "no handler");
        fail (sName);
      }
      catch (final SAXNotSupportedException ex)
      {
        // expected
      }

    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "file");
    assertEquals ("file", aReader.getProperty (XMLConstants.ACCESS_EXTERNAL_DTD));
    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, null);
    assertEquals ("", aReader.getProperty (XMLConstants.ACCESS_EXTERNAL_DTD));
    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "http");
    assertEquals ("http", aReader.getProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA));

    aReader.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, "compact");
    assertEquals (EParserFlavour.COMPACT, aReader.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
    aReader.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, EParserFlavour.FAST);
    assertEquals (EParserFlavour.FAST, aReader.getProperty (PhXmlXMLReader.PROPERTY_FLAVOUR));
    try
    {
      aReader.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, "tiny");
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    // the flavour change takes effect
    aReader.setProperty (PhXmlXMLReader.PROPERTY_FLAVOUR, EParserFlavour.COMPACT);
    aReader.parse (_src ("<a>text</a>"));
  }

  @Test
  public void testLimitPropertyRoundTrips () throws Exception
  {
    final String [] aLimits = { "entityExpansionLimit",
                                "totalEntitySizeLimit",
                                "maxGeneralEntitySizeLimit",
                                "maxParameterEntitySizeLimit",
                                "elementAttributeLimit",
                                "maxElementDepth",
                                "maxXMLNameLimit" };
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    int n = 10;
    for (final String sLimit : aLimits)
    {
      // the JDK and the Oracle name are the same setting
      aReader.setProperty ("jdk.xml." + sLimit, Integer.toString (n));
      assertEquals (sLimit, Integer.valueOf (n), aReader.getProperty ("jdk.xml." + sLimit));
      assertEquals (sLimit, Integer.valueOf (n), aReader.getProperty (ORACLE + sLimit));
      aReader.setProperty (ORACLE + sLimit, Integer.valueOf (n + 1));
      assertEquals (sLimit, Integer.valueOf (n + 1), aReader.getProperty ("jdk.xml." + sLimit));
      // white space around a number
      aReader.setProperty ("jdk.xml." + sLimit, " " + (n + 2) + " ");
      assertEquals (sLimit, Integer.valueOf (n + 2), aReader.getProperty (ORACLE + sLimit));
      try
      {
        aReader.setProperty ("jdk.xml." + sLimit, "many");
        fail (sLimit);
      }
      catch (final SAXNotSupportedException ex)
      {
        // expected
      }
      try
      {
        aReader.setProperty ("jdk.xml." + sLimit, Boolean.TRUE);
        fail (sLimit);
      }
      catch (final SAXNotSupportedException ex)
      {
        // expected
      }
      n += 10;
    }
    // accepted for compatibility, without effect
    for (final String sLimit : new String [] { "entityReplacementLimit", "maxOccurLimit", "maxElementDepthLimit" })
      aReader.setProperty ("jdk.xml." + sLimit, "5");
  }

  @Test
  public void testSecureProcessing () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty ("jdk.xml.entityExpansionLimit", "5");
    aReader.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, false);
    assertFalse (aReader.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));
    // all limits are off
    assertEquals (Integer.valueOf (0), aReader.getProperty ("jdk.xml.entityExpansionLimit"));
    assertEquals (Integer.valueOf (0), aReader.getProperty ("jdk.xml.elementAttributeLimit"));
    assertEquals (Integer.valueOf (0), aReader.getProperty ("jdk.xml.maxXMLNameLimit"));
    // switched on again: the defaults
    aReader.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, true);
    assertTrue (aReader.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_ENTITY_EXPANSION_LIMIT), aReader.getProperty ("jdk.xml.entityExpansionLimit"));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_ELEMENT_ATTRIBUTE_LIMIT), aReader.getProperty ("jdk.xml.elementAttributeLimit"));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_TOTAL_ENTITY_SIZE_LIMIT), aReader.getProperty ("jdk.xml.totalEntitySizeLimit"));
  }

  @Test
  public void testEntityExpansionLimit () throws Exception
  {
    final String sDtd = "<!DOCTYPE a [<!ENTITY e 'x'>]>";
    for (final String sName : new String [] { "jdk.xml.entityExpansionLimit", ORACLE + "entityExpansionLimit" })
    {
      final PhXmlXMLReader aReader = new PhXmlXMLReader ();
      aReader.setProperty (sName, Integer.valueOf (2));
      aReader.parse (_src (sDtd + "<a>&e;&e;</a>"));
      final String sMsg = _parseError (aReader, sDtd + "<a>&e;&e;&e;</a>");
      assertTrue (sMsg, sMsg.contains ("more than 2 entity expansions"));
      // also in attribute values
      _parseError (aReader, sDtd + "<a x='&e;&e;&e;'/>");
      // 0 means no limit
      aReader.setProperty (sName, "0");
      aReader.parse (_src (sDtd + "<a>" + "&e;".repeat (1000) + "</a>"));
    }
  }

  @Test
  public void testEntitySizeLimits () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty ("jdk.xml.maxGeneralEntitySizeLimit", "3");
    aReader.parse (_src ("<!DOCTYPE a [<!ENTITY e 'abc'>]><a>&e;</a>"));
    String sMsg = _parseError (aReader, "<!DOCTYPE a [<!ENTITY e 'abcd'>]><a>&e;</a>");
    assertTrue (sMsg, sMsg.contains ("The size of entity 'e' exceeds the limit of 3"));

    final PhXmlXMLReader aReader2 = new PhXmlXMLReader ();
    aReader2.setProperty (ORACLE + "maxParameterEntitySizeLimit", "8");
    aReader2.parse (_src ("<!DOCTYPE a [<!ENTITY % p '<!--x-->'>%p;]><a/>"));
    sMsg = _parseError (aReader2, "<!DOCTYPE a [<!ENTITY % p '<!--xy-->'>%p;]><a/>");
    assertTrue (sMsg, sMsg.contains ("The size of entity 'p' exceeds the limit of 8"));

    final PhXmlXMLReader aReader3 = new PhXmlXMLReader ();
    aReader3.setProperty ("jdk.xml.totalEntitySizeLimit", "5");
    aReader3.parse (_src ("<!DOCTYPE a [<!ENTITY e 'abc'>]><a>&e;</a>"));
    sMsg = _parseError (aReader3, "<!DOCTYPE a [<!ENTITY e 'abc'>]><a>&e;&e;</a>");
    assertTrue (sMsg, sMsg.contains ("accumulated size of entities exceeds the limit of 5"));
  }

  @Test
  public void testElementAttributeLimit () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty ("jdk.xml.elementAttributeLimit", "2");
    aReader.parse (_src ("<a x='1' y='2'><b z='3'/></a>"));
    final String sMsg = _parseError (aReader, "<a x='1' y='2' z='3'/>");
    assertTrue (sMsg, sMsg.contains ("exceeds the limit of 2"));
  }

  @Test
  public void testMaxElementDepth () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty (ORACLE + "maxElementDepth", "2");
    aReader.parse (_src ("<a><b/><b/></a>"));
    final String sMsg = _parseError (aReader, "<a><b><c/></b></a>");
    assertTrue (sMsg, sMsg.contains ("'c' has a depth that exceeds the limit of 2"));
  }

  @Test
  public void testMaxNameLength () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setProperty ("jdk.xml.maxXMLNameLimit", "5");
    aReader.parse (_src ("<abcde fghij='1'/>"));
    _parseError (aReader, "<abcdef/>");
    _parseError (aReader, "<a abcdef='1'/>");
    // the default allows long names
    new PhXmlXMLReader ().parse (_src ("<" + "n".repeat (50_000) + "/>"));
  }

  @Test
  public void testDuringParse () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final DefaultHandler2 aLexical = new DefaultHandler2 ();
    aReader.setProperty (P + "lexical-handler", aLexical);
    final List <String> aOut = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs) throws SAXException
      {
        aOut.add (String.valueOf (aReader.getFeature (F + "is-standalone")));
        aOut.add ((String) aReader.getProperty (P + "document-xml-version"));
        // readable during the parse
        aOut.add (String.valueOf (aReader.getFeature (F + "namespaces")));
        assertSame (aLexical, aReader.getProperty (P + "lexical-handler"));
        // read-only during the parse
        for (final String sFeature : new String [] { F + "namespaces", F + "validation", XMLConstants.FEATURE_SECURE_PROCESSING })
          try
          {
            aReader.setFeature (sFeature, false);
            fail (sFeature);
          }
          catch (final SAXNotSupportedException ex)
          {
            // expected
          }
        try
        {
          aReader.setProperty ("jdk.xml.entityExpansionLimit", "1");
          fail ();
        }
        catch (final SAXNotSupportedException ex)
        {
          // expected
        }
        try
        {
          aReader.parse (_src ("<x/>"));
          fail ();
        }
        catch (final IllegalStateException | IOException ex)
        {
          // expected
        }
      }
    });
    aReader.parse (_src ("<?xml version='1.0' standalone='no'?><a/>"));
    assertEquals ("[false, 1.0, true]", aOut.toString ());
    // unchanged after the parse
    assertTrue (aReader.getFeature (F + "namespaces"));
    assertEquals (Integer.valueOf (XmlParserSettings.DEFAULT_ENTITY_EXPANSION_LIMIT), aReader.getProperty ("jdk.xml.entityExpansionLimit"));
    // and changeable again
    aReader.setFeature (F + "namespaces", false);
    assertFalse (aReader.getFeature (F + "namespaces"));
  }

  /**
   * JDK limit properties without meaning for this parser are accepted and only stored.
   *
   * @throws Exception
   *         on error
   */
  @Test
  public void testInapplicableLimitsAreStored () throws Exception
  {
    for (final String sName : new String [] { "jdk.xml.entityReplacementLimit",
                                              "jdk.xml.maxOccurLimit",
                                              "http://www.oracle.com/xml/jaxp/properties/maxElementDepthLimit" })
    {
      final PhXmlXMLReader aReader = new PhXmlXMLReader ();
      assertNull (sName, aReader.getProperty (sName));
      aReader.setProperty (sName, "42");
      assertEquals (sName, Integer.valueOf (42), aReader.getProperty (sName));
    }
  }

  @Test
  public void testRejectedChangeDuringParseKeepsValue () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final DefaultHandler2 aLexical = new DefaultHandler2 ();
    aReader.setProperty (P + "lexical-handler", aLexical);
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs) throws SAXException
      {
        try
        {
          aReader.setProperty (P + "lexical-handler", new DefaultHandler2 ());
        }
        catch (final SAXNotSupportedException ex)
        {
          // if rejected, the value must stay unchanged
          assertSame (aLexical, aReader.getProperty (P + "lexical-handler"));
        }
        try
        {
          aReader.setFeature (F + "use-entity-resolver2", false);
        }
        catch (final SAXNotSupportedException ex)
        {
          assertTrue (aReader.getFeature (F + "use-entity-resolver2"));
        }
      }
    });
    aReader.parse (_src ("<a/>"));
  }

  @Test
  public void testSettingsChangesApplyToNextParse () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aOut = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.add (sURI + "|" + sLocalName + "|" + sQName);
      }
    });
    final String sXml = "<p:a xmlns:p='urn:p'/>";
    aReader.parse (_src (sXml));
    aReader.setFeature (F + "namespaces", false);
    aReader.parse (_src (sXml));
    aReader.getSettings ().setNamespaceAware (true);
    aReader.parse (_src (sXml));
    assertEquals ("[urn:p|a|p:a, ||p:a, urn:p|a|p:a]", aOut.toString ());
  }

  @Test
  public void testParseBySystemID () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    try
    {
      aReader.parse ((InputSource) null);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
    try
    {
      aReader.parse ("file:///does/not/exist/ph-xml-parser.xml");
      fail ();
    }
    catch (final IOException ex)
    {
      // expected
    }
  }
}
