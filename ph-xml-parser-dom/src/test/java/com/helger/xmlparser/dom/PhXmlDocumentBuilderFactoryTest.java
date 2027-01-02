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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.compact.CompactDocument;
import com.helger.xmlparser.dom.fast.FastDocument;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlSAXParser;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Tests of {@link PhXmlDocumentBuilderFactory}: features, attributes and schema settings as the JAXP
 * javadoc of {@link DocumentBuilderFactory} defines them.
 *
 * @author Philip Helger
 */
public final class PhXmlDocumentBuilderFactoryTest
{
  private static final String SAX_NAMESPACES = "http://xml.org/sax/features/namespaces";
  private static final String SAX_VALIDATION = "http://xml.org/sax/features/validation";
  private static final String XSD = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                                    "<xs:element name='a' type='xs:int'/>" +
                                    "</xs:schema>";

  /** Records the errors of a parse; fatal errors are thrown again as SAX requires */
  private static final class ErrorRecorder implements ErrorHandler
  {
    private final List <SAXParseException> m_aErrors = new ArrayList <> ();

    public void warning (final SAXParseException ex)
    {
      // ignored
    }

    public void error (final SAXParseException ex)
    {
      m_aErrors.add (ex);
    }

    public void fatalError (final SAXParseException ex) throws SAXParseException
    {
      throw ex;
    }
  }

  @NonNull
  private static PhXmlDocumentBuilderFactory [] _createFactories ()
  {
    return new PhXmlDocumentBuilderFactory [] { new PhXmlDocumentBuilderFactory (),
                                                new PhXmlCompactDocumentBuilderFactory () };
  }

  @NonNull
  private static Document _parse (@NonNull final DocumentBuilder aDB, @NonNull final String sXml) throws Exception
  {
    return aDB.parse (new InputSource (new NonBlockingStringReader (sXml)));
  }

  @Test
  public void testFlavour () throws Exception
  {
    final PhXmlDocumentBuilderFactory aFast = new PhXmlDocumentBuilderFactory ();
    assertSame (EParserFlavour.FAST, aFast.getFlavour ());
    assertTrue (_parse (aFast.newDocumentBuilder (), "<a/>") instanceof FastDocument);

    final PhXmlDocumentBuilderFactory aCompact = new PhXmlCompactDocumentBuilderFactory ();
    assertSame (EParserFlavour.COMPACT, aCompact.getFlavour ());
    assertTrue (_parse (aCompact.newDocumentBuilder (), "<a/>") instanceof CompactDocument);

    assertSame (EParserFlavour.COMPACT, new PhXmlDocumentBuilderFactory (EParserFlavour.COMPACT).getFlavour ());
  }

  @Test
  public void testNamespaceAndValidationFeatures () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      // The JAXP defaults
      assertFalse (aDBF.isNamespaceAware ());
      assertFalse (aDBF.isValidating ());
      assertFalse (aDBF.getFeature (SAX_NAMESPACES));
      assertFalse (aDBF.getFeature (SAX_VALIDATION));

      // The SAX features and the factory switches are the same setting
      aDBF.setFeature (SAX_NAMESPACES, true);
      assertTrue (aDBF.isNamespaceAware ());
      assertTrue (aDBF.getFeature (SAX_NAMESPACES));
      aDBF.setFeature (SAX_VALIDATION, true);
      assertTrue (aDBF.isValidating ());
      assertTrue (aDBF.getFeature (SAX_VALIDATION));

      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      assertTrue (aDB.isNamespaceAware ());
      assertTrue (aDB.isValidating ());

      aDBF.setNamespaceAware (false);
      aDBF.setValidating (false);
      assertFalse (aDBF.getFeature (SAX_NAMESPACES));
      assertFalse (aDBF.getFeature (SAX_VALIDATION));
      final DocumentBuilder aDB2 = aDBF.newDocumentBuilder ();
      assertFalse (aDB2.isNamespaceAware ());
      assertFalse (aDB2.isValidating ());
    }
  }

  @Test
  public void testOtherFeatures () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      // A feature not set gives the reader's default
      assertFalse (aDBF.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
      assertTrue (aDBF.getFeature (PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD));

      aDBF.setFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE, true);
      assertTrue (aDBF.getFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE));
      aDBF.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, false);
      assertFalse (aDBF.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING));

      // The features set are applied to the builders created
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      aDB.setErrorHandler (new ErrorRecorder ());
      try
      {
        _parse (aDB, "<!DOCTYPE a><a/>");
        fail ("A DOCTYPE must be refused");
      }
      catch (final SAXParseException ex)
      {
        // expected
      }
      assertNotNull (_parse (aDB, "<a/>").getDocumentElement ());
    }
  }

  @Test
  public void testUnknownFeature ()
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      // JAXP: ParserConfigurationException if the factory does not support the feature
      try
      {
        aDBF.setFeature ("urn:unknown-feature", true);
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }
      try
      {
        aDBF.getFeature ("urn:unknown-feature");
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }
      // JAXP contract: NullPointerException for a null name
      try
      {
        aDBF.setFeature (null, true);
        fail ();
      }
      catch (final NullPointerException | ParserConfigurationException ex)
      {
        assertTrue (ex instanceof NullPointerException);
      }
      try
      {
        aDBF.getFeature (null);
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testAttributes () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      // Not set: the default of the reader (the JDK's "all")
      assertEquals ("all", aDBF.getAttribute (XMLConstants.ACCESS_EXTERNAL_DTD));
      aDBF.setAttribute (XMLConstants.ACCESS_EXTERNAL_DTD, "file");
      assertEquals ("file", aDBF.getAttribute (XMLConstants.ACCESS_EXTERNAL_DTD));
      // A new builder is created with the attribute
      assertNotNull (aDBF.newDocumentBuilder ());
      // null removes the attribute again
      aDBF.setAttribute (XMLConstants.ACCESS_EXTERNAL_DTD, null);
      assertEquals ("all", aDBF.getAttribute (XMLConstants.ACCESS_EXTERNAL_DTD));

      // The schema attributes have no default value
      assertNull (aDBF.getAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));
      assertNull (aDBF.getAttribute (PhXmlSAXParser.JAXP_SCHEMA_SOURCE));
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      assertEquals (XMLConstants.W3C_XML_SCHEMA_NS_URI, aDBF.getAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE));

      // JAXP: IllegalArgumentException for an unrecognised attribute
      try
      {
        aDBF.setAttribute ("urn:unknown-attribute", "x");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aDBF.getAttribute ("urn:unknown-attribute");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      // A null name is not recognised either (the JDK throws the same for a value)
      try
      {
        aDBF.setAttribute (null, "x");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aDBF.setAttribute (null, null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aDBF.getAttribute (null);
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    }
  }

  @Test
  public void testSchemaAndXInclude () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      assertNull (aDBF.getSchema ());
      assertFalse (aDBF.isXIncludeAware ());
      final Schema aSchema = SchemaFactory.newDefaultInstance ()
                                          .newSchema (new StreamSource (new NonBlockingStringReader (XSD)));
      aDBF.setSchema (aSchema);
      aDBF.setXIncludeAware (true);
      assertSame (aSchema, aDBF.getSchema ());
      assertTrue (aDBF.isXIncludeAware ());

      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      assertSame (aSchema, aDB.getSchema ());
      assertTrue (aDB.isXIncludeAware ());
    }
  }

  @Test
  public void testSchemaValidation () throws Exception
  {
    final Schema aSchema = SchemaFactory.newDefaultInstance ()
                                        .newSchema (new StreamSource (new NonBlockingStringReader (XSD)));
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      aDBF.setNamespaceAware (true);
      aDBF.setSchema (aSchema);
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      final ErrorRecorder aRecorder = new ErrorRecorder ();
      aDB.setErrorHandler (aRecorder);

      // valid
      assertEquals ("12", _parse (aDB, "<a>12</a>").getDocumentElement ().getTextContent ());
      assertTrue (aRecorder.m_aErrors.isEmpty ());

      // invalid: the error goes to the error handler, the document is still returned
      assertNotNull (_parse (aDB, "<a>x</a>"));
      assertFalse (aRecorder.m_aErrors.isEmpty ());
    }
  }

  @Test
  public void testSchemaLanguageAttribute () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      aDBF.setNamespaceAware (true);
      aDBF.setValidating (true);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_SOURCE,
                         new NonBlockingByteArrayInputStream (XSD.getBytes (StandardCharsets.UTF_8)));
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      // As with the JDK: the builder reports the factory's flag, although it validates by XSD (#7)
      assertTrue (aDB.isValidating ());
      // The builder validates against the XSD, not against a DTD: no "no grammar" error
      final ErrorRecorder aRecorder = new ErrorRecorder ();
      aDB.setErrorHandler (aRecorder);
      assertNotNull (_parse (aDB, "<a>1</a>"));
      assertTrue (aRecorder.m_aErrors.toString (), aRecorder.m_aErrors.isEmpty ());
      assertNotNull (_parse (aDB, "<a>x</a>"));
      assertFalse (aRecorder.m_aErrors.isEmpty ());
    }
  }

  @Test
  public void testSchemaLanguageWithoutSource () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      aDBF.setNamespaceAware (true);
      aDBF.setValidating (true);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      // Without a source the schema comes from the xsi hints of the instance: an instance without
      // hints has no declaration of its root element
      final DocumentBuilder aDB = aDBF.newDocumentBuilder ();
      final ErrorRecorder aRecorder = new ErrorRecorder ();
      aDB.setErrorHandler (aRecorder);
      assertNotNull (_parse (aDB, "<a/>"));
      assertFalse (aRecorder.m_aErrors.isEmpty ());
    }
  }

  @Test
  public void testSchemaLanguageErrors () throws Exception
  {
    for (final PhXmlDocumentBuilderFactory aDBF : _createFactories ())
    {
      // Only W3C XML Schema is a supported schema language
      aDBF.setValidating (true);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, "urn:unknown-schema-language");
      try
      {
        aDBF.newDocumentBuilder ();
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }

      // Not validating: the schema language is ignored
      aDBF.setValidating (false);
      assertNotNull (aDBF.newDocumentBuilder ());

      // JAXP: the schema language attribute and a Schema cannot be combined
      aDBF.setValidating (true);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE, XMLConstants.W3C_XML_SCHEMA_NS_URI);
      aDBF.setSchema (SchemaFactory.newDefaultInstance ().newSchema (new StreamSource (new NonBlockingStringReader (XSD))));
      try
      {
        aDBF.newDocumentBuilder ();
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }

      // A schema source that is no schema
      aDBF.setSchema (null);
      aDBF.setAttribute (PhXmlSAXParser.JAXP_SCHEMA_SOURCE,
                         new NonBlockingByteArrayInputStream ("<no-schema/>".getBytes (StandardCharsets.UTF_8)));
      try
      {
        aDBF.newDocumentBuilder ();
        fail ();
      }
      catch (final ParserConfigurationException ex)
      {
        // expected
      }
    }
  }
}
