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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xml.sax.InputSource;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link PhXmlSAXParser}, in particular the JAXP 1.2 properties schemaLanguage and
 * schemaSource, and of {@link JaxpSchemaSourceHelper}.
 *
 * @author Philip Helger
 */
public final class PhXmlSAXParserTest
{
  private static final String XSD_A = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                                      "<xs:element name='root'><xs:complexType><xs:sequence><xs:element name='n' type='xs:int'/></xs:sequence></xs:complexType></xs:element>" +
                                      "</xs:schema>";
  private static final String XSD_B = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:b'>" +
                                      "<xs:element name='b' type='xs:int'/>" +
                                      "</xs:schema>";
  private static final String VALID_A = "<root><n>42</n></root>";
  private static final String INVALID_A = "<root><n>abc</n></root>";
  private static final String VALID_B = "<b xmlns='urn:b'>1</b>";
  private static final String INVALID_B = "<b xmlns='urn:b'>x</b>";

  @Rule
  public final TemporaryFolder m_aTmp = new TemporaryFolder ();

  @NonNull
  private File _file (@NonNull final String sName, @NonNull final String sContent) throws Exception
  {
    final File aFile = m_aTmp.newFile (sName);
    Files.writeString (aFile.toPath (), sContent, StandardCharsets.UTF_8);
    return aFile;
  }

  @NonNull
  private static SAXParser _validatingParser (final boolean bNamespaceAware) throws Exception
  {
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setNamespaceAware (bNamespaceAware);
    aSPF.setValidating (true);
    return aSPF.newSAXParser ();
  }

  @NonNull
  private static List <String> _errors (@NonNull final SAXParser aParser, @NonNull final String sXml) throws Exception
  {
    final List <String> ret = new ArrayList <> ();
    aParser.parse (new InputSource (new NonBlockingStringReader (sXml)), new DefaultHandler2 ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        ret.add (ex.getMessage ());
      }
    });
    return ret;
  }

  private static void _assertValidates (@NonNull final SAXParser aParser,
                                        @NonNull final String sValid,
                                        @NonNull final String sInvalid) throws Exception
  {
    final List <String> aErrors = _errors (aParser, sValid);
    assertEquals (aErrors.toString (), 0, aErrors.size ());
    assertTrue (_errors (aParser, sInvalid).size () > 0);
  }

  @Test
  public void testSchemaSourceTypes () throws Exception
  {
    final File aFile = _file ("a.xsd", XSD_A);
    final byte [] aBytes = XSD_A.getBytes (StandardCharsets.UTF_8);
    final InputSource aByteSource = new InputSource (new NonBlockingByteArrayInputStream (aBytes));
    final InputSource aCharSource = new InputSource (new NonBlockingStringReader (XSD_A));
    final InputSource aSystemIDSource = new InputSource (aFile.toURI ().toString ());
    try (final FileInputStream aFIS = new FileInputStream (aFile))
    {
      for (final Object aSource : new Object [] { aFile.toURI ().toString (),
                                                  aFile,
                                                  aFIS,
                                                  new NonBlockingByteArrayInputStream (aBytes),
                                                  aByteSource,
                                                  aCharSource,
                                                  aSystemIDSource,
                                                  new Object [] { aFile },
                                                  new String [] { aFile.toURI ().toString () } })
        for (final boolean bNamespaceAware : new boolean [] { true, false })
        {
          // stream based sources can only be read once
          if (!bNamespaceAware &&
              (aSource == aFIS || aSource instanceof NonBlockingByteArrayInputStream || aSource == aByteSource || aSource == aCharSource))
            continue;
          final SAXParser aParser = _validatingParser (bNamespaceAware);
          aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
          aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, aSource);
          assertEquals (XMLConstants.W3C_XML_SCHEMA_NS_URI, aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));
          assertSame (aSource, aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE));
          assertTrue (aParser.getXMLReader () instanceof SchemaValidatingXMLReader);
          _assertValidates (aParser, VALID_A, INVALID_A);
        }
    }
  }

  @Test
  public void testSeveralSchemaSources () throws Exception
  {
    final File aFileA = _file ("a.xsd", XSD_A);
    final File aFileB = _file ("b.xsd", XSD_B);
    final SAXParser aParser = _validatingParser (true);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, new Object [] { aFileA, aFileB.toURI ().toString () });
    _assertValidates (aParser, VALID_A, INVALID_A);
    _assertValidates (aParser, VALID_B, INVALID_B);
  }

  @Test
  public void testSchemaLocationHints () throws Exception
  {
    final File aFile = _file ("a.xsd", XSD_A);
    final SAXParser aParser = _validatingParser (true);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
    assertNull (aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE));
    final String sHint = " xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' xsi:noNamespaceSchemaLocation='" +
                         aFile.toURI () +
                         "'";
    _assertValidates (aParser, VALID_A.replace ("<root>", "<root" + sHint + ">"), INVALID_A.replace ("<root>", "<root" + sHint + ">"));
  }

  @Test
  public void testXsdReplacesDtdValidation () throws Exception
  {
    final SAXParser aParser = _validatingParser (true);
    // DTD validation: the DOCTYPE does not match
    final String sXml = "<!DOCTYPE root [<!ELEMENT root EMPTY>]>" + VALID_A;
    assertTrue (_errors (aParser, sXml).size () > 0);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, new InputSource (new NonBlockingStringReader (XSD_A)));
    final List <String> aErrors = _errors (aParser, sXml);
    assertEquals (aErrors.toString (), 0, aErrors.size ());
  }

  @Test
  public void testResetSchemaLanguageRestoresDtdValidation () throws Exception
  {
    final SAXParser aParser = _validatingParser (true);
    final String sXml = "<!DOCTYPE root [<!ELEMENT root EMPTY>]>" + VALID_A;
    final int nDtdErrors = _errors (aParser, sXml).size ();
    assertTrue (nDtdErrors > 0);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, null);
    assertNull (aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));
    assertTrue (aParser.getXMLReader () instanceof PhXmlXMLReader);
    assertEquals (nDtdErrors, _errors (aParser, sXml).size ());
  }

  @Test
  public void testPropertyErrors () throws Exception
  {
    // not validating
    final SAXParser aNonValidating = new PhXmlSAXParserFactory ().newSAXParser ();
    try
    {
      aNonValidating.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }

    // unsupported language: rejected, the previous value stays
    final SAXParser aValidating = _validatingParser (true);
    try
    {
      aValidating.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.RELAXNG_NS_URI);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
    assertNull (aValidating.getProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));

    // source before language
    try
    {
      _validatingParser (true).setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, XSD_A);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }

    // unsupported source types
    for (final Object aSource : new Object [] { Integer.valueOf (1), new Object [] { "a.xsd", Integer.valueOf (1) }, new Object [] { null } })
    {
      final SAXParser aParser = _validatingParser (true);
      aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      try
      {
        aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, aSource);
        fail ();
      }
      catch (final SAXNotSupportedException ex)
      {
        // expected
      }
    }

    // an invalid schema
    final SAXParser aParser = _validatingParser (true);
    aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try
    {
      aParser.setProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE, new InputSource (new NonBlockingStringReader ("<no-schema/>")));
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }

    // a Schema is set already
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setNamespaceAware (true);
    aSPF.setValidating (true);
    aSPF.setSchema (SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (XSD_A))));
    try
    {
      aSPF.newSAXParser ().setProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      // expected
    }
  }

  @Test
  public void testOtherPropertiesGoToTheReader () throws Exception
  {
    final SAXParser aParser = new PhXmlSAXParserFactory ().newSAXParser ();
    aParser.setProperty ("jdk.xml.entityExpansionLimit", "7");
    assertEquals (Integer.valueOf (7), aParser.getProperty ("jdk.xml.entityExpansionLimit"));
    assertEquals (Integer.valueOf (7), aParser.getXMLReader ().getProperty ("jdk.xml.entityExpansionLimit"));
    assertNull (aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));
    assertNull (aParser.getProperty (PhXmlSAXParser.JAXP_SCHEMA_SOURCE));
  }

  @Test
  public void testSchemaSourceHelper () throws Exception
  {
    final File aFile = _file ("a.xsd", XSD_A);
    Source [] aSources = JaxpSchemaSourceHelper.getSources ("http://example.org/a.xsd");
    assertEquals (1, aSources.length);
    assertEquals ("http://example.org/a.xsd", aSources[0].getSystemId ());

    aSources = JaxpSchemaSourceHelper.getSources (aFile);
    assertEquals (aFile.toURI ().toString (), aSources[0].getSystemId ());

    final NonBlockingByteArrayInputStream aIS = new NonBlockingByteArrayInputStream (new byte [0]);
    aSources = JaxpSchemaSourceHelper.getSources (aIS);
    assertSame (aIS, ((StreamSource) aSources[0]).getInputStream ());

    final InputSource aByteSource = new InputSource (aIS);
    aByteSource.setSystemId ("urn:x");
    aSources = JaxpSchemaSourceHelper.getSources (aByteSource);
    assertSame (aIS, ((StreamSource) aSources[0]).getInputStream ());
    assertEquals ("urn:x", aSources[0].getSystemId ());

    final NonBlockingStringReader aReader = new NonBlockingStringReader ("");
    aSources = JaxpSchemaSourceHelper.getSources (new InputSource (aReader));
    assertSame (aReader, ((StreamSource) aSources[0]).getReader ());
    assertNull (aSources[0].getSystemId ());

    aSources = JaxpSchemaSourceHelper.getSources (new Object [] { "urn:a", aFile, aIS });
    assertEquals (3, aSources.length);
    assertEquals ("urn:a", aSources[0].getSystemId ());
    assertSame (aIS, ((StreamSource) aSources[2]).getInputStream ());

    assertEquals (0, JaxpSchemaSourceHelper.getSources (new Object [0]).length);
    try
    {
      JaxpSchemaSourceHelper.getSources (new StringBuilder ("a.xsd"));
      fail ();
    }
    catch (final SAXNotSupportedException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("java.lang.StringBuilder"));
    }
  }

  @Test
  public void testParseWithSchemaFromFactory () throws Exception
  {
    final Schema aSchema = SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (XSD_A)));
    final PhXmlSAXParserFactory aSPF = new PhXmlSAXParserFactory ();
    aSPF.setSchema (aSchema);
    // neither namespace aware nor validating: the schema validates anyway
    final SAXParser aParser = aSPF.newSAXParser ();
    _assertValidates (aParser, VALID_A, INVALID_A);
  }
}
