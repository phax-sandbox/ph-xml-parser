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

import java.util.LinkedHashMap;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.sax.JaxpSchemaSourceHelper;
import com.helger.xmlparser.sax.PhXmlSAXParser;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * The JAXP {@link DocumentBuilderFactory} of ph-xml-parser. The no-argument constructor creates the
 * fast flavour (mutable DOM); {@link PhXmlCompactDocumentBuilderFactory} creates the compact
 * flavour (read-only DOM). Features and attributes are those of {@link PhXmlXMLReader} (SAX
 * features, secure processing, the Apache features disallow-doctype-decl and load-external-dtd, the
 * JAXP access properties and JDK limits) plus the JAXP 1.2 schema language and source attributes.
 *
 * @author Philip Helger
 */
@NotThreadSafe
@IsSPIImplementation
public class PhXmlDocumentBuilderFactory extends DocumentBuilderFactory
{
  private final EParserFlavour m_eFlavour;
  private final Map <String, Boolean> m_aFeatures = new LinkedHashMap <> ();
  private final Map <String, Object> m_aAttributes = new LinkedHashMap <> ();
  private Schema m_aSchema;
  private boolean m_bXIncludeAware;

  /**
   * Constructor for the fast flavour.
   */
  public PhXmlDocumentBuilderFactory ()
  {
    this (EParserFlavour.FAST);
  }

  /**
   * Constructor.
   *
   * @param eFlavour
   *        The parser flavour used for the created document builders. May not be <code>null</code>.
   */
  public PhXmlDocumentBuilderFactory (@NonNull final EParserFlavour eFlavour)
  {
    m_eFlavour = eFlavour;
  }

  /**
   * @return The parser flavour passed in the constructor. Never <code>null</code>.
   */
  @NonNull
  public final EParserFlavour getFlavour ()
  {
    return m_eFlavour;
  }

  @NonNull
  private PhXmlXMLReader _createConfiguredReader () throws SAXNotRecognizedException, SAXNotSupportedException
  {
    // The reader turns the features and attributes into XmlParserSettings, exactly as for SAX; the
    // schema attributes are no reader properties and are handled in newDocumentBuilder
    final PhXmlXMLReader aReader = new PhXmlXMLReader (m_eFlavour);
    for (final Map.Entry <String, Boolean> aEntry : m_aFeatures.entrySet ())
      aReader.setFeature (aEntry.getKey (), aEntry.getValue ().booleanValue ());

    for (final Map.Entry <String, Object> aEntry : m_aAttributes.entrySet ())
      if (!aEntry.getKey ().equals (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE) &&
          !aEntry.getKey ().equals (PhXmlSAXParser.JAXP_SCHEMA_SOURCE))
        aReader.setProperty (aEntry.getKey (), aEntry.getValue ());
    return aReader;
  }

  @Override
  public DocumentBuilder newDocumentBuilder () throws ParserConfigurationException
  {
    try
    {
      final XmlParserSettings aSettings = _createConfiguredReader ().getSettings ().clone ();
      // The DOM needs the namespace declarations as Attr nodes in the xmlns namespace, the internal
      // subset text for DocumentType, entity boundaries only for EntityReference nodes (never for
      // the predefined entities) and CDATA boundaries only if CDATA sections are kept as nodes
      aSettings.setNamespaceAware (isNamespaceAware ())
               .setValidating (isValidating ())
               .setReportNamespaceAttributes (true)
               .setXmlnsURIs (true)
               .setKeepInternalSubset (true)
               .setReportEntityBoundaries (!isExpandEntityReferences ())
               .setReportPredefinedEntities (false)
               .setReportCDataBoundaries (!isCoalescing ());
      if (m_bXIncludeAware)
        aSettings.setXIncludeAware (true);
      final DomBuildOptions aOptions = new DomBuildOptions ().setNamespaceAware (isNamespaceAware ())
                                                             .setIgnoringElementContentWhitespace (isIgnoringElementContentWhitespace ())
                                                             .setExpandEntityReferences (isExpandEntityReferences ())
                                                             .setIgnoringComments (isIgnoringComments ())
                                                             .setCoalescing (isCoalescing ());
      Schema aSchema = m_aSchema;
      final Object aLanguage = m_aAttributes.get (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE);
      if (aLanguage != null && isValidating ())
      {
        if (!XMLConstants.W3C_XML_SCHEMA_NS_URI.equals (aLanguage))
          throw new ParserConfigurationException ("Unsupported schema language '" + aLanguage + "'");

        if (aSchema != null)
          throw new ParserConfigurationException ("The schema language attribute cannot be combined with a Schema");

        final SchemaFactory aSF = SchemaFactory.newDefaultInstance ();
        final Object aSource = m_aAttributes.get (PhXmlSAXParser.JAXP_SCHEMA_SOURCE);
        aSchema = aSource == null ? aSF.newSchema () : aSF.newSchema (JaxpSchemaSourceHelper.getSources (aSource));
        // XSD validation replaces DTD validation
        aSettings.setValidating (false);
      }
      return new PhXmlDocumentBuilder (m_eFlavour, aSettings, aOptions, aSchema, m_bXIncludeAware, isValidating ());
    }
    catch (final SAXException ex)
    {
      throw new ParserConfigurationException (ex.getMessage ());
    }
  }

  @Override
  public void setAttribute (@NonNull final String sName, final Object aValue)
  {
    if (sName == null)
      throw new IllegalArgumentException ("The attribute name may not be null");

    // Tried on a throw-away reader, so that an unsupported attribute or value fails here and not
    // only in newDocumentBuilder
    if (!sName.equals (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE) && !sName.equals (PhXmlSAXParser.JAXP_SCHEMA_SOURCE))
      try
      {
        new PhXmlXMLReader (m_eFlavour).setProperty (sName, aValue);
      }
      catch (final SAXException ex)
      {
        throw new IllegalArgumentException ("Unsupported attribute '" + sName + "': " + ex.getMessage ());
      }

    if (aValue == null)
      m_aAttributes.remove (sName);
    else
      m_aAttributes.put (sName, aValue);
  }

  @Override
  public Object getAttribute (final String sName)
  {
    if (sName == null)
      throw new IllegalArgumentException ("The attribute name may not be null");

    if (m_aAttributes.containsKey (sName))
      return m_aAttributes.get (sName);

    if (sName.equals (PhXmlSAXParser.JAXP_SCHEMA_LANGUAGE) || sName.equals (PhXmlSAXParser.JAXP_SCHEMA_SOURCE))
      return null;

    // Not set: the reader's default value
    try
    {
      return new PhXmlXMLReader (m_eFlavour).getProperty (sName);
    }
    catch (final SAXException ex)
    {
      throw new IllegalArgumentException ("Unsupported attribute '" + sName + "': " + ex.getMessage ());
    }
  }

  @Override
  public void setFeature (@NonNull final String sName, final boolean bValue) throws ParserConfigurationException
  {
    // required by the JAXP contract of DocumentBuilderFactory.setFeature
    if (sName == null)
      throw new NullPointerException ("Feature name");

    try
    {
      new PhXmlXMLReader (m_eFlavour).setFeature (sName, bValue);
    }
    catch (final SAXException ex)
    {
      throw new ParserConfigurationException ("Unsupported feature '" + sName + "': " + ex.getMessage ());
    }

    // The SAX namespaces and validation features are the factory's own switches, so that
    // setNamespaceAware/setValidating and the features cannot disagree
    if ("http://xml.org/sax/features/namespaces".equals (sName))
      setNamespaceAware (bValue);
    else
      if ("http://xml.org/sax/features/validation".equals (sName))
        setValidating (bValue);
      else
        m_aFeatures.put (sName, Boolean.valueOf (bValue));
  }

  @Override
  public boolean getFeature (@NonNull final String sName) throws ParserConfigurationException
  {
    if (sName == null)
      throw new ParserConfigurationException ("The feature name may not be null");

    if ("http://xml.org/sax/features/namespaces".equals (sName))
      return isNamespaceAware ();

    if ("http://xml.org/sax/features/validation".equals (sName))
      return isValidating ();

    final Boolean aValue = m_aFeatures.get (sName);
    if (aValue != null)
      return aValue.booleanValue ();

    try
    {
      return new PhXmlXMLReader (m_eFlavour).getFeature (sName);
    }
    catch (final SAXException ex)
    {
      throw new ParserConfigurationException ("Unsupported feature '" + sName + "': " + ex.getMessage ());
    }
  }

  @Override
  public Schema getSchema ()
  {
    return m_aSchema;
  }

  @Override
  public void setSchema (final Schema aSchema)
  {
    m_aSchema = aSchema;
  }

  @Override
  public boolean isXIncludeAware ()
  {
    return m_bXIncludeAware;
  }

  @Override
  public void setXIncludeAware (final boolean bState)
  {
    m_bXIncludeAware = bState;
  }
}
