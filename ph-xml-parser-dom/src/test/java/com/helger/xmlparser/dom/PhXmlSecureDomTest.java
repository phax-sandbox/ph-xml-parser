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
package com.helger.xmlparser.dom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.jspecify.annotations.NonNull;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Test class {@link PhXmlSecureDom}: the usual attacks on XML parsers fail or read nothing.
 *
 * @author Philip Helger
 */
public final class PhXmlSecureDomTest
{
  @ClassRule
  public static final TemporaryFolder TEMP = new TemporaryFolder ();

  private static String s_sSecretURI;
  private static String s_sDtdURI;
  private static String s_sEntityURI;

  @BeforeClass
  public static void createFiles () throws Exception
  {
    final File aSecret = TEMP.newFile ("secret.txt");
    Files.writeString (aSecret.toPath (), "SECRET", StandardCharsets.UTF_8);
    s_sSecretURI = aSecret.toURI ().toString ();
    final File aDtd = TEMP.newFile ("evil.dtd");
    Files.writeString (aDtd.toPath (), "<!ATTLIST a x CDATA 'LOADED'>", StandardCharsets.UTF_8);
    s_sDtdURI = aDtd.toURI ().toString ();
    final File aEntity = TEMP.newFile ("evil.ent");
    Files.writeString (aEntity.toPath (), "<!ATTLIST a x CDATA 'LOADED'>", StandardCharsets.UTF_8);
    s_sEntityURI = aEntity.toURI ().toString ();
  }

  /**
   * @return The text and the attribute values of the document element, or the message of the fatal
   *         error prefixed with "error:"
   */
  @NonNull
  private static String _parse (@NonNull final DocumentBuilder aBuilder, @NonNull final String sXml) throws Exception
  {
    try
    {
      final Element aRoot = aBuilder.parse (new InputSource (new NonBlockingStringReader (sXml))).getDocumentElement ();
      final StringBuilder aSB = new StringBuilder ();
      final NamedNodeMap aAttrs = aRoot.getAttributes ();
      for (int i = 0; i < aAttrs.getLength (); i++)
        aSB.append ('@').append (aAttrs.item (i).getNodeName ()).append ('=').append (aAttrs.item (i).getNodeValue ());
      return aSB.append (aRoot.getTextContent ()).toString ();
    }
    catch (final SAXParseException ex)
    {
      return "error:" + ex.getMessage ();
    }
  }

  private static void _assertAttacksFail (@NonNull final DocumentBuilder aReader, final boolean bAllowDoctype) throws Exception
  {
    // external general entity (XXE)
    final String sXxe = _parse (aReader, "<!DOCTYPE a [<!ENTITY x SYSTEM '" + s_sSecretURI + "'>]><a>&x;</a>");
    assertFalse (sXxe, sXxe.contains ("SECRET"));
    // external DTD subset
    final String sDtd = _parse (aReader, "<!DOCTYPE a SYSTEM '" + s_sDtdURI + "'><a/>");
    assertFalse (sDtd, sDtd.contains ("LOADED"));
    // external parameter entity
    final String sPe = _parse (aReader, "<!DOCTYPE a [<!ENTITY % p SYSTEM '" + s_sEntityURI + "'>%p;]><a/>");
    assertFalse (sPe, sPe.contains ("LOADED"));
    // billion laughs: fails whether or not a DOCTYPE is allowed
    final StringBuilder aLaughs = new StringBuilder ("<!DOCTYPE a [<!ENTITY l0 'ha'>");
    for (int i = 1; i < 12; i++)
      aLaughs.append ("<!ENTITY l").append (i).append (" '").append (("&l" + (i - 1) + ";").repeat (10)).append ("'>");
    aLaughs.append ("]><a>&l11;</a>");
    assertTrue (_parse (aReader, aLaughs.toString ()).startsWith ("error:"));
    // XInclude
    final String sXi = _parse (aReader,
                               "<a xmlns:xi='http://www.w3.org/2001/XInclude'><xi:include href='" +
                                        s_sSecretURI +
                                        "' parse='text'/></a>");
    // not processed: the include element stays as it is
    assertFalse (sXi, sXi.contains ("SECRET"));
    assertEquals ("@xmlns:xi=http://www.w3.org/2001/XInclude", sXi);
    // internal subset
    final String sInternal = _parse (aReader, "<!DOCTYPE a [<!ENTITY e 'v'>]><a>&e;</a>");
    if (bAllowDoctype)
      assertEquals ("v", sInternal);
    else
      assertTrue (sInternal, sInternal.startsWith ("error:") && sInternal.contains ("DOCTYPE"));
    // a document without DOCTYPE
    assertEquals ("@b=1t", _parse (aReader, "<a b='1'>t</a>"));
  }

  @Test
  public void testDefaults () throws Exception
  {
    _assertAttacksFail (PhXmlSecureDom.newDocumentBuilder (), false);
    _assertAttacksFail (PhXmlSecureDom.newDocumentBuilderFactory ().newDocumentBuilder (), false);
    assertTrue (PhXmlSecureDom.newDocumentBuilderFactory ().isNamespaceAware ());
    assertTrue (PhXmlSecureDom.newDocumentBuilderFactory ().getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));
    assertEquals ("", PhXmlSecureDom.newDocumentBuilderFactory ().getAttribute (XMLConstants.ACCESS_EXTERNAL_DTD));
    assertEquals ("", PhXmlSecureDom.newDocumentBuilderFactory ().getAttribute (XMLConstants.ACCESS_EXTERNAL_SCHEMA));
  }

  @Test
  public void testAllFlavours () throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final boolean bAllowDoctype : new boolean [] { false, true })
        _assertAttacksFail (PhXmlSecureDom.newDocumentBuilder (eFlavour, bAllowDoctype), bAllowDoctype);
  }

  @Test
  public void testValidatingStillReadsNothing () throws Exception
  {
    final DocumentBuilderFactory aFactory = PhXmlSecureDom.newDocumentBuilderFactory (EParserFlavour.FAST, true);
    aFactory.setValidating (true);
    final String sDtd = _parse (aFactory.newDocumentBuilder (), "<!DOCTYPE a SYSTEM '" + s_sDtdURI + "'><a/>");
    if (!sDtd.startsWith ("error:"))
      fail (sDtd);
  }
}
