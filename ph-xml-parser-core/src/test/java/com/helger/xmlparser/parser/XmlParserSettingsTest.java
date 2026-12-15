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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.EntityResolver;
import org.xml.sax.SAXParseException;

/**
 * Tests of {@link XmlParserSettings}: defaults, setters, cloning and the enforcement of each limit
 * by the scanner.
 *
 * @author Philip Helger
 */
public final class XmlParserSettingsTest
{
  @NonNull
  private static String _repeat (@NonNull final String s, final int n)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < n; i++)
      aSB.append (s);
    return aSB.toString ();
  }

  private static void _assertOK (@NonNull final XmlParserSettings aSettings, @NonNull final String sXml) throws Exception
  {
    final List <String> aTokens = ScannerTestHelper.tokens (aSettings, sXml);
    assertEquals ("EOD", aTokens.get (aTokens.size () - 1));
  }

  private static void _assertLimit (@NonNull final XmlParserSettings aSettings,
                                    @NonNull final String sXml,
                                    @NonNull final String sMessagePart) throws Exception
  {
    final SAXParseException ex = ScannerTestHelper.parseError (aSettings, sXml);
    assertTrue (ex.getMessage (), ex.getMessage ().contains (sMessagePart));
  }

  @Test
  public void testDefaults ()
  {
    final XmlParserSettings a = new XmlParserSettings ();
    assertSame (EParserFlavour.FAST, a.getFlavour ());
    assertTrue (a.isNamespaceAware ());
    assertFalse (a.isReportNamespaceAttributes ());
    assertFalse (a.isXmlnsURIs ());
    assertFalse (a.isValidating ());
    assertTrue (a.isLoadExternalDtd ());
    assertTrue (a.isExternalGeneralEntities ());
    assertTrue (a.isExternalParameterEntities ());
    assertFalse (a.isDisallowDoctype ());
    assertFalse (a.isReportEntityBoundaries ());
    assertFalse (a.isReportPredefinedEntities ());
    assertFalse (a.isReportCDataBoundaries ());
    assertFalse (a.isKeepInternalSubset ());
    assertFalse (a.isKeepDoctypeText ());
    assertTrue (a.isProcessDtd ());
    assertTrue (a.isResolveDtdURIs ());
    assertEquals ("all", a.getAccessExternalDtd ());
    assertNull (a.getEntityResolver ());
    assertEquals (64_000, a.getEntityExpansionLimit ());
    assertEquals (50_000_000, a.getTotalEntitySizeLimit ());
    assertEquals (0, a.getMaxGeneralEntitySize ());
    assertEquals (1_000_000, a.getMaxParameterEntitySize ());
    assertEquals (10_000, a.getElementAttributeLimit ());
    assertEquals (0, a.getMaxElementDepth ());
    assertEquals (100_000, a.getMaxNameLength ());
    assertEquals (XmlParserSettings.DEFAULT_ENTITY_EXPANSION_LIMIT, a.getEntityExpansionLimit ());
    assertEquals (XmlParserSettings.DEFAULT_TOTAL_ENTITY_SIZE_LIMIT, a.getTotalEntitySizeLimit ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_GENERAL_ENTITY_SIZE, a.getMaxGeneralEntitySize ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_PARAMETER_ENTITY_SIZE, a.getMaxParameterEntitySize ());
    assertEquals (XmlParserSettings.DEFAULT_ELEMENT_ATTRIBUTE_LIMIT, a.getElementAttributeLimit ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_ELEMENT_DEPTH, a.getMaxElementDepth ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_NAME_LENGTH, a.getMaxNameLength ());
    assertEquals (EParserFlavour.FAST.getCharBufferSize (), a.getCharBufferSize ());
  }

  @Test
  public void testSetters ()
  {
    final EntityResolver aResolver = (sPublicID, sSystemID) -> null;
    final XmlParserSettings a = new XmlParserSettings ();
    // all setters are chainable
    assertSame (a,
                a.setFlavour (EParserFlavour.COMPACT)
                 .setNamespaceAware (false)
                 .setReportNamespaceAttributes (true)
                 .setXmlnsURIs (true)
                 .setValidating (true)
                 .setLoadExternalDtd (false)
                 .setExternalGeneralEntities (false)
                 .setExternalParameterEntities (false)
                 .setDisallowDoctype (true)
                 .setReportEntityBoundaries (true)
                 .setReportPredefinedEntities (true)
                 .setReportCDataBoundaries (true)
                 .setKeepInternalSubset (true)
                 .setKeepDoctypeText (true)
                 .setProcessDtd (false)
                 .setResolveDtdURIs (false)
                 .setAccessExternalDtd ("file,jar")
                 .setEntityResolver (aResolver)
                 .setEntityExpansionLimit (1)
                 .setTotalEntitySizeLimit (2)
                 .setMaxGeneralEntitySize (3)
                 .setMaxParameterEntitySize (4)
                 .setElementAttributeLimit (5)
                 .setMaxElementDepth (6)
                 .setMaxNameLength (7)
                 .setCharBufferSize (8));
    assertSame (EParserFlavour.COMPACT, a.getFlavour ());
    assertFalse (a.isNamespaceAware ());
    assertTrue (a.isReportNamespaceAttributes ());
    assertTrue (a.isXmlnsURIs ());
    assertTrue (a.isValidating ());
    assertFalse (a.isLoadExternalDtd ());
    assertFalse (a.isExternalGeneralEntities ());
    assertFalse (a.isExternalParameterEntities ());
    assertTrue (a.isDisallowDoctype ());
    assertTrue (a.isReportEntityBoundaries ());
    assertTrue (a.isReportPredefinedEntities ());
    assertTrue (a.isReportCDataBoundaries ());
    assertTrue (a.isKeepInternalSubset ());
    assertTrue (a.isKeepDoctypeText ());
    assertFalse (a.isProcessDtd ());
    assertFalse (a.isResolveDtdURIs ());
    assertEquals ("file,jar", a.getAccessExternalDtd ());
    assertSame (aResolver, a.getEntityResolver ());
    assertEquals (1, a.getEntityExpansionLimit ());
    assertEquals (2, a.getTotalEntitySizeLimit ());
    assertEquals (3, a.getMaxGeneralEntitySize ());
    assertEquals (4, a.getMaxParameterEntitySize ());
    assertEquals (5, a.getElementAttributeLimit ());
    assertEquals (6, a.getMaxElementDepth ());
    assertEquals (7, a.getMaxNameLength ());
    assertEquals (8, a.getCharBufferSize ());
  }

  @Test
  public void testCharBufferSize ()
  {
    final XmlParserSettings a = new XmlParserSettings ();
    assertEquals (64 * 1024, a.getCharBufferSize ());
    a.setFlavour (EParserFlavour.COMPACT);
    assertEquals (4 * 1024, a.getCharBufferSize ());
    a.setCharBufferSize (10);
    assertEquals (10, a.getCharBufferSize ());
    // values <= 0 mean the default of the flavour
    a.setCharBufferSize (0);
    assertEquals (4 * 1024, a.getCharBufferSize ());
    a.setCharBufferSize (-5);
    a.setFlavour (EParserFlavour.FAST);
    assertEquals (64 * 1024, a.getCharBufferSize ());
  }

  @Test
  public void testSecureProcessing ()
  {
    final XmlParserSettings a = new XmlParserSettings ().setSecureProcessing (false);
    assertEquals (0, a.getEntityExpansionLimit ());
    assertEquals (0, a.getTotalEntitySizeLimit ());
    assertEquals (0, a.getMaxGeneralEntitySize ());
    assertEquals (0, a.getMaxParameterEntitySize ());
    assertEquals (0, a.getElementAttributeLimit ());
    assertEquals (0, a.getMaxElementDepth ());
    assertEquals (0, a.getMaxNameLength ());

    a.setMaxElementDepth (17).setSecureProcessing (true);
    assertEquals (XmlParserSettings.DEFAULT_ENTITY_EXPANSION_LIMIT, a.getEntityExpansionLimit ());
    assertEquals (XmlParserSettings.DEFAULT_TOTAL_ENTITY_SIZE_LIMIT, a.getTotalEntitySizeLimit ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_GENERAL_ENTITY_SIZE, a.getMaxGeneralEntitySize ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_PARAMETER_ENTITY_SIZE, a.getMaxParameterEntitySize ());
    assertEquals (XmlParserSettings.DEFAULT_ELEMENT_ATTRIBUTE_LIMIT, a.getElementAttributeLimit ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_ELEMENT_DEPTH, a.getMaxElementDepth ());
    assertEquals (XmlParserSettings.DEFAULT_MAX_NAME_LENGTH, a.getMaxNameLength ());
  }

  @Test
  public void testCloneIsIndependent ()
  {
    final EntityResolver aResolver = (sPublicID, sSystemID) -> null;
    final XmlParserSettings a = new XmlParserSettings ().setValidating (true)
                                                        .setMaxNameLength (42)
                                                        .setAccessExternalDtd ("file")
                                                        .setEntityResolver (aResolver)
                                                        .setFlavour (EParserFlavour.COMPACT)
                                                        .setCharBufferSize (99);
    final XmlParserSettings b = a.clone ();
    assertNotSame (a, b);
    assertTrue (b.isValidating ());
    assertEquals (42, b.getMaxNameLength ());
    assertEquals ("file", b.getAccessExternalDtd ());
    // the resolver is shared, not copied
    assertSame (aResolver, b.getEntityResolver ());
    assertSame (EParserFlavour.COMPACT, b.getFlavour ());
    assertEquals (99, b.getCharBufferSize ());

    b.setValidating (false)
     .setMaxNameLength (7)
     .setAccessExternalDtd ("")
     .setEntityResolver (null)
     .setFlavour (EParserFlavour.FAST)
     .setCharBufferSize (0)
     .setNamespaceAware (false);
    assertTrue (a.isValidating ());
    assertEquals (42, a.getMaxNameLength ());
    assertEquals ("file", a.getAccessExternalDtd ());
    assertSame (aResolver, a.getEntityResolver ());
    assertSame (EParserFlavour.COMPACT, a.getFlavour ());
    assertEquals (99, a.getCharBufferSize ());
    assertTrue (a.isNamespaceAware ());
  }

  @Test
  public void testEntityExpansionLimit () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'x'>]><a>&e;&e;&e;</a>";
    _assertOK (new XmlParserSettings ().setEntityExpansionLimit (3), sXml);
    _assertLimit (new XmlParserSettings ().setEntityExpansionLimit (2), sXml, "entity expansions");
    // 0 means unlimited
    _assertOK (new XmlParserSettings ().setEntityExpansionLimit (0),
               "<!DOCTYPE a [<!ENTITY e 'x'>]><a>" + _repeat ("&e;", 70_000) + "</a>");
    // the default limit applies
    _assertLimit (new XmlParserSettings (),
                  "<!DOCTYPE a [<!ENTITY e 'x'>]><a>" + _repeat ("&e;", 64_001) + "</a>",
                  "entity expansions");
    // predefined entities and character references are no entity expansions
    _assertOK (new XmlParserSettings ().setEntityExpansionLimit (1), "<a>&lt;&lt;&amp;&#65;&#65;</a>");
    // nested expansions count each, also in attribute values
    final String sNested = "<!DOCTYPE a [<!ENTITY i 'x'><!ENTITY o '&i;&i;'>]><a v='&o;'/>";
    _assertOK (new XmlParserSettings ().setEntityExpansionLimit (3), sNested);
    _assertLimit (new XmlParserSettings ().setEntityExpansionLimit (2), sNested, "entity expansions");
    // the counter is per document
    final XmlScanner aScanner = ScannerTestHelper.createScanner (new XmlParserSettings ().setEntityExpansionLimit (3));
    for (int i = 0; i < 3; i++)
      ScannerTestHelper.tokens (aScanner, ScannerTestHelper.source (sXml));
  }

  @Test
  public void testTotalEntitySizeLimit () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'xxxxx'>]><a>&e;&e;&e;</a>";
    _assertOK (new XmlParserSettings ().setTotalEntitySizeLimit (15), sXml);
    _assertLimit (new XmlParserSettings ().setTotalEntitySizeLimit (14), sXml, "accumulated size");
    _assertOK (new XmlParserSettings ().setTotalEntitySizeLimit (0), sXml);
    // in attribute values as well
    _assertLimit (new XmlParserSettings ().setTotalEntitySizeLimit (9),
                  "<!DOCTYPE a [<!ENTITY e 'xxxxx'>]><a v='&e;&e;'/>",
                  "accumulated size");
    // the size of internal parameter entities counts too
    _assertLimit (new XmlParserSettings ().setTotalEntitySizeLimit (14),
                  "<!DOCTYPE a [<!ENTITY % p '<!ENTITY e \"v\">'> %p;]><a/>",
                  "accumulated size");
  }

  @Test
  public void testMaxGeneralEntitySize () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!ENTITY e 'xxxxx'>]><a>&e;</a>";
    _assertOK (new XmlParserSettings ().setMaxGeneralEntitySize (5), sXml);
    _assertLimit (new XmlParserSettings ().setMaxGeneralEntitySize (4), sXml, "exceeds the limit of 4");
    // default: unlimited
    _assertOK (new XmlParserSettings (),
               "<!DOCTYPE a [<!ENTITY e '" + _repeat ("x", 2_000_000) + "'>]><a>&e;</a>");
    // in attribute values
    _assertLimit (new XmlParserSettings ().setMaxGeneralEntitySize (4),
                  "<!DOCTYPE a [<!ENTITY e 'xxxxx'>]><a v='&e;'/>",
                  "exceeds the limit of 4");
    // the limit for general entities does not apply to parameter entities
    _assertOK (new XmlParserSettings ().setMaxGeneralEntitySize (1),
               "<!DOCTYPE a [<!ENTITY % p '<!ENTITY e \"v\">'> %p;]><a/>");
  }

  @Test
  public void testMaxParameterEntitySize () throws Exception
  {
    // the replacement text "<!ENTITY e 'v'>" has 15 characters
    final String sXml = "<!DOCTYPE a [<!ENTITY % p \"<!ENTITY e 'v'>\"> %p;]><a>&e;</a>";
    _assertOK (new XmlParserSettings ().setMaxParameterEntitySize (15), sXml);
    _assertLimit (new XmlParserSettings ().setMaxParameterEntitySize (14), sXml, "exceeds the limit of 14");
    _assertOK (new XmlParserSettings ().setMaxParameterEntitySize (0), sXml);
    // the limit for parameter entities does not apply to general entities
    _assertOK (new XmlParserSettings ().setMaxParameterEntitySize (1), "<!DOCTYPE a [<!ENTITY e 'xxxxx'>]><a>&e;</a>");
  }

  @Test
  public void testElementAttributeLimit () throws Exception
  {
    final String sXml = "<a x='1' y='2' z='3'/>";
    _assertOK (new XmlParserSettings ().setElementAttributeLimit (3), sXml);
    _assertLimit (new XmlParserSettings ().setElementAttributeLimit (2), sXml, "number of attributes");
    _assertOK (new XmlParserSettings ().setElementAttributeLimit (0), sXml);
    // the limit is per element
    _assertOK (new XmlParserSettings ().setElementAttributeLimit (1), "<a x='1'><b y='2'/><b z='3'/></a>");
    // namespace declarations count, as they are attributes in the document
    _assertLimit (new XmlParserSettings ().setElementAttributeLimit (1),
                  "<a xmlns:p='urn:p' p:x='1'/>",
                  "number of attributes");
    // attributes defaulted from the DTD count as well
    _assertLimit (new XmlParserSettings ().setElementAttributeLimit (1),
                  "<!DOCTYPE a [<!ATTLIST a d CDATA 'def'>]><a x='1'/>",
                  "number of attributes");
    // the default limit applies
    final StringBuilder aSB = new StringBuilder ("<a");
    for (int i = 0; i <= 10_000; i++)
      aSB.append (" a").append (i).append ("=''");
    _assertLimit (new XmlParserSettings (), aSB.append ("/>").toString (), "number of attributes");
  }

  @Test
  public void testMaxElementDepth () throws Exception
  {
    final String sXml = "<a><b><c/></b><b/></a>";
    _assertOK (new XmlParserSettings ().setMaxElementDepth (3), sXml);
    _assertLimit (new XmlParserSettings ().setMaxElementDepth (2), sXml, "depth");
    _assertLimit (new XmlParserSettings ().setMaxElementDepth (1), sXml, "depth");
    // default: unlimited
    _assertOK (new XmlParserSettings (), _repeat ("<a>", 10_000) + _repeat ("</a>", 10_000));
  }

  @Test
  public void testMaxNameLength () throws Exception
  {
    final String sName = _repeat ("n", 10);
    for (final String sXml : new String [] { "<" + sName + "/>",
                                             "<a " + sName + "='1'/>",
                                             "<?" + sName + "?><a/>",
                                             "<!DOCTYPE a [<!ENTITY " + sName + " 'x'>]><a/>" })
      for (final int nBufferSize : new int [] { -1, 1, 4 })
      {
        _assertOK (new XmlParserSettings ().setMaxNameLength (10).setCharBufferSize (nBufferSize), sXml);
        _assertLimit (new XmlParserSettings ().setMaxNameLength (9).setCharBufferSize (nBufferSize), sXml, "limit of 9");
        _assertOK (new XmlParserSettings ().setMaxNameLength (0).setCharBufferSize (nBufferSize), sXml);
      }
    // the default limit applies, 0 is unlimited
    final String sLong = "<" + _repeat ("n", 100_001) + "/>";
    _assertLimit (new XmlParserSettings (), sLong, "limit of 100000");
    _assertOK (new XmlParserSettings ().setMaxNameLength (0), sLong);
    _assertOK (new XmlParserSettings (), "<" + _repeat ("n", 100_000) + "/>");
  }

  @Test
  public void testLimitsWithSecureProcessingOff () throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setSecureProcessing (false);
    _assertOK (aSettings, "<!DOCTYPE a [<!ENTITY e 'x'>]><a>" + _repeat ("&e;", 70_000) + "</a>");
    _assertOK (aSettings, "<" + _repeat ("n", 100_001) + "/>");
  }
}
