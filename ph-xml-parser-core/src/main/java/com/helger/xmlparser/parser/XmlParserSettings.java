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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.EntityResolver;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * All settings of the scanner. The defaults are those of a SAX {@link org.xml.sax.XMLReader}:
 * namespace aware, not validating, external entities and the external DTD subset are read (JAXP
 * default "all"), and the entity limits of JDK 21 with secure processing apply.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XmlParserSettings implements Cloneable
{
  /** Default limit of entity expansions per document (JDK 21 default) */
  public static final int DEFAULT_ENTITY_EXPANSION_LIMIT = 64_000;
  /** Default limit of the total size of all expanded entities in characters */
  public static final int DEFAULT_TOTAL_ENTITY_SIZE_LIMIT = 50_000_000;
  /** Default limit of the size of a single general entity (0 = none) */
  public static final int DEFAULT_MAX_GENERAL_ENTITY_SIZE = 0;
  /** Default limit of the size of a single parameter entity */
  public static final int DEFAULT_MAX_PARAMETER_ENTITY_SIZE = 1_000_000;
  /** Default limit of attributes per element */
  public static final int DEFAULT_ELEMENT_ATTRIBUTE_LIMIT = 10_000;
  /** Default limit of the element nesting depth (0 = none) */
  public static final int DEFAULT_MAX_ELEMENT_DEPTH = 0;
  /**
   * Default limit of the length of a name. Larger than the JDK's 1,000, which rejects valid
   * documents of the W3C test suite; the buffer of a name is bounded by this limit.
   */
  public static final int DEFAULT_MAX_NAME_LENGTH = 100_000;

  private EParserFlavour m_eFlavour = EParserFlavour.FAST;
  private boolean m_bNamespaceAware = true;
  private boolean m_bReportNamespaceAttributes = false;
  private boolean m_bXmlnsURIs = false;
  private boolean m_bValidating = false;
  private boolean m_bLoadExternalDtd = true;
  private boolean m_bExternalGeneralEntities = true;
  private boolean m_bExternalParameterEntities = true;
  private boolean m_bDisallowDoctype = false;
  private boolean m_bReportEntityBoundaries = false;
  private boolean m_bReportCDataBoundaries = false;
  private boolean m_bReportPredefinedEntities = false;
  private boolean m_bKeepInternalSubset = false;
  private boolean m_bResolveDtdURIs = true;
  private String m_sAccessExternalDtd = "all";
  private EntityResolver m_aEntityResolver;
  private int m_nEntityExpansionLimit = DEFAULT_ENTITY_EXPANSION_LIMIT;
  private int m_nTotalEntitySizeLimit = DEFAULT_TOTAL_ENTITY_SIZE_LIMIT;
  private int m_nMaxGeneralEntitySize = DEFAULT_MAX_GENERAL_ENTITY_SIZE;
  private int m_nMaxParameterEntitySize = DEFAULT_MAX_PARAMETER_ENTITY_SIZE;
  private int m_nElementAttributeLimit = DEFAULT_ELEMENT_ATTRIBUTE_LIMIT;
  private int m_nMaxElementDepth = DEFAULT_MAX_ELEMENT_DEPTH;
  private int m_nMaxNameLength = DEFAULT_MAX_NAME_LENGTH;
  private int m_nCharBufferSize = -1;

  public XmlParserSettings ()
  {}

  @NonNull
  public EParserFlavour getFlavour ()
  {
    return m_eFlavour;
  }

  @NonNull
  public XmlParserSettings setFlavour (@NonNull final EParserFlavour e)
  {
    m_eFlavour = e;
    return this;
  }

  public boolean isNamespaceAware ()
  {
    return m_bNamespaceAware;
  }

  @NonNull
  public XmlParserSettings setNamespaceAware (final boolean b)
  {
    m_bNamespaceAware = b;
    return this;
  }

  /**
   * @return <code>true</code> if namespace declarations (<code>xmlns</code> attributes) stay in the
   *         attribute list in namespace aware mode (SAX feature namespace-prefixes).
   */
  public boolean isReportNamespaceAttributes ()
  {
    return m_bReportNamespaceAttributes;
  }

  @NonNull
  public XmlParserSettings setReportNamespaceAttributes (final boolean b)
  {
    m_bReportNamespaceAttributes = b;
    return this;
  }

  /**
   * @return <code>true</code> if namespace declarations reported as attributes are in the namespace
   *         <code>http://www.w3.org/2000/xmlns/</code> (SAX feature xmlns-uris).
   */
  public boolean isXmlnsURIs ()
  {
    return m_bXmlnsURIs;
  }

  @NonNull
  public XmlParserSettings setXmlnsURIs (final boolean b)
  {
    m_bXmlnsURIs = b;
    return this;
  }

  public boolean isValidating ()
  {
    return m_bValidating;
  }

  @NonNull
  public XmlParserSettings setValidating (final boolean b)
  {
    m_bValidating = b;
    return this;
  }

  /**
   * @return <code>true</code> if the external DTD subset is read when not validating. A validating
   *         parser always reads it.
   */
  public boolean isLoadExternalDtd ()
  {
    return m_bLoadExternalDtd;
  }

  @NonNull
  public XmlParserSettings setLoadExternalDtd (final boolean b)
  {
    m_bLoadExternalDtd = b;
    return this;
  }

  public boolean isExternalGeneralEntities ()
  {
    return m_bExternalGeneralEntities;
  }

  @NonNull
  public XmlParserSettings setExternalGeneralEntities (final boolean b)
  {
    m_bExternalGeneralEntities = b;
    return this;
  }

  public boolean isExternalParameterEntities ()
  {
    return m_bExternalParameterEntities;
  }

  @NonNull
  public XmlParserSettings setExternalParameterEntities (final boolean b)
  {
    m_bExternalParameterEntities = b;
    return this;
  }

  /**
   * @return <code>true</code> if a document type declaration is a fatal error.
   */
  public boolean isDisallowDoctype ()
  {
    return m_bDisallowDoctype;
  }

  @NonNull
  public XmlParserSettings setDisallowDoctype (final boolean b)
  {
    m_bDisallowDoctype = b;
    return this;
  }

  /**
   * @return <code>true</code> if the start and end of general entities in content (and of parameter
   *         entities in the DTD) are reported as tokens.
   */
  public boolean isReportEntityBoundaries ()
  {
    return m_bReportEntityBoundaries;
  }

  @NonNull
  public XmlParserSettings setReportEntityBoundaries (final boolean b)
  {
    m_bReportEntityBoundaries = b;
    return this;
  }

  /**
   * @return <code>true</code> if references to the five predefined entities (<code>&amp;lt;</code>
   *         etc.) in content are reported with entity boundaries as well, like the JDK's SAX parser
   *         does. Only effective together with {@link #isReportEntityBoundaries()}.
   */
  public boolean isReportPredefinedEntities ()
  {
    return m_bReportPredefinedEntities;
  }

  @NonNull
  public XmlParserSettings setReportPredefinedEntities (final boolean b)
  {
    m_bReportPredefinedEntities = b;
    return this;
  }

  /**
   * @return <code>true</code> if CDATA sections are reported with start and end tokens; otherwise
   *         their content is reported as plain characters.
   */
  public boolean isReportCDataBoundaries ()
  {
    return m_bReportCDataBoundaries;
  }

  @NonNull
  public XmlParserSettings setReportCDataBoundaries (final boolean b)
  {
    m_bReportCDataBoundaries = b;
    return this;
  }

  /**
   * @return <code>true</code> if the text of the internal DTD subset is kept (DOM
   *         DocumentType.getInternalSubset).
   */
  public boolean isKeepInternalSubset ()
  {
    return m_bKeepInternalSubset;
  }

  @NonNull
  public XmlParserSettings setKeepInternalSubset (final boolean b)
  {
    m_bKeepInternalSubset = b;
    return this;
  }

  /**
   * @return <code>true</code> if the system IDs reported for notations and entities in the DTD are
   *         made absolute (SAX feature resolve-dtd-uris).
   */
  public boolean isResolveDtdURIs ()
  {
    return m_bResolveDtdURIs;
  }

  @NonNull
  public XmlParserSettings setResolveDtdURIs (final boolean b)
  {
    m_bResolveDtdURIs = b;
    return this;
  }

  /**
   * @return The protocols allowed for external DTDs and entities in the form of
   *         {@link javax.xml.XMLConstants#ACCESS_EXTERNAL_DTD}: "all", "" (none) or a comma
   *         separated list like "file,jar".
   */
  @NonNull
  public String getAccessExternalDtd ()
  {
    return m_sAccessExternalDtd;
  }

  @NonNull
  public XmlParserSettings setAccessExternalDtd (@NonNull final String s)
  {
    m_sAccessExternalDtd = s;
    return this;
  }

  @Nullable
  public EntityResolver getEntityResolver ()
  {
    return m_aEntityResolver;
  }

  @NonNull
  public XmlParserSettings setEntityResolver (@Nullable final EntityResolver a)
  {
    m_aEntityResolver = a;
    return this;
  }

  public int getEntityExpansionLimit ()
  {
    return m_nEntityExpansionLimit;
  }

  @NonNull
  public XmlParserSettings setEntityExpansionLimit (@Nonnegative final int n)
  {
    m_nEntityExpansionLimit = n;
    return this;
  }

  public int getTotalEntitySizeLimit ()
  {
    return m_nTotalEntitySizeLimit;
  }

  @NonNull
  public XmlParserSettings setTotalEntitySizeLimit (@Nonnegative final int n)
  {
    m_nTotalEntitySizeLimit = n;
    return this;
  }

  public int getMaxGeneralEntitySize ()
  {
    return m_nMaxGeneralEntitySize;
  }

  @NonNull
  public XmlParserSettings setMaxGeneralEntitySize (@Nonnegative final int n)
  {
    m_nMaxGeneralEntitySize = n;
    return this;
  }

  public int getMaxParameterEntitySize ()
  {
    return m_nMaxParameterEntitySize;
  }

  @NonNull
  public XmlParserSettings setMaxParameterEntitySize (@Nonnegative final int n)
  {
    m_nMaxParameterEntitySize = n;
    return this;
  }

  public int getElementAttributeLimit ()
  {
    return m_nElementAttributeLimit;
  }

  @NonNull
  public XmlParserSettings setElementAttributeLimit (@Nonnegative final int n)
  {
    m_nElementAttributeLimit = n;
    return this;
  }

  public int getMaxElementDepth ()
  {
    return m_nMaxElementDepth;
  }

  @NonNull
  public XmlParserSettings setMaxElementDepth (@Nonnegative final int n)
  {
    m_nMaxElementDepth = n;
    return this;
  }

  public int getMaxNameLength ()
  {
    return m_nMaxNameLength;
  }

  @NonNull
  public XmlParserSettings setMaxNameLength (@Nonnegative final int n)
  {
    m_nMaxNameLength = n;
    return this;
  }

  /**
   * Switches all limits on (with their defaults) or off (0 = unlimited), like
   * {@link javax.xml.XMLConstants#FEATURE_SECURE_PROCESSING}.
   *
   * @param bSecure
   *        <code>true</code> for the default limits
   * @return this
   */
  @NonNull
  public XmlParserSettings setSecureProcessing (final boolean bSecure)
  {
    m_nEntityExpansionLimit = bSecure ? DEFAULT_ENTITY_EXPANSION_LIMIT : 0;
    m_nTotalEntitySizeLimit = bSecure ? DEFAULT_TOTAL_ENTITY_SIZE_LIMIT : 0;
    m_nMaxGeneralEntitySize = bSecure ? DEFAULT_MAX_GENERAL_ENTITY_SIZE : 0;
    m_nMaxParameterEntitySize = bSecure ? DEFAULT_MAX_PARAMETER_ENTITY_SIZE : 0;
    m_nElementAttributeLimit = bSecure ? DEFAULT_ELEMENT_ATTRIBUTE_LIMIT : 0;
    m_nMaxElementDepth = bSecure ? DEFAULT_MAX_ELEMENT_DEPTH : 0;
    m_nMaxNameLength = bSecure ? DEFAULT_MAX_NAME_LENGTH : 0;
    return this;
  }

  /**
   * @return The initial size of the character buffer; the flavour's default if not set.
   */
  public int getCharBufferSize ()
  {
    return m_nCharBufferSize > 0 ? m_nCharBufferSize : m_eFlavour.getCharBufferSize ();
  }

  /**
   * Sets the initial size of the character buffer. Mainly for tests: very small buffers exercise
   * the handling of tokens across buffer boundaries.
   *
   * @param n
   *        The size; &le; 0 for the flavour's default
   * @return this
   */
  @NonNull
  public XmlParserSettings setCharBufferSize (final int n)
  {
    m_nCharBufferSize = n;
    return this;
  }

  @Override
  @NonNull
  public XmlParserSettings clone ()
  {
    try
    {
      return (XmlParserSettings) super.clone ();
    }
    catch (final CloneNotSupportedException ex)
    {
      throw new IllegalStateException (ex);
    }
  }
}
