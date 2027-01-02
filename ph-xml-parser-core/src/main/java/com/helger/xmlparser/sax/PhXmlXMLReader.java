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

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DeclHandler;
import org.xml.sax.ext.EntityResolver2;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.IDtdListener;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;
import com.helger.xmlparser.xinclude.XIncludeScanner;

/**
 * The SAX2 {@link XMLReader} of ph-xml-parser. It drives the pull {@link XmlScanner} and forwards
 * its tokens to the handlers; character data is passed without copying.
 * <p>
 * Supported features: the SAX2 standard features (namespaces, namespace-prefixes, validation,
 * external-general-entities, external-parameter-entities, lexical-handler/parameter-entities,
 * string-interning, use-attributes2, use-locator2, use-entity-resolver2, xmlns-uris,
 * resolve-dtd-uris, is-standalone, xml-1.1, unicode-normalization-checking), secure processing, and
 * the Apache features disallow-doctype-decl and nonvalidating/load-external-dtd. Supported
 * properties: lexical-handler, declaration-handler, document-xml-version, the JAXP access
 * properties, the JDK entity limits, {@value #PROPERTY_FLAVOUR} and {@value #PROPERTY_NAME_RULES}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlXMLReader implements XMLReader
{
  private static final String SAX_FEATURE = "http://xml.org/sax/features/";
  private static final String SAX_PROPERTY = "http://xml.org/sax/properties/";

  /** Apache Xerces feature: fatal error for a DOCTYPE */
  public static final String FEATURE_DISALLOW_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl";

  /** Apache Xerces feature: read the external DTD subset when not validating */
  public static final String FEATURE_LOAD_EXTERNAL_DTD = "http://apache.org/xml/features/nonvalidating/load-external-dtd";

  /** Apache Xerces feature: XInclude processing (needs namespace processing) */
  public static final String FEATURE_XINCLUDE = "http://apache.org/xml/features/xinclude";

  /** Apache Xerces feature: xml:base attributes on included elements (default on) */
  public static final String FEATURE_XINCLUDE_FIXUP_BASE_URIS = "http://apache.org/xml/features/xinclude/fixup-base-uris";

  /** Apache Xerces feature: xml:lang attributes on included elements (default on) */
  public static final String FEATURE_XINCLUDE_FIXUP_LANGUAGE = "http://apache.org/xml/features/xinclude/fixup-language";

  /**
   * SAX feature: XML 1.1 is supported (default on). Switched off, a document labelled "1.1" is
   * parsed as XML 1.0 (see {@link XmlParserSettings#setXml11Enabled(boolean)}). Writable here,
   * unlike in SAX, where the feature is read-only.
   */
  public static final String FEATURE_XML11 = SAX_FEATURE + "xml-1.1";

  private static final String JDK_PROPERTY_PREFIX = "jdk.xml.";
  private static final String ORACLE_PROPERTY_PREFIX = "http://www.oracle.com/xml/jaxp/properties/";
  private static final String HELGER_PROPERTY_PREFIX = "http://helger.com/ph-xml-parser/properties/";

  /** Property for the parser flavour (value: {@link EParserFlavour} or its name) */
  public static final String PROPERTY_FLAVOUR = HELGER_PROPERTY_PREFIX + "flavour";

  /**
   * Property for the rules for the characters of names (value: {@link EXmlNameRules} or its name).
   * Default is {@link EXmlNameRules#FIFTH_EDITION}; {@link EXmlNameRules#FOURTH_EDITION} accepts
   * exactly the names the JDK parser accepts.
   */
  public static final String PROPERTY_NAME_RULES = HELGER_PROPERTY_PREFIX + "name-rules";

  // Not final: SAXParser.reset restores a copy (internalRestore)
  private XmlParserSettings m_aSettings = new XmlParserSettings ();
  private SymbolTable m_aSymbols;
  private XmlScanner m_aScanner;
  // The scanner works on a copy of the settings, so any change requires a new scanner
  private boolean m_bSettingsChanged = true;
  private boolean m_bUseEntityResolver2 = true;
  // Features and properties that affect the scanner are rejected during a parse: the running
  // scanner would not see them, and they would silently take effect only for the next document
  private boolean m_bParsing;

  private ContentHandler m_aContentHandler;
  private DTDHandler m_aDTDHandler;
  private EntityResolver m_aEntityResolver;
  private ErrorHandler m_aErrorHandler;
  private LexicalHandler m_aLexicalHandler;
  private DeclHandler m_aDeclHandler;
  // Only stored so that JAXP code setting it does not fail: this reader never loads a schema
  private String m_sAccessExternalSchema = "all";
  // JDK limit properties that are accepted for compatibility but do not apply to this parser
  private final Map <String, Integer> m_aInapplicableLimits = new HashMap <> ();

  /**
   * Constructor creating a reader of the {@link EParserFlavour#FAST fast} flavour.
   */
  public PhXmlXMLReader ()
  {
    this (EParserFlavour.FAST);
  }

  /**
   * Constructor.
   *
   * @param eFlavour
   *        The parser flavour to use. Stored in the settings. May not be <code>null</code>.
   */
  public PhXmlXMLReader (@NonNull final EParserFlavour eFlavour)
  {
    m_aSettings.setFlavour (eFlavour);
  }

  /**
   * @return The settings, which may be changed directly between parses.
   */
  @NonNull
  public XmlParserSettings getSettings ()
  {
    // the caller may change the returned object, so assume that it does
    m_bSettingsChanged = true;
    return m_aSettings;
  }

  /**
   * The features and properties of a reader without its handlers, as {@link #internalGetSnapshot()}
   * takes them.
   *
   * @param settings
   *        The settings, of which the snapshot keeps a copy
   * @param useEntityResolver2
   *        The feature use-entity-resolver2
   * @param accessExternalSchema
   *        The stored access property for schemas
   * @param inapplicableLimits
   *        The stored limits that do not apply, of which the snapshot keeps a copy
   */
  @Immutable
  record Snapshot (@NonNull XmlParserSettings settings,
                   boolean useEntityResolver2,
                   @NonNull String accessExternalSchema,
                   @NonNull Map <String, Integer> inapplicableLimits)
  {
    Snapshot
    {
      settings = settings.clone ();
      inapplicableLimits = Map.copyOf (inapplicableLimits);
    }

    /**
     * @return A copy of the settings, so that the snapshot cannot be changed.
     */
    @Override
    @NonNull
    public XmlParserSettings settings ()
    {
      return settings.clone ();
    }
  }

  /**
   * @return The current features and properties, for {@link #internalRestore(Snapshot)}
   */
  @NonNull
  Snapshot internalGetSnapshot ()
  {
    return new Snapshot (m_aSettings, m_bUseEntityResolver2, m_sAccessExternalSchema, m_aInapplicableLimits);
  }

  /**
   * Restores the features and properties of a snapshot and removes all handlers and the entity
   * resolver (used by {@link PhXmlSAXParser#reset()}). The symbol table is kept if the flavour is
   * unchanged.
   *
   * @param aSnapshot
   *        The snapshot to restore. May not be <code>null</code>.
   */
  void internalRestore (@NonNull final Snapshot aSnapshot)
  {
    final XmlParserSettings aSettings = aSnapshot.settings ();
    if (aSettings.getFlavour () != m_aSettings.getFlavour ())
      m_aSymbols = null;
    m_aSettings = aSettings;
    m_bUseEntityResolver2 = aSnapshot.useEntityResolver2 ();
    m_sAccessExternalSchema = aSnapshot.accessExternalSchema ();
    m_aInapplicableLimits.clear ();
    m_aInapplicableLimits.putAll (aSnapshot.inapplicableLimits ());
    m_aContentHandler = null;
    m_aDTDHandler = null;
    m_aEntityResolver = null;
    m_aErrorHandler = null;
    m_aLexicalHandler = null;
    m_aDeclHandler = null;
    m_bSettingsChanged = true;
  }

  private void _changed () throws SAXNotSupportedException
  {
    if (m_bParsing)
      throw new SAXNotSupportedException ("Features and properties cannot be changed during a parse");
    m_bSettingsChanged = true;
  }

  public boolean getFeature (@NonNull final String sName) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (sName == null)
      throw new SAXNotRecognizedException ("The feature name may not be null");

    switch (sName)
    {
      case SAX_FEATURE + "namespaces":
        return m_aSettings.isNamespaceAware ();
      case SAX_FEATURE + "namespace-prefixes":
        // the value set, as with the JDK (without namespace processing the xmlns attributes are
        // reported as ordinary attributes whatever it says)
        return m_aSettings.isReportNamespaceAttributes ();
      case SAX_FEATURE + "validation":
        return m_aSettings.isValidating ();
      case SAX_FEATURE + "external-general-entities":
        return m_aSettings.isExternalGeneralEntities ();
      case SAX_FEATURE + "external-parameter-entities":
        return m_aSettings.isExternalParameterEntities ();
      case SAX_FEATURE + "lexical-handler/parameter-entities":
      case SAX_FEATURE + "string-interning":
      case SAX_FEATURE + "use-attributes2":
      case SAX_FEATURE + "use-locator2":
        // always on: names come interned from the symbol table, the scanner is the Locator2 and the
        // attributes are always the Attributes2 view
        return true;
      case SAX_FEATURE + "resolve-dtd-uris":
        return m_aSettings.isResolveDtdURIs ();
      case SAX_FEATURE + "use-entity-resolver2":
        return m_bUseEntityResolver2;
      case SAX_FEATURE + "xmlns-uris":
        return m_aSettings.isXmlnsURIs ();
      case FEATURE_XML11:
        return m_aSettings.isXml11Enabled ();
      case SAX_FEATURE + "unicode-normalization-checking":
        // Unicode normalisation is not checked (optional in XML 1.1 section 2.13)
        return false;
      case SAX_FEATURE + "is-standalone":
        // the standalone declaration is only known once the XML declaration has been read
        if (!m_bParsing || m_aScanner == null)
          throw new SAXNotSupportedException ("The feature 'is-standalone' is only available during a parse");
        return m_aScanner.isStandalone ();
      case XMLConstants.FEATURE_SECURE_PROCESSING:
        // setSecureProcessing switches all limits together; the entity expansion limit stands for
        // them
        return m_aSettings.getEntityExpansionLimit () > 0;
      case FEATURE_DISALLOW_DOCTYPE:
        return m_aSettings.isDisallowDoctype ();
      case FEATURE_LOAD_EXTERNAL_DTD:
        return m_aSettings.isLoadExternalDtd ();
      case FEATURE_XINCLUDE:
        return m_aSettings.isXIncludeAware ();
      case FEATURE_XINCLUDE_FIXUP_BASE_URIS:
        return m_aSettings.isXIncludeFixupBaseURIs ();
      case FEATURE_XINCLUDE_FIXUP_LANGUAGE:
        return m_aSettings.isXIncludeFixupLanguage ();
      default:
        throw new SAXNotRecognizedException ("Feature '" + sName + "' is not recognized");
    }
  }

  public void setFeature (@NonNull final String sName,
                          final boolean bValue) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (sName == null)
      throw new SAXNotRecognizedException ("The feature name may not be null");

    switch (sName)
    {
      case SAX_FEATURE + "namespaces":
        _changed ();
        m_aSettings.setNamespaceAware (bValue);
        break;
      case SAX_FEATURE + "namespace-prefixes":
        _changed ();
        m_aSettings.setReportNamespaceAttributes (bValue);
        break;
      case SAX_FEATURE + "validation":
        _changed ();
        m_aSettings.setValidating (bValue);
        break;
      case SAX_FEATURE + "external-general-entities":
        _changed ();
        m_aSettings.setExternalGeneralEntities (bValue);
        break;
      case SAX_FEATURE + "external-parameter-entities":
        _changed ();
        m_aSettings.setExternalParameterEntities (bValue);
        break;
      case SAX_FEATURE + "use-entity-resolver2":
        _changed ();
        m_bUseEntityResolver2 = bValue;
        break;
      case SAX_FEATURE + "xmlns-uris":
        _changed ();
        m_aSettings.setXmlnsURIs (bValue);
        break;
      case SAX_FEATURE + "resolve-dtd-uris":
        _changed ();
        m_aSettings.setResolveDtdURIs (bValue);
        break;
      case SAX_FEATURE + "lexical-handler/parameter-entities":
      case SAX_FEATURE + "string-interning":
      case SAX_FEATURE + "use-attributes2":
      case SAX_FEATURE + "use-locator2":
        // fixed behaviour: setting the value it already has is fine, anything else is not supported
        if (!bValue)
          throw new SAXNotSupportedException ("Feature '" + sName + "' cannot be switched off");
        break;
      case FEATURE_XML11:
        _changed ();
        m_aSettings.setXml11Enabled (bValue);
        break;
      case SAX_FEATURE + "unicode-normalization-checking":
        if (bValue)
          throw new SAXNotSupportedException ("Feature '" + sName + "' cannot be switched on");
        break;
      case SAX_FEATURE + "is-standalone":
        throw new SAXNotSupportedException ("Feature '" + sName + "' is read-only");
      case XMLConstants.FEATURE_SECURE_PROCESSING:
        _changed ();
        m_aSettings.setSecureProcessing (bValue);
        break;
      case FEATURE_DISALLOW_DOCTYPE:
        _changed ();
        m_aSettings.setDisallowDoctype (bValue);
        break;
      case FEATURE_LOAD_EXTERNAL_DTD:
        _changed ();
        m_aSettings.setLoadExternalDtd (bValue);
        break;
      case FEATURE_XINCLUDE:
        _changed ();
        m_aSettings.setXIncludeAware (bValue);
        break;
      case FEATURE_XINCLUDE_FIXUP_BASE_URIS:
        _changed ();
        m_aSettings.setXIncludeFixupBaseURIs (bValue);
        break;
      case FEATURE_XINCLUDE_FIXUP_LANGUAGE:
        _changed ();
        m_aSettings.setXIncludeFixupLanguage (bValue);
        break;
      default:
        throw new SAXNotRecognizedException ("Feature '" + sName + "' is not recognized");
    }
  }

  @Nullable
  private static String _getLimitPropertyName (@NonNull final String sName)
  {
    if (sName.startsWith (JDK_PROPERTY_PREFIX))
      return sName.substring (JDK_PROPERTY_PREFIX.length ());
    if (sName.startsWith (ORACLE_PROPERTY_PREFIX))
      return sName.substring (ORACLE_PROPERTY_PREFIX.length ());
    return null;
  }

  private static int _toInt (@Nullable final Object aValue, @NonNull final String sName) throws SAXNotSupportedException
  {
    try
    {
      if (aValue instanceof final Number aNumber)
        return aNumber.intValue ();
      if (aValue instanceof final String sValue)
        return Integer.parseInt (sValue.trim ());
    }
    catch (final NumberFormatException ex)
    {
      // fall through
    }
    throw new SAXNotSupportedException ("Property '" + sName + "' needs an integer value");
  }

  public Object getProperty (@NonNull final String sName) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (sName == null)
      throw new SAXNotRecognizedException ("The property name may not be null");

    switch (sName)
    {
      case SAX_PROPERTY + "lexical-handler":
        return m_aLexicalHandler;
      case SAX_PROPERTY + "declaration-handler":
        return m_aDeclHandler;
      case SAX_PROPERTY + "document-xml-version":
        if (!m_bParsing || m_aScanner == null)
          throw new SAXNotSupportedException ("The property 'document-xml-version' is only available during a parse");
        return m_aScanner.getXMLVersion ();
      case XMLConstants.ACCESS_EXTERNAL_DTD:
        return m_aSettings.getAccessExternalDtd ();
      case XMLConstants.ACCESS_EXTERNAL_SCHEMA:
        return m_sAccessExternalSchema;
      case PROPERTY_FLAVOUR:
        return m_aSettings.getFlavour ();
      case PROPERTY_NAME_RULES:
        return m_aSettings.getNameRules ();
      default:
        final String sLimit = _getLimitPropertyName (sName);
        if (sLimit != null)
          switch (sLimit)
          {
            case "entityExpansionLimit":
              return Integer.valueOf (m_aSettings.getEntityExpansionLimit ());
            case "totalEntitySizeLimit":
              return Integer.valueOf (m_aSettings.getTotalEntitySizeLimit ());
            case "maxGeneralEntitySizeLimit":
              return Integer.valueOf (m_aSettings.getMaxGeneralEntitySize ());
            case "maxParameterEntitySizeLimit":
              return Integer.valueOf (m_aSettings.getMaxParameterEntitySize ());
            case "elementAttributeLimit":
              return Integer.valueOf (m_aSettings.getElementAttributeLimit ());
            case "maxElementDepth":
              return Integer.valueOf (m_aSettings.getMaxElementDepth ());
            case "maxXMLNameLimit":
              return Integer.valueOf (m_aSettings.getMaxNameLength ());
            case "entityReplacementLimit":
            case "maxOccurLimit":
            case "maxElementDepthLimit":
              // only stored; null if never set
              return m_aInapplicableLimits.get (sLimit);
          }
        throw new SAXNotRecognizedException ("Property '" + sName + "' is not recognized");
    }
  }

  public void setProperty (@NonNull final String sName,
                           final Object aValue) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    if (sName == null)
      throw new SAXNotRecognizedException ("The property name may not be null");

    switch (sName)
    {
      case SAX_PROPERTY + "lexical-handler":
        if (aValue != null && !(aValue instanceof LexicalHandler))
          throw new SAXNotSupportedException ("The lexical handler must implement LexicalHandler");
        // the scanner reports entity and CDATA boundaries only when there is a lexical handler
        _changed ();
        m_aLexicalHandler = (LexicalHandler) aValue;
        break;
      case SAX_PROPERTY + "declaration-handler":
        if (aValue != null && !(aValue instanceof DeclHandler))
          throw new SAXNotSupportedException ("The declaration handler must implement DeclHandler");
        // no scanner setting depends on it: DtdForwarder reads the field at each event
        m_aDeclHandler = (DeclHandler) aValue;
        break;
      case SAX_PROPERTY + "document-xml-version":
        throw new SAXNotSupportedException ("Property '" + sName + "' is read-only");
      case XMLConstants.ACCESS_EXTERNAL_DTD:
        _changed ();
        m_aSettings.setAccessExternalDtd (aValue == null ? "" : aValue.toString ());
        break;
      case XMLConstants.ACCESS_EXTERNAL_SCHEMA:
        m_sAccessExternalSchema = aValue == null ? "" : aValue.toString ();
        break;
      case PROPERTY_FLAVOUR:
        _changed ();
        if (aValue instanceof final EParserFlavour eFlavour)
          m_aSettings.setFlavour (eFlavour);
        else
          try
          {
            m_aSettings.setFlavour (EParserFlavour.valueOf (String.valueOf (aValue).toUpperCase (Locale.ROOT)));
          }
          catch (final IllegalArgumentException ex)
          {
            throw new SAXNotSupportedException ("Unknown flavour '" + aValue + "'");
          }
        // the symbol table capacity and retained size depend on the flavour
        m_aSymbols = null;
        break;
      case PROPERTY_NAME_RULES:
        _changed ();
        if (aValue instanceof final EXmlNameRules eRules)
          m_aSettings.setNameRules (eRules);
        else
          try
          {
            m_aSettings.setNameRules (EXmlNameRules.valueOf (String.valueOf (aValue).toUpperCase (Locale.ROOT)));
          }
          catch (final IllegalArgumentException ex)
          {
            throw new SAXNotSupportedException ("Unknown name rules '" + aValue + "'");
          }
        break;
      default:
        final String sLimit = _getLimitPropertyName (sName);
        if (sLimit != null)
        {
          // the jdk.xml.* and Oracle names of the JDK limits, so that existing configurations work
          final int n = _toInt (aValue, sName);
          _changed ();
          switch (sLimit)
          {
            case "entityExpansionLimit":
              m_aSettings.setEntityExpansionLimit (n);
              return;
            case "totalEntitySizeLimit":
              m_aSettings.setTotalEntitySizeLimit (n);
              return;
            case "maxGeneralEntitySizeLimit":
              m_aSettings.setMaxGeneralEntitySize (n);
              return;
            case "maxParameterEntitySizeLimit":
              m_aSettings.setMaxParameterEntitySize (n);
              return;
            case "elementAttributeLimit":
              m_aSettings.setElementAttributeLimit (n);
              return;
            case "maxElementDepth":
              m_aSettings.setMaxElementDepth (n);
              return;
            case "maxXMLNameLimit":
              m_aSettings.setMaxNameLength (n);
              return;
            case "entityReplacementLimit":
            case "maxOccurLimit":
            case "maxElementDepthLimit":
              // accepted for compatibility and only stored: not applicable
              m_aInapplicableLimits.put (sLimit, Integer.valueOf (n));
              return;
          }
        }
        throw new SAXNotRecognizedException ("Property '" + sName + "' is not recognized");
    }
  }

  public void setEntityResolver (final EntityResolver aResolver)
  {
    m_aEntityResolver = aResolver;
    // the resolver is part of the scanner settings (unlike the handlers, which are read per parse)
    m_bSettingsChanged = true;
  }

  public EntityResolver getEntityResolver ()
  {
    return m_aEntityResolver;
  }

  public void setDTDHandler (final DTDHandler aHandler)
  {
    m_aDTDHandler = aHandler;
  }

  public DTDHandler getDTDHandler ()
  {
    return m_aDTDHandler;
  }

  public void setContentHandler (final ContentHandler aHandler)
  {
    m_aContentHandler = aHandler;
  }

  public ContentHandler getContentHandler ()
  {
    return m_aContentHandler;
  }

  public void setErrorHandler (final ErrorHandler aHandler)
  {
    m_aErrorHandler = aHandler;
  }

  public ErrorHandler getErrorHandler ()
  {
    return m_aErrorHandler;
  }

  public void parse (final String sSystemID) throws IOException, SAXException
  {
    parse (new InputSource (sSystemID));
  }

  @NonNull
  private XmlScanner _getScanner ()
  {
    if (m_aScanner == null || m_bSettingsChanged)
    {
      final EParserFlavour eFlavour = m_aSettings.getFlavour ();
      if (m_aSymbols == null)
        m_aSymbols = new SymbolTable (eFlavour.getSymbolTableCapacity (), eFlavour.getSymbolTableRetained ());
      // the symbol table is kept between parses (trimmed by the scanner to the flavour's retained
      // size) so that recurring names need no new XmlName
      final XmlParserSettings aSettings = m_aSettings.clone ();
      EntityResolver aResolver = m_aEntityResolver;
      // use-entity-resolver2 off: hide the EntityResolver2 interface, so the scanner calls neither
      // getExternalSubset nor the four-argument resolveEntity
      if (aResolver instanceof final EntityResolver2 aResolver2 && !m_bUseEntityResolver2)
        aResolver = (sPublicId, sSystemId) -> aResolver2.resolveEntity (sPublicId, sSystemId);
      aSettings.setEntityResolver (aResolver);
      // entity and CDATA boundary tokens only when there is a lexical handler to receive them
      aSettings.setReportEntityBoundaries (m_aLexicalHandler != null);
      aSettings.setReportCDataBoundaries (m_aLexicalHandler != null);
      // predefined entities (&lt; etc.) are reported as entity boundaries, as the JDK does
      aSettings.setReportPredefinedEntities (true);
      // the XInclude scanner only when asked for: as long as its class is not loaded, the accessors
      // of
      // XmlScanner stay monomorphic. Without namespaces nothing is included, as in the JDK
      m_aScanner = aSettings.isXIncludeAware () && aSettings.isNamespaceAware () ? XIncludeScanner.create (aSettings,
                                                                                                           m_aSymbols)
                                                                                 : new XmlScanner (aSettings,
                                                                                                   m_aSymbols);
      m_bSettingsChanged = false;
    }
    return m_aScanner;
  }

  @NotThreadSafe ("uses the handlers of the enclosing reader")
  private final class DtdForwarder implements IDtdListener
  {
    @Override
    public void startDTD (final String sName, final String sPublicID, final String sSystemID) throws SAXException
    {
      if (m_aLexicalHandler != null)
        m_aLexicalHandler.startDTD (sName, sPublicID, sSystemID);
    }

    @Override
    public void endDTD () throws SAXException
    {
      if (m_aLexicalHandler != null)
        m_aLexicalHandler.endDTD ();
    }

    @Override
    public void startEntity (final String sName) throws SAXException
    {
      if (m_aLexicalHandler != null)
        m_aLexicalHandler.startEntity (sName);
    }

    @Override
    public void endEntity (final String sName) throws SAXException
    {
      if (m_aLexicalHandler != null)
        m_aLexicalHandler.endEntity (sName);
    }

    @Override
    public void comment (final char [] aBuf, final int nOfs, final int nLen) throws SAXException
    {
      if (m_aLexicalHandler != null)
        m_aLexicalHandler.comment (aBuf, nOfs, nLen);
    }

    @Override
    public void processingInstruction (final String sTarget, final String sData) throws SAXException
    {
      // processing instructions in the DTD go to the ContentHandler like those in the document
      if (m_aContentHandler != null)
        m_aContentHandler.processingInstruction (sTarget, sData);
    }

    @Override
    public void elementDecl (final String sName, final String sModel) throws SAXException
    {
      if (m_aDeclHandler != null)
        m_aDeclHandler.elementDecl (sName, sModel);
    }

    @Override
    public void attributeDecl (final String sElementName,
                               final String sAttrName,
                               final String sType,
                               final String sMode,
                               final String sValue) throws SAXException
    {
      if (m_aDeclHandler != null)
        m_aDeclHandler.attributeDecl (sElementName, sAttrName, sType, sMode, sValue);
    }

    @Override
    public void internalEntityDecl (final String sName, final String sValue) throws SAXException
    {
      if (m_aDeclHandler != null)
        m_aDeclHandler.internalEntityDecl (sName, sValue);
    }

    @Override
    public void externalEntityDecl (final String sName,
                                    final String sPublicID,
                                    final String sSystemID) throws SAXException
    {
      if (m_aDeclHandler != null)
        m_aDeclHandler.externalEntityDecl (sName, sPublicID, sSystemID);
    }

    @Override
    public void unparsedEntityDecl (final String sName,
                                    final String sPublicID,
                                    final String sSystemID,
                                    final String sNotationName) throws SAXException
    {
      if (m_aDTDHandler != null)
        m_aDTDHandler.unparsedEntityDecl (sName, sPublicID, sSystemID, sNotationName);
    }

    @Override
    public void notationDecl (final String sName, final String sPublicID, final String sSystemID) throws SAXException
    {
      if (m_aDTDHandler != null)
        m_aDTDHandler.notationDecl (sName, sPublicID, sSystemID);
    }
  }

  public void parse (final InputSource aInput) throws IOException, SAXException
  {
    if (aInput == null)
      throw new IllegalArgumentException ("The input source must not be null");
    if (m_bParsing)
      throw new IllegalStateException ("The parser is already parsing");
    final XmlScanner aScanner = _getScanner ();
    m_bParsing = true;
    try
    {
      // a do-nothing handler instead of null checks for every event in the loop
      final ContentHandler aCH = m_aContentHandler != null ? m_aContentHandler : new DefaultHandler ();
      final LexicalHandler aLH = m_aLexicalHandler;
      final boolean bNamespaces = aScanner.getSettings ().isNamespaceAware ();
      aScanner.setErrorHandler (m_aErrorHandler);
      // DTD events are delivered by the scanner while it reads the DOCTYPE, before the DOCTYPE
      // token;
      // without any handler the forwarder is not needed at all
      aScanner.setDtdListener (m_aLexicalHandler != null ||
                               m_aDeclHandler != null ||
                               m_aDTDHandler != null ||
                               m_aContentHandler != null ? new DtdForwarder () : null);
      aScanner.setInput (aInput);
      // SAX requires the locator before startDocument; the scanner itself is the Locator2
      aCH.setDocumentLocator (aScanner);
      aCH.startDocument ();
      // one attribute view for the whole parse: it reads the current start tag of the scanner
      final ScannerAttributes aAttrs = new ScannerAttributes (aScanner, bNamespaces);
      while (true)
      {
        switch (aScanner.next ())
        {
          case XmlScanner.START_ELEMENT:
          {
            final XmlName aName = aScanner.getElementName ();
            if (bNamespaces)
            {
              // SAX: startPrefixMapping before the startElement of the declaring element. The
              // scanner binds nothing for a declaration of the predeclared xml prefix, so it is
              // never reported as a mapping
              final int nNs = aScanner.getNamespaceDeclCount ();
              for (int i = 0; i < nNs; i++)
                aCH.startPrefixMapping (aScanner.getNamespaceDeclPrefix (i), aScanner.getNamespaceDeclURI (i));
              aCH.startElement (aScanner.getElementURI (), aName.getLocalName (), aName.getQName (), aAttrs);
            }
            else
              aCH.startElement ("", "", aName.getQName (), aAttrs);
            break;
          }
          case XmlScanner.END_ELEMENT:
          {
            final XmlName aName = aScanner.getElementName ();
            if (bNamespaces)
            {
              aCH.endElement (aScanner.getElementURI (), aName.getLocalName (), aName.getQName ());
              // SAX: endPrefixMapping after the endElement of the declaring element
              final int nNs = aScanner.getNamespaceDeclCount ();
              for (int i = 0; i < nNs; i++)
                aCH.endPrefixMapping (aScanner.getNamespaceDeclPrefix (i));
            }
            else
              aCH.endElement ("", "", aName.getQName ());
            break;
          }
          case XmlScanner.CHARACTERS:
            // zero copy: the range is in the scanner's buffer and valid until the next next ()
            if (aScanner.isIgnorableWhitespace ())
              aCH.ignorableWhitespace (aScanner.getTextBuffer (), aScanner.getTextStart (), aScanner.getTextLength ());
            else
              aCH.characters (aScanner.getTextBuffer (), aScanner.getTextStart (), aScanner.getTextLength ());
            break;
          case XmlScanner.COMMENT:
            if (aLH != null)
              aLH.comment (aScanner.getTextBuffer (), aScanner.getTextStart (), aScanner.getTextLength ());
            break;
          case XmlScanner.PROCESSING_INSTRUCTION:
            aCH.processingInstruction (aScanner.getPITarget ().getQName (), aScanner.getPIData ());
            break;
          case XmlScanner.START_CDATA:
            if (aLH != null)
              aLH.startCDATA ();
            break;
          case XmlScanner.END_CDATA:
            if (aLH != null)
              aLH.endCDATA ();
            break;
          case XmlScanner.START_ENTITY:
            if (aLH != null)
              aLH.startEntity (aScanner.getEntityName ());
            break;
          case XmlScanner.END_ENTITY:
            if (aLH != null)
              aLH.endEntity (aScanner.getEntityName ());
            break;
          case XmlScanner.SKIPPED_ENTITY:
            aCH.skippedEntity (aScanner.getEntityName ());
            break;
          case XmlScanner.DOCTYPE:
            // everything of the DTD was already reported through the DtdForwarder
            break;
          case XmlScanner.END_DOCUMENT:
            aCH.endDocument ();
            return;
          default:
            throw new IllegalStateException ("Unexpected token");
        }
      }
    }
    finally
    {
      m_bParsing = false;
      // also after an error: closes the open inputs and frees per document state for the next parse
      aScanner.reset ();
    }
  }
}
