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
  private EXmlNameRules m_eNameRules = EXmlNameRules.FIFTH_EDITION;
  private boolean m_bXml11Enabled = true;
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
  private boolean m_bKeepDoctypeText = false;
  private boolean m_bProcessDtd = true;
  private boolean m_bResolveDtdURIs = true;
  private boolean m_bXIncludeAware = false;
  private boolean m_bXIncludeFixupBaseURIs = true;
  private boolean m_bXIncludeFixupLanguage = true;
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

  /**
   * Constructor with the default settings.
   */
  public XmlParserSettings ()
  {}

  /**
   * @return The parser flavour. Default is {@link EParserFlavour#FAST}.
   */
  @NonNull
  public EParserFlavour getFlavour ()
  {
    return m_eFlavour;
  }

  /**
   * Sets the parser flavour, which determines the default buffer and symbol table sizes. Default is
   * {@link EParserFlavour#FAST}.
   *
   * @param e
   *        The flavour to use. May not be <code>null</code>.
   * @return this
   */
  @NonNull
  public XmlParserSettings setFlavour (@NonNull final EParserFlavour e)
  {
    m_eFlavour = e;
    return this;
  }

  /**
   * @return The rules for the characters of names. Default is {@link EXmlNameRules#FIFTH_EDITION}.
   */
  @NonNull
  public EXmlNameRules getNameRules ()
  {
    return m_eNameRules;
  }

  /**
   * Sets the rules for the characters of names. Default is {@link EXmlNameRules#FIFTH_EDITION};
   * {@link EXmlNameRules#FOURTH_EDITION} accepts exactly the names the JDK parser accepts.
   *
   * @param e
   *        The name rules to use. May not be <code>null</code>.
   * @return this
   */
  @NonNull
  public XmlParserSettings setNameRules (@NonNull final EXmlNameRules e)
  {
    m_eNameRules = e;
    return this;
  }

  /**
   * @return <code>true</code> if documents with version "1.1" in their XML declaration are parsed
   *         by the rules of XML 1.1 and Namespaces in XML 1.1. Default is <code>true</code>.
   */
  public boolean isXml11Enabled ()
  {
    return m_bXml11Enabled;
  }

  /**
   * Switches the support of XML 1.1 on or off. When on (the default), a document with version "1.1"
   * in its XML declaration is parsed by the rules of XML 1.1 (line ends NEL, LSEP and CR NEL,
   * restricted characters, character references to control characters, names of the 5th edition)
   * and Namespaces in XML 1.1 (prefix undeclaration). When off, such a document is parsed as XML
   * 1.0, as XML 1.0 (Fifth Edition) section 2.8 requires of an XML 1.0 processor. Documents of any
   * other version are always parsed as XML 1.0.
   *
   * @param b
   *        <code>true</code> to parse XML 1.1 documents as XML 1.1
   * @return this
   */
  @NonNull
  public XmlParserSettings setXml11Enabled (final boolean b)
  {
    m_bXml11Enabled = b;
    return this;
  }

  /**
   * @return <code>true</code> if namespaces are processed (SAX feature namespaces). Default is
   *         <code>true</code>.
   */
  public boolean isNamespaceAware ()
  {
    return m_bNamespaceAware;
  }

  /**
   * Enables or disables namespace processing (SAX feature namespaces). Default is <code>true</code>.
   *
   * @param b
   *        <code>true</code> to process namespaces
   * @return this
   */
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

  /**
   * Defines whether namespace declarations (<code>xmlns</code> attributes) stay in the attribute list in
   * namespace aware mode (SAX feature namespace-prefixes). Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to report namespace declarations as attributes
   * @return this
   */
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

  /**
   * Defines whether namespace declarations reported as attributes are in the namespace
   * <code>http://www.w3.org/2000/xmlns/</code> (SAX feature xmlns-uris). Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to put namespace declaration attributes in the xmlns namespace
   * @return this
   */
  @NonNull
  public XmlParserSettings setXmlnsURIs (final boolean b)
  {
    m_bXmlnsURIs = b;
    return this;
  }

  /**
   * @return <code>true</code> if the document is validated against its DTD (SAX feature validation).
   *         Default is <code>false</code>.
   */
  public boolean isValidating ()
  {
    return m_bValidating;
  }

  /**
   * Enables or disables DTD validation (SAX feature validation). Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to validate against the DTD
   * @return this
   */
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

  /**
   * Defines whether the external DTD subset is read when not validating. A validating parser always
   * reads it. Default is <code>true</code>.
   *
   * @param b
   *        <code>true</code> to read the external DTD subset
   * @return this
   */
  @NonNull
  public XmlParserSettings setLoadExternalDtd (final boolean b)
  {
    m_bLoadExternalDtd = b;
    return this;
  }

  /**
   * @return <code>true</code> if external general entities are read when not validating; otherwise a
   *         reference to one is reported as skipped entity (SAX feature external-general-entities).
   *         Default is <code>true</code>.
   */
  public boolean isExternalGeneralEntities ()
  {
    return m_bExternalGeneralEntities;
  }

  /**
   * Defines whether external general entities are read when not validating; otherwise a reference
   * to one is reported as skipped entity (SAX feature external-general-entities). A validating parser
   * always reads them. Default is <code>true</code>.
   *
   * @param b
   *        <code>true</code> to read external general entities
   * @return this
   */
  @NonNull
  public XmlParserSettings setExternalGeneralEntities (final boolean b)
  {
    m_bExternalGeneralEntities = b;
    return this;
  }

  /**
   * @return <code>true</code> if external parameter entities are read when not validating (SAX feature
   *         external-parameter-entities). Default is <code>true</code>.
   */
  public boolean isExternalParameterEntities ()
  {
    return m_bExternalParameterEntities;
  }

  /**
   * Defines whether external parameter entities are read when not validating; otherwise the
   * following declarations are skipped (SAX feature external-parameter-entities). A validating parser
   * always reads them. Default is <code>true</code>.
   *
   * @param b
   *        <code>true</code> to read external parameter entities
   * @return this
   */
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

  /**
   * Defines whether a document type declaration is a fatal error. Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to reject documents with a DOCTYPE
   * @return this
   */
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

  /**
   * Defines whether the start and end of general entities in content (and of parameter entities in
   * the DTD) are reported as tokens. Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to report entity boundaries
   * @return this
   */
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

  /**
   * Defines whether references to the five predefined entities in content are reported with entity
   * boundaries as well. Only effective together with {@link #isReportEntityBoundaries()}. Default is
   * <code>false</code>.
   *
   * @param b
   *        <code>true</code> to report predefined entities with boundaries
   * @return this
   */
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

  /**
   * Defines whether CDATA sections are reported with start and end tokens; otherwise their content
   * is reported as plain characters. Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to report CDATA boundaries
   * @return this
   */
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

  /**
   * Defines whether the text of the internal DTD subset is kept. Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to keep the internal subset text
   * @return this
   */
  @NonNull
  public XmlParserSettings setKeepInternalSubset (final boolean b)
  {
    m_bKeepInternalSubset = b;
    return this;
  }

  /**
   * @return <code>true</code> if the complete text of the document type declaration (from
   *         <code>&lt;!DOCTYPE</code> to the closing <code>&gt;</code>) is kept (StAX DTD event).
   */
  public boolean isKeepDoctypeText ()
  {
    return m_bKeepDoctypeText;
  }

  /**
   * Defines whether the complete text of the document type declaration is kept. Default is
   * <code>false</code>.
   *
   * @param b
   *        <code>true</code> to keep the text of the document type declaration
   * @return this
   */
  @NonNull
  public XmlParserSettings setKeepDoctypeText (final boolean b)
  {
    m_bKeepDoctypeText = b;
    return this;
  }

  /**
   * @return <code>true</code> if the declarations of the DTD take effect (the default),
   *         <code>false</code> if the document type declaration is only checked for
   *         well-formedness (StAX property supportDTD = false).
   */
  public boolean isProcessDtd ()
  {
    return m_bProcessDtd;
  }

  /**
   * Defines whether the declarations of the DTD take effect. When <code>false</code>, the internal
   * subset is still read and checked for well-formedness, but afterwards the document has no
   * declarations: no entities, attribute defaults or attribute types, nothing to validate against,
   * and every reference to a general entity other than the predefined ones is undeclared. No external
   * part of the DTD is read then, whatever the other settings say. Default is <code>true</code>.
   *
   * @param b
   *        <code>false</code> to ignore the declarations of the DTD
   * @return this
   */
  @NonNull
  public XmlParserSettings setProcessDtd (final boolean b)
  {
    m_bProcessDtd = b;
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

  /**
   * Defines whether the system IDs reported for notations and entities in the DTD are made absolute
   * (SAX feature resolve-dtd-uris). Default is <code>true</code>.
   *
   * @param b
   *        <code>true</code> to make the system IDs absolute
   * @return this
   */
  @NonNull
  public XmlParserSettings setResolveDtdURIs (final boolean b)
  {
    m_bResolveDtdURIs = b;
    return this;
  }

  /**
   * @return <code>true</code> if XInclude 1.0 elements are processed. Needs namespace processing:
   *         without it nothing is included.
   */
  public boolean isXIncludeAware ()
  {
    return m_bXIncludeAware;
  }

  /**
   * Defines whether XInclude 1.0 elements are processed. Needs namespace processing: without it
   * nothing is included (as in the JDK). Default is <code>false</code>.
   *
   * @param b
   *        <code>true</code> to process XInclude
   * @return this
   */
  @NonNull
  public XmlParserSettings setXIncludeAware (final boolean b)
  {
    m_bXIncludeAware = b;
    return this;
  }

  /**
   * @return <code>true</code> if included elements get an <code>xml:base</code> attribute when their
   *         base URI differs from the one of the include parent (XInclude section 4.5.5).
   */
  public boolean isXIncludeFixupBaseURIs ()
  {
    return m_bXIncludeFixupBaseURIs;
  }

  /**
   * Defines whether included elements get an <code>xml:base</code> attribute when their base URI
   * differs from the one of the include parent (Xerces feature
   * <code>http://apache.org/xml/features/xinclude/fixup-base-uris</code>). Default is
   * <code>true</code>, as in the JDK.
   *
   * @param b
   *        <code>true</code> to add the attribute
   * @return this
   */
  @NonNull
  public XmlParserSettings setXIncludeFixupBaseURIs (final boolean b)
  {
    m_bXIncludeFixupBaseURIs = b;
    return this;
  }

  /**
   * @return <code>true</code> if included elements get an <code>xml:lang</code> attribute when their
   *         language differs from the one of the include parent (XInclude section 4.5.6).
   */
  public boolean isXIncludeFixupLanguage ()
  {
    return m_bXIncludeFixupLanguage;
  }

  /**
   * Defines whether included elements get an <code>xml:lang</code> attribute when their language
   * differs from the one of the include parent (Xerces feature
   * <code>http://apache.org/xml/features/xinclude/fixup-language</code>). Default is
   * <code>true</code>, as in the JDK.
   *
   * @param b
   *        <code>true</code> to add the attribute
   * @return this
   */
  @NonNull
  public XmlParserSettings setXIncludeFixupLanguage (final boolean b)
  {
    m_bXIncludeFixupLanguage = b;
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

  /**
   * Sets the protocols allowed for external DTDs and entities in the form of
   * {@link javax.xml.XMLConstants#ACCESS_EXTERNAL_DTD}. It is checked only when no entity resolver
   * provided the input. Default is "all".
   *
   * @param s
   *        "all", "" (none) or a comma separated list like "file,jar". May not be
   *        <code>null</code>.
   * @return this
   */
  @NonNull
  public XmlParserSettings setAccessExternalDtd (@NonNull final String s)
  {
    m_sAccessExternalDtd = s;
    return this;
  }

  /**
   * @return The entity resolver used for external entities and the external DTD subset. May be
   *         <code>null</code>. Default is <code>null</code>.
   */
  @Nullable
  public EntityResolver getEntityResolver ()
  {
    return m_aEntityResolver;
  }

  /**
   * Sets the entity resolver used for external entities and the external DTD subset. An
   * {@link org.xml.sax.ext.EntityResolver2} is called with the unresolved system ID. Default is
   * <code>null</code>.
   *
   * @param a
   *        The resolver to use. May be <code>null</code>.
   * @return this
   */
  @NonNull
  public XmlParserSettings setEntityResolver (@Nullable final EntityResolver a)
  {
    m_aEntityResolver = a;
    return this;
  }

  /**
   * @return The maximum number of entity expansions per document; 0 means unlimited. Default is
   *         {@link #DEFAULT_ENTITY_EXPANSION_LIMIT}.
   */
  public int getEntityExpansionLimit ()
  {
    return m_nEntityExpansionLimit;
  }

  /**
   * Sets the maximum number of entity expansions per document. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_ENTITY_EXPANSION_LIMIT}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setEntityExpansionLimit (@Nonnegative final int n)
  {
    m_nEntityExpansionLimit = n;
    return this;
  }

  /**
   * @return The maximum accumulated size of all expanded entities in characters; 0 means unlimited. Default is
   *         {@link #DEFAULT_TOTAL_ENTITY_SIZE_LIMIT}.
   */
  public int getTotalEntitySizeLimit ()
  {
    return m_nTotalEntitySizeLimit;
  }

  /**
   * Sets the maximum accumulated size of all expanded entities in characters. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_TOTAL_ENTITY_SIZE_LIMIT}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setTotalEntitySizeLimit (@Nonnegative final int n)
  {
    m_nTotalEntitySizeLimit = n;
    return this;
  }

  /**
   * @return The maximum size of a single general entity in characters; 0 means unlimited. Default is
   *         {@link #DEFAULT_MAX_GENERAL_ENTITY_SIZE}.
   */
  public int getMaxGeneralEntitySize ()
  {
    return m_nMaxGeneralEntitySize;
  }

  /**
   * Sets the maximum size of a single general entity in characters. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_MAX_GENERAL_ENTITY_SIZE}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setMaxGeneralEntitySize (@Nonnegative final int n)
  {
    m_nMaxGeneralEntitySize = n;
    return this;
  }

  /**
   * @return The maximum size of a single parameter entity in characters; 0 means unlimited. Default is
   *         {@link #DEFAULT_MAX_PARAMETER_ENTITY_SIZE}.
   */
  public int getMaxParameterEntitySize ()
  {
    return m_nMaxParameterEntitySize;
  }

  /**
   * Sets the maximum size of a single parameter entity in characters. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_MAX_PARAMETER_ENTITY_SIZE}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setMaxParameterEntitySize (@Nonnegative final int n)
  {
    m_nMaxParameterEntitySize = n;
    return this;
  }

  /**
   * @return The maximum number of attributes per element; 0 means unlimited. Default is
   *         {@link #DEFAULT_ELEMENT_ATTRIBUTE_LIMIT}.
   */
  public int getElementAttributeLimit ()
  {
    return m_nElementAttributeLimit;
  }

  /**
   * Sets the maximum number of attributes per element. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_ELEMENT_ATTRIBUTE_LIMIT}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setElementAttributeLimit (@Nonnegative final int n)
  {
    m_nElementAttributeLimit = n;
    return this;
  }

  /**
   * @return The maximum element nesting depth; 0 means unlimited. Default is
   *         {@link #DEFAULT_MAX_ELEMENT_DEPTH}.
   */
  public int getMaxElementDepth ()
  {
    return m_nMaxElementDepth;
  }

  /**
   * Sets the maximum element nesting depth. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_MAX_ELEMENT_DEPTH}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
  @NonNull
  public XmlParserSettings setMaxElementDepth (@Nonnegative final int n)
  {
    m_nMaxElementDepth = n;
    return this;
  }

  /**
   * @return The maximum length of a name in characters; 0 means unlimited. Default is
   *         {@link #DEFAULT_MAX_NAME_LENGTH}.
   */
  public int getMaxNameLength ()
  {
    return m_nMaxNameLength;
  }

  /**
   * Sets the maximum length of a name in characters. Exceeding it is a fatal error. Default is
   * {@link #DEFAULT_MAX_NAME_LENGTH}.
   *
   * @param n
   *        The limit; 0 for unlimited
   * @return this
   */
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
