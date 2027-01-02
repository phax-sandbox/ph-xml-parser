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

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.Parser;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.XMLReaderAdapter;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The JAXP {@link SAXParser} of ph-xml-parser.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlSAXParser extends SAXParser
{
  /** JAXP 1.2 property: schema language for validation with schema location hints */
  public static final String JAXP_SCHEMA_LANGUAGE = "http://java.sun.com/xml/jaxp/properties/schemaLanguage";
  /** JAXP 1.2 property: schema source */
  public static final String JAXP_SCHEMA_SOURCE = "http://java.sun.com/xml/jaxp/properties/schemaSource";

  private final PhXmlXMLReader m_aReader;
  private final boolean m_bNamespaceAware;
  private final boolean m_bValidating;
  private final Schema m_aSchema;
  private final boolean m_bXIncludeAware;
  // The reader's configuration as newSAXParser created it, for reset
  private final PhXmlXMLReader.Snapshot m_aInitialState;
  private XMLReader m_aEffectiveReader;
  private String m_sSchemaLanguage;
  private Object m_aSchemaSource;

  PhXmlSAXParser (@NonNull final PhXmlXMLReader aReader,
                  final boolean bNamespaceAware,
                  final boolean bValidating,
                  @Nullable final Schema aSchema,
                  final boolean bXIncludeAware)
  {
    m_aReader = aReader;
    m_bNamespaceAware = bNamespaceAware;
    m_bValidating = bValidating;
    m_aSchema = aSchema;
    m_bXIncludeAware = bXIncludeAware;
    m_aInitialState = aReader.internalGetSnapshot ();
    // with a JAXP Schema the application gets the wrapper, whose parse sends the events through the
    // schema's ValidatorHandler
    m_aEffectiveReader = aSchema == null ? aReader : new SchemaValidatingXMLReader (aReader, aSchema);
  }

  @Override
  @Deprecated
  public Parser getParser () throws SAXException
  {
    return new XMLReaderAdapter (getXMLReader ());
  }

  @Override
  public XMLReader getXMLReader ()
  {
    return m_aEffectiveReader;
  }

  @Override
  public boolean isNamespaceAware ()
  {
    return m_bNamespaceAware;
  }

  @Override
  public boolean isValidating ()
  {
    return m_bValidating;
  }

  @Override
  public Schema getSchema ()
  {
    return m_aSchema;
  }

  @Override
  public boolean isXIncludeAware ()
  {
    return m_bXIncludeAware;
  }

  private void _updateHintValidation () throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (XMLConstants.W3C_XML_SCHEMA_NS_URI.equals (m_sSchemaLanguage))
    {
      if (m_aSchema != null)
        throw new SAXNotSupportedException ("The schema language cannot be set when a Schema is set");
      try
      {
        final SchemaFactory aSF = SchemaFactory.newDefaultInstance ();
        final Schema aHintSchema;
        // without a source the schema is taken from the xsi:schemaLocation hints of the document
        if (m_aSchemaSource == null)
          aHintSchema = aSF.newSchema ();
        else
          aHintSchema = aSF.newSchema (JaxpSchemaSourceHelper.getSources (m_aSchemaSource));
        // XSD validation replaces DTD validation
        m_aReader.setFeature ("http://xml.org/sax/features/validation", false);
        m_aEffectiveReader = new SchemaValidatingXMLReader (m_aReader, aHintSchema);
      }
      catch (final SAXException ex)
      {
        throw new SAXNotSupportedException ("Failed to create the schema: " + ex.getMessage ());
      }
    }
    else
    {
      // no schema language (any more): back to DTD validation as configured
      m_aReader.setFeature ("http://xml.org/sax/features/validation", m_bValidating);
      if (m_aSchema == null)
        m_aEffectiveReader = m_aReader;
    }
  }

  @Override
  public void setProperty (final String sName,
                           final Object aValue) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (JAXP_SCHEMA_LANGUAGE.equals (sName))
    {
      if (!m_bValidating)
        throw new SAXNotSupportedException ("The schema language can only be set on a validating parser");

      final String sLanguage = aValue == null ? null : aValue.toString ();
      if (sLanguage != null && !XMLConstants.W3C_XML_SCHEMA_NS_URI.equals (sLanguage))
        throw new SAXNotSupportedException ("Unsupported schema language '" + sLanguage + "'");
      m_sSchemaLanguage = sLanguage;
      _updateHintValidation ();
      return;
    }

    if (JAXP_SCHEMA_SOURCE.equals (sName))
    {
      if (m_sSchemaLanguage == null)
        throw new SAXNotSupportedException ("The schema source requires the schema language to be set first");
      m_aSchemaSource = aValue;
      _updateHintValidation ();
      return;
    }
    m_aEffectiveReader.setProperty (sName, aValue);
  }

  /**
   * Restores the state this parser had when the factory created it: the features and properties of
   * the factory, no handlers, no entity resolver and no error handler, no schema language or
   * source. The reader and its symbol table are kept, so a reset parser is cheaper than a new one.
   */
  @Override
  public void reset ()
  {
    m_aReader.internalRestore (m_aInitialState);
    m_sSchemaLanguage = null;
    m_aSchemaSource = null;
    // a new wrapper, as the old one keeps the handlers set on it
    m_aEffectiveReader = m_aSchema == null ? m_aReader : new SchemaValidatingXMLReader (m_aReader, m_aSchema);
  }

  @Override
  public Object getProperty (final String sName) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (JAXP_SCHEMA_LANGUAGE.equals (sName))
      return m_sSchemaLanguage;
    if (JAXP_SCHEMA_SOURCE.equals (sName))
      return m_aSchemaSource;
    return m_aEffectiveReader.getProperty (sName);
  }
}
