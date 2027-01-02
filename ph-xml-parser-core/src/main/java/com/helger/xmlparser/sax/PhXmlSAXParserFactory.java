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

import java.util.LinkedHashMap;
import java.util.Map;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.validation.Schema;

import org.jspecify.annotations.NonNull;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * The JAXP {@link SAXParserFactory} of ph-xml-parser. The no-argument constructor creates the fast flavour;
 * {@link PhXmlCompactSAXParserFactory} creates the compact one.
 *
 * @author Philip Helger
 */
@NotThreadSafe
@IsSPIImplementation
public class PhXmlSAXParserFactory extends SAXParserFactory
{
  private final EParserFlavour m_eFlavour;
  // in the order of setting, so that they are applied to each new reader in the same order
  private final Map <String, Boolean> m_aFeatures = new LinkedHashMap <> ();
  private Schema m_aSchema;
  private boolean m_bXIncludeAware;

  /**
   * Constructor creating a factory for parsers of the {@link EParserFlavour#FAST fast} flavour.
   */
  public PhXmlSAXParserFactory ()
  {
    this (EParserFlavour.FAST);
  }

  /**
   * Constructor.
   *
   * @param eFlavour
   *        The flavour of the parsers this factory creates. May not be <code>null</code>.
   */
  public PhXmlSAXParserFactory (@NonNull final EParserFlavour eFlavour)
  {
    m_eFlavour = eFlavour;
  }

  /**
   * @return The flavour of the parsers this factory creates
   */
  @NonNull
  public final EParserFlavour getFlavour ()
  {
    return m_eFlavour;
  }

  @NonNull
  private PhXmlXMLReader _createReader () throws SAXNotRecognizedException, SAXNotSupportedException
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (m_eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/namespaces", isNamespaceAware ());
    aReader.setFeature ("http://xml.org/sax/features/namespace-prefixes", !isNamespaceAware ());
    aReader.setFeature ("http://xml.org/sax/features/validation", isValidating ());
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE, m_bXIncludeAware);
    // explicitly set features come last, so they override the defaults derived above
    for (final Map.Entry <String, Boolean> aEntry : m_aFeatures.entrySet ())
      aReader.setFeature (aEntry.getKey (), aEntry.getValue ().booleanValue ());
    return aReader;
  }

  @Override
  public SAXParser newSAXParser () throws ParserConfigurationException
  {
    try
    {
      return new PhXmlSAXParser (_createReader (), isNamespaceAware (), isValidating (), m_aSchema, m_bXIncludeAware);
    }
    catch (final SAXNotRecognizedException | SAXNotSupportedException ex)
    {
      throw new ParserConfigurationException (ex.getMessage ());
    }
  }

  @Override
  public void setFeature (final String sName, final boolean bValue) throws ParserConfigurationException,
                                                                    SAXNotRecognizedException,
                                                                    SAXNotSupportedException
  {
    // required by the JAXP contract of SAXParserFactory.setFeature
    if (sName == null)
      throw new NullPointerException ("Feature name");
    // check that the reader accepts it
    new PhXmlXMLReader (m_eFlavour).setFeature (sName, bValue);
    // these two are JAXP factory settings of their own and must stay in sync with them
    if ("http://xml.org/sax/features/namespaces".equals (sName))
      setNamespaceAware (bValue);
    else
      if ("http://xml.org/sax/features/validation".equals (sName))
        setValidating (bValue);
      else
        m_aFeatures.put (sName, Boolean.valueOf (bValue));
  }

  @Override
  public boolean getFeature (final String sName) throws ParserConfigurationException,
                                                 SAXNotRecognizedException,
                                                 SAXNotSupportedException
  {
    if (sName == null)
      throw new SAXNotRecognizedException ("The feature name may not be null");
    final Boolean aValue = m_aFeatures.get (sName);
    if (aValue != null)
      return aValue.booleanValue ();
    return _createReader ().getFeature (sName);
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
