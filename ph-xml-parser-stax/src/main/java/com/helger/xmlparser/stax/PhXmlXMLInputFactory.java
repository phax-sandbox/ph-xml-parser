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

import java.io.FilterInputStream;
import java.io.FilterReader;
import java.io.InputStream;
import java.io.Reader;

import javax.xml.XMLConstants;
import javax.xml.stream.EventFilter;
import javax.xml.stream.StreamFilter;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLReporter;
import javax.xml.stream.XMLResolver;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.XMLEventAllocator;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * The StAX {@link XMLInputFactory} of ph-xml-parser. The no-argument constructor creates the fast
 * flavour; {@link PhXmlCompactXMLInputFactory} creates the compact one.
 * <p>
 * Supported properties: all standard ones ({@link #IS_VALIDATING} is DTD validation, with validity
 * errors going to the {@link XMLReporter}), the JDK properties
 * {@value #PROPERTY_REPORT_CDATA_EVENT} and {@value #PROPERTY_IGNORE_EXTERNAL_DTD}, the SAX feature
 * {@value #PROPERTY_EXTERNAL_PARAMETER_ENTITIES} as a boolean property,
 * {@link XMLConstants#ACCESS_EXTERNAL_DTD}, the JDK limit properties (<code>jdk.xml.*</code> and
 * their Oracle names, as for the SAX reader), {@value PhXmlXMLReader#PROPERTY_FLAVOUR} and
 * {@value PhXmlXMLReader#PROPERTY_NAME_RULES} and the SAX feature
 * {@value PhXmlXMLReader#FEATURE_XML11} as a boolean property (XML 1.1 support, default on).
 * Boolean properties also accept the strings "true" and "false".
 * <p>
 * Each reader gets a copy of the configuration when it is created. Streams and readers given by the
 * caller are never closed by the reader (as the StAX javadoc of {@link XMLStreamReader#close()}
 * says); what the reader opens itself from a system ID is closed at the end of the document, on an
 * error and on {@link XMLStreamReader#close()}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
@IsSPIImplementation
public class PhXmlXMLInputFactory extends XMLInputFactory
{
  /** JDK property: CDATA sections are reported as CDATA events instead of CHARACTERS */
  public static final String PROPERTY_REPORT_CDATA_EVENT = "http://java.sun.com/xml/stream/properties/report-cdata-event";
  /**
   * JDK property: the external DTD subset is not read (unless validating). As with the JDK,
   * external parameter entities are still read; {@link #PROPERTY_EXTERNAL_PARAMETER_ENTITIES}
   * switches them off.
   *
   * @since 0.9.1
   */
  public static final String PROPERTY_IGNORE_EXTERNAL_DTD = "http://java.sun.com/xml/stream/properties/ignore-external-dtd";
  /**
   * The SAX feature as a boolean property: external parameter entities (and the external DTD subset
   * when it is read) are read (default <code>true</code>); with <code>false</code> and not
   * validating, declarations after an unread parameter entity reference are not processed (XML 1.0
   * section 5.1).
   *
   * @since 0.9.1
   */
  public static final String PROPERTY_EXTERNAL_PARAMETER_ENTITIES = "http://xml.org/sax/features/external-parameter-entities";

  private static final String JDK_PROPERTY_PREFIX = "jdk.xml.";
  private static final String ORACLE_PROPERTY_PREFIX = "http://www.oracle.com/xml/jaxp/properties/";

  private boolean m_bNamespaceAware = true;
  private boolean m_bValidating = false;
  private boolean m_bCoalescing = false;
  private boolean m_bReplacingEntityReferences = true;
  private boolean m_bSupportingExternalEntities = true;
  private boolean m_bSupportDtd = true;
  private boolean m_bReportCDataEvent = false;
  private boolean m_bIgnoreExternalDtd = false;
  private boolean m_bExternalParameterEntities = true;
  private XMLReporter m_aReporter;
  private XMLResolver m_aResolver;
  private XMLEventAllocator m_aAllocator;
  // holds the settings that the SAX reader maps from the same property names (flavour, external
  // access, JDK limits), so that both APIs accept exactly the same values
  private final PhXmlXMLReader m_aPropertySink;
  // created on demand from the properties and dropped on every change; it keeps the idle scanners
  // that the readers reuse, so readers of one configuration share them
  private volatile StaxReaderConfig m_aConfig;

  /**
   * Never closes the stream of the caller.
   */
  @NotThreadSafe
  private static final class NonClosingInputStream extends FilterInputStream
  {
    NonClosingInputStream (@NonNull @WillNotClose final InputStream aIS)
    {
      super (aIS);
    }

    @Override
    public void close ()
    {
      // the caller's stream stays open
    }
  }

  /**
   * Never closes the reader of the caller.
   */
  @NotThreadSafe
  private static final class NonClosingReader extends FilterReader
  {
    NonClosingReader (@NonNull @WillNotClose final Reader aReader)
    {
      super (aReader);
    }

    @Override
    public void close ()
    {
      // the caller's reader stays open
    }
  }

  /**
   * Constructor creating a factory for readers of the {@link EParserFlavour#FAST fast} flavour.
   */
  public PhXmlXMLInputFactory ()
  {
    this (EParserFlavour.FAST);
  }

  /**
   * Constructor.
   *
   * @param eFlavour
   *        The flavour of the readers this factory creates. May not be <code>null</code>.
   */
  public PhXmlXMLInputFactory (@NonNull final EParserFlavour eFlavour)
  {
    m_aPropertySink = new PhXmlXMLReader (eFlavour);
  }

  /**
   * @return The flavour of the readers this factory creates
   */
  @NonNull
  public EParserFlavour getFlavour ()
  {
    return m_aPropertySink.getSettings ().getFlavour ();
  }

  private static boolean _toBoolean (@NonNull final String sName, @Nullable final Object aValue)
  {
    if (aValue instanceof final Boolean aBool)
      return aBool.booleanValue ();

    if (aValue instanceof final String sValue)
    {
      if ("true".equalsIgnoreCase (sValue))
        return true;
      if ("false".equalsIgnoreCase (sValue))
        return false;
    }

    throw new IllegalArgumentException ("Property '" + sName + "' requires a boolean value, not '" + aValue + "'");
  }

  /**
   * @param sName
   *        A property name. May not be <code>null</code>.
   * @return <code>true</code> if the property is one of those the SAX reader maps (flavour, name
   *         rules, external DTD access, JDK limits)
   */
  private static boolean _isSinkProperty (@NonNull final String sName)
  {
    return sName.equals (PhXmlXMLReader.PROPERTY_FLAVOUR) ||
           sName.equals (PhXmlXMLReader.PROPERTY_NAME_RULES) ||
           sName.equals (XMLConstants.ACCESS_EXTERNAL_DTD) ||
           sName.startsWith (JDK_PROPERTY_PREFIX) ||
           sName.startsWith (ORACLE_PROPERTY_PREFIX);
  }

  @NonNull
  private static IllegalArgumentException _notSupported (@NonNull final String sName)
  {
    return new IllegalArgumentException ("Property '" + sName + "' is not supported");
  }

  @Override
  public boolean isPropertySupported (@Nullable final String sName)
  {
    if (sName == null)
      return false;

    switch (sName)
    {
      case IS_NAMESPACE_AWARE:
      case IS_VALIDATING:
      case IS_COALESCING:
      case IS_REPLACING_ENTITY_REFERENCES:
      case IS_SUPPORTING_EXTERNAL_ENTITIES:
      case SUPPORT_DTD:
      case REPORTER:
      case RESOLVER:
      case ALLOCATOR:
      case PROPERTY_REPORT_CDATA_EVENT:
      case PROPERTY_IGNORE_EXTERNAL_DTD:
      case PROPERTY_EXTERNAL_PARAMETER_ENTITIES:
      case PhXmlXMLReader.FEATURE_XML11:
        return true;
      default:
        if (!_isSinkProperty (sName))
          return false;
        try
        {
          m_aPropertySink.getProperty (sName);
          return true;
        }
        catch (final SAXNotRecognizedException | SAXNotSupportedException ex)
        {
          return false;
        }
    }
  }

  @Override
  @Nullable
  public Object getProperty (@NonNull final String sName)
  {
    if (sName == null)
      throw new IllegalArgumentException ("The property name must not be null");

    switch (sName)
    {
      case IS_NAMESPACE_AWARE:
        return Boolean.valueOf (m_bNamespaceAware);
      case IS_VALIDATING:
        return Boolean.valueOf (m_bValidating);
      case IS_COALESCING:
        return Boolean.valueOf (m_bCoalescing);
      case IS_REPLACING_ENTITY_REFERENCES:
        return Boolean.valueOf (m_bReplacingEntityReferences);
      case IS_SUPPORTING_EXTERNAL_ENTITIES:
        return Boolean.valueOf (m_bSupportingExternalEntities);
      case SUPPORT_DTD:
        return Boolean.valueOf (m_bSupportDtd);
      case REPORTER:
        return m_aReporter;
      case RESOLVER:
        return m_aResolver;
      case ALLOCATOR:
        return m_aAllocator;
      case PROPERTY_REPORT_CDATA_EVENT:
        return Boolean.valueOf (m_bReportCDataEvent);
      case PROPERTY_IGNORE_EXTERNAL_DTD:
        return Boolean.valueOf (m_bIgnoreExternalDtd);
      case PROPERTY_EXTERNAL_PARAMETER_ENTITIES:
        return Boolean.valueOf (m_bExternalParameterEntities);
      case PhXmlXMLReader.FEATURE_XML11:
        return Boolean.valueOf (m_aPropertySink.getSettings ().isXml11Enabled ());
      default:
        if (_isSinkProperty (sName))
          try
          {
            return m_aPropertySink.getProperty (sName);
          }
          catch (final SAXNotRecognizedException | SAXNotSupportedException ex)
          {
            // not one of the names the SAX reader knows
          }
        throw _notSupported (sName);
    }
  }

  @Override
  public void setProperty (@NonNull final String sName, final Object aValue)
  {
    if (sName == null)
      throw new IllegalArgumentException ("The property name must not be null");

    m_aConfig = null;
    switch (sName)
    {
      case IS_NAMESPACE_AWARE:
        m_bNamespaceAware = _toBoolean (sName, aValue);
        break;
      case IS_VALIDATING:
        m_bValidating = _toBoolean (sName, aValue);
        break;
      case IS_COALESCING:
        m_bCoalescing = _toBoolean (sName, aValue);
        break;
      case IS_REPLACING_ENTITY_REFERENCES:
        m_bReplacingEntityReferences = _toBoolean (sName, aValue);
        break;
      case IS_SUPPORTING_EXTERNAL_ENTITIES:
        m_bSupportingExternalEntities = _toBoolean (sName, aValue);
        break;
      case SUPPORT_DTD:
        m_bSupportDtd = _toBoolean (sName, aValue);
        break;
      case PROPERTY_REPORT_CDATA_EVENT:
        m_bReportCDataEvent = _toBoolean (sName, aValue);
        break;
      case PROPERTY_IGNORE_EXTERNAL_DTD:
        m_bIgnoreExternalDtd = _toBoolean (sName, aValue);
        break;
      case PROPERTY_EXTERNAL_PARAMETER_ENTITIES:
        m_bExternalParameterEntities = _toBoolean (sName, aValue);
        break;
      case PhXmlXMLReader.FEATURE_XML11:
        m_aPropertySink.getSettings ().setXml11Enabled (_toBoolean (sName, aValue));
        break;
      case REPORTER:
        if (aValue != null && !(aValue instanceof XMLReporter))
          throw new IllegalArgumentException ("The reporter must implement XMLReporter");
        m_aReporter = (XMLReporter) aValue;
        break;
      case RESOLVER:
        if (aValue != null && !(aValue instanceof XMLResolver))
          throw new IllegalArgumentException ("The resolver must implement XMLResolver");
        m_aResolver = (XMLResolver) aValue;
        break;
      case ALLOCATOR:
        if (aValue != null && !(aValue instanceof XMLEventAllocator))
          throw new IllegalArgumentException ("The allocator must implement XMLEventAllocator");
        m_aAllocator = (XMLEventAllocator) aValue;
        break;
      default:
        if (!_isSinkProperty (sName))
          throw _notSupported (sName);
        try
        {
          m_aPropertySink.setProperty (sName, aValue);
        }
        catch (final SAXNotRecognizedException ex)
        {
          throw _notSupported (sName);
        }
        catch (final SAXNotSupportedException ex)
        {
          throw new IllegalArgumentException (ex.getMessage (), ex);
        }
    }
  }

  @Override
  @Nullable
  public XMLReporter getXMLReporter ()
  {
    return m_aReporter;
  }

  @Override
  public void setXMLReporter (@Nullable final XMLReporter aReporter)
  {
    m_aConfig = null;
    m_aReporter = aReporter;
  }

  @Override
  @Nullable
  public XMLResolver getXMLResolver ()
  {
    return m_aResolver;
  }

  @Override
  public void setXMLResolver (@Nullable final XMLResolver aResolver)
  {
    m_aConfig = null;
    m_aResolver = aResolver;
  }

  @Override
  @Nullable
  public XMLEventAllocator getEventAllocator ()
  {
    return m_aAllocator;
  }

  @Override
  public void setEventAllocator (@Nullable final XMLEventAllocator aAllocator)
  {
    m_aAllocator = aAllocator;
  }

  /**
   * @return The configuration for a new reader, from the current properties
   */
  @NonNull
  private StaxReaderConfig _createConfig ()
  {
    final XmlParserSettings aSettings = m_aPropertySink.getSettings ().clone ();
    aSettings.setNamespaceAware (m_bNamespaceAware);
    // without DTD support there is nothing to validate against
    aSettings.setValidating (m_bValidating && m_bSupportDtd);
    aSettings.setExternalGeneralEntities (m_bSupportingExternalEntities);
    aSettings.setProcessDtd (m_bSupportDtd);
    // validating reads both whatever these say (as with SAX)
    aSettings.setLoadExternalDtd (m_bSupportDtd && !m_bIgnoreExternalDtd);
    aSettings.setExternalParameterEntities (m_bSupportDtd && m_bExternalParameterEntities);
    aSettings.setReportNamespaceAttributes (false);
    aSettings.setXmlnsURIs (false);
    // entity boundaries tell the reader where an entity reference is (non-replacing mode); the
    // predefined entities are always replaced. As with the JDK, coalescing replaces entity
    // references whatever IS_REPLACING_ENTITY_REFERENCES says.
    aSettings.setReportEntityBoundaries (!m_bReplacingEntityReferences && !m_bCoalescing);
    aSettings.setReportPredefinedEntities (false);
    // CDATA boundaries are always needed: an empty CDATA section is still one text event (JDK)
    aSettings.setReportCDataBoundaries (true);
    aSettings.setKeepDoctypeText (true);
    aSettings.setKeepInternalSubset (false);
    // the entity and notation declarations give the system IDs as written, as with the JDK
    aSettings.setResolveDtdURIs (false);
    aSettings.setEntityResolver (m_aResolver == null ? null : new StaxEntityResolver (m_aResolver));
    return new StaxReaderConfig (aSettings,
                                 m_bCoalescing,
                                 m_bReplacingEntityReferences,
                                 m_bSupportDtd,
                                 m_bReportCDataEvent,
                                 m_aReporter);
  }

  @NonNull
  private PhXmlXMLStreamReader _createReader (@NonNull final InputSource aSrc) throws XMLStreamException
  {
    StaxReaderConfig aConfig = m_aConfig;
    if (aConfig == null)
    {
      aConfig = _createConfig ();
      m_aConfig = aConfig;
    }
    return new PhXmlXMLStreamReader (aConfig, aSrc);
  }

  @NonNull
  private static InputSource _toInputSource (@Nullable final String sSystemID,
                                             @Nullable final InputStream aIS) throws XMLStreamException
  {
    if (aIS == null)
      throw new XMLStreamException ("The input stream must not be null");
    final InputSource ret = new InputSource (new NonClosingInputStream (aIS));
    ret.setSystemId (sSystemID);
    return ret;
  }

  @NonNull
  private static InputSource _toInputSource (@Nullable final String sSystemID,
                                             @Nullable final Reader aReader) throws XMLStreamException
  {
    if (aReader == null)
      throw new XMLStreamException ("The reader must not be null");
    final InputSource ret = new InputSource (new NonClosingReader (aReader));
    ret.setSystemId (sSystemID);
    return ret;
  }

  @NonNull
  private static InputSource _toInputSource (@Nullable final Source aSource) throws XMLStreamException
  {
    if (aSource == null)
      throw new XMLStreamException ("The source must not be null");
    if (!(aSource instanceof final StreamSource aSS))
      throw new UnsupportedOperationException ("Cannot create XMLStreamReader or XMLEventReader from a " +
                                               aSource.getClass ().getName ());
    final InputSource ret = new InputSource (aSS.getSystemId ());
    ret.setPublicId (aSS.getPublicId ());
    if (aSS.getInputStream () != null)
      ret.setByteStream (new NonClosingInputStream (aSS.getInputStream ()));
    if (aSS.getReader () != null)
      ret.setCharacterStream (new NonClosingReader (aSS.getReader ()));
    return ret;
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final Reader aReader) throws XMLStreamException
  {
    return _createReader (_toInputSource (null, aReader));
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final Source aSource) throws XMLStreamException
  {
    return _createReader (_toInputSource (aSource));
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final InputStream aIS) throws XMLStreamException
  {
    return _createReader (_toInputSource (null, aIS));
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final InputStream aIS, final String sEncoding) throws XMLStreamException
  {
    final InputSource aSrc = _toInputSource (null, aIS);
    // an external encoding (XML 1.0 Appendix F.2), which takes precedence over the declaration
    aSrc.setEncoding (sEncoding);
    return _createReader (aSrc);
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final String sSystemID, final InputStream aIS) throws XMLStreamException
  {
    return _createReader (_toInputSource (sSystemID, aIS));
  }

  @Override
  @NonNull
  public XMLStreamReader createXMLStreamReader (final String sSystemID, final Reader aReader) throws XMLStreamException
  {
    return _createReader (_toInputSource (sSystemID, aReader));
  }

  @NonNull
  private XMLEventReader _createEventReader (@NonNull final XMLStreamReader aReader)
  {
    final XMLEventAllocator aAllocator = m_aAllocator == null ? new PhXmlXMLEventAllocator ()
                                                              : m_aAllocator.newInstance ();
    return new PhXmlXMLEventReader (aReader, aAllocator);
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final Reader aReader) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (aReader));
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final String sSystemID, final Reader aReader) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (sSystemID, aReader));
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final XMLStreamReader aReader) throws XMLStreamException
  {
    if (aReader == null)
      throw new XMLStreamException ("The stream reader must not be null");
    return _createEventReader (aReader);
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final Source aSource) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (aSource));
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final InputStream aIS) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (aIS));
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final InputStream aIS, final String sEncoding) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (aIS, sEncoding));
  }

  @Override
  @NonNull
  public XMLEventReader createXMLEventReader (final String sSystemID, final InputStream aIS) throws XMLStreamException
  {
    return _createEventReader (createXMLStreamReader (sSystemID, aIS));
  }

  @Override
  @NonNull
  public XMLStreamReader createFilteredReader (final XMLStreamReader aReader,
                                               final StreamFilter aFilter) throws XMLStreamException
  {
    if (aReader == null || aFilter == null)
      throw new XMLStreamException ("The reader and the filter must not be null");
    return new StaxFilteredStreamReader (aReader, aFilter);
  }

  @Override
  @NonNull
  public XMLEventReader createFilteredReader (final XMLEventReader aReader,
                                              final EventFilter aFilter) throws XMLStreamException
  {
    if (aReader == null || aFilter == null)
      throw new XMLStreamException ("The reader and the filter must not be null");
    return new StaxFilteredEventReader (aReader, aFilter);
  }
}
