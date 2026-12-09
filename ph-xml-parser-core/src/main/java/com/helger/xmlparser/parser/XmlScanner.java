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

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.DtdContentAutomaton;
import com.helger.xmlparser.dtd.DtdElementDecl;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.dtd.EDtdContentType;
import com.helger.xmlparser.dtd.EDtdDefaultType;

/**
 * The pull scanner: {@link #next()} returns the next token of the document and the accessors give
 * its data. Character data is handed out as a range of an internal buffer, which stays valid until
 * the next call of {@link #next()}; names are {@link XmlName} instances from the symbol table;
 * attribute values are kept as character ranges and only turned into strings on request.
 * <p>
 * Usage: {@link #setInput(InputSource)}, then {@link #next()} until {@link #END_DOCUMENT}. A scanner
 * can be reused for further documents after {@link #reset()}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XmlScanner extends AbstractDtdScanner
{
  /** A start tag (also of an empty element, followed by {@link #END_ELEMENT}) */
  public static final int START_ELEMENT = 1;
  /** An end tag */
  public static final int END_ELEMENT = 2;
  /** A chunk of character data */
  public static final int CHARACTERS = 3;
  /** A comment */
  public static final int COMMENT = 4;
  /** A processing instruction */
  public static final int PROCESSING_INSTRUCTION = 5;
  /** Start of a CDATA section (only if CDATA boundaries are reported) */
  public static final int START_CDATA = 6;
  /** End of a CDATA section (only if CDATA boundaries are reported) */
  public static final int END_CDATA = 7;
  /** The document type declaration was processed; see {@link #getDtd()} */
  public static final int DOCTYPE = 8;
  /** Start of a general entity in content (only if entity boundaries are reported) */
  public static final int START_ENTITY = 9;
  /** End of a general entity in content (only if entity boundaries are reported) */
  public static final int END_ENTITY = 10;
  /** A reference to an entity that was not read */
  public static final int SKIPPED_ENTITY = 11;
  /** The end of the document */
  public static final int END_DOCUMENT = 12;

  private static final int S_PROLOG = 0;
  private static final int S_CONTENT = 1;
  private static final int S_CDATA = 2;
  private static final int S_EPILOG = 3;
  private static final int S_END = 4;

  private static final byte ATTR_SPECIFIED = 1;
  private static final byte ATTR_NSDECL = 2;

  private final boolean m_bNamespaceAware;
  private final boolean m_bReportNsAttrs;
  private final boolean m_bXmlnsURIs;
  private final boolean m_bReportEntities;
  private final boolean m_bReportCData;
  private final boolean m_bReportPredefined;
  private final SymbolTable m_aUriSymbols;

  private int m_nState;
  private boolean m_bPendingEmptyEnd;
  private boolean m_bPendingPop;
  private boolean m_bSeenDoctype;
  // a predefined entity reported with boundaries: 1 = its character is next, 2 = its end is next
  private int m_nPendingPredefined;

  // current text token
  private char [] m_aTextBuf;
  private int m_nTextStart;
  private int m_nTextLen;
  private boolean m_bIgnorableWS;
  private final char [] m_aRefChars = new char [2];

  // current PI / entity name
  private XmlName m_aPITarget;
  private String m_sEntityName;

  // attributes of the current start tag
  private int m_nAttrCount;
  private XmlName [] m_aAttrNames = new XmlName [16];
  private String [] m_aAttrURIs = new String [16];
  private int [] m_aAttrValStart = new int [16];
  private int [] m_aAttrValLen = new int [16];
  private String [] m_aAttrValStr = new String [16];
  private byte [] m_aAttrFlags = new byte [16];
  private DtdAttributeDecl [] m_aAttrDecls = new DtdAttributeDecl [16];
  private final TextBuffer m_aAttrValues = new TextBuffer (256);
  private int m_nLastAttrCount;
  // counted while the start tag is scanned: namespace declarations and prefixed attributes
  private int m_nNsDeclAttrs;
  private int m_nPrefixedAttrs;

  // element stack
  private int m_nDepth;
  private XmlName [] m_aElemNames = new XmlName [32];
  private String [] m_aElemURIs = new String [32];
  private int [] m_aElemNsStart = new int [32];
  private InputFrame [] m_aElemFrames = new InputFrame [32];
  private DtdElementDecl [] m_aElemDecls = new DtdElementDecl [32];
  private int [] m_aElemStates = new int [32];

  // namespace bindings
  private int m_nNsCount;
  private String [] m_aNsPrefixes = new String [16];
  private String [] m_aNsURIs = new String [16];

  // validation
  private Set <String> m_aIDs;
  private Map <String, int []> m_aIDRefs;
  private boolean m_bRootSeen;

  /**
   * @param aSettings
   *        The settings. The constructor copies namespace processing, validation and the reporting
   *        options (namespace attributes, xmlns URIs, entity, predefined entity and CDATA
   *        boundaries); later changes of these have no effect. All other settings (limits, entity
   *        resolver, external access, DTD loading, ...) are read when they are used. Give each
   *        scanner its own copy ({@link XmlParserSettings#clone()}) if the object may change while
   *        the scanner is in use.
   * @param aSymbols
   *        The symbol table for names. May be shared between parses of the same thread.
   */
  public XmlScanner (@NonNull final XmlParserSettings aSettings, @NonNull final SymbolTable aSymbols)
  {
    super (aSettings, aSymbols);
    m_bNamespaceAware = aSettings.isNamespaceAware ();
    m_bReportNsAttrs = aSettings.isReportNamespaceAttributes () || !m_bNamespaceAware;
    m_bXmlnsURIs = aSettings.isXmlnsURIs ();
    m_bReportEntities = aSettings.isReportEntityBoundaries ();
    m_bReportCData = aSettings.isReportCDataBoundaries ();
    m_bReportPredefined = m_bReportEntities && aSettings.isReportPredefinedEntities ();
    m_aUriSymbols = new SymbolTable (64, 1024);
  }

  /**
   * Resets the scanner for the next document and closes any open input.
   */
  public void reset ()
  {
    retainDocumentBuffer ();
    while (m_aFrame != null)
      try
      {
        popFrame ();
      }
      catch (final IOException ex)
      {
        // ignore on reset
      }
    m_aBuf = null;
    m_nPos = 0;
    m_nEnd = 0;
    m_nMark = -1;
    m_nState = S_PROLOG;
    m_bPendingEmptyEnd = false;
    m_bPendingPop = false;
    m_bSeenDoctype = false;
    m_nPendingPredefined = 0;
    m_nDepth = 0;
    m_nNsCount = 0;
    for (int i = 0; i < m_nLastAttrCount; i++)
      m_aAttrValStr[i] = null;
    m_nAttrCount = 0;
    m_nLastAttrCount = 0;
    m_nEntityExpansions = 0;
    m_nTotalEntitySize = 0;
    m_sXmlVersion = null;
    m_sDocEncoding = null;
    m_sDeclaredEncoding = null;
    m_nStandalone = 0;
    m_aIDs = null;
    m_aIDRefs = null;
    m_bRootSeen = false;
    resetDtdState ();
    m_aSymbols.trimAfterParse ();
    m_aUriSymbols.trimAfterParse ();
  }

  /**
   * Opens the document and reads its XML declaration.
   *
   * @param aSrc
   *        The input source. May not be <code>null</code>.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on error in the XML declaration or encoding
   */
  public void setInput (@NonNull final InputSource aSrc) throws IOException, SAXException
  {
    reset ();
    final InputFrame aFrame = openInputSource (aSrc, null, true);
    pushFrame (aFrame);
    scanXmlDeclIfPresent (false, aFrame);
    m_sXmlVersion = aFrame.m_sVersion;
    m_sDocEncoding = aFrame.m_sEncoding;
  }

  // ------------------------------------------------------------------------
  // Accessors

  /**
   * @return <code>true</code> if the document has an XML declaration with a version
   */
  public boolean hasXmlDeclaration ()
  {
    return m_sXmlVersion != null;
  }

  /**
   * @return The encoding name of the document entity (declared or detected), <code>null</code> for
   *         a character stream input.
   */
  @Nullable
  public String getDocumentEncoding ()
  {
    return m_sDocEncoding;
  }

  /**
   * @return The encoding named in the XML declaration (DOM Document.getXmlEncoding), or
   *         <code>null</code> if there is no declaration or it has no encoding.
   */
  @Nullable
  public String getDeclaredEncoding ()
  {
    return m_sDeclaredEncoding;
  }

  /**
   * @return The current element nesting depth (1 for the document element)
   */
  public int getDepth ()
  {
    return m_nDepth;
  }

  /**
   * @return The name of the current element (START_ELEMENT and END_ELEMENT)
   */
  @NonNull
  public XmlName getElementName ()
  {
    return m_aElemNames[m_nDepth - 1];
  }

  /**
   * @return The namespace URI of the current element, the empty string for none (and when not
   *         namespace aware)
   */
  @NonNull
  public String getElementURI ()
  {
    return m_aElemURIs[m_nDepth - 1];
  }

  /**
   * @return The number of attributes of the current START_ELEMENT token, including attributes
   *         defaulted from the DTD
   */
  public int getAttributeCount ()
  {
    return m_nAttrCount;
  }

  /**
   * @param i
   *        Attribute index
   * @return The name of the attribute
   */
  @NonNull
  public XmlName getAttributeName (final int i)
  {
    return m_aAttrNames[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The namespace URI, empty string for none.
   */
  @NonNull
  public String getAttributeURI (final int i)
  {
    return m_aAttrURIs[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The normalised value. The string is created on the first call.
   */
  @NonNull
  public String getAttributeValue (final int i)
  {
    String ret = m_aAttrValStr[i];
    if (ret == null)
    {
      ret = new String (m_aAttrValues.m_aChars, m_aAttrValStart[i], m_aAttrValLen[i]);
      m_aAttrValStr[i] = ret;
    }
    return ret;
  }

  /**
   * @return The buffer with the attribute values; see {@link #getAttributeValueStart(int)}
   */
  public char @NonNull [] getAttributeValueBuffer ()
  {
    return m_aAttrValues.m_aChars;
  }

  /**
   * @param i
   *        Attribute index
   * @return The index of the first character of the normalised value in
   *         {@link #getAttributeValueBuffer()}
   */
  public int getAttributeValueStart (final int i)
  {
    return m_aAttrValStart[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The length of the normalised value in {@link #getAttributeValueBuffer()}
   */
  public int getAttributeValueLength (final int i)
  {
    return m_aAttrValLen[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return The declared type as SAX reports it, "CDATA" if undeclared.
   */
  @NonNull
  public String getAttributeType (final int i)
  {
    final DtdAttributeDecl aDecl = m_aAttrDecls[i];
    return aDecl == null ? "CDATA" : aDecl.getType ().getSaxName ();
  }

  /**
   * @param i
   *        Attribute index
   * @return The declaration of the attribute or <code>null</code>
   */
  @Nullable
  public DtdAttributeDecl getAttributeDecl (final int i)
  {
    return m_aAttrDecls[i];
  }

  /**
   * @param i
   *        Attribute index
   * @return <code>true</code> if the attribute is specified in the document, <code>false</code> if
   *         it is defaulted from the DTD
   */
  public boolean isAttributeSpecified (final int i)
  {
    return (m_aAttrFlags[i] & ATTR_SPECIFIED) != 0;
  }

  /**
   * @param i
   *        Attribute index
   * @return <code>true</code> if the attribute is a namespace declaration
   */
  public boolean isAttributeNamespaceDecl (final int i)
  {
    return (m_aAttrFlags[i] & ATTR_NSDECL) != 0;
  }

  /**
   * @return The number of namespace declarations of the current element (START_ELEMENT and
   *         END_ELEMENT)
   */
  public int getNamespaceDeclCount ()
  {
    return m_nNsCount - m_aElemNsStart[m_nDepth - 1];
  }

  /**
   * @param i
   *        Index of the namespace declaration, 0-based, less than {@link #getNamespaceDeclCount()}
   * @return The declared prefix of the current element, "" for the default namespace
   */
  @NonNull
  public String getNamespaceDeclPrefix (final int i)
  {
    return m_aNsPrefixes[m_aElemNsStart[m_nDepth - 1] + i];
  }

  /**
   * @param i
   *        Index of the namespace declaration, 0-based, less than {@link #getNamespaceDeclCount()}
   * @return The declared namespace URI of the current element, "" if the default namespace is
   *         undeclared
   */
  @NonNull
  public String getNamespaceDeclURI (final int i)
  {
    return m_aNsURIs[m_aElemNsStart[m_nDepth - 1] + i];
  }

  /**
   * Resolves a prefix with the bindings in scope.
   *
   * @param sPrefix
   *        The prefix, "" for the default namespace
   * @return The URI or <code>null</code> if unbound
   */
  @Nullable
  public String getNamespaceURI (@NonNull final String sPrefix)
  {
    return _lookupNamespace (sPrefix.intern ());
  }

  /**
   * @return The buffer of the current CHARACTERS or COMMENT token
   */
  public char @NonNull [] getTextBuffer ()
  {
    return m_aTextBuf;
  }

  /**
   * @return The index of the first character of the current token in {@link #getTextBuffer()}
   */
  public int getTextStart ()
  {
    return m_nTextStart;
  }

  /**
   * @return The number of characters of the current token in {@link #getTextBuffer()}
   */
  public int getTextLength ()
  {
    return m_nTextLen;
  }

  /**
   * @return The text of the current CHARACTERS or COMMENT token as a new string
   */
  @NonNull
  public String getText ()
  {
    return new String (m_aTextBuf, m_nTextStart, m_nTextLen);
  }

  /**
   * @return <code>true</code> if the current CHARACTERS token is white space in element content
   *         (ignorable white space)
   */
  public boolean isIgnorableWhitespace ()
  {
    return m_bIgnorableWS;
  }

  /**
   * @return <code>true</code> if the current CHARACTERS token is inside a CDATA section
   */
  public boolean isInCData ()
  {
    return m_nState == S_CDATA;
  }

  /**
   * @return The target of the current PROCESSING_INSTRUCTION token
   */
  @NonNull
  public XmlName getPITarget ()
  {
    return m_aPITarget;
  }

  /**
   * @return The data of the current PROCESSING_INSTRUCTION token
   */
  @NonNull
  public String getPIData ()
  {
    return tokString ();
  }

  /**
   * @return The name of the entity of START_ENTITY, END_ENTITY and SKIPPED_ENTITY
   */
  @NonNull
  public String getEntityName ()
  {
    return m_sEntityName;
  }

  // ------------------------------------------------------------------------
  // Element stack and namespaces

  private void _pushElement (@NonNull final XmlName aName, @Nullable final DtdElementDecl aDecl, final int nNsStart) throws SAXException
  {
    if (m_nDepth == m_aElemNames.length)
    {
      final int nNew = m_nDepth * 2;
      m_aElemNames = Arrays.copyOf (m_aElemNames, nNew);
      m_aElemURIs = Arrays.copyOf (m_aElemURIs, nNew);
      m_aElemNsStart = Arrays.copyOf (m_aElemNsStart, nNew);
      m_aElemFrames = Arrays.copyOf (m_aElemFrames, nNew);
      m_aElemDecls = Arrays.copyOf (m_aElemDecls, nNew);
      m_aElemStates = Arrays.copyOf (m_aElemStates, nNew);
    }
    final int nMaxDepth = m_aSettings.getMaxElementDepth ();
    if (nMaxDepth > 0 && m_nDepth >= nMaxDepth)
      throw fatal ("The element '" + aName + "' has a depth that exceeds the limit of " + nMaxDepth);
    m_aElemNames[m_nDepth] = aName;
    m_aElemNsStart[m_nDepth] = nNsStart;
    m_aElemFrames[m_nDepth] = m_aFrame;
    m_aElemDecls[m_nDepth] = aDecl;
    m_aElemStates[m_nDepth] = DtdContentAutomaton.START;
    m_nDepth++;
  }

  private void _popElement ()
  {
    m_bPendingPop = false;
    m_nDepth--;
    m_nNsCount = m_aElemNsStart[m_nDepth];
    if (m_nDepth == 0)
      m_nState = S_EPILOG;
  }

  @Nullable
  private String _lookupNamespace (@NonNull final String sPrefix)
  {
    final String [] aPrefixes = m_aNsPrefixes;
    for (int i = m_nNsCount - 1; i >= 0; i--)
      if (aPrefixes[i] == sPrefix)
        return m_aNsURIs[i];
    if (sPrefix == "xml")
      return XML_NS_URI;
    if (sPrefix.isEmpty ())
      return "";
    return null;
  }

  private void _bindNamespace (@NonNull final String sPrefix, @NonNull final String sURI)
  {
    if (m_nNsCount == m_aNsPrefixes.length)
    {
      m_aNsPrefixes = Arrays.copyOf (m_aNsPrefixes, m_nNsCount * 2);
      m_aNsURIs = Arrays.copyOf (m_aNsURIs, m_nNsCount * 2);
    }
    m_aNsPrefixes[m_nNsCount] = sPrefix;
    m_aNsURIs[m_nNsCount] = sURI;
    m_nNsCount++;
  }

  @NonNull
  private String _getAttrValueURI (final int i)
  {
    final int nStart = m_aAttrValStart[i];
    final int nLen = m_aAttrValLen[i];
    final char [] aChars = m_aAttrValues.m_aChars;
    return m_aUriSymbols.lookup (aChars, nStart, nLen, SymbolTable.hash (aChars, nStart, nLen)).getQName ();
  }

  private void _processNamespaces (@NonNull final XmlName aElemName) throws SAXException
  {
    final int nAttrCount = m_nAttrCount;
    // 1. declarations
    if (m_nNsDeclAttrs > 0)
      for (int i = 0; i < nAttrCount; i++)
      {
        final XmlName aName = m_aAttrNames[i];
        final String sQName = aName.getQName ();
        if (sQName == "xmlns")
        {
          final String sURI = _getAttrValueURI (i);
          if (sURI == XML_NS_URI || sURI == XMLNS_NS_URI)
            throw fatal ("The namespace '" + sURI + "' must not be declared as the default namespace");
          _bindNamespace ("", sURI);
          m_aAttrFlags[i] |= ATTR_NSDECL;
        }
        else
          if (aName.getPrefix () == "xmlns")
          {
            if (!aName.isValidQName ())
              throw fatal ("The namespace declaration '" + sQName + "' is not a valid qualified name");
            final String sPrefix = aName.getLocalName ();
            final String sURI = _getAttrValueURI (i);
            if (sPrefix == "xmlns")
              throw fatal ("The prefix 'xmlns' must not be declared");
            if (sPrefix == "xml")
            {
              if (sURI != XML_NS_URI)
                throw fatal ("The prefix 'xml' must not be bound to any namespace other than its usual one");
            }
            else
              if (sURI == XML_NS_URI)
                throw fatal ("The namespace '" + XML_NS_URI + "' must only be bound to the prefix 'xml'");
            if (sURI == XMLNS_NS_URI)
              throw fatal ("The namespace '" + XMLNS_NS_URI + "' must not be declared");
            if (sURI.isEmpty ())
              throw fatal ("The prefix '" + sPrefix + "' must not be undeclared (empty namespace name) in XML 1.0");
            // "xml" is predeclared: a (correct) declaration binds nothing and reports no prefix mapping
            if (sPrefix != "xml")
              _bindNamespace (sPrefix, sURI);
            m_aAttrFlags[i] |= ATTR_NSDECL;
          }
      }
    // 2. element
    if (!aElemName.isValidQName ())
      throw fatal ("The element name '" + aElemName + "' is not a valid qualified name");
    final String sElemPrefix = aElemName.getPrefix ();
    if (sElemPrefix == "xmlns")
      throw fatal ("The element name '" + aElemName + "' must not use the prefix 'xmlns'");
    final String sElemURI = _lookupNamespace (sElemPrefix);
    if (sElemURI == null)
      throw fatal ("The prefix '" + sElemPrefix + "' for element '" + aElemName + "' is not bound");
    m_aElemURIs[m_nDepth - 1] = sElemURI;
    // 3. attributes (unprefixed ones are in no namespace, as set by _addAttribute)
    if (m_nNsDeclAttrs == 0 && m_nPrefixedAttrs == 0)
    {
      for (int i = 0; i < nAttrCount; i++)
        if (!m_aAttrNames[i].isValidQName ())
          throw fatal ("The attribute name '" + m_aAttrNames[i] + "' is not a valid qualified name");
      return;
    }
    int nPrefixed = 0;
    for (int i = 0; i < nAttrCount; i++)
    {
      if ((m_aAttrFlags[i] & ATTR_NSDECL) != 0)
      {
        m_aAttrURIs[i] = m_bXmlnsURIs ? XMLNS_NS_URI : "";
        continue;
      }
      final XmlName aName = m_aAttrNames[i];
      if (!aName.isValidQName ())
        throw fatal ("The attribute name '" + aName + "' is not a valid qualified name");
      final String sPrefix = aName.getPrefix ();
      if (sPrefix.isEmpty ())
        m_aAttrURIs[i] = "";
      else
      {
        final String sURI = _lookupNamespace (sPrefix);
        if (sURI == null)
          throw fatal ("The prefix '" + sPrefix + "' for attribute '" + aName + "' of element '" + aElemName + "' is not bound");
        m_aAttrURIs[i] = sURI;
        nPrefixed++;
      }
    }
    // 4. duplicate expanded names
    if (nPrefixed > 0 && nAttrCount > 1)
      for (int i = 0; i < nAttrCount; i++)
      {
        if ((m_aAttrFlags[i] & ATTR_NSDECL) != 0 || m_aAttrURIs[i].isEmpty ())
          continue;
        for (int j = 0; j < i; j++)
          if (m_aAttrURIs[j] == m_aAttrURIs[i] &&
              (m_aAttrFlags[j] & ATTR_NSDECL) == 0 &&
              m_aAttrNames[j].getLocalName () == m_aAttrNames[i].getLocalName ())
            throw fatal ("The attributes '" +
                         m_aAttrNames[j] +
                         "' and '" +
                         m_aAttrNames[i] +
                         "' of element '" +
                         aElemName +
                         "' have the same expanded name");
      }
    // 5. remove namespace declarations from the attribute list
    // (by attribute count: a declaration of the predeclared "xml" prefix binds nothing)
    if (!m_bReportNsAttrs && m_nNsDeclAttrs > 0)
    {
      int nOut = 0;
      for (int i = 0; i < nAttrCount; i++)
      {
        if ((m_aAttrFlags[i] & ATTR_NSDECL) != 0)
          continue;
        if (nOut != i)
        {
          m_aAttrNames[nOut] = m_aAttrNames[i];
          m_aAttrURIs[nOut] = m_aAttrURIs[i];
          m_aAttrValStart[nOut] = m_aAttrValStart[i];
          m_aAttrValLen[nOut] = m_aAttrValLen[i];
          m_aAttrValStr[nOut] = m_aAttrValStr[i];
          m_aAttrFlags[nOut] = m_aAttrFlags[i];
          m_aAttrDecls[nOut] = m_aAttrDecls[i];
        }
        nOut++;
      }
      for (int i = nOut; i < nAttrCount; i++)
        m_aAttrValStr[i] = null;
      m_nAttrCount = nOut;
    }
  }

  // ------------------------------------------------------------------------
  // Attributes

  private void _growAttrs ()
  {
    final int nNew = m_aAttrNames.length * 2;
    m_aAttrNames = Arrays.copyOf (m_aAttrNames, nNew);
    m_aAttrURIs = Arrays.copyOf (m_aAttrURIs, nNew);
    m_aAttrValStart = Arrays.copyOf (m_aAttrValStart, nNew);
    m_aAttrValLen = Arrays.copyOf (m_aAttrValLen, nNew);
    m_aAttrValStr = Arrays.copyOf (m_aAttrValStr, nNew);
    m_aAttrFlags = Arrays.copyOf (m_aAttrFlags, nNew);
    m_aAttrDecls = Arrays.copyOf (m_aAttrDecls, nNew);
  }

  /**
   * Scans an attribute value after the opening quote into the attribute value buffer, normalised
   * (white space to space, references expanded).
   */
  private void _scanAttrValue (final char cQuote) throws IOException, SAXException
  {
    final TextBuffer aTB = m_aAttrValues;
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      int nPos = m_nPos;
      final int nRunStart = nPos;
      final byte [] aStop = XmlChars.ATTR_STOP;
      while (nPos < nEnd && aStop[aBuf[nPos]] == 0)
        nPos++;
      if (nPos > nRunStart)
        aTB.append (aBuf, nRunStart, nPos - nRunStart);
      m_nPos = nPos;
      if (nPos >= nEnd)
      {
        if (!fill ())
          throw fatal ("The attribute value is not terminated");
        continue;
      }
      final char c = aBuf[nPos];
      if (c == cQuote)
      {
        m_nPos = nPos + 1;
        return;
      }
      switch (c)
      {
        case '"':
        case '\'':
          aTB.append (c);
          m_nPos++;
          break;
        case '\t':
        case '\n':
        case '\r':
          read ();
          aTB.append (' ');
          break;
        case '<':
          throw fatal ("The value of an attribute must not contain the '<' character");
        case '&':
        {
          m_nPos++;
          if (peek () == '#')
          {
            m_nPos++;
            aTB.appendCodePoint (scanCharRefAfterHash ());
            break;
          }
          final XmlName aRefName = scanName ();
          if (aRefName == null)
            throw fatal ("The entity name must immediately follow the '&' in the entity reference");
          if (read () != ';')
            throw fatal ("The reference to entity '" + aRefName + "' must end with the ';' delimiter");
          final int nPredef = getPredefinedEntityChar (aRefName);
          if (nPredef >= 0)
            aTB.append ((char) nPredef);
          else
          {
            final DtdEntityDecl aEntity = resolveEntityInAttrValue (aRefName);
            if (aEntity != null)
            {
              if (aEntity.isUnparsed ())
                throw fatal ("The unparsed entity '" + aRefName + "' must not be referenced");
              appendEntityToAttrValue (aEntity, aTB);
            }
          }
          break;
        }
        default:
          aTB.appendCodePoint (readCheckedCodePoint ());
          break;
      }
    }
  }

  private void _addAttribute (@NonNull final XmlName aName, final int nValStart, final int nValLen, final byte nFlags) throws SAXException
  {
    if (m_nAttrCount == m_aAttrNames.length)
      _growAttrs ();
    final int nLimit = m_aSettings.getElementAttributeLimit ();
    if (nLimit > 0 && m_nAttrCount >= nLimit)
      throw fatal ("The number of attributes exceeds the limit of " + nLimit);
    final int i = m_nAttrCount++;
    if (aName.hasPrefix ())
    {
      if (aName.getPrefix () == "xmlns")
        m_nNsDeclAttrs++;
      else
        m_nPrefixedAttrs++;
    }
    else
      if (aName.getQName () == "xmlns")
        m_nNsDeclAttrs++;
    m_aAttrNames[i] = aName;
    m_aAttrURIs[i] = "";
    m_aAttrValStart[i] = nValStart;
    m_aAttrValLen[i] = nValLen;
    m_aAttrValStr[i] = null;
    m_aAttrFlags[i] = nFlags;
    m_aAttrDecls[i] = null;
  }

  private void _checkDuplicateAttributes (@NonNull final XmlName aElemName) throws SAXException
  {
    final int n = m_nAttrCount;
    if (n < 2)
      return;
    if (n <= 16)
    {
      for (int i = 1; i < n; i++)
      {
        final XmlName aName = m_aAttrNames[i];
        for (int j = 0; j < i; j++)
          if (m_aAttrNames[j] == aName)
            throw fatal ("Attribute '" + aName + "' was already specified for element '" + aElemName + "'");
      }
    }
    else
    {
      final Set <XmlName> aSeen = new HashSet <> ();
      for (int i = 0; i < n; i++)
        if (!aSeen.add (m_aAttrNames[i]))
          throw fatal ("Attribute '" + m_aAttrNames[i] + "' was already specified for element '" + aElemName + "'");
    }
  }

  private boolean _isAttrSpecified (@NonNull final XmlName aName, final int nCount)
  {
    for (int i = 0; i < nCount; i++)
      if (m_aAttrNames[i] == aName)
        return true;
    return false;
  }

  private void _addIDRef (@NonNull final String sRef)
  {
    if (m_aIDRefs == null)
      m_aIDRefs = new HashMap <> ();
    m_aIDRefs.putIfAbsent (sRef, new int [] { getLineNumber (), getColumnNumber () });
  }

  // Names in ID, IDREF(S), ENTITY(IES) values must be colon free with namespaces (Namespaces in
  // XML 1.0, section 7)
  private boolean _isValidName (@NonNull final String s)
  {
    return m_bNamespaceAware ? XmlChars.isNCName (s) : XmlChars.isName (s);
  }

  private void _validateAttrValue (@NonNull final DtdAttributeDecl aDecl, @NonNull final String sValue) throws SAXException
  {
    final String sWhat = "Attribute '" + aDecl.getName () + "' with value '" + sValue + "'";
    switch (aDecl.getType ())
    {
      case ID:
        if (!_isValidName (sValue))
          error (sWhat + " must be a valid name (ID)");
        else
        {
          if (m_aIDs == null)
            m_aIDs = new HashSet <> ();
          if (!m_aIDs.add (sValue))
            error ("The ID value '" + sValue + "' is not unique (ID)");
        }
        break;
      case IDREF:
        if (!_isValidName (sValue))
          error (sWhat + " must be a valid name (IDREF)");
        else
          _addIDRef (sValue);
        break;
      case IDREFS:
        if (sValue.isEmpty ())
          error (sWhat + " must be a list of names (IDREFS)");
        else
          for (final String s : sValue.split (" "))
            if (!_isValidName (s))
              error (sWhat + " must be a list of names (IDREFS)");
            else
              _addIDRef (s);
        break;
      case ENTITY:
      case ENTITIES:
      {
        if (sValue.isEmpty ())
        {
          error (sWhat + " must name an unparsed entity (Entity Name)");
          break;
        }
        for (final String s : sValue.split (" "))
        {
          if (aDecl.getType () == EDtdAttributeType.ENTITY && s.length () != sValue.length ())
          {
            error (sWhat + " must be a single name (Entity Name)");
            break;
          }
          final DtdEntityDecl aEntity = m_aDtd.getGeneralEntity (s);
          if (!_isValidName (s))
            error (sWhat + " must be a colon free name (Entity Name)");
          else
            if (aEntity == null || !aEntity.isUnparsed ())
              error (sWhat + " must name an unparsed entity declared in the DTD (Entity Name)");
        }
        break;
      }
      case NMTOKEN:
        if (!XmlChars.isNmtoken (sValue))
          error (sWhat + " must be a valid name token (Name Token)");
        break;
      case NMTOKENS:
        if (sValue.isEmpty ())
          error (sWhat + " must be a list of name tokens (Name Token)");
        else
          for (final String s : sValue.split (" "))
            if (!XmlChars.isNmtoken (s))
              error (sWhat + " must be a list of name tokens (Name Token)");
        break;
      case NOTATION:
      case ENUMERATION:
      {
        boolean bFound = false;
        for (final String s : aDecl.getEnumeration ())
          if (s.equals (sValue))
          {
            bFound = true;
            break;
          }
        if (!bFound)
          error (sWhat + " must be one of the declared values (" +
                 (aDecl.getType () == EDtdAttributeType.NOTATION ? "Notation Attributes" : "Enumeration") +
                 ")");
        break;
      }
      default:
        break;
    }
    if (aDecl.getDefaultType () == EDtdDefaultType.FIXED && !sValue.equals (aDecl.getDefaultValue ()))
      error (sWhat + " must have the fixed value '" + aDecl.getDefaultValue () + "' (Attribute Default Value Legal)");
  }

  /**
   * Applies the attribute declarations: types, normalisation of tokenized values, default values,
   * and (if validating) the attribute validity constraints.
   */
  private void _processAttributesWithDtd (@NonNull final XmlName aElemName,
                                          @Nullable final DtdElementDecl aDecl) throws SAXException
  {
    final int nSpecified = m_nAttrCount;
    for (int i = 0; i < nSpecified; i++)
    {
      final DtdAttributeDecl aAttrDecl = aDecl == null ? null : aDecl.getAttribute (m_aAttrNames[i]);
      m_aAttrDecls[i] = aAttrDecl;
      if (aAttrDecl == null)
      {
        if (m_bValidating)
          error ("Attribute '" + m_aAttrNames[i] + "' must be declared for element type '" + aElemName + "'");
        continue;
      }
      if (aAttrDecl.getType ().isTokenized ())
      {
        final int nStart = m_aAttrValStart[i];
        final int nOldLen = m_aAttrValLen[i];
        final int nNewEnd = collapseSpaces (m_aAttrValues.m_aChars, nStart, nStart + nOldLen);
        if (nNewEnd - nStart != nOldLen)
        {
          m_aAttrValLen[i] = nNewEnd - nStart;
          if (m_nStandalone == 1 && aAttrDecl.isExternal ())
            vc ("The value of attribute '" +
                m_aAttrNames[i] +
                "' is changed by normalisation, but declared in external markup in a standalone document (Standalone Document Declaration)");
        }
      }
      if (m_bValidating)
        _validateAttrValue (aAttrDecl, getAttributeValue (i));
    }
    if (aDecl == null)
      return;
    for (final DtdAttributeDecl aAttrDecl : aDecl.getAttributes ())
    {
      if (_isAttrSpecified (aAttrDecl.getName (), nSpecified))
        continue;
      if (aAttrDecl.getDefaultType () == EDtdDefaultType.REQUIRED)
        vc ("Attribute '" + aAttrDecl.getName () + "' is required for element type '" + aElemName + "' (Required Attribute)");
      else
        if (aAttrDecl.hasDefaultValue ())
        {
          if (m_nStandalone == 1 && aAttrDecl.isExternal ())
            vc ("Attribute '" +
                aAttrDecl.getName () +
                "' gets its default value from external markup in a standalone document (Standalone Document Declaration)");
          final String sValue = aAttrDecl.getDefaultValue ();
          final int nStart = m_aAttrValues.length ();
          m_aAttrValues.append (sValue.toCharArray (), 0, sValue.length ());
          _addAttribute (aAttrDecl.getName (), nStart, sValue.length (), (byte) 0);
          final int i = m_nAttrCount - 1;
          m_aAttrDecls[i] = aAttrDecl;
          m_aAttrValStr[i] = sValue;
          if (m_bValidating)
          {
            final EDtdAttributeType eType = aAttrDecl.getType ();
            if (eType == EDtdAttributeType.IDREF || eType == EDtdAttributeType.IDREFS)
              for (final String s : sValue.split (" "))
                _addIDRef (s);
            else
              if (eType == EDtdAttributeType.ENTITY || eType == EDtdAttributeType.ENTITIES)
                _validateAttrValue (aAttrDecl, sValue);
          }
        }
    }
  }

  // ------------------------------------------------------------------------
  // Validation of content

  private void _validateChildElement (@NonNull final XmlName aName, @Nullable final DtdElementDecl aDecl) throws SAXException
  {
    if (aDecl == null || !aDecl.isDeclared ())
      error ("Element type '" + aName + "' must be declared (Element Valid)");
    if (m_nDepth == 0)
      return;
    final int nParent = m_nDepth - 1;
    final DtdElementDecl aParent = m_aElemDecls[nParent];
    if (aParent == null)
      return;
    switch (aParent.getContentType ())
    {
      case EMPTY:
        error ("The element type '" + aParent.getName () + "' is declared EMPTY but contains the element '" + aName + "'");
        break;
      case MIXED:
        if (!aParent.getMixedNames ().contains (aName))
          error ("The element '" + aName + "' is not allowed in the mixed content of '" + aParent.getName () + "'");
        break;
      case CHILDREN:
      {
        final int nState = m_aElemStates[nParent];
        if (nState != DtdContentAutomaton.ERROR)
        {
          final int nNext = aParent.getAutomaton ().next (nState, aName);
          if (nNext == DtdContentAutomaton.ERROR)
            error ("The element '" +
                   aName +
                   "' is not allowed here in the content of '" +
                   aParent.getName () +
                   "'; expected: " +
                   aParent.getAutomaton ().getExpected (nState) +
                   " (Element Valid)");
          m_aElemStates[nParent] = nNext;
        }
        break;
      }
      default:
        break;
    }
  }

  private void _validateEndElement () throws SAXException
  {
    final int nCur = m_nDepth - 1;
    final DtdElementDecl aDecl = m_aElemDecls[nCur];
    if (aDecl != null && aDecl.getContentType () == EDtdContentType.CHILDREN)
    {
      final int nState = m_aElemStates[nCur];
      if (nState != DtdContentAutomaton.ERROR && !aDecl.getAutomaton ().isFinal (nState))
        error ("The content of element '" +
               aDecl.getName () +
               "' is incomplete; expected: " +
               aDecl.getAutomaton ().getExpected (nState) +
               " (Element Valid)");
    }
  }

  /**
   * Checks character data against the content type of the current element and decides whether it
   * is ignorable white space.
   *
   * @param bDirect
   *        <code>true</code> if the characters come from a character reference or a CDATA section,
   *        which never count as white space in element content
   */
  private void _checkText (final boolean bDirect) throws SAXException
  {
    m_bIgnorableWS = false;
    if (m_nDepth == 0 || m_aDtd == null)
      return;
    final DtdElementDecl aDecl = m_aElemDecls[m_nDepth - 1];
    if (aDecl == null)
      return;
    final EDtdContentType eType = aDecl.getContentType ();
    if (eType == EDtdContentType.CHILDREN)
    {
      final boolean bWS = XmlChars.isAllWS (m_aTextBuf, m_nTextStart, m_nTextLen);
      if (bWS && !bDirect)
      {
        m_bIgnorableWS = true;
        if (m_nStandalone == 1 && aDecl.isExternal () && m_aFrame.m_aEntity == null)
          vc ("White space occurs in the element content of '" +
              aDecl.getName () +
              "', which is declared in external markup in a standalone document (Standalone Document Declaration)");
      }
      else
        if (m_bValidating)
          error ("Character data is not allowed in the element content of '" + aDecl.getName () + "' (Element Valid)");
    }
    else
      if (eType == EDtdContentType.EMPTY && m_bValidating && m_nTextLen > 0)
        error ("The element '" + aDecl.getName () + "' is declared EMPTY but has content (Element Valid)");
  }

  private void _checkEmptyContent (@NonNull final String sWhat) throws SAXException
  {
    if (!m_bValidating || m_nDepth == 0)
      return;
    final DtdElementDecl aDecl = m_aElemDecls[m_nDepth - 1];
    if (aDecl != null && aDecl.getContentType () == EDtdContentType.EMPTY)
      error ("The element '" + aDecl.getName () + "' is declared EMPTY but contains " + sWhat + " (Element Valid)");
  }

  private void _validateEndDocument () throws SAXException
  {
    if (m_aIDRefs != null)
      for (final Map.Entry <String, int []> aEntry : m_aIDRefs.entrySet ())
        if (m_aIDs == null || !m_aIDs.contains (aEntry.getKey ()))
          error ("The IDREF '" + aEntry.getKey () + "' does not match the value of any ID attribute (IDREF)");
  }

  // ------------------------------------------------------------------------
  // Tags

  private int _scanStartTag () throws IOException, SAXException
  {
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("The markup in the document following the root element must be well-formed (invalid start tag)");
    if (!m_bRootSeen && !m_bSeenDoctype)
      scanExternalSubsetWithoutDoctype (aName);
    for (int i = 0; i < m_nLastAttrCount; i++)
      m_aAttrValStr[i] = null;
    m_nAttrCount = 0;
    m_nNsDeclAttrs = 0;
    m_nPrefixedAttrs = 0;
    m_aAttrValues.m_nLen = 0;
    boolean bEmpty = false;
    while (true)
    {
      // inline white space skipping
      boolean bWS = false;
      char c;
      while (true)
      {
        if (m_nPos >= m_nEnd && !fill ())
          throw fatal ("The start tag of element '" + aName + "' is not terminated");
        c = m_aBuf[m_nPos];
        if (c == ' ' || c == '\t')
        {
          m_nPos++;
          bWS = true;
        }
        else
          if (c == '\n' || c == '\r')
          {
            read ();
            bWS = true;
          }
          else
            break;
      }
      if (c == '>')
      {
        m_nPos++;
        break;
      }
      if (c == '/')
      {
        m_nPos++;
        if (read () != '>')
          throw fatal ("The element type '" + aName + "' must be followed by '>' after '/'");
        bEmpty = true;
        break;
      }
      if (!bWS)
        throw fatal ("Element type '" + aName + "' must be followed by either attribute specifications, '>' or '/>'");
      final XmlName aAttrName = scanName ();
      if (aAttrName == null)
        throw fatal ("Element type '" + aName + "' must be followed by either attribute specifications, '>' or '/>' but found " + charDesc (c));
      skipWS ();
      if (read () != '=')
        throw fatal ("Attribute name '" + aAttrName + "' associated with element type '" + aName + "' must be followed by the '=' character");
      skipWS ();
      final int cQuote = read ();
      if (cQuote != '"' && cQuote != '\'')
        throw fatal ("Open quote is expected for attribute '" + aAttrName + "' associated with element type '" + aName + "'");
      final int nValStart = m_aAttrValues.m_nLen;
      _scanAttrValue ((char) cQuote);
      _addAttribute (aAttrName, nValStart, m_aAttrValues.m_nLen - nValStart, ATTR_SPECIFIED);
    }
    _checkDuplicateAttributes (aName);

    DtdElementDecl aDecl = null;
    if (m_aDtd != null)
    {
      aDecl = m_aDtd.getElement (aName);
      if (aDecl != null && aDecl.needsAttributeProcessing () || m_bValidating)
        _processAttributesWithDtd (aName, aDecl);
      else
        if (aDecl != null)
          for (int i = 0; i < m_nAttrCount; i++)
            m_aAttrDecls[i] = aDecl.getAttribute (m_aAttrNames[i]);
    }
    if (m_bValidating)
    {
      if (!m_bRootSeen)
      {
        if (m_aDtd == null)
          error ("Document is invalid: no grammar found");
        else
          if (m_aDtd.getName () != aName)
            error ("The document type declaration's root element type '" +
                   m_aDtd.getName () +
                   "' does not match the root element '" +
                   aName +
                   "' (Root Element Type)");
      }
      if (m_aDtd != null)
        _validateChildElement (aName, aDecl);
    }
    m_bRootSeen = true;
    _pushElement (aName, aDecl, m_nNsCount);
    if (m_bNamespaceAware)
      _processNamespaces (aName);
    else
      m_aElemURIs[m_nDepth - 1] = "";
    m_nLastAttrCount = m_nAttrCount;
    m_bPendingEmptyEnd = bEmpty;
    return START_ELEMENT;
  }

  private int _scanEndTag () throws IOException, SAXException
  {
    final XmlName aExpected = m_aElemNames[m_nDepth - 1];
    final char [] aExp = aExpected.m_aChars;
    final int nLen = aExp.length;
    // fast path: the name followed by '>'
    if (ensure (nLen + 1))
    {
      final char [] aBuf = m_aBuf;
      final int nPos = m_nPos;
      int i = 0;
      while (i < nLen && aBuf[nPos + i] == aExp[i])
        i++;
      if (i == nLen && aBuf[nPos + nLen] == '>')
      {
        m_nPos = nPos + nLen + 1;
        return _endElement ();
      }
    }
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("A name is expected in the end tag");
    if (aName != aExpected)
      throw fatal ("The element type '" + aExpected + "' must be terminated by the matching end-tag '</" + aExpected + ">'");
    skipWS ();
    if (read () != '>')
      throw fatal ("The end-tag for element type '" + aExpected + "' must end with a '>' delimiter");
    return _endElement ();
  }

  private int _endElement () throws SAXException
  {
    if (m_aElemFrames[m_nDepth - 1] != m_aFrame)
      throw fatal ("The element '" + m_aElemNames[m_nDepth - 1] + "' must start and end within the same entity");
    if (m_bValidating)
      _validateEndElement ();
    m_bPendingPop = true;
    return END_ELEMENT;
  }

  // ------------------------------------------------------------------------
  // Text

  /**
   * Scans character data in content.
   *
   * @return <code>true</code> if a CHARACTERS token was produced, <code>false</code> if the current
   *         position is at markup or at the end of the entity.
   */
  private boolean _scanText () throws IOException, SAXException
  {
    final byte [] aStop = XmlChars.TEXT_STOP;
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      final int nStart = m_nPos;
      final boolean bNormEOL = m_aFrame.m_aReader != null;
      final boolean bEOF = m_aFrame.m_bEOF;
      int nPos = nStart;
      int nW = -1;
      int nLine = m_nLine;
      int nLineStart = m_nLineStart;
      boolean bNeedMore = false;
      loop: while (true)
      {
        // the hot loop: one table lookup per character
        if (nW < 0)
        {
          while (nPos < nEnd && aStop[aBuf[nPos]] == 0)
            nPos++;
        }
        else
        {
          while (nPos < nEnd)
          {
            final char c = aBuf[nPos];
            if (aStop[c] != 0)
              break;
            aBuf[nW++] = c;
            nPos++;
          }
        }
        if (nPos >= nEnd)
          break;
        final char c = aBuf[nPos];
        switch (c)
        {
          case '<':
          case '&':
            break loop;
          case '\n':
            nLine++;
            nLineStart = nPos + 1;
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\r':
            if (!bNormEOL)
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (nPos + 1 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nW < 0)
              nW = nPos;
            aBuf[nW++] = '\n';
            nPos++;
            if (nPos < nEnd && aBuf[nPos] == '\n')
              nPos++;
            nLine++;
            nLineStart = nPos;
            continue;
          case ']':
            if (nPos + 2 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nPos + 2 < nEnd && aBuf[nPos + 1] == ']' && aBuf[nPos + 2] == '>')
            {
              m_nPos = nPos;
              m_nLine = nLine;
              m_nLineStart = nLineStart;
              throw fatal ("The character sequence ']]>' must not appear in content unless used to mark the end of a CDATA section");
            }
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          default:
            if (c >= 0xD800 && c <= 0xDBFF)
            {
              if (nPos + 1 >= nEnd)
              {
                if (!bEOF)
                {
                  bNeedMore = true;
                  break loop;
                }
                m_nPos = nPos;
                throw fatal ("Invalid surrogate pair at the end of the input");
              }
              final char c2 = aBuf[nPos + 1];
              if (c2 < 0xDC00 || c2 > 0xDFFF)
              {
                m_nPos = nPos;
                throw fatal ("Invalid surrogate pair (" + charDesc (c) + " followed by " + charDesc (c2) + ")");
              }
              if (nW >= 0)
              {
                aBuf[nW++] = c;
                aBuf[nW++] = c2;
              }
              nPos += 2;
              continue;
            }
            m_nPos = nPos;
            m_nLine = nLine;
            m_nLineStart = nLineStart;
            throw fatal ("An invalid XML character (Unicode: " + charDesc (c) + ") was found in the element content of the document");
        }
      }
      m_nPos = nPos;
      m_nLine = nLine;
      m_nLineStart = nLineStart;
      final int nLen = (nW >= 0 ? nW : nPos) - nStart;
      if (nLen > 0)
      {
        m_aTextBuf = aBuf;
        m_nTextStart = nStart;
        m_nTextLen = nLen;
        return true;
      }
      if (nPos < nEnd && !bNeedMore)
        return false;
      if (!fill () && !bNeedMore)
        return false;
    }
  }

  /**
   * Scans a chunk of a CDATA section.
   *
   * @return <code>true</code> if a chunk was produced, <code>false</code> if the end of the section
   *         was consumed.
   */
  private boolean _scanCDataChunk () throws IOException, SAXException
  {
    while (true)
    {
      final char [] aBuf = m_aBuf;
      final int nEnd = m_nEnd;
      final int nStart = m_nPos;
      final boolean bNormEOL = m_aFrame.m_aReader != null;
      final boolean bEOF = m_aFrame.m_bEOF;
      int nPos = nStart;
      int nW = -1;
      boolean bNeedMore = false;
      boolean bAtEnd = false;
      loop: while (nPos < nEnd)
      {
        final char c = aBuf[nPos];
        if (c >= 0x20 && c < 0xD800 && c != ']')
        {
          if (nW >= 0)
            aBuf[nW++] = c;
          nPos++;
          continue;
        }
        switch (c)
        {
          case ']':
            if (nPos + 2 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nPos + 2 < nEnd && aBuf[nPos + 1] == ']' && aBuf[nPos + 2] == '>')
            {
              bAtEnd = true;
              break loop;
            }
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\n':
            m_nLine++;
            m_nLineStart = nPos + 1;
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\t':
            if (nW >= 0)
              aBuf[nW++] = c;
            nPos++;
            continue;
          case '\r':
            if (!bNormEOL)
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (nPos + 1 >= nEnd && !bEOF)
            {
              bNeedMore = true;
              break loop;
            }
            if (nW < 0)
              nW = nPos;
            aBuf[nW++] = '\n';
            nPos++;
            if (nPos < nEnd && aBuf[nPos] == '\n')
              nPos++;
            m_nLine++;
            m_nLineStart = nPos;
            continue;
          default:
            if (c >= 0xE000 && c < 0xFFFE)
            {
              if (nW >= 0)
                aBuf[nW++] = c;
              nPos++;
              continue;
            }
            if (c >= 0xD800 && c <= 0xDBFF)
            {
              if (nPos + 1 >= nEnd && !bEOF)
              {
                bNeedMore = true;
                break loop;
              }
              if (nPos + 1 < nEnd && aBuf[nPos + 1] >= 0xDC00 && aBuf[nPos + 1] <= 0xDFFF)
              {
                if (nW >= 0)
                {
                  aBuf[nW++] = c;
                  aBuf[nW++] = aBuf[nPos + 1];
                }
                nPos += 2;
                continue;
              }
            }
            m_nPos = nPos;
            throw fatal ("An invalid XML character (Unicode: " + charDesc (c) + ") was found in the CDATA section");
        }
      }
      m_nPos = nPos;
      final int nLen = (nW >= 0 ? nW : nPos) - nStart;
      if (nLen > 0)
      {
        m_aTextBuf = aBuf;
        m_nTextStart = nStart;
        m_nTextLen = nLen;
        return true;
      }
      if (bAtEnd)
      {
        m_nPos += 3;
        return false;
      }
      if (!fill () && !bNeedMore)
        throw fatal ("The CDATA section is not terminated");
    }
  }

  private int _setRefText (final int nCP)
  {
    m_aTextBuf = m_aRefChars;
    m_nTextStart = 0;
    if (nCP < 0x10000)
    {
      m_aRefChars[0] = (char) nCP;
      m_nTextLen = 1;
    }
    else
    {
      m_aRefChars[0] = Character.highSurrogate (nCP);
      m_aRefChars[1] = Character.lowSurrogate (nCP);
      m_nTextLen = 2;
    }
    return CHARACTERS;
  }

  /**
   * Handles a reference in content (after the '&amp;').
   *
   * @return The token, or 0 if an entity was entered without a token
   */
  private int _scanReferenceInContent () throws IOException, SAXException
  {
    if (peek () == '#')
    {
      m_nPos++;
      _setRefText (scanCharRefAfterHash ());
      _checkText (true);
      return CHARACTERS;
    }
    final XmlName aName = scanName ();
    if (aName == null)
      throw fatal ("The entity name must immediately follow the '&' in the entity reference");
    if (read () != ';')
      throw fatal ("The reference to entity '" + aName + "' must end with the ';' delimiter");
    final int nPredef = getPredefinedEntityChar (aName);
    if (nPredef >= 0)
    {
      _setRefText (nPredef);
      _checkText (true);
      if (m_bReportPredefined)
      {
        m_sEntityName = aName.getQName ();
        m_nPendingPredefined = 1;
        return START_ENTITY;
      }
      return CHARACTERS;
    }
    final String sName = aName.getQName ();
    final DtdEntityDecl aEntity = m_aDtd == null ? null : m_aDtd.getGeneralEntity (sName);
    if (aEntity == null || (m_nStandalone == 1 && aEntity.isExternalDecl ()))
    {
      final String sMsg = "The entity '" + sName + "' was referenced, but not declared";
      if (m_aDtd == null || !m_aDtd.hasExternalParts () || m_nStandalone == 1)
        throw fatal (sMsg);
      vc (sMsg);
      m_sEntityName = sName;
      return SKIPPED_ENTITY;
    }
    if (aEntity.isUnparsed ())
      throw fatal ("The unparsed entity '" + sName + "' must not be referenced in content");
    if (aEntity.isInUse ())
      throw fatal ("Recursive reference to entity '" + sName + "'");
    _checkEmptyContent ("a reference to entity '" + sName + "'");
    final InputFrame aFrame;
    if (aEntity.isExternal ())
    {
      if (!m_bValidating && !m_aSettings.isExternalGeneralEntities ())
      {
        m_sEntityName = sName;
        return SKIPPED_ENTITY;
      }
      countExpansion (aEntity, 0);
      aFrame = openExternal (sName, aEntity.getPublicID (), aEntity.getSystemID (), aEntity.getBaseURI ());
      aFrame.m_aEntity = aEntity;
      aFrame.m_sReportName = sName;
      aFrame.m_nElementDepth = m_nDepth;
      pushFrame (aFrame);
      scanXmlDeclIfPresent (true, aFrame);
    }
    else
    {
      countExpansion (aEntity, aEntity.getValue ().length);
      aFrame = createInternalFrame (aEntity, sName);
      aFrame.m_nElementDepth = m_nDepth;
      pushFrame (aFrame);
    }
    if (m_bReportEntities)
    {
      aFrame.m_bReported = true;
      m_sEntityName = sName;
      return START_ENTITY;
    }
    return 0;
  }

  // ------------------------------------------------------------------------
  // Main loop

  private int _nextContent () throws IOException, SAXException
  {
    while (true)
    {
      if (m_nPos >= m_nEnd && !fill ())
      {
        final InputFrame aFrame = m_aFrame;
        if (aFrame.m_aEntity != null)
        {
          if (m_nDepth != aFrame.m_nElementDepth)
            throw fatal ("The replacement text of entity '" +
                         aFrame.m_aEntity.getName () +
                         "' is not well-formed: element '" +
                         m_aElemNames[m_nDepth - 1] +
                         "' is not closed within the entity");
          popFrame ();
          if (aFrame.m_bReported)
          {
            m_sEntityName = aFrame.m_sReportName;
            return END_ENTITY;
          }
          continue;
        }
        throw fatal ("XML document structures must start and end within the same entity (element '" +
                     m_aElemNames[m_nDepth - 1] +
                     "' is not closed)");
      }
      final char c = m_aBuf[m_nPos];
      if (c == '<')
      {
        if (!ensure (2))
          throw fatal ("Incomplete markup at the end of the entity");
        final char c1 = m_aBuf[m_nPos + 1];
        if (c1 == '/')
        {
          m_nPos += 2;
          return _scanEndTag ();
        }
        if (c1 == '!')
        {
          if (lookingAt ("<!--"))
          {
            m_nPos += 4;
            scanCommentBody ();
            _checkEmptyContent ("a comment");
            m_aTextBuf = m_aTok;
            m_nTextStart = 0;
            m_nTextLen = m_nTokLen;
            return COMMENT;
          }
          if (lookingAt ("<![CDATA["))
          {
            m_nPos += 9;
            m_nState = S_CDATA;
            _checkEmptyContent ("a CDATA section");
            if (m_bReportCData)
              return START_CDATA;
            final int nToken = _nextCData ();
            if (nToken != 0)
              return nToken;
            continue;
          }
          throw fatal ("The markup in content must be a comment, a CDATA section or an element");
        }
        if (c1 == '?')
        {
          m_nPos += 2;
          m_aPITarget = scanPI ();
          _checkEmptyContent ("a processing instruction");
          return PROCESSING_INSTRUCTION;
        }
        m_nPos++;
        return _scanStartTag ();
      }
      if (c == '&')
      {
        m_nPos++;
        final int nToken = _scanReferenceInContent ();
        if (nToken != 0)
          return nToken;
        continue;
      }
      if (_scanText ())
      {
        _checkText (false);
        return CHARACTERS;
      }
    }
  }

  /**
   * @return The next token in a CDATA section, or 0 if the section ended without a token
   */
  private int _nextCData () throws IOException, SAXException
  {
    if (_scanCDataChunk ())
    {
      _checkText (true);
      return CHARACTERS;
    }
    m_nState = S_CONTENT;
    return m_bReportCData ? END_CDATA : 0;
  }

  private int _nextOutside () throws IOException, SAXException
  {
    while (true)
    {
      skipWS ();
      final int c = peek ();
      if (c < 0)
      {
        if (m_nState == S_PROLOG)
          throw fatal ("Premature end of file: the document has no root element");
        m_nState = S_END;
        if (m_bValidating)
          _validateEndDocument ();
        return END_DOCUMENT;
      }
      if (c != '<')
        throw fatal (m_nState == S_PROLOG ? "Content is not allowed in prolog"
                                          : "Content is not allowed in trailing section");
      if (!ensure (2))
        throw fatal ("Incomplete markup at the end of the document");
      final char c1 = m_aBuf[m_nPos + 1];
      if (c1 == '?')
      {
        m_nPos += 2;
        m_aPITarget = scanPI ();
        return PROCESSING_INSTRUCTION;
      }
      if (c1 == '!')
      {
        if (lookingAt ("<!--"))
        {
          m_nPos += 4;
          scanCommentBody ();
          m_aTextBuf = m_aTok;
          m_nTextStart = 0;
          m_nTextLen = m_nTokLen;
          return COMMENT;
        }
        if (lookingAt ("<!DOCTYPE"))
        {
          if (m_nState != S_PROLOG || m_bSeenDoctype)
            throw fatal ("The document type declaration must come before the root element and occur only once");
          m_bSeenDoctype = true;
          m_nPos += 9;
          scanDoctypeDecl ();
          return DOCTYPE;
        }
        throw fatal ("The markup in the document preceding the root element must be well-formed");
      }
      if (m_nState == S_EPILOG)
        throw fatal ("The markup in the document following the root element must be well-formed (only one root element is allowed)");
      m_nPos++;
      m_nState = S_CONTENT;
      return _scanStartTag ();
    }
  }

  /**
   * @return The next token. After {@link #END_DOCUMENT} it keeps returning {@link #END_DOCUMENT}.
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on a fatal error, or from the error handler
   */
  public int next () throws IOException, SAXException
  {
    if (m_nPendingPredefined != 0)
    {
      if (m_nPendingPredefined == 1)
      {
        m_nPendingPredefined = 2;
        return CHARACTERS;
      }
      m_nPendingPredefined = 0;
      return END_ENTITY;
    }
    if (m_bPendingPop)
      _popElement ();
    if (m_bPendingEmptyEnd)
    {
      m_bPendingEmptyEnd = false;
      if (m_bValidating)
        _validateEndElement ();
      m_bPendingPop = true;
      return END_ELEMENT;
    }
    switch (m_nState)
    {
      case S_CONTENT:
        return _nextContent ();
      case S_CDATA:
      {
        final int nToken = _nextCData ();
        return nToken != 0 ? nToken : _nextContent ();
      }
      case S_END:
        return END_DOCUMENT;
      default:
        return _nextOutside ();
    }
  }
}
