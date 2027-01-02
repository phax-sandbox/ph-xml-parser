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
package com.helger.xmlparser.stax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Test class {@link PhXmlSecureStax}: the usual attacks on XML parsers fail or read nothing.
 *
 * @author Philip Helger
 */
public final class PhXmlSecureStaxTest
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
   * @return The text and attribute values reported, or the message of the error prefixed with
   *         "error:"
   */
  @NonNull
  private static String _parse (@NonNull final XMLInputFactory aFactory, @NonNull final String sXml)
  {
    final StringBuilder aSB = new StringBuilder ();
    try
    {
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
      while (aReader.hasNext ())
      {
        final int nEvent = aReader.next ();
        if (nEvent == XMLStreamConstants.START_ELEMENT)
        {
          for (int i = 0; i < aReader.getAttributeCount (); i++)
            aSB.append ('@').append (aReader.getAttributeLocalName (i)).append ('=').append (aReader.getAttributeValue (i));
        }
        else
          if (nEvent == XMLStreamConstants.CHARACTERS)
            aSB.append (aReader.getText ());
      }
      aReader.close ();
      return aSB.toString ();
    }
    catch (final XMLStreamException ex)
    {
      return "error:" + ex.getMessage ();
    }
  }

  private static void _assertAttacksFail (@NonNull final XMLInputFactory aReader, final boolean bAllowDoctype)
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
    // internal subset
    final String sInternal = _parse (aReader, "<!DOCTYPE a [<!ENTITY e 'v'>]><a>&e;</a>");
    if (bAllowDoctype)
      assertEquals ("v", sInternal);
    else
      assertTrue (sInternal, sInternal.startsWith ("error:"));
    // a document without DOCTYPE
    assertEquals ("@b=1t", _parse (aReader, "<a b='1'>t</a>"));
  }

  @Test
  public void testDefaults ()
  {
    final XMLInputFactory aFactory = PhXmlSecureStax.newXMLInputFactory ();
    _assertAttacksFail (aFactory, false);
    assertEquals (Boolean.TRUE, aFactory.getProperty (XMLInputFactory.IS_NAMESPACE_AWARE));
    assertEquals (Boolean.FALSE, aFactory.getProperty (XMLInputFactory.SUPPORT_DTD));
    assertEquals ("", aFactory.getProperty (XMLConstants.ACCESS_EXTERNAL_DTD));
  }

  @Test
  public void testAllFlavours ()
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final boolean bAllowDoctype : new boolean [] { false, true })
        _assertAttacksFail (PhXmlSecureStax.newXMLInputFactory (eFlavour, bAllowDoctype), bAllowDoctype);
  }

  @Test
  public void testValidatingStillReadsNothing ()
  {
    final XMLInputFactory aFactory = PhXmlSecureStax.newXMLInputFactory (EParserFlavour.FAST, true);
    aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.TRUE);
    final String sDtd = _parse (aFactory, "<!DOCTYPE a SYSTEM '" + s_sDtdURI + "'><a/>");
    if (!sDtd.startsWith ("error:"))
      fail (sDtd);
  }
}
